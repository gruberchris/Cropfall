package org.chrisgruber.cropfall.client.ui;

import static org.junit.jupiter.api.Assertions.*;

import org.chrisgruber.cropfall.client.engine.InputState;
import org.chrisgruber.cropfall.client.engine.InputState.Tool;
import org.chrisgruber.cropfall.client.graphics.FarmMeshBuilder;
import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.chrisgruber.cropfall.common.sim.Plot;
import org.chrisgruber.cropfall.common.sim.PlotState;
import org.junit.jupiter.api.Test;

class HudBuilderTest {

    @Test
    void hudMeshLayoutAndIndices() {
        FarmState farm = new FarmState(4, 4, 500);
        InputState input = new InputState();
        var hudMesh = HudBuilder.build(1280, 720, farm, input, 10_000L);

        assertTrue(hudMesh.vertices().length > 0);
        assertEquals(0, hudMesh.vertices().length % (4 * FarmMeshBuilder.VERTEX_FLOATS));
        assertEquals(0, hudMesh.indices().length % 6);

        int maxVert = hudMesh.vertices().length / FarmMeshBuilder.VERTEX_FLOATS - 1;
        for (int i : hudMesh.indices()) {
            assertTrue(i >= 0 && i <= maxVert);
        }
    }

    @Test
    void hotbarClickDetection() {
        int sw = 1280;
        int sh = 720;
        int startX = HudBuilder.hotbarStartX(sw);
        int startY = HudBuilder.hotbarStartY(sh);

        // Click on each slot center
        for (int i = 0; i < HudBuilder.TOTAL_SLOTS; i++) {
            double mx = startX + i * (HudBuilder.SLOT_W + HudBuilder.SLOT_GAP) + HudBuilder.SLOT_W / 2.0;
            double my = startY + HudBuilder.SLOT_H / 2.0;
            assertEquals(i, HudBuilder.getClickedSlot(mx, my, sw, sh));
        }

        // Outside hotbar
        assertEquals(-1, HudBuilder.getClickedSlot(10, 10, sw, sh));
        assertEquals(-1, HudBuilder.getClickedSlot(startX - 50, startY, sw, sh));
        assertEquals(-1, HudBuilder.getClickedSlot(startX, startY - 50, sw, sh));
    }

    @Test
    void buildsCleanlyForAllToolsAndCropStates() {
        FarmState farm = new FarmState(5, 5, 1000);
        // Set up various plot states
        farm.plow(0, 0); // PLOWED
        farm.plow(0, 1);
        farm.plant(0, 1, CropType.WHEAT, 1_000L); // GROWING dry
        farm.plow(0, 2);
        farm.plant(0, 2, CropType.CARROT, 1_000L);
        farm.water(0, 2, 2_000L); // GROWING watered
        farm.plow(0, 3);
        farm.plant(0, 3, CropType.WHEAT, 1_000L);
        farm.tick(1_000L + 60_000L); // READY
        farm.plow(0, 4);
        farm.plant(0, 4, CropType.WHEAT, 1_000L);
        farm.tick(1_000L + 60_000L + FarmState.WITHER_GRACE_SECONDS * 1000L); // WITHERED

        InputState input = new InputState();

        // Test each tool mode and each plot inspection
        for (Tool tool : Tool.values()) {
            input.tool = tool;
            for (CropType crop : CropType.values()) {
                input.crop = crop;
                for (int z = 0; z < 5; z++) {
                    input.selX = 0;
                    input.selZ = z;
                    input.hasSelection = true;
                    var mesh = HudBuilder.build(1280, 720, farm, input, 10_000L);
                    assertTrue(mesh.vertices().length > 0);
                    assertTrue(mesh.indices().length > 0);
                }
            }
        }

        // Test without selection
        input.hasSelection = false;
        var noSelMesh = HudBuilder.build(1280, 720, farm, input, 10_000L);
        assertTrue(noSelMesh.vertices().length > 0);
    }

