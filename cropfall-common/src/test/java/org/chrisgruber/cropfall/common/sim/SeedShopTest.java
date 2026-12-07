package org.chrisgruber.cropfall.common.sim;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import org.chrisgruber.cropfall.common.save.FarmSave;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Headless unit tests for the Tier-1 #2 seed economy: packet purchases through {@link
 * FarmState#buySeeds}, planting consuming held seeds instead of coins, clean refusals with no
 * mutation, and save v4 persistence/migration of the seed store.
 */
class SeedShopTest {

    @Test
    void newFarmStartsWithAnEmptySeedStore() {
        FarmState farm = new FarmState(20, 20, 200);
        assertEquals(0, farm.seeds.totalUnits());
        for (CropType crop : CropType.values()) {
            assertEquals(0, farm.seeds.count(crop));
        }
    }

    @Test
    void buySeedsChargesExactCostAndStocksTheStore() {
        FarmState farm = new FarmState(4, 4, 100);
        long coinsBefore = farm.coins;

        assertTrue(farm.buySeeds(CropType.WHEAT, FarmState.SEED_PACKET_SIZE));
        assertEquals(coinsBefore - FarmState.SEED_PACKET_SIZE * CropType.WHEAT.seedCost, farm.coins,
                "packet costs exactly units x seedCost");
        assertEquals(FarmState.SEED_PACKET_SIZE, farm.seeds.count(CropType.WHEAT));

        // A second, different crop stacks independently.
        assertTrue(farm.buySeeds(CropType.CARROT, 2));
        assertEquals(2, farm.seeds.count(CropType.CARROT));
        assertEquals(0, farm.seeds.count(CropType.PUMPKIN), "untouched crops stay at zero");
    }

    @Test
    void buySeedsRefusesCleanlyWhenShortOrNonsensical() {
        FarmState farm = new FarmState(4, 4, 30); // wheat packet costs 50 — unaffordable
        long coinsBefore = farm.coins;
        long versionBefore = farm.version;

        assertFalse(farm.buySeeds(CropType.WHEAT, FarmState.SEED_PACKET_SIZE));
        assertEquals(coinsBefore, farm.coins, "refusal deducts nothing");
        assertEquals(0, farm.seeds.count(CropType.WHEAT), "refusal stocks nothing");
        assertEquals(versionBefore, farm.version);

        // Exact-cost purchase succeeds (boundary: coins == cost is affordable).
        farm.coins = CropType.WHEAT.seedCost * FarmState.SEED_PACKET_SIZE;
        assertTrue(farm.buySeeds(CropType.WHEAT, FarmState.SEED_PACKET_SIZE));
        assertEquals(0, farm.coins);

        // Non-positive units and null crop are clean no-ops.
        versionBefore = farm.version;
        assertFalse(farm.buySeeds(CropType.WHEAT, 0));
        assertFalse(farm.buySeeds(CropType.WHEAT, -3));
        assertFalse(farm.buySeeds(null, 5));
        assertEquals(versionBefore, farm.version, "no-op purchases do not bump the version");
    }

    @Test
    void plantingConsumesOneSeedAndNeverTouchesCoins() {
        FarmState farm = new FarmState(4, 4, 500);
        farm.seeds.add(CropType.WHEAT, 3);
        assertTrue(farm.plow(0, 0));
        long coinsBefore = farm.coins;

        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        assertEquals(coinsBefore, farm.coins, "planting no longer charges seed coins");
        assertEquals(2, farm.seeds.count(CropType.WHEAT), "one seed consumed per plant");

        assertTrue(farm.plow(1, 0));
        assertTrue(farm.plant(1, 0, CropType.WHEAT, 0));
        assertEquals(1, farm.seeds.count(CropType.WHEAT));

        // Drain to exactly zero: the next plant refuses and mutates nothing.
        assertTrue(farm.plow(2, 0));
        assertTrue(farm.plant(2, 0, CropType.WHEAT, 0));
        assertEquals(0, farm.seeds.count(CropType.WHEAT));

        assertTrue(farm.plow(3, 0));
        long versionBefore = farm.version;
        assertFalse(farm.plant(3, 0, CropType.WHEAT, 0), "empty seed store refuses planting");
        assertEquals(PlotState.PLOWED, farm.plot(3, 0).state, "refusal leaves the plot unplanted");
        assertNull(farm.plot(3, 0).crop);
        assertEquals(coinsBefore, farm.coins, "refusal never falls back to charging coins");
        assertEquals(versionBefore, farm.version, "refusal is not a state change");
    }

