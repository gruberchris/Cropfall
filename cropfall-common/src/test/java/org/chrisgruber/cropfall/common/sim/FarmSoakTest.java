package org.chrisgruber.cropfall.common.sim;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Soak and determinism tests ensuring simulation stability under high tick volumes
 * and chaotic user input.
 */
class FarmSoakTest {

    @Test
    void soakTwentyThousandTicks() {
        final int TICKS = 20_000;
        final int W = 8;
        final int H = 8;
        FarmState farm = new FarmState(W, H, 500);

        Random rng = new Random(0xCAFE_BABE);
        long nowMillis = 1_000_000L;

        long plowCount = 0;
        long plantCount = 0;
        long waterCount = 0;
        long harvestCount = 0;

        for (int i = 0; i < TICKS; i++) {
            nowMillis += 50L; // 20 Hz tick
            farm.tick(nowMillis);

            int r = rng.nextInt(W);
            int c = rng.nextInt(H);
            Plot p = farm.plot(r, c);

            switch (p.state) {
                case GRASS -> {
                    if (farm.plow(r, c)) plowCount++;
                }
                case PLOWED -> {
                    CropType[] crops = CropType.values();
                    CropType crop = crops[rng.nextInt(crops.length)];
                    // Seeds replaced the coin charge: buy one when short (if affordable), then plant.
                    if (farm.level >= crop.requiredLevel) {
                        if (farm.seeds.count(crop) <= 0 && farm.coins >= crop.seedCost) {
                            farm.buySeeds(crop, 1);
                        }
                        if (farm.seeds.count(crop) > 0) {
                            if (farm.plant(r, c, crop, nowMillis)) plantCount++;
                        }
                    }
                }
                case GROWING -> {
                    if (!p.watered) {
                        if (farm.canWater <= 0) farm.refillCan(); // the player walks to the pond
                        if (farm.water(r, c, nowMillis)) waterCount++;
                    }
                }
                case READY -> {
                    long earned = farm.harvest(r, c, nowMillis);
                    if (earned > 0) harvestCount++;
                }
                case WITHERED -> {
                    farm.harvest(r, c, nowMillis); // clears withered
                    harvestCount++;
                }
            }

            assertTrue(farm.coins >= 0, "Coins must never drop below 0: " + farm.coins);
            assertTrue(farm.xp >= 0, "XP must never drop below 0: " + farm.xp);
            assertTrue(farm.level >= 1, "Level must be >= 1: " + farm.level);
        }

        assertTrue(plowCount > 0, "Should have plowed plots");
        assertTrue(plantCount > 0, "Should have planted crops");
        assertTrue(harvestCount > 0, "Should have harvested crops");
        assertTrue(waterCount > 0, "Should have watered crops");
        assertTrue(farm.level > 1, "Should have leveled up after 20k ticks of active farming");
    }

    @Test
    void simulationDeterminism() {
        final int TICKS = 5_000;
        FarmState farm1 = new FarmState(6, 6, 300);
        FarmState farm2 = new FarmState(6, 6, 300);

        Random rng1 = new Random(1337);
        Random rng2 = new Random(1337);

        long now = 100_000L;
        for (int i = 0; i < TICKS; i++) {
            now += 50L;
            farm1.tick(now);
            farm2.tick(now);

            int r1 = rng1.nextInt(6);
            int c1 = rng1.nextInt(6);
            int action1 = rng1.nextInt(4);

            int r2 = rng2.nextInt(6);
            int c2 = rng2.nextInt(6);
            int action2 = rng2.nextInt(4);

            assertEquals(r1, r2);
            assertEquals(c1, c2);
            assertEquals(action1, action2);

            performAction(farm1, r1, c1, action1, now);
            performAction(farm2, r2, c2, action2, now);

            assertEquals(farm1.coins, farm2.coins);
            assertEquals(farm1.xp, farm2.xp);
            assertEquals(farm1.level, farm2.level);
            assertEquals(farm1.canWater, farm2.canWater); // v4 state must stay in lockstep too
            for (CropType crop : CropType.values()) {
                assertEquals(farm1.seeds.count(crop), farm2.seeds.count(crop));
            }
        }

        for (int r = 0; r < 6; r++) {
            for (int c = 0; c < 6; c++) {
                Plot p1 = farm1.plot(r, c);
                Plot p2 = farm2.plot(r, c);
                assertEquals(p1.state, p2.state);
                assertEquals(p1.crop, p2.crop);
                assertEquals(p1.watered, p2.watered);
                assertEquals(p1.readyAtMillis, p2.readyAtMillis);
            }
        }
    }

    private void performAction(FarmState farm, int r, int c, int action, long now) {
        switch (action) {
            case 0 -> farm.plow(r, c);
            case 1 -> {
                CropType crop = CropType.values()[r % CropType.values().length];
                // Mirror the soak test's seed economy: buy one when short, then plant.
                if (farm.level >= crop.requiredLevel) {
                    if (farm.seeds.count(crop) <= 0 && farm.coins >= crop.seedCost) {
                        farm.buySeeds(crop, 1);
                    }
                    if (farm.seeds.count(crop) > 0) {
                        farm.plant(r, c, crop, now);
                    }
                }
            }
            case 2 -> {
                if (farm.canWater <= 0) farm.refillCan(); // the player walks to the pond
                farm.water(r, c, now);
            }
            case 3 -> farm.harvest(r, c, now);
        }
    }
}
