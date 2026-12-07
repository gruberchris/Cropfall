package org.chrisgruber.cropfall.client.graphics;

import static org.junit.jupiter.api.Assertions.*;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.junit.jupiter.api.Test;

class SetDressingBuilderTest {

    private static int quads(FarmMeshBuilder.MeshData m) {
        return m.vertices().length / (4 * FarmMeshBuilder.VERTEX_FLOATS);
    }

    @Test
    void buildIsDeterministicAndWithinBudget() {
        FarmState farm = new FarmState(8, 8, 500);
        var a = SetDressingBuilder.build(farm);
        var b = SetDressingBuilder.build(farm);
        assertArrayEquals(a.vertices(), b.vertices(), "same extent must yield the identical mesh");
        assertArrayEquals(a.indices(), b.indices());

        int q = quads(a);
        assertTrue(q > 0, "dressing should emit geometry");
        assertTrue(q <= SetDressingBuilder.MAX_DRESSING_QUADS, "quads=" + q);
        assertEquals(0, a.vertices().length % (4 * FarmMeshBuilder.VERTEX_FLOATS));
        assertEquals(0, a.indices().length % 6);

        int maxVert = a.vertices().length / FarmMeshBuilder.VERTEX_FLOATS - 1;
        for (int i : a.indices()) {
            assertTrue(i >= 0 && i <= maxVert, "index " + i + " out of range");
        }
        for (float f : a.vertices()) {
            assertTrue(Float.isFinite(f), "dressing vertex must be finite");
        }
    }

    @Test
    void worstCaseExtentStillFitsBudget() {
        // MAX_FARM_SIZE fence posts dominate the quad count; the budget must hold there.
        FarmState big = new FarmState(FarmState.MAX_FARM_SIZE, FarmState.MAX_FARM_SIZE, 10_000);
        var mesh = SetDressingBuilder.build(big);
        assertTrue(quads(mesh) <= SetDressingBuilder.MAX_DRESSING_QUADS,
                "quads=" + quads(mesh) + " budget=" + SetDressingBuilder.MAX_DRESSING_QUADS);
    }

    /**
     * A3 alpha-channel pin: dressing and emissive windows are opaque geometry, so every vertex's
     * trailing alpha lane must be exactly 1.0 — the scene/HUD pipelines blend by src-alpha now,
     * and any sub-1.0 write here would make fence posts/trees/barn translucent.
     */
    @Test
    void dressingAndWindowsWriteOpaqueAlpha() {
        FarmState farm = new FarmState(8, 8, 500);
        float[][] meshes = {SetDressingBuilder.build(farm).vertices(),
                SetDressingBuilder.buildWindows(farm, 1f).vertices()};
        for (float[] v : meshes) {
            assertEquals(0, v.length % FarmMeshBuilder.VERTEX_FLOATS);
            for (int i = 9; i < v.length; i += FarmMeshBuilder.VERTEX_FLOATS) {
                assertEquals(1.0f, v[i], "dressing/window vertex alpha must be opaque 1.0");
            }
        }
    }

    @Test
    void scatterStaysOutsideFenceAndClearOfProps() {
        FarmState farm = new FarmState(8, 8, 500);
        float fx = SetDressingBuilder.fenceHalfX(farm);
        float fz = SetDressingBuilder.fenceHalfZ(farm);
        SetDressingBuilder.PondRect pond = SetDressingBuilder.pondRect(farm);
        SetDressingBuilder.Rect barn = SetDressingBuilder.barnRect(farm);
        float[] scare = SetDressingBuilder.scarecrowPos(farm);

        float[][] spots = SetDressingBuilder.scatter(farm, 40, 7, 1.5f, 4.0f);
        assertTrue(spots.length > 0);
        for (float[] p : spots) {
            // Beyond the fence line on at least one axis (never inside the plot grid).
            assertTrue(Math.abs(p[0]) > fx || Math.abs(p[1]) > fz, "prop inside farm: " + p[0] + "," + p[1]);
            // Pond / barn / scarecrow clearances.
            assertFalse(Math.abs(p[0] - pond.cx()) < pond.half() + 1.3f
                    && Math.abs(p[1] - pond.cz()) < pond.half() + 1.3f, "prop in pond");
            assertFalse(Math.abs(p[0] - barn.cx()) < barn.halfX() + 1.2f
                    && Math.abs(p[1] - barn.cz()) < barn.halfZ() + 1.2f, "prop in barn");
            assertFalse(Math.abs(p[0] - scare[0]) < 1.1f && Math.abs(p[1] - scare[1]) < 1.1f,
                    "prop on scarecrow");
        }

        // Deterministic: same arguments -> identical spots.
        assertArrayEquals(spots, SetDressingBuilder.scatter(farm, 40, 7, 1.5f, 4.0f));
    }

