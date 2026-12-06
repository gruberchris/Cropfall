package org.chrisgruber.cropfall.common.sim;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class MarketTest {

    @Test
    void deterministicSameInputsSameOutput() {
        for (CropType crop : CropType.values()) {
            for (long t = 0; t < 10 * Market.DAY_MILLIS; t += 7919L) { // odd stride, no alignment luck
                long a = Market.price(crop, t);
                long b = new Market(Market.DEFAULT_SEED).priceUnit(crop, t);
                assertEquals(a, b, "static and default-seed instance must agree for " + crop + " at " + t);
            }
        }
    }

    @Test
    void differentSeedsGiveDifferentSeries() {
        long t = 3 * Market.DAY_MILLIS + 12345;
        boolean anyDiffers = false;
        for (CropType crop : CropType.values()) {
            if (new Market(1).priceUnit(crop, t) != new Market(2).priceUnit(crop, t)) {
                anyDiffers = true;
                break;
            }
        }
        assertTrue(anyDiffers, "seed should influence prices for at least one crop");
    }

    @Test
    void priceBoundedAcrossManyTimesAndSeeds() {
        long[] seeds = {Market.DEFAULT_SEED, 0L, -1L, Long.MIN_VALUE, Long.MAX_VALUE, 42L};
        for (CropType crop : CropType.values()) {
            double lo = Market.MIN_MULTIPLIER * crop.yieldCoins;
            double hi = Market.MAX_MULTIPLIER * crop.yieldCoins;
            for (long seed : seeds) {
                Market m = new Market(seed);
                // sweep across many days, including negative times and sub-day steps
                for (int day = -5; day <= 40; day++) {
                    long base = day * Market.DAY_MILLIS;
                    for (long off : new long[] {0L, 1L, Market.DAY_MILLIS / 3, Market.DAY_MILLIS / 2, Market.DAY_MILLIS - 1}) {
                        long t = base + off;
                        double mult = m.multiplier(crop, t);
                        assertTrue(mult >= Market.MIN_MULTIPLIER && mult <= Market.MAX_MULTIPLIER,
                                "multiplier out of band for " + crop + " seed=" + seed + " t=" + t + ": " + mult);
                        long price = m.priceUnit(crop, t);
                        assertTrue(price >= 1, "price must be positive: " + price);
                        assertTrue(price <= Math.ceil(hi), "price above band for " + crop + ": " + price);
                    }
                }
            }
        }
    }

    @Test
    void anchoredNearBaseValue() {
        // At t=0 the wave is 0, so multiplier = 1 + jitter in [1-0.15, 1+0.15] -> price near base.
        for (CropType crop : CropType.values()) {
            long p = Market.price(crop, 0L);
            assertTrue(p >= Math.floor(0.8 * crop.yieldCoins) && p <= Math.ceil(1.2 * crop.yieldCoins),
                    "price at t=0 should be near base for " + crop + ": " + p);
        }
    }

    @Test
    void priceFluctuatesOverTime() {
        // Half a wave period away, the sine term is at its peak; with default seed wheat must differ.
        boolean anyCropDiffers = false;
        for (CropType crop : CropType.values()) {
            long p0 = Market.price(crop, 0L);
            long pHalf = Market.price(crop, (long) (Market.WAVE_PERIOD_DAYS / 2 * Market.DAY_MILLIS));
            if (p0 != pHalf) {
                anyCropDiffers = true;
                break;
            }
        }
        assertTrue(anyCropDiffers, "prices must fluctuate over time for at least one crop");

        // And wheat specifically sees a meaningful swing across the band.
        long min = Long.MAX_VALUE;
        long max = Long.MIN_VALUE;
        for (int day = 0; day <= 8; day++) {
            long p = Market.price(CropType.WHEAT, day * Market.DAY_MILLIS);
            min = Math.min(min, p);
            max = Math.max(max, p);
        }
        assertTrue(max > min, "wheat price should vary across days");
    }

    @Test
    void jitterStepsOncePerDay() {
        // Within a day the wave is smooth; crossing a day boundary changes the jitter term.
        Market m = new Market(Market.DEFAULT_SEED);
        double before = m.multiplier(CropType.CARROT, Market.DAY_MILLIS - 1);
        double after = m.multiplier(CropType.CARROT, Market.DAY_MILLIS + 1);
        assertNotEquals(before, after, "day-bucket jitter should change across a day boundary");
    }
}
