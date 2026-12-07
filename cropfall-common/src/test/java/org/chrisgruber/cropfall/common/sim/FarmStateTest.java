package org.chrisgruber.cropfall.common.sim;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class FarmStateTest {
    @Test
    void plowPlantGrowHarvestCycle() {
        FarmState farm = new FarmState(4, 4, 100);
        assertTrue(farm.plow(1, 1));
        assertFalse(farm.plow(1, 1));
        farm.seeds.add(CropType.WHEAT, 1); // planting consumes a held seed, not coins
        assertTrue(farm.plant(1, 1, CropType.WHEAT, 0));
        assertEquals(100, farm.coins); // seeds replaced the coin charge
        // Keep the soil wet so the crop grows at nominal pace.
        assertTrue(farm.water(1, 1, 0));
        farm.tick(59_000);
        assertEquals(PlotState.GROWING, farm.plot(1, 1).state);
        // Ready time may drift a hair from moisture decay debt; tick exactly onto it.
        farm.tick(farm.plot(1, 1).readyAtMillis);
        assertEquals(PlotState.READY, farm.plot(1, 1).state);
        long units = farm.harvest(1, 1, 60_000);
        assertEquals(1, units); // harvest returns units harvested, not coins
        assertEquals(100, farm.coins); // no direct coin conversion anymore
        assertEquals(1, farm.inventory.count(CropType.WHEAT));
        assertEquals(PlotState.PLOWED, farm.plot(1, 1).state);
    }

    @Test
    void harvestStillGrantsXpButNotCoins() {
        FarmState farm = new FarmState(2, 2, 100);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0)); // coins untouched: seeds replaced the charge
        farm.tick(60_000);
        assertEquals(1, farm.harvest(0, 0, 60_000));
        assertEquals(100, farm.coins); // harvest no longer converts yield to coins
        assertEquals(10, farm.xp); // xpReward behavior preserved
        assertEquals(1, farm.level);
    }

    @Test
    void sellConvertsProduceToCoins() {
        FarmState farm = new FarmState(2, 2, 50);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0)); // coins stay 50
        farm.tick(60_000);
        assertEquals(1, farm.harvest(0, 0, 60_000));
        assertEquals(50, farm.coins);

        long earned = farm.sell(CropType.WHEAT, 1, 25);
        assertEquals(25, earned);
        assertEquals(75, farm.coins); // price * units added
        assertEquals(0, farm.inventory.count(CropType.WHEAT));
    }

    @Test
    void sellMoreThanOwnedFailsCleanly() {
        FarmState farm = new FarmState(2, 2, 100);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        farm.tick(60_000);
        farm.harvest(0, 0, 60_000); // 1 wheat in inventory

        assertEquals(0, farm.sell(CropType.WHEAT, 2, 25)); // not enough stock
        assertEquals(100, farm.coins); // unchanged (planting no longer costs coins)
        assertEquals(1, farm.inventory.count(CropType.WHEAT)); // nothing removed

        assertEquals(0, farm.sell(CropType.CARROT, 1, 60)); // own none at all
        assertEquals(100, farm.coins);
        assertEquals(0, farm.sell(CropType.WHEAT, 0, 25)); // zero units is a no-op
        assertEquals(0, farm.sell(CropType.WHEAT, -1, 25)); // negative rejected
        assertEquals(100, farm.coins);

        assertEquals(25, farm.sell(CropType.WHEAT, 1, 25)); // exact stock still sellable after failures
    }

    @Test
    void witherAfterGraceAndClear() {
        FarmState farm = new FarmState(2, 2, 100);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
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
        assertFalse(farm.plant(0, 0, CropType.PUMPKIN, 0)); // level gate fires before any seed check
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        // Watering tops moisture to max instead of the old one-shot timestamp speedup.
        assertTrue(farm.water(0, 0, 1000));
        assertEquals(FarmState.MOISTURE_MAX, farm.plot(0, 0).moisture, 0f);
        assertEquals(60_000, farm.plot(0, 0).readyAtMillis); // nominal ready time untouched
        assertFalse(farm.water(0, 0, 2000)); // saturated -> no-op
    }

    @Test
    void sellHeldUsesCurrentMarketPrice() {
        FarmState farm = new FarmState(2, 2, 0);
        long t = 3 * Market.DAY_MILLIS + 54_321L; // mid-series instant, not a day boundary
        farm.inventory.add(CropType.CARROT, 4);

        long earned = farm.sellHeld(CropType.CARROT, t);
        assertEquals(4 * Market.price(CropType.CARROT, t), earned);
        assertEquals(earned, farm.coins);
        assertEquals(0, farm.inventory.count(CropType.CARROT)); // whole stack gone
    }

    @Test
    void sellEverythingSellsWholeBarnAtMarketPrices() {
        FarmState farm = new FarmState(2, 2, 10);
        long t = 5 * Market.DAY_MILLIS + 7L;
        farm.inventory.add(CropType.WHEAT, 3);
        farm.inventory.add(CropType.CARROT, 2);
        farm.inventory.add(CropType.PUMPKIN, 1);

        long expected = 3 * Market.price(CropType.WHEAT, t)
                + 2 * Market.price(CropType.CARROT, t)
                + 1 * Market.price(CropType.PUMPKIN, t);
        assertEquals(expected, farm.sellEverything(t));
        assertTrue(farm.inventory.isEmpty());
        assertEquals(10 + expected, farm.coins);
    }

    @Test
    void sellingFromEmptyBarnIsANoOp() {
        FarmState farm = new FarmState(2, 2, 7);
        long versionBefore = farm.version;
        assertEquals(0, farm.sellHeld(CropType.WHEAT, 123L)); // holds none
        assertEquals(0, farm.sellEverything(123L)); // barn empty
        assertEquals(versionBefore, farm.version); // nothing mutated, no renderer rebuild triggered
        assertEquals(7, farm.coins);
    }
}
