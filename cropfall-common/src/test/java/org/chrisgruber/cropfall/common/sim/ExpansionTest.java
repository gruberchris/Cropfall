package org.chrisgruber.cropfall.common.sim;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import org.chrisgruber.cropfall.common.save.FarmSave;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Farm expansion: cost curve, cap boundaries, re-index fidelity and save round-trip. */
class ExpansionTest {

    /** Exact cost values at key extents + strict escalation ring over ring on a square farm. */
    @Test
    void costCurveIsExactAndEscalates() {
        FarmState farm = new FarmState(20, 20, 100_000);
        // First ring on a fresh farm: (2*20 + 2*20 + 4) = 84 tiles * 5 = 420 coins.
        assertEquals(420, farm.expansionCost());
        long previous = farm.expansionCost();
        for (int i = 0; i < 5; i++) {
            assertTrue(farm.expand());
            long cost = farm.expansionCost();
            assertTrue(cost > previous, "each ring must cost more than the last (got " + cost + ")");
            previous = cost;
        }
        // 20x20 -> 30x30 after five rings: (2*30 + 2*30 + 4) * 5 = 620.
        assertEquals(30, farm.width);
        assertEquals(620, previous);

        // Non-square and tiny extents use the same formula: tiles added = 2w + 2d + 4.
        assertEquals(5 * (2 * 3 + 2 * 2 + 4), new FarmState(3, 2, 0).expansionCost()); // 70
        assertEquals(5 * (2 * 1 + 2 * 1 + 4), new FarmState(1, 1, 0).expansionCost()); // 40
    }

    /** Expansion re-indexes existing plots +1 per axis; world positions and fields stay exact. */
    @Test
    void expandPreservesPlotStateAndWorldPositions() {
        FarmState farm = new FarmState(6, 4, 10_000);
        farm.level = 3;
        assertTrue(farm.plow(2, 1));
        farm.seeds.add(CropType.CARROT, 1);
        assertTrue(farm.plant(2, 1, CropType.CARROT, 1_000));
        assertTrue(farm.water(2, 1, 1_000));
        farm.tick(2_000); // partial moisture decay on the GROWING plot
        float wetMoisture = farm.plot(2, 1).moisture;
        assertTrue(wetMoisture > 0f && wetMoisture < FarmState.MOISTURE_MAX);
        long readyAt = farm.plot(2, 1).readyAtMillis;
        long witherAt = farm.plot(2, 1).witherAtMillis;

        int oldWidth = farm.width;
        int oldDepth = farm.depth;
        assertTrue(farm.expand());
        assertEquals(oldWidth + 2, farm.width);
        assertEquals(oldDepth + 2, farm.depth);

        // The crop moved to (x+1, z+1) with every field bit-identical.
        Plot moved = farm.plot(3, 2);
        assertEquals(PlotState.GROWING, moved.state);
        assertEquals(CropType.CARROT, moved.crop);
        assertEquals(1_000L, moved.plantedAtMillis);
        assertEquals(wetMoisture, moved.moisture, 0f);
        assertTrue(moved.watered);
        assertEquals(readyAt, moved.readyAtMillis);
        assertEquals(witherAt, moved.witherAtMillis);

        // World positions are unchanged: the client centers (x - (w-1)/2) * PITCH, and both the
        // index shift (+1) and the extent growth (+2 per axis) cancel exactly.
        for (int x = 0; x < oldWidth; x++) {
            for (int z = 0; z < oldDepth; z++) {
                assertEquals(x - (oldWidth - 1) / 2f, (x + 1) - (farm.width - 1) / 2f, 0f,
                        "world X must not shift at (" + x + "," + z + ")");
                assertEquals(z - (oldDepth - 1) / 2f, (z + 1) - (farm.depth - 1) / 2f, 0f,
                        "world Z must not shift at (" + x + "," + z + ")");
            }
        }

        // The whole new ring is fresh default soil.
        for (int x = 0; x < farm.width; x++) {
            for (int z = 0; z < farm.depth; z++) {
                boolean onRing = x == 0 || z == 0 || x == farm.width - 1 || z == farm.depth - 1;
                if (!onRing) continue;
                Plot p = farm.plot(x, z);
                assertEquals(PlotState.GRASS, p.state);
                assertNull(p.crop);
                assertEquals(0f, p.moisture, 0f);
                assertFalse(p.watered);
                assertEquals(0L, p.plantedAtMillis);
                assertEquals(0L, p.readyAtMillis);
                assertEquals(0L, p.witherAtMillis);
            }
        }

        // The sim keeps working on the grown grid: the shifted crop still ripens in place.
        farm.tick(readyAt);
        assertEquals(PlotState.READY, farm.plot(3, 2).state);
    }

