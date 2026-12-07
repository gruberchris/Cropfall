package org.chrisgruber.cropfall.common.sim;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/** Headless unit tests for fertilizer and crop quality tiers. */
class FertilizerTest {

    @Test
    void fertilizeRequiresGrowingPlotAndBags() {
        FarmState farm = new FarmState(2, 2, 100);
        
        // Can't fertilize GRASS.
        assertFalse(farm.fertilize(0, 0), "Cannot fertilize GRASS plot");
        
        // Plow and plant.
        assertTrue(farm.plow(0, 0));
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        
        // Can't fertilize without bags.
        assertEquals(0, farm.fertilizerBags);
        assertFalse(farm.fertilize(0, 0), "Cannot fertilize without bags");
        
        // Give bags and fertilize.
        farm.fertilizerBags = 1;
        assertTrue(farm.fertilize(0, 0), "Should fertilize with available bag");
        assertEquals(0, farm.fertilizerBags, "Bag should be consumed");
        assertTrue(farm.plot(0, 0).fertilized, "Plot should be marked fertilized");
        
        // Can't fertilize twice.
        farm.fertilizerBags = 1;
        assertFalse(farm.fertilize(0, 0), "Cannot fertilize already-fertilized plot");
        assertEquals(1, farm.fertilizerBags, "Bag should not be consumed on failed fertilize");
    }

    @Test
    void fertilizedCropYieldsHighQuality() {
        FarmState farm = new FarmState(2, 2, 100);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        
        // Fast-forward to READY.
        long readyTime = CropType.WHEAT.growTimeSeconds * 1000L;
        farm.tick(readyTime);
        
        // Fertilize before harvest (still GROWING->READY transition happened, but plot is still valid).
        // Actually, once READY we can't fertilize anymore (state != GROWING). Let's fertilize before ticking.
        farm = new FarmState(2, 2, 100);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        farm.fertilizerBags = 1;
        assertTrue(farm.fertilize(0, 0));
        
        // Now tick to READY.
        farm.tick(readyTime);
        assertEquals(PlotState.READY, farm.plot(0, 0).state);
        
        // Harvest should yield HIGH quality.
        assertEquals(1, farm.harvest(0, 0, readyTime));
        assertEquals(1, farm.inventory.count(CropType.WHEAT, CropQuality.HIGH), 
                "Fertilized crop should yield HIGH quality");
        assertEquals(0, farm.inventory.count(CropType.WHEAT, CropQuality.NORMAL),
                "No NORMAL quality should be yielded");
    }

    @Test
    void unfertilizedCropYieldsNormalQuality() {
        FarmState farm = new FarmState(2, 2, 100);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        
        long readyTime = CropType.WHEAT.growTimeSeconds * 1000L;
        farm.tick(readyTime);
        
        assertEquals(1, farm.harvest(0, 0, readyTime));
        assertEquals(1, farm.inventory.count(CropType.WHEAT, CropQuality.NORMAL), 
                "Unfertilized crop should yield NORMAL quality");
        assertEquals(0, farm.inventory.count(CropType.WHEAT, CropQuality.HIGH),
                "No HIGH quality should be yielded");
    }

    @Test
    void highQualitySellsForMore() {
        FarmState farm = new FarmState(2, 2, 100);
        
        // Add one HIGH wheat only (to test price scaling in isolation).
        farm.inventory.add(CropType.WHEAT, CropQuality.HIGH, 1);
        
        long basePrice = 25; // Wheat's yieldCoins
        
        // Sell HIGH (should earn 1.5x base price).
        long highEarned = farm.sell(CropType.WHEAT, 1, basePrice);
        long expectedHigh = Math.round(basePrice * CropQuality.HIGH.priceMultiplier());
        assertEquals(expectedHigh, highEarned, "HIGH quality should sell at multiplied price");
        
        // Now add NORMAL and sell it.
        farm.inventory.add(CropType.WHEAT, CropQuality.NORMAL, 1);
        long normalEarned = farm.sell(CropType.WHEAT, 1, basePrice);
        assertEquals(basePrice, normalEarned, "NORMAL quality should sell at base price");
    }

    @Test
    void sellingPrefersHighQualityFirst() {
        FarmState farm = new FarmState(2, 2, 100);
        
        // Add one NORMAL and two HIGH wheat.
        farm.inventory.add(CropType.WHEAT, CropQuality.NORMAL, 1);
        farm.inventory.add(CropType.WHEAT, CropQuality.HIGH, 2);
        
        long basePrice = 25;
        
        // Sell 2 units: should take both HIGH (more valuable), leave NORMAL.
        long earned = farm.sell(CropType.WHEAT, 2, basePrice);
        long expectedEarned = 2 * Math.round(basePrice * CropQuality.HIGH.priceMultiplier());
        assertEquals(expectedEarned, earned, "Should sell HIGH quality first");
        
        assertEquals(0, farm.inventory.count(CropType.WHEAT, CropQuality.HIGH), 
                "All HIGH should be sold");
        assertEquals(1, farm.inventory.count(CropType.WHEAT, CropQuality.NORMAL),
                "NORMAL should remain");
    }

