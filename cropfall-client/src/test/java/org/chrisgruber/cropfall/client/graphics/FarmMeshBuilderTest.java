package org.chrisgruber.cropfall.client.graphics;

import static org.junit.jupiter.api.Assertions.*;
import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.chrisgruber.cropfall.common.sim.PlotState;
import org.junit.jupiter.api.Test;

class FarmMeshBuilderTest {
    @Test
    void meshLayoutAndIndices() {
        FarmState farm = new FarmState(4, 4, 500);
        farm.plow(0, 0);
        farm.plant(0, 0, CropType.WHEAT, 0);
        var mesh = FarmMeshBuilder.build(farm, -1, -1, 0);

        // Vertices must be multiples of 4 quads * 9 floats
        assertEquals(0, mesh.vertices().length % (4 * FarmMeshBuilder.VERTEX_FLOATS));
        // Indices must be multiples of 6 (2 triangles per quad)
        assertEquals(0, mesh.indices().length % 6);

        int maxVert = mesh.vertices().length / FarmMeshBuilder.VERTEX_FLOATS - 1;
        for (int i : mesh.indices()) {
            assertTrue(i >= 0 && i <= maxVert, "Index " + i + " out of range [0, " + maxVert + "]");
        }

        // Check finite coordinates and valid normals
        for (int v = 0; v < mesh.vertices().length; v += FarmMeshBuilder.VERTEX_FLOATS) {
            float x = mesh.vertices()[v];
            float y = mesh.vertices()[v + 1];
            float z = mesh.vertices()[v + 2];
            float r = mesh.vertices()[v + 3];
            float g = mesh.vertices()[v + 4];
            float b = mesh.vertices()[v + 5];
            float nx = mesh.vertices()[v + 6];
            float ny = mesh.vertices()[v + 7];
            float nz = mesh.vertices()[v + 8];

            assertTrue(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z));
            assertTrue(r >= 0f && g >= 0f && b >= 0f);
            float normLen = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            assertTrue(normLen > 0.5f && normLen < 1.5f, "Normal length should be approximately 1, got " + normLen);
        }
    }

    @Test
    void cropStagesGenerateDistinctGeometry() {
        for (CropType crop : CropType.values()) {
            FarmState farm = new FarmState(2, 2, 500);
            farm.level = 10;
            farm.plow(0, 0);
            boolean planted = farm.plant(0, 0, crop, 0);
            assertTrue(planted, "Should plant " + crop + " at level 10");

            // Sprout stage (early)
            var sproutMesh = FarmMeshBuilder.build(farm, -1, -1, 0);
            assertTrue(sproutMesh.vertices().length > 0);

            // Mid growth stage
            long midTime = (farm.plot(0, 0).readyAtMillis - farm.plot(0, 0).plantedAtMillis) * 3 / 4;
            farm.tick(midTime);
            var midMesh = FarmMeshBuilder.build(farm, -1, -1, midTime);
            assertTrue(midMesh.vertices().length >= sproutMesh.vertices().length);

            // Ready stage
            farm.tick(farm.plot(0, 0).readyAtMillis + 100);
            assertEquals(PlotState.READY, farm.plot(0, 0).state);
            var readyMesh = FarmMeshBuilder.build(farm, -1, -1, farm.plot(0, 0).readyAtMillis + 100);
            assertTrue(readyMesh.vertices().length > sproutMesh.vertices().length,
                    crop + " ready stage should have richer 3D geometry than sprout");

            // Withered stage
            farm.tick(farm.plot(0, 0).witherAtMillis + 100);
            assertEquals(PlotState.WITHERED, farm.plot(0, 0).state);
            var witheredMesh = FarmMeshBuilder.build(farm, -1, -1, farm.plot(0, 0).witherAtMillis + 100);
            assertTrue(witheredMesh.vertices().length > 0);
        }
    }

    @Test
    void wateredSoilIsDarker() {
        FarmState farm = new FarmState(2, 2, 500);
        farm.plow(0, 0);
        farm.plant(0, 0, CropType.WHEAT, 0);
        float[] dryColor = FarmMeshBuilder.groundColor(farm.plot(0, 0), 0, false);
        boolean watered = farm.water(0, 0, 0);
        assertTrue(watered);
        float[] wetColor = FarmMeshBuilder.groundColor(farm.plot(0, 0), 0, false);

        assertTrue(wetColor[0] < dryColor[0]);
        assertTrue(wetColor[1] < dryColor[1]);
    }

    @Test
    void worldToPlotRoundtrip() {
        FarmState farm = new FarmState(20, 20, 200);
        for (int x = 0; x < 20; x += 7) {
            for (int z = 0; z < 20; z += 5) {
                int[] got = FarmMeshBuilder.worldToPlot(farm, FarmMeshBuilder.centerX(farm, x), FarmMeshBuilder.centerZ(farm, z));
                assertNotNull(got);
                assertEquals(x, got[0]);
                assertEquals(z, got[1]);
            }
        }
        assertNull(FarmMeshBuilder.worldToPlot(farm, 1000f, 1000f));
    }

    @Test
    void groundJitterIsDeterministicAndVariesPerPlot() {
        FarmState farm = new FarmState(4, 4, 500);

        // Same inputs -> identical mesh (stable across frames)
        var a = FarmMeshBuilder.build(farm, -1, -1, 1234L);
        var b = FarmMeshBuilder.build(farm, -1, -1, 1234L);
        assertArrayEquals(a.vertices(), b.vertices());
        assertArrayEquals(a.indices(), b.indices());

        // Jitter stays within +/-5% of the base color and differs between plots
        float[] base = {0.15f, 0.42f, 0.15f}; // GRASS
        boolean anyDifferent = false;
        for (int x = 0; x < 4; x++) {
            for (int z = 0; z < 4; z++) {
                float[] c = FarmMeshBuilder.groundColor(farm.plot(x, z), 0, false);
                for (int i = 0; i < 3; i++) {
                    assertTrue(c[i] >= base[i] * 0.95f - 1e-6f && c[i] <= base[i] * 1.05f + 1e-6f,
                            "Jittered color out of +/-5% band at (" + x + "," + z + ")");
                }
                if (c[0] != base[0] || c[1] != base[1] || c[2] != base[2]) anyDifferent = true;
            }
        }
        assertTrue(anyDifferent, "Per-plot ground colors should not all be identical");

        // Jitter is a pure function of (x,z)
        assertEquals(FarmMeshBuilder.plotJitter(3, 7), FarmMeshBuilder.plotJitter(3, 7), 0f);
    }

    @Test
    void selectedPlotColorPulsesWithTime() {
        FarmState farm = new FarmState(2, 2, 500);
        var plot = farm.plot(1, 1);

        // Pulse period is ~1600ms; quarter-period samples land on different brightness levels
        float[] atZero = FarmMeshBuilder.groundColor(plot, 0L, true);
        float[] atQuarter = FarmMeshBuilder.groundColor(plot, 400L, true);

        // Deterministic for the same timestamp
        assertArrayEquals(atZero, FarmMeshBuilder.groundColor(plot, 0L, true));

        boolean differs = false;
        for (int i = 0; i < 3; i++) {
            if (atZero[i] != atQuarter[i]) differs = true;
        }
        assertTrue(differs, "Selected plot color should vary with nowMillis");

        // Selection still brightens relative to unselected on average
        float[] plain = FarmMeshBuilder.groundColor(plot, 0L, false);
        assertTrue(atZero[1] > plain[1]);
    }

    @Test
    void tilledPlotsGetFurrowsAndSelectionRingWithoutOverflow() {
        FarmState farm = new FarmState(8, 8, 500);
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) {
                farm.plow(x, z);
            }
        }
        // Selected plot exercises the pulsing ring path too
        var mesh = FarmMeshBuilder.build(farm, 3, 5, 700L);

        assertEquals(0, mesh.vertices().length % (4 * FarmMeshBuilder.VERTEX_FLOATS));
        int maxVert = mesh.vertices().length / FarmMeshBuilder.VERTEX_FLOATS - 1;
        for (int i : mesh.indices()) {
            assertTrue(i >= 0 && i <= maxVert, "Index " + i + " out of range");
        }

        // Furrows add geometry: per tilled plot 3 ridge quads, plus the selection ring's 4 quads.
        // Total = skirt(1) + grounds(64) + furrows(192) + ring(4).
        int plowedQuads = mesh.vertices().length / (4 * FarmMeshBuilder.VERTEX_FLOATS);
        assertEquals(1 + 64 + 64 * 3 + 4, plowedQuads);

        // Stress the budget: a full farm of ready wheat (heaviest crop geometry) must not overflow
        FarmState big = new FarmState(20, 20, 10_000_000);
        big.level = 10;
        for (int x = 0; x < 20; x++) {
            for (int z = 0; z < 20; z++) {
                big.plow(x, z);
                assertTrue(big.plant(x, z, CropType.WHEAT, 0));
            }
        }
        long readyTime = big.plot(0, 0).readyAtMillis + 100;
        big.tick(readyTime);
        var stressMesh = FarmMeshBuilder.build(big, 0, 0, readyTime);
        assertTrue(stressMesh.vertices().length > 0);
    }
}
