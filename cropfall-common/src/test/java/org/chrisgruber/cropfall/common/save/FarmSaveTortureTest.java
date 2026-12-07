package org.chrisgruber.cropfall.common.save;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.chrisgruber.cropfall.common.sim.PlotState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Torture tests for save system resilience against power-cuts, partial writes,
 * file corruption, and long offline duration jumps.
 */
class FarmSaveTortureTest {

    @Test
    void powerCutDuringAtomicWriteDoesNotCorruptPrimary(@TempDir Path dir) throws Exception {
        Path slot = dir.resolve("farm.save.json");
        Path tmp = dir.resolve("farm.save.json.tmp");

        FarmState initialFarm = new FarmState(4, 4, 150);
        initialFarm.plow(0, 0);
        FarmSave.save(initialFarm, slot, 10_000L);
        assertTrue(Files.exists(slot));

        // Simulate a power-cut while writing .tmp: partially written file exists
        Files.writeString(tmp, "{\"version\": 1, \"coins\": 99999, \"grid\": [ {incomplete json");

        // The primary save file must remain completely intact and valid
        FarmState reloaded = FarmSave.loadWithBackup(slot, 10_000L);
        assertEquals(150, reloaded.coins);
        assertEquals(PlotState.PLOWED, reloaded.plot(0, 0).state);

        // Next save should cleanly overwrite the orphaned .tmp file
        initialFarm.plow(1, 1);
        FarmSave.save(initialFarm, slot, 12_000L);
        assertFalse(Files.exists(tmp), "Temporary file should have been moved/cleaned up");

        FarmState finalReload = FarmSave.loadWithBackup(slot, 12_000L);
        assertEquals(PlotState.PLOWED, finalReload.plot(1, 1).state);
    }

    @Test
    void fallbackToBakWhenPrimaryIsCorruptedOrZeroByte(@TempDir Path dir) throws Exception {
        Path slot = dir.resolve("farm.save.json");
        Path bak = dir.resolve("farm.save.json.bak");

        FarmState farm = new FarmState(3, 3, 500);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
        farm.plant(0, 0, CropType.WHEAT, 1_000L);
        FarmSave.save(farm, slot, 1_000L);

        // Advance and save again to generate .bak
        farm.water(0, 0, 2_000L);
        FarmSave.save(farm, slot, 2_000L);
        assertTrue(Files.exists(bak), "Backup save .bak must exist after second save");

        // Corrupt primary to zero-length (simulating sudden zeroed file)
        Files.write(slot, new byte[0]);

        FarmState recovered = FarmSave.loadWithBackup(slot, 2_000L);
        assertNotNull(recovered);
        assertEquals(3, recovered.width);
        assertEquals(PlotState.GROWING, recovered.plot(0, 0).state);
        // .bak represents the state prior to the second save
        assertFalse(recovered.plot(0, 0).watered);
    }

    @Test
    void rapidSequentialSavesStressTest(@TempDir Path dir) throws Exception {
        Path slot = dir.resolve("farm.save.json");
        FarmState farm = new FarmState(5, 5, 200);

        long now = 50_000L;
        for (int i = 0; i < 100; i++) {
            farm.coins += 10;
            farm.xp += 5;
            now += 500L;
            FarmSave.save(farm, slot, now);
        }

        FarmState loaded = FarmSave.loadWithBackup(slot, now);
        assertEquals(200 + 100 * 10, loaded.coins);
        assertEquals(100 * 5, loaded.xp);
    }

    @Test
    void longOfflineTimeJumpPausesWitherGrace(@TempDir Path dir) throws Exception {
        Path slot = dir.resolve("farm.save.json");
        FarmState farm = new FarmState(2, 2, 200);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
        farm.plant(0, 0, CropType.WHEAT, 0L);
        FarmSave.save(farm, slot, 0L);

        // Player returns 7 days later. The crop ripened while away, but the wither grace must
        // not burn offline (Tier-1 #6 fairness): it is READY on arrival, not instantly WITHERED.
        long oneWeekLater = TimeUnit.DAYS.toMillis(7);
        FarmState reloaded = FarmSave.loadWithBackup(slot, oneWeekLater);
        assertEquals(PlotState.READY, reloaded.plot(0, 0).state,
                "offline ripening must not wither before the player can act");

        // The restored deadline lies in the future: grace survived the offline jump intact.
        long extendedDeadline = reloaded.plot(0, 0).witherAtMillis;
        assertTrue(extendedDeadline > oneWeekLater, "wither deadline must be pushed past arrival");

        // Ignored after arrival it still withers once the (extended) grace expires...
        reloaded.tick(extendedDeadline);
        assertEquals(PlotState.WITHERED, reloaded.plot(0, 0).state);
        // ...and clearing a withered crop reverts the plot to PLOWED.
        assertEquals(0, reloaded.harvest(0, 0, extendedDeadline));
        assertEquals(PlotState.PLOWED, reloaded.plot(0, 0).state);
    }

    @Test
    void unknownOrExtraJsonFieldsDoNotBreakLoader(@TempDir Path dir) throws Exception {
        Path slot = dir.resolve("farm.save.json");
        String jsonWithExtraFields = """
            {
              "version": 1,
              "width": 2,
              "depth": 2,
              "coins": 450,
              "xp": 120,
              "level": 3,
              "futureUnknownField": "someValue",
              "experimentalFeatures": {"autoHarvester": true},
              "plots": [
                {"x": 0, "z": 0, "state": "PLOWED", "watered": false, "extraMeta": 42},
                {"x": 0, "z": 1, "state": "GRASS", "watered": false},
                {"x": 1, "z": 0, "state": "GRASS", "watered": false},
                {"x": 1, "z": 1, "state": "GRASS", "watered": false}
              ]
            }
            """;
        Files.writeString(slot, jsonWithExtraFields);

        FarmState loaded = FarmSave.loadWithBackup(slot, 100_000L);
        assertNotNull(loaded);
        assertEquals(450, loaded.coins);
        assertEquals(120, loaded.xp);
        assertEquals(3, loaded.level);
        assertEquals(PlotState.PLOWED, loaded.plot(0, 0).state);
    }
}
