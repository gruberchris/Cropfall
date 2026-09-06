package org.chrisgruber.cropfall.common.sim;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class FarmStateTest {
    @Test
    void plowPlantGrowHarvestCycle() {
        FarmState farm = new FarmState(4, 4, 100);
        assertTrue(farm.plow(1, 1));
        assertFalse(farm.plow(1, 1));
        assertTrue(farm.plant(1, 1, CropType.WHEAT, 0));
        assertEquals(90, farm.coins);
        farm.tick(59_000);
        assertEquals(PlotState.GROWING, farm.plot(1, 1).state);
        farm.tick(60_000);
        assertEquals(PlotState.READY, farm.plot(1, 1).state);
        long earned = farm.harvest(1, 1, 60_000);
        assertEquals(25, earned);
        assertEquals(115, farm.coins);
        assertEquals(PlotState.PLOWED, farm.plot(1, 1).state);
    }

    @Test
    void witherAfterGraceAndClear() {
        FarmState farm = new FarmState(2, 2, 100);
        farm.plow(0, 0);
        farm.plant(0, 0, CropType.WHEAT, 0);
        long witherAt = 60_000 + FarmState.WITHER_GRACE_SECONDS * 1000L;
        farm.tick(witherAt - 1);
        assertEquals(PlotState.READY, farm.plot(0, 0).state);
        farm.tick(witherAt);
        assertEquals(PlotState.WITHERED, farm.plot(0, 0).state);
        assertEquals(0, farm.harvest(0, 0, witherAt));
        assertEquals(PlotState.PLOWED, farm.plot(0, 0).state);
    }

    @Test
    void levelGatingAndWatering() {
        FarmState farm = new FarmState(2, 2, 1000);
        farm.plow(0, 0);
        assertFalse(farm.plant(0, 0, CropType.PUMPKIN, 0));
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        assertTrue(farm.water(0, 0, 1000));
        assertFalse(farm.water(0, 0, 2000));
        assertTrue(farm.plot(0, 0).readyAtMillis < 60_000);
    }
}
