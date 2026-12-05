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
        // Keep the soil wet so the crop grows at nominal pace.
        assertTrue(farm.water(1, 1, 0));
        farm.tick(59_000);
        assertEquals(PlotState.GROWING, farm.plot(1, 1).state);
        // Ready time may drift a hair from moisture decay debt; tick exactly onto it.
        farm.tick(farm.plot(1, 1).readyAtMillis);
        assertEquals(PlotState.READY, farm.plot(1, 1).state);
        long units = farm.harvest(1, 1, 60_000);
        assertEquals(1, units); // harvest returns units harvested, not coins
        assertEquals(90, farm.coins); // no direct coin conversion anymore
        assertEquals(1, farm.inventory.count(CropType.WHEAT));
        assertEquals(PlotState.PLOWED, farm.plot(1, 1).state);
    }

    @Test
    void harvestStillGrantsXpButNotCoins() {
        FarmState farm = new FarmState(2, 2, 100);
        farm.plow(0, 0);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0)); // coins 90 after seed cost
        farm.tick(60_000);
        assertEquals(1, farm.harvest(0, 0, 60_000));
        assertEquals(90, farm.coins); // harvest no longer converts yield to coins
        assertEquals(10, farm.xp); // xpReward behavior preserved
        assertEquals(1, farm.level);
    }

    @Test
    void sellConvertsProduceToCoins() {
        FarmState farm = new FarmState(2, 2, 50);
        farm.plow(0, 0);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0)); // coins 40
        farm.tick(60_000);
        assertEquals(1, farm.harvest(0, 0, 60_000));
        assertEquals(40, farm.coins);

        long earned = farm.sell(CropType.WHEAT, 1, 25);
        assertEquals(25, earned);
        assertEquals(65, farm.coins); // price * units added
        assertEquals(0, farm.inventory.count(CropType.WHEAT));
    }

    @Test
    void sellMoreThanOwnedFailsCleanly() {
        FarmState farm = new FarmState(2, 2, 100);
        farm.plow(0, 0);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        farm.tick(60_000);
        farm.harvest(0, 0, 60_000); // 1 wheat in inventory

        assertEquals(0, farm.sell(CropType.WHEAT, 2, 25)); // not enough stock
        assertEquals(90, farm.coins); // unchanged (plant cost only)
        assertEquals(1, farm.inventory.count(CropType.WHEAT)); // nothing removed

        assertEquals(0, farm.sell(CropType.CARROT, 1, 60)); // own none at all
        assertEquals(90, farm.coins);
        assertEquals(0, farm.sell(CropType.WHEAT, 0, 25)); // zero units is a no-op
        assertEquals(0, farm.sell(CropType.WHEAT, -1, 25)); // negative rejected
        assertEquals(90, farm.coins);

        assertEquals(25, farm.sell(CropType.WHEAT, 1, 25)); // exact stock still sellable after failures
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
        // Watering tops moisture to max instead of the old one-shot timestamp speedup.
        assertTrue(farm.water(0, 0, 1000));
        assertEquals(FarmState.MOISTURE_MAX, farm.plot(0, 0).moisture, 0f);
        assertEquals(60_000, farm.plot(0, 0).readyAtMillis); // nominal ready time untouched
        assertFalse(farm.water(0, 0, 2000)); // saturated -> no-op
    }
}