    @Test
    void fertilizedCropGrantsMoreXp() {
        FarmState farmNormal = new FarmState(2, 2, 100);
        FarmState farmFertilized = new FarmState(2, 2, 100);
        
        // Plant wheat in both.
        farmNormal.plow(0, 0);
        farmNormal.seeds.add(CropType.WHEAT, 1);
        assertTrue(farmNormal.plant(0, 0, CropType.WHEAT, 0));
        
        farmFertilized.plow(0, 0);
        farmFertilized.seeds.add(CropType.WHEAT, 1);
        assertTrue(farmFertilized.plant(0, 0, CropType.WHEAT, 0));
        farmFertilized.fertilizerBags = 1;
        assertTrue(farmFertilized.fertilize(0, 0));
        
        long readyTime = CropType.WHEAT.growTimeSeconds * 1000L;
        farmNormal.tick(readyTime);
        farmFertilized.tick(readyTime);
        
        // Harvest both.
        farmNormal.harvest(0, 0, readyTime);
        farmFertilized.harvest(0, 0, readyTime);
        
        // Fertilized should grant more XP (1.25x).
        long normalXp = farmNormal.xp;
        long fertilizedXp = farmFertilized.xp;
        assertEquals(CropType.WHEAT.xpReward, normalXp, "NORMAL should grant base XP");
        assertTrue(fertilizedXp > normalXp, 
                "Fertilized should grant more XP: " + fertilizedXp + " vs " + normalXp);
    }

    @Test
    void fertilizerFlagResetsOnHarvest() {
        FarmState farm = new FarmState(2, 2, 100);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        farm.fertilizerBags = 1;
        assertTrue(farm.fertilize(0, 0));
        
        long readyTime = CropType.WHEAT.growTimeSeconds * 1000L;
        farm.tick(readyTime);
        farm.harvest(0, 0, readyTime);
        
        // Plot should be back to PLOWED with fertilized=false.
        Plot p = farm.plot(0, 0);
        assertEquals(PlotState.PLOWED, p.state);
        assertFalse(p.fertilized, "Fertilized flag should reset after harvest");
    }

    @Test
    void cropQualityMultipliersAreCorrect() {
        assertEquals(1.0, CropQuality.NORMAL.priceMultiplier(), 0.001);
        assertEquals(1.5, CropQuality.HIGH.priceMultiplier(), 0.001);
        
        assertEquals(100, CropQuality.NORMAL.xpMultiplier());
        assertEquals(125, CropQuality.HIGH.xpMultiplier());
        
        // Price application.
        assertEquals(25, CropQuality.NORMAL.applyToPrice(25));
        assertEquals(38, CropQuality.HIGH.applyToPrice(25)); // 25 * 1.5 = 37.5, rounds to 38
        
        // Minimum price is 1 coin.
        assertEquals(1, CropQuality.NORMAL.applyToPrice(0));
    }

    @Test
    void buyFertilizerBagDeductsCoinsAndAddsBag() {
        FarmState farm = new FarmState(2, 2, 100);
        long versionBefore = farm.version;

        assertTrue(farm.buyFertilizerBag());
        assertEquals(100 - FarmState.FERTILIZER_BAG_PRICE, farm.coins);
        assertEquals(1, farm.fertilizerBags);
        assertTrue(farm.version > versionBefore, "purchase must bump the change counter");

        // The bought bag is usable end-to-end: fertilize consumes it.
        assertTrue(farm.plow(0, 0));
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        assertTrue(farm.fertilize(0, 0));
        assertEquals(0, farm.fertilizerBags);

        // Repeated purchases stack.
        farm.coins = FarmState.FERTILIZER_BAG_PRICE * 2;
        assertTrue(farm.buyFertilizerBag());
        assertTrue(farm.buyFertilizerBag());
        assertEquals(2, farm.fertilizerBags);
        assertEquals(0, farm.coins);
    }

    @Test
    void buyFertilizerBagFailsCleanlyWithoutCoins() {
        FarmState farm = new FarmState(2, 2, FarmState.FERTILIZER_BAG_PRICE - 1);
        long versionBefore = farm.version;

        assertFalse(farm.buyFertilizerBag(), "one coin short must not buy");
        assertEquals(FarmState.FERTILIZER_BAG_PRICE - 1, farm.coins, "failed purchase changes nothing");
        assertEquals(0, farm.fertilizerBags);
        assertEquals(versionBefore, farm.version);

        // Exactly the price succeeds (boundary).
        farm.coins = FarmState.FERTILIZER_BAG_PRICE;
        assertTrue(farm.buyFertilizerBag());
        assertEquals(0, farm.coins);
        assertEquals(1, farm.fertilizerBags);
    }

    @Test
    void quoteSellHeldMatchesActualPayoutWithoutMutating() {
        FarmState farm = new FarmState(2, 2, 0);
        long now = 123_456_789L;

        // Empty barn quotes zero.
        assertEquals(0, farm.quoteSellHeld(CropType.WHEAT, now));

        // Mixed-quality stack: quote must be bit-identical to the actual sellHeld payout.
        farm.inventory.add(CropType.WHEAT, CropQuality.NORMAL, 3);
        farm.inventory.add(CropType.WHEAT, CropQuality.HIGH, 1);
        long coinsBefore = farm.coins;
        long versionBefore = farm.version;

        long quote = farm.quoteSellHeld(CropType.WHEAT, now);
        assertEquals(coinsBefore, farm.coins, "quote must not touch coins");
        assertEquals(versionBefore, farm.version, "quote must not bump the change counter");
        assertEquals(4, farm.inventory.count(CropType.WHEAT), "quote must not consume produce");

        long payout = farm.sellHeld(CropType.WHEAT, now);
        assertEquals(payout, quote, "HUD preview must equal the real payout");

        // Quality-aware: one HIGH unit beats four NORMAL units at the same base price.
        long base = Market.price(CropType.WHEAT, now);
        assertTrue(quote > 4 * base, "HIGH quality must lift the quote above a plain stack count");
    }
}
