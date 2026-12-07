package org.chrisgruber.cropfall.common.save;

import static org.junit.jupiter.api.Assertions.*;
import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.chrisgruber.cropfall.common.sim.Plot;
import org.chrisgruber.cropfall.common.sim.PlotState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FarmSaveTest {
    @Test
    void roundtripAndOfflineProgress(@TempDir Path dir) throws Exception {
        Path slot = dir.resolve("farm.save.json");
        FarmState farm = new FarmState(3, 3, 200);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
        farm.plant(0, 0, CropType.WHEAT, 0);
        FarmSave.save(farm, slot, 0);
        assertTrue(java.nio.file.Files.exists(slot));
        // Reload 61s later: wheat (60s) should be READY via offline progress.
        FarmState loaded = FarmSave.loadWithBackup(slot, 61_000);
        assertEquals(PlotState.READY, loaded.plot(0, 0).state);
        assertEquals(farm.coins, loaded.coins);
    }

    @Test
    void corruptPrimaryFallsBackToBackup(@TempDir Path dir) throws Exception {
        Path slot = dir.resolve("farm.save.json");
        FarmState farm = new FarmState(2, 2, 200);
        FarmSave.save(farm, slot, 0);
        FarmSave.save(farm, slot, 1); // second save creates .bak
        java.nio.file.Files.writeString(slot, "not-json{{{");
        FarmState loaded = FarmSave.loadWithBackup(slot, 1);
        assertEquals(2, loaded.width);
    }

    @Test
    void v2RoundTripPreservesMoistureAndInventory(@TempDir Path dir) throws Exception {
        Path slot = dir.resolve("farm.save.json");
        FarmState farm = new FarmState(3, 2, 100);
        farm.level = 2; // CARROT requires level 2
        assertTrue(farm.plow(0, 0));
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        assertTrue(farm.water(0, 0, 0)); // wet plot with partial moisture after one tick
        assertTrue(farm.plow(1, 0));
        farm.seeds.add(CropType.CARROT, 1);
        assertTrue(farm.plant(1, 0, CropType.CARROT, 0)); // dry GROWING plot
        long savedAt = 20_000L;
        farm.tick(savedAt);
        float wetMoisture = farm.plot(0, 0).moisture;
        assertTrue(wetMoisture < FarmState.MOISTURE_MAX && wetMoisture > 0f, "test needs partial moisture");
        // Two crops held, one absent.
        farm.inventory.add(CropType.WHEAT, 3);
        farm.inventory.add(CropType.PUMPKIN, 7);

        FarmSave.save(farm, slot, savedAt);
        String json = Files.readString(slot);
        assertTrue(json.contains("\"moisture\""), "v2 saves persist moisture");
        assertTrue(json.contains("\"inventory\""), "v2 saves persist the inventory");

        // Load at the save instant: no offline progress, values must survive exactly.
        FarmState loaded = FarmSave.loadWithBackup(slot, savedAt);
        assertEquals(wetMoisture, loaded.plot(0, 0).moisture, 1e-4f);
        assertTrue(loaded.plot(0, 0).watered, "wet mirror derived from persisted moisture");
        assertEquals(0f, loaded.plot(1, 0).moisture, 0f);
        assertFalse(loaded.plot(1, 0).watered, "dry mirror stays false");
        assertEquals(3, loaded.inventory.count(CropType.WHEAT));
        assertEquals(7, loaded.inventory.count(CropType.PUMPKIN));
        assertEquals(0, loaded.inventory.count(CropType.CARROT), "absent crops stay absent");
    }

    @Test
    void wateredMirrorIsDerivedFromMoistureNotPersistedFlag(@TempDir Path dir) throws Exception {
        // Build a v2 save, then flip every legacy watered flag before writing: loading must
        // re-derive the mirror from moisture and ignore whatever the file claims.
        FarmState farm = new FarmState(2, 1, 100);
        assertTrue(farm.plow(0, 0));
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        assertTrue(farm.water(0, 0, 0)); // wet plot; plot (1,0) stays dry GRASS
        SaveData data = SaveData.from(farm, 1_000L);
        for (SaveData.PlotDto d : data.plots) {
            d.watered = !d.watered; // lie: wet -> false, dry -> true
        }
        Path slot = dir.resolve("farm.save.json");
        Files.writeString(slot, new Gson().toJson(data));

        FarmState loaded = FarmSave.loadWithBackup(slot, 1_000L);
        assertTrue(loaded.plot(0, 0).watered, "mirror follows persisted moisture, not the file flag");
        assertFalse(loaded.plot(1, 0).watered);
    }

    @Test
    void offlineProgressAppliesOnlyOverSavedGap(@TempDir Path dir) throws Exception {
        // Regression guard for lastTick seeding: once moisture is persisted, a load must decay
        // and accrue growth debt over [savedAt, now] only — never re-applying time before the save.
        Path slot = dir.resolve("farm.save.json");
        FarmState farm = new FarmState(2, 2, 100);
        long plantedAt = 1_000_000L;
        assertTrue(farm.plow(0, 0));
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, plantedAt));
        Plot p = farm.plot(0, 0);
        // Park ripening so the crop stays GROWING across the whole offline gap.
        p.readyAtMillis = Long.MAX_VALUE / 4;
        p.witherAtMillis = Long.MAX_VALUE / 4 + FarmState.WITHER_GRACE_SECONDS * 1000L;
        assertTrue(farm.water(0, 0, plantedAt));

        long savedAt = plantedAt + 60_000L; // one minute of live decay before the save
        farm.tick(savedAt);
        float savedMoisture = p.moisture;
        long readyAtSaved = p.readyAtMillis; // nominal + debt accrued over [plantedAt, savedAt]
        FarmSave.save(farm, slot, savedAt);

        long gap = 30 * 60_000L; // half an hour offline
        FarmState loaded = FarmSave.loadWithBackup(slot, savedAt + gap);
        Plot q = loaded.plot(0, 0);
        assertEquals(PlotState.GROWING, q.state);

        // Expected values recomputed with the same float arithmetic as FarmState.tick.
        float perMs = FarmState.MOISTURE_MAX / (float) (FarmState.MOISTURE_DRY_SECONDS * 1000L);
        float expectedMoisture = savedMoisture - perMs * gap;
        assertEquals(expectedMoisture, q.moisture, 1e-3f, "moisture decays over the offline gap only");

        float scale = FarmState.GROWTH_SCALE_DRY
                + (FarmState.GROWTH_SCALE_WET - FarmState.GROWTH_SCALE_DRY) * (expectedMoisture / FarmState.MOISTURE_MAX);
        long expectedDebt = (long) (gap * (1f - scale));
        assertEquals(expectedDebt, q.readyAtMillis - readyAtSaved, "growth debt accrues over the gap only");

        // The old double-counting bug would have decayed over [plantedAt, now] instead.
        float buggyMoisture = savedMoisture - perMs * (gap + 60_000L);
        assertNotEquals(buggyMoisture, q.moisture, 1e-3f);
    }

    @Test
    void corruptFutureSavedAtDoesNotFreezeTheSim(@TempDir Path dir) throws Exception {
        // A corrupt save with an absurd future-dated savedAtMillis must not seed the tick
        // baseline beyond any real clock: FarmSave.load clamps it to nowMillis so live ticks
        // keep dt > 0 and decay/debt/ripening proceed normally. All fixed millis, no wall clock.
        Path slot = dir.resolve("farm.save.json");
        FarmState farm = new FarmState(2, 1, 100);
        assertTrue(farm.plow(0, 0));
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0)); // nominal readyAt = 60_000
        assertTrue(farm.water(0, 0, 0)); // wet soil -> near-nominal growth pace
        SaveData corrupt = SaveData.from(farm, Long.MAX_VALUE); // absurd future-dated save point
        Files.writeString(slot, new Gson().toJson(corrupt));

        long now = 30_000L;
        FarmState loaded = FarmSave.loadWithBackup(slot, now);
        assertEquals(PlotState.GROWING, loaded.plot(0, 0).state, "load itself must not tick past ripening");

        // Live ticks after load: the sim advances relative to the real clock instead of freezing.
        loaded.tick(45_000L);
        Plot p = loaded.plot(0, 0);
        assertEquals(PlotState.GROWING, p.state);
        assertTrue(p.moisture < FarmState.MOISTURE_MAX && p.moisture > 0f,
                "moisture must decay over [30_000, 45_000] — a frozen baseline would leave it untouched");

        loaded.tick(61_000L);
        assertEquals(PlotState.READY, loaded.plot(0, 0).state, "crop ripens on schedule relative to the real clock");
    }

    @Test
    void futureVersionPrimaryFallsBackToBackup(@TempDir Path dir) throws Exception {
        Path slot = dir.resolve("farm.save.json");
        FarmState farm = new FarmState(2, 2, 300);
        farm.plow(0, 0);
        FarmSave.save(farm, slot, 1_000L);
        farm.coins += 50;
        FarmSave.save(farm, slot, 2_000L); // .bak holds the coins-300 state

        // Overwrite the primary with a future-version save.
        SaveData future = SaveData.from(farm, 2_000L);
        future.version = FarmState.SAVE_VERSION + 1;
        Files.writeString(slot, new Gson().toJson(future));

        FarmState loaded = FarmSave.loadWithBackup(slot, 2_000L);
        assertEquals(300, loaded.coins, "recovered from .bak after a future-version primary");
    }

    @Test
    void offlineLoadPreservesRemainingWitherGraceOfReadyPlot(@TempDir Path dir) throws Exception {
        Path slot = dir.resolve("farm.save.json");
        FarmState farm = new FarmState(2, 2, 100);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        Plot p = farm.plot(0, 0);

        // Ripen on schedule, then save mid-grace with a known remaining window.
        farm.tick(p.readyAtMillis);
        assertEquals(PlotState.READY, p.state);
        long savedAt = p.readyAtMillis + 60_000L; // 60s into the 300s grace
        long remainingAtSave = p.witherAtMillis - savedAt;
        assertTrue(remainingAtSave > 0 && remainingAtSave < FarmState.WITHER_GRACE_SECONDS * 1000L);
        FarmSave.save(farm, slot, savedAt);

        // Return one hour later: the deadline passed while away, but fairness restores the plot
        // with exactly the grace that was left at save time — no more, no less.
        long now = savedAt + 3_600_000L;
        FarmState loaded = FarmSave.loadWithBackup(slot, now);
        Plot q = loaded.plot(0, 0);
        assertEquals(PlotState.READY, q.state, "grace must not burn while the player is away");
        assertEquals(now + remainingAtSave, q.witherAtMillis,
                "remaining grace at save time must survive the offline jump exactly");

        // And it is harvestable right now — the whole point of the fairness rule.
        assertEquals(1, loaded.harvest(0, 0, now));
    }

    @Test
    void alreadyWitheredPlotStaysWitheredAcrossOfflineLoad(@TempDir Path dir) throws Exception {
        Path slot = dir.resolve("farm.save.json");
        FarmState farm = new FarmState(2, 2, 100);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        Plot p = farm.plot(0, 0);

        // Let it wither fully BEFORE saving: the player saw a withered plot at save time.
        farm.tick(p.witherAtMillis + 1_000L);
        assertEquals(PlotState.WITHERED, p.state);
        FarmSave.save(farm, slot, p.witherAtMillis + 1_000L);

        // Fairness must not resurrect crops that were already dead in the save.
        FarmState loaded = FarmSave.loadWithBackup(slot, p.witherAtMillis + 86_400_000L);
        assertEquals(PlotState.WITHERED, loaded.plot(0, 0).state,
                "a plot withered at save time stays withered");
    }
}