    @Test
    void layoutKeepsPropsAndWaterInsideApron() {
        FarmState farm = new FarmState(8, 8, 500);
        float apronHalf = SetDressingBuilder.skirtHalf(farm) + SetDressingBuilder.APRON_MARGIN;
        SetDressingBuilder.PondRect pond = SetDressingBuilder.pondRect(farm);
        assertTrue(pond.cx() + pond.half() < apronHalf, "pond must sit on the apron");
        assertTrue(pond.cz() + pond.half() < apronHalf, "pond must sit on the apron");
        SetDressingBuilder.Rect barn = SetDressingBuilder.barnRect(farm);
        assertTrue(Math.abs(barn.cz()) + barn.halfZ() < apronHalf, "barn must sit on the apron");
    }

    /**
     * Tier-1 #1 refill click target: pointInPond must cover the whole visible pond (water surface
     * PLUS its dirt rim) and nothing beyond it, and must follow the extent-derived pondRect across
     * an expansion. The rim half-width is pinned here so emitter and hit test cannot drift apart.
     */
    @Test
    void pointInPondCoversWaterAndRimButNothingBeyond() {
        FarmState farm = new FarmState(8, 8, 500);
        SetDressingBuilder.PondRect pond = SetDressingBuilder.pondRect(farm);
        float outer = pond.half() + 0.5f; // water half-size + dirt rim width (emitter constant)

        // Center and anywhere on the water or rim count (just-inside-the-edge probes: exact
        // float equality at cx+outer is not associative, and clicks are continuous anyway).
        assertTrue(SetDressingBuilder.pointInPond(farm, pond.cx(), pond.cz()));
        assertTrue(SetDressingBuilder.pointInPond(farm, pond.cx() - pond.half(), pond.cz()), "water edge");
        assertTrue(SetDressingBuilder.pointInPond(farm, pond.cx() + outer - 0.001f, pond.cz()), "outer rim");
        assertTrue(SetDressingBuilder.pointInPond(farm, pond.cx(), pond.cz() - outer + 0.001f), "outer rim (z)");

        // One epsilon beyond the rim on any axis does not.
        assertFalse(SetDressingBuilder.pointInPond(farm, pond.cx() + outer + 0.01f, pond.cz()));
        assertFalse(SetDressingBuilder.pointInPond(farm, pond.cx(), pond.cz() + outer + 0.01f));

        // The plot grid itself is never "pond" (refill clicks cannot steal field clicks).
        assertFalse(SetDressingBuilder.pointInPond(farm, 0f, 0f), "farm center is not the pond");

        // Expansion re-centers the extent formula; the predicate must track the NEW footprint
        // exactly (the pond moves one PITCH per axis, so boundaries shift with it).
        FarmState grown = new FarmState(10, 10, 500);
        SetDressingBuilder.PondRect moved = SetDressingBuilder.pondRect(grown);
        assertNotEquals(pond.cx(), moved.cx(), "expansion re-centers the pond");
        float grownOuter = moved.half() + 0.5f;
        assertTrue(SetDressingBuilder.pointInPond(grown, moved.cx(), moved.cz()));
        assertFalse(SetDressingBuilder.pointInPond(grown, moved.cx() + grownOuter + 0.01f, moved.cz()),
                "expanded farm's rim boundary is checked against the moved pond");
        // Purity: querying one extent never disturbs another's geometry.
        assertTrue(SetDressingBuilder.pointInPond(farm, pond.cx(), pond.cz()));
    }

    @Test
    void barnWindowsGlowWithNightFactor() {
        FarmState farm = new FarmState(8, 8, 500);
        var day = SetDressingBuilder.buildWindows(farm, 0f);
        var night = SetDressingBuilder.buildWindows(farm, 1f);

        int q = quads(day);
        assertTrue(q >= 1 && q <= SetDressingBuilder.MAX_EMISSIVE_QUADS, "window quads=" + q);
        assertEquals(quads(night), q, "geometry is static; only colors move");
        assertArrayEquals(day.indices(), night.indices());

        // Positions/normals are static; only the color channels lerp with night.
        boolean colorDiffers = false;
        for (int i = 0; i < day.vertices().length; i++) {
            int lane = i % FarmMeshBuilder.VERTEX_FLOATS;
            if (lane >= 3 && lane <= 5) { // color.rgb
                if (day.vertices()[i] != night.vertices()[i]) colorDiffers = true;
            } else {
                assertEquals(day.vertices()[i], night.vertices()[i], "position/normal float " + i + " must not move");
            }
        }
        assertTrue(colorDiffers, "window colors must lerp with the night factor");

        // Night glow is warmer: red channel rises to 1.0 at night=1 (day glass sits at 0.2).
        assertEquals(0.2f, day.vertices()[3], 1e-6f);
        assertEquals(1.0f, night.vertices()[3], 1e-6f);
    }
}
