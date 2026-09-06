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
}
