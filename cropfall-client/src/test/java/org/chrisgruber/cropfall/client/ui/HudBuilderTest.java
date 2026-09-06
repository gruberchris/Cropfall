package org.chrisgruber.cropfall.client.ui;

import static org.junit.jupiter.api.Assertions.*;

import org.chrisgruber.cropfall.client.engine.InputState;
import org.chrisgruber.cropfall.client.engine.InputState.Tool;
import org.chrisgruber.cropfall.client.graphics.FarmMeshBuilder;
import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.FarmState;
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
}
