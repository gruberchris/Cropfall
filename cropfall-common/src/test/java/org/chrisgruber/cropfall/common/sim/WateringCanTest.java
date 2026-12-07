package org.chrisgruber.cropfall.common.sim;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import org.chrisgruber.cropfall.common.save.FarmSave;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Headless unit tests for the Tier-1 #1 watering-can mechanic: capacity, consumption-only-on-
 * success, clean refusals with an empty can, refill semantics, and save v4 persistence/migration.
 */
class WateringCanTest {

    /** Plow + plant a wheat crop on (0,0) with ripening parked far out so ticks cannot interfere. */
    private static FarmState growingFarm() {
        FarmState farm = new FarmState(2, 2, 100);
        assertTrue(farm.plow(0, 0));
        farm.seeds.add(CropType.WHEAT, 1); // planting consumes a held seed now
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        Plot p = farm.plot(0, 0);
        p.readyAtMillis = Long.MAX_VALUE / 4;
        p.witherAtMillis = Long.MAX_VALUE / 4 + FarmState.WITHER_GRACE_SECONDS * 1000L;
        return farm;
    }

    @Test
    void newFarmStartsCanFull() {
        FarmState farm = new FarmState(20, 20, 200);
        assertEquals(FarmState.CAN_CAPACITY, farm.canWater);
    }

    @Test
    void successfulWateringConsumesExactlyOneChargeEach() {
        FarmState farm = growingFarm();
        Plot p = farm.plot(0, 0);
        for (int i = 0; i < FarmState.CAN_CAPACITY; i++) {
            p.moisture = 0f; // dry the soil again so the next watering is a real success
            assertTrue(farm.water(0, 0, 0), "watering #" + (i + 1) + " should succeed");
            assertEquals(FarmState.CAN_CAPACITY - i - 1, farm.canWater,
                    "each successful watering consumes exactly one charge");
            assertEquals(FarmState.MOISTURE_MAX, p.moisture, 0f);
        }
        assertEquals(0, farm.canWater);
    }

    @Test
    void emptyCanRefusesCleanlyWithoutAnyMutation() {
        FarmState farm = growingFarm();
        farm.canWater = 0;
        Plot p = farm.plot(0, 0);
        p.moisture = 10f; // waterable: GROWING and below max — the can is the ONLY blocker
        long versionBefore = farm.version;

        assertFalse(farm.water(0, 0, 0), "empty can must refuse to water");
        assertEquals(0, farm.canWater, "refusal never drives the count negative");
        assertEquals(10f, p.moisture, 0f, "refusal leaves soil untouched");
        assertFalse(p.watered);
        assertEquals(versionBefore, farm.version, "refusal is not a state change");
    }

    @Test
    void refusalsThatAreNotTheCanNeverConsumeWater() {
        FarmState farm = growingFarm();
        Plot p = farm.plot(0, 0);
        int canBefore = farm.canWater;

        // Saturated soil: no-op even with a full can.
        assertTrue(farm.water(0, 0, 0));
        assertEquals(canBefore - 1, farm.canWater);
        assertFalse(farm.water(0, 0, 0), "saturated soil is a no-op");
        assertEquals(canBefore - 1, farm.canWater, "no-op watering must not consume");

        // Non-GROWING plot: no-op even with water in the can.
        assertFalse(farm.water(1, 1, 0), "GRASS cannot be watered");
        assertEquals(canBefore - 1, farm.canWater, "refused-by-state watering must not consume");
    }

    @Test
    void refillTopsUpAndOnlyReportsChangeWhenItActuallyRefilled() {
        FarmState farm = growingFarm();
        farm.canWater = 5;
        long versionBefore = farm.version;

        assertTrue(farm.refillCan(), "a partially empty can reports a real refill");
        assertEquals(FarmState.CAN_CAPACITY, farm.canWater);
        assertEquals(versionBefore + 1, farm.version, "refill bumps the sim version once");

        versionBefore = farm.version;
        assertFalse(farm.refillCan(), "an already-full can is a no-op");
        assertEquals(FarmState.CAN_CAPACITY, farm.canWater);
        assertEquals(versionBefore, farm.version, "no-op refill must not bump the version");
    }

    @Test
    void canWaterRoundTripsThroughSaveV4(@TempDir Path dir) throws Exception {
        FarmState farm = growingFarm();
        farm.canWater = 7;
        Path slot = dir.resolve("farm.save.json");
        long savedAt = 1_000_000L;
        FarmSave.save(farm, slot, savedAt);

        // Load at the saved instant: pure round-trip, no offline progress in between.
        FarmState loaded = FarmSave.loadWithBackup(slot, savedAt);
        assertEquals(7, loaded.canWater, "v4 persists the exact water level");
    }

    @Test
    void preV4SavesMigrateToAFullCanAndCorruptLevelsAreClamped(@TempDir Path dir) throws Exception {
        // A genuine v3-shaped file (no canWater key at all): migration must stock a FULL can.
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
              "inventory": [],
              "fertilizerBags": 2
            }
            """);
        FarmState migrated = FarmSave.loadWithBackup(v3, 0L);
        assertEquals(FarmState.CAN_CAPACITY, migrated.canWater,
                "pre-v4 saves migrate with a full can — the mechanic never punishes old progress");
        assertEquals(2, migrated.fertilizerBags, "v3 fields still load alongside the migration");

        // v4 files with junk levels are clamped into [0, CAN_CAPACITY], never fatal.
        Path low = dir.resolve("low.save.json");
        Files.writeString(low, """
            {
              "version": 4,
              "width": 1,
              "depth": 1,
              "coins": 50,
              "xp": 0,
              "level": 1,
              "savedAtMillis": 0,
              "plots": [{"x": 0, "z": 0, "state": "GRASS"}],
              "canWater": -5
            }
            """);
        assertEquals(0, FarmSave.loadWithBackup(low, 0L).canWater, "negative level clamps to empty");

        Path high = dir.resolve("high.save.json");
        Files.writeString(high, """
            {
              "version": 4,
              "width": 1,
              "depth": 1,
              "coins": 50,
              "xp": 0,
              "level": 1,
              "savedAtMillis": 0,
              "plots": [{"x": 0, "z": 0, "state": "GRASS"}],
              "canWater": 999
            }
            """);
        assertEquals(FarmState.CAN_CAPACITY, FarmSave.loadWithBackup(high, 0L).canWater,
                "oversized level clamps to capacity");
    }
}