    @Test
    void needsWaterOnlyForDryGrowingPlots() {
        FarmState farm = new FarmState(2, 2, 500);
        assertFalse(HudBuilder.needsWater(farm.plot(0, 0)), "GRASS never needs water");

        assertTrue(farm.plow(0, 0));
        assertFalse(HudBuilder.needsWater(farm.plot(0, 0)), "PLOWED soil never needs water");

        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        Plot g = farm.plot(0, 0);
        assertTrue(HudBuilder.needsWater(g), "freshly planted dry soil needs water");

        // Threshold is strictly-below: exactly NEEDS_WATER_MOISTURE does not cue.
        g.moisture = HudBuilder.NEEDS_WATER_MOISTURE;
        assertFalse(HudBuilder.needsWater(g));
        g.moisture = HudBuilder.NEEDS_WATER_MOISTURE - 0.1f;
        assertTrue(HudBuilder.needsWater(g));

        farm.water(0, 0, 0);
        assertFalse(HudBuilder.needsWater(g), "watered soil does not need water");

        // Residual moisture on a ripe plot must NOT cue (no misleading prompt post-ripening).
        g.state = PlotState.READY;
        g.moisture = 10f;
        assertFalse(HudBuilder.needsWater(g));

        // Withered plots keep that same frozen residual and must not cue either: dead crops
        // are never watered, so a prompt there would be misleading just like on READY.
        g.state = PlotState.WITHERED;
        assertFalse(HudBuilder.needsWater(g));
    }

    @Test
    void moistureFractionClampsToUnitRange() {
        FarmState farm = new FarmState(1, 1, 0);
        Plot p = farm.plot(0, 0);
        assertEquals(0f, HudBuilder.moistureFraction(p), 0f);
        p.moisture = FarmState.MOISTURE_MAX;
        assertEquals(1f, HudBuilder.moistureFraction(p), 0f);
        // Defensive clamps: the sim never produces out-of-range moisture, but a negative or
        // over-max value must not yield negative bar widths or >1 fills.
        p.moisture = -5f;
        assertEquals(0f, HudBuilder.moistureFraction(p), 0f);
        p.moisture = 150f;
        assertEquals(1f, HudBuilder.moistureFraction(p), 0f);
    }