    @Test
    void levelGateIsCheckedBeforeSeedsAreConsumed() {
        FarmState farm = new FarmState(4, 4, 500); // level 1: pumpkin needs 3
        farm.seeds.add(CropType.PUMPKIN, 5);
        assertTrue(farm.plow(0, 0));

        assertFalse(farm.plant(0, 0, CropType.PUMPKIN, 0), "under-levelled crop cannot be planted");
        assertEquals(5, farm.seeds.count(CropType.PUMPKIN), "the level gate must not eat stock");

        farm.level = 3;
        assertTrue(farm.plant(0, 0, CropType.PUMPKIN, 0));
        assertEquals(4, farm.seeds.count(CropType.PUMPKIN));
    }

    @Test
    void seedsRoundTripThroughSaveV4(@TempDir Path dir) throws Exception {
        FarmState farm = new FarmState(3, 3, 500);
        farm.buySeeds(CropType.WHEAT, 7);
        farm.buySeeds(CropType.PUMPKIN, 2);
        Path slot = dir.resolve("farm.save.json");
        long savedAt = 2_000_000L;
        FarmSave.save(farm, slot, savedAt);

        FarmState loaded = FarmSave.loadWithBackup(slot, savedAt);
        assertEquals(7, loaded.seeds.count(CropType.WHEAT));
        assertEquals(2, loaded.seeds.count(CropType.PUMPKIN));
        assertEquals(0, loaded.seeds.count(CropType.CARROT), "zero-count crops are not written");
    }

    @Test
    void preV4SavesMigrateToAnEmptySeedStoreAndJunkEntriesAreSkipped(@TempDir Path dir) throws Exception {
        // A v3-shaped file (no seeds key): migration leaves the store empty — the player buys
        // packets with existing coins.
        Path v3 = dir.resolve("v3.save.json");
        Files.writeString(v3, """
            {
              "version": 3,
              "width": 1,
              "depth": 1,
              "coins": 50,
              "xp": 0,
              "level": 1,
              "savedAtMillis": 0,
              "plots": [{"x": 0, "z": 0, "state": "GRASS"}],
              "inventory": []
            }
            """);
        FarmState migrated = FarmSave.loadWithBackup(v3, 0L);
        assertEquals(0, migrated.seeds.totalUnits(), "pre-v4 saves migrate with an empty seed store");

        // v4 file full of junk seed entries: unknown/null crop names and non-positive units are
        // skipped, valid ones survive — same tolerance as the produce inventory.
        Path junk = dir.resolve("junk.save.json");
        Files.writeString(junk, """
            {
              "version": 4,
              "width": 1,
              "depth": 1,
              "coins": 50,
              "xp": 0,
              "level": 1,
              "savedAtMillis": 0,
              "plots": [{"x": 0, "z": 0, "state": "GRASS"}],
              "seeds": [
                {"crop": "WHEAT", "units": 4},
                {"crop": "SUPER_CROP", "units": 9},
                {"crop": null, "units": 3},
                {"crop": "CARROT", "units": 0},
                {"crop": "PUMPKIN", "units": -5}
              ]
            }
            """);
        FarmState loaded = FarmSave.loadWithBackup(junk, 0L);
        assertEquals(4, loaded.seeds.count(CropType.WHEAT), "valid seed entry survives");
        assertEquals(0, loaded.seeds.totalUnits() - 4, "junk entries contribute nothing");

        // Explicit JSON null seeds list loads as empty (Gson overwrites the initializer).
        Path nulls = dir.resolve("null.save.json");
        Files.writeString(nulls, """
            {
              "version": 4,
              "width": 1,
              "depth": 1,
              "coins": 50,
              "xp": 0,
              "level": 1,
              "savedAtMillis": 0,
              "plots": null,
              "seeds": null
            }
            """);
        assertEquals(0, FarmSave.loadWithBackup(nulls, 0L).seeds.totalUnits());
    }
}