    /** Success deducts exactly the cost and bumps version once; failure mutates nothing. */
    @Test
    void expandDeductsCostAndFailsCleanly() {
        FarmState farm = new FarmState(4, 4, 0);
        long cost = farm.expansionCost(); // (2*4 + 2*4 + 4) * 5 = 100

        // One coin short: clean failure — no mutation of anything observable.
        farm.coins = cost - 1;
        long versionBefore = farm.version;
        assertFalse(farm.expand());
        assertEquals(cost - 1, farm.coins);
        assertEquals(4, farm.width);
        assertEquals(versionBefore, farm.version);

        // Exactly enough: success, exact deduction, single version bump.
        farm.coins = cost;
        assertTrue(farm.expand());
        assertEquals(0, farm.coins);
        assertEquals(6, farm.width);
        assertEquals(versionBefore + 1, farm.version);
    }

    /** Cap boundaries: growth stops at 64 per axis; odd sizes near the cap are stuck by design. */
    @Test
    void expansionStopsAtTheCap() {
        FarmState big = new FarmState(62, 62, 1_000_000);
        assertTrue(big.canExpand());
        assertTrue(big.expand());
        assertEquals(64, big.width);
        assertEquals(64, big.depth);
        assertFalse(big.canExpand());
        long versionAtCap = big.version;
        assertFalse(big.expand(), "expanding past the cap must fail");
        assertEquals(versionAtCap, big.version);

        // Ring growth needs room on BOTH axes: 63x63 is stuck even though it is one tile short.
        FarmState odd = new FarmState(63, 63, 1_000_000);
        assertFalse(odd.canExpand());
        assertFalse(odd.expand());

        // ...and a wide-but-short farm is blocked by its width axis alone (symmetric rings).
        FarmState lopsided = new FarmState(63, 20, 1_000_000);
        assertFalse(lopsided.canExpand());
    }

    /** An expanded farm with crops, moisture and inventory round-trips through the v2 save. */
    @Test
    void expandedFarmSaveRoundTrips(@TempDir Path dir) throws Exception {
        Path slot = dir.resolve("farm.save.json");
        FarmState farm = new FarmState(4, 4, 500);
        farm.level = 3;
        assertTrue(farm.plow(1, 1));
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(1, 1, CropType.WHEAT, 0));
        assertTrue(farm.water(1, 1, 0));
        farm.tick(1_000); // partial moisture on the GROWING plot
        farm.inventory.add(CropType.PUMPKIN, 4);

        assertTrue(farm.expand());
        assertTrue(farm.expand()); // now 8x8 with the crop at (3, 3)
        long savedAt = 5_000L;
        FarmSave.save(farm, slot, savedAt);
        FarmState loaded = FarmSave.loadWithBackup(slot, savedAt); // same instant: no offline tick

        assertEquals(8, loaded.width);
        assertEquals(8, loaded.depth);
        assertEquals(farm.coins, loaded.coins);
        assertEquals(4, loaded.inventory.count(CropType.PUMPKIN));
        for (int x = 0; x < farm.width; x++) {
            for (int z = 0; z < farm.depth; z++) {
                Plot a = farm.plot(x, z);
                Plot b = loaded.plot(x, z);
                assertEquals(a.state, b.state, "state mismatch at (" + x + "," + z + ")");
                assertEquals(a.crop, b.crop, "crop mismatch at (" + x + "," + z + ")");
                assertEquals(a.moisture, b.moisture, 0f, "moisture mismatch at (" + x + "," + z + ")");
                assertEquals(a.readyAtMillis, b.readyAtMillis);
                assertEquals(a.witherAtMillis, b.witherAtMillis);
            }
        }
    }
}