    @Test
    void growingInspectorMoistureReadoutBuildsCleanlyAndDeterministically() {
        FarmState farm = new FarmState(2, 2, 500);
        assertTrue(farm.plow(0, 0));
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0)); // GROWING dry -> NEEDS WATER cue path
        Plot p = farm.plot(0, 0);

        InputState input = new InputState();
        input.hasSelection = true;
        input.selX = 0;
        input.selZ = 0;

        // Dry: cue text present, bar trough only (no fill quad at zero moisture).
        var dryMesh = HudBuilder.build(1280, 720, farm, input, 30_000L);
        assertValidHudMesh(dryMesh);

        // Mid levels with identically shaped digits ("MOIST 30%" vs "MOIST 50%"): no cue,
        // partial bar fill. Same element count — the bar reacts via width/color, never geometry.
        // (Count equality is only asserted across same-digit-shape readouts: this segment font
        // draws different digits with different rect counts, e.g. '9' has more segments than '3'.)
        p.moisture = 30f;
        var midMesh = HudBuilder.build(1280, 720, farm, input, 30_000L);
        assertValidHudMesh(midMesh);

        p.moisture = 50f;
        var highMesh = HudBuilder.build(1280, 720, farm, input, 30_000L);
        assertValidHudMesh(highMesh);
        assertEquals(midMesh.vertices().length, highMesh.vertices().length);

        // The dry inspector carries the NEEDS WATER cue text: strictly more geometry than the
        // cue-free mid-level card (which only adds a single fill quad in exchange).
        assertTrue(dryMesh.vertices().length > midMesh.vertices().length,
                "NEEDS WATER cue should add visible geometry to the dry inspector");

        // Saturated reads "MOIST 100%" — one digit longer than two-digit levels, so its mesh is
        // legitimately larger; it must still build cleanly and deterministically.
        p.moisture = FarmState.MOISTURE_MAX;
        var wetMesh = HudBuilder.build(1280, 720, farm, input, 30_000L);
        assertValidHudMesh(wetMesh);

        // Deterministic for identical inputs (vector HUD has no wall-clock dependence here).
        var wetAgain = HudBuilder.build(1280, 720, farm, input, 30_000L);
        assertArrayEquals(wetMesh.vertices(), wetAgain.vertices());
        assertArrayEquals(wetMesh.indices(), wetAgain.indices());
    }

    @Test
    void moistureBarQuadsArePinnedInGeometry() {
        FarmState farm = new FarmState(2, 2, 500);
        assertTrue(farm.plow(0, 0));
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0)); // GROWING dry -> NEEDS WATER cue path
        Plot p = farm.plot(0, 0);

        InputState input = new InputState();
        input.hasSelection = true;
        input.selX = 0;
        input.selZ = 0;

        // m=0 emits the trough only (fraction 0 skips the fill); m=6 adds exactly one narrow
        // fill quad. Both levels sit below the needs-water threshold, so both cards carry the
        // identical cue and timer text, and "MOIST 0%" vs "MOIST 6%" draw digits with equal
        // rect counts ('0' and '6' masks are both 6 segments) — the vertex delta is therefore
        // exactly one fill quad, with no digit-shape correction needed.
        var dryMesh = HudBuilder.build(1280, 720, farm, input, 30_000L);
        p.moisture = 6f;
        var dampMesh = HudBuilder.build(1280, 720, farm, input, 30_000L);

        assertEquals(dryMesh.vertices().length + 4 * FarmMeshBuilder.VERTEX_FLOATS,
                dampMesh.vertices().length, "the fill quad must be the only geometry difference");

        // Direct geometric pin on the bar row itself: exactly one quad (the trough) when dry,
        // two (trough + fill) when damp. Deleting either emitRect in HudBuilder's GROWING case
        // drops one of these counts and fails this test.
        int barY = HudBuilder.hotbarStartY(720) + 43; // inspector card row: cardY + 43, height 4
        assertEquals(1, countQuadsInRow(dryMesh, barY), "trough quad missing at moisture 0");
        assertEquals(2, countQuadsInRow(dampMesh, barY), "fill quad missing at moisture 6");
    }

    /** Counts quads whose y extent lies exactly in the inspector's moisture-bar row [barY, barY+4]. */
    private static int countQuadsInRow(FarmMeshBuilder.MeshData mesh, int barY) {
        float[] v = mesh.vertices();
        int stride = 4 * FarmMeshBuilder.VERTEX_FLOATS;
        int count = 0;
        for (int q = 0; q * stride < v.length; q++) {
            float ymin = Float.MAX_VALUE;
            float ymax = -Float.MAX_VALUE;
            for (int i = 0; i < 4; i++) {
                float y = v[q * stride + i * FarmMeshBuilder.VERTEX_FLOATS + 1];
                ymin = Math.min(ymin, y);
                ymax = Math.max(ymax, y);
            }
            if (ymin == barY && ymax == barY + 4) count++;
        }
        return count;
    }

    private static void assertValidHudMesh(FarmMeshBuilder.MeshData mesh) {
        assertTrue(mesh.vertices().length > 0);
        assertEquals(0, mesh.vertices().length % (4 * FarmMeshBuilder.VERTEX_FLOATS));
        assertEquals(0, mesh.indices().length % 6);
        int maxVert = mesh.vertices().length / FarmMeshBuilder.VERTEX_FLOATS - 1;
        for (int i : mesh.indices()) {
            assertTrue(i >= 0 && i <= maxVert, "Index " + i + " out of range [0, " + maxVert + "]");
        }
    }
}
