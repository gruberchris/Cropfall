package org.chrisgruber.cropfall.common.sim;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import org.chrisgruber.cropfall.common.save.FarmSave;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Headless unit tests for the moisture mechanic: decay curve, growth scaling, top-ups, guards. */
class MoistureTest {

    /** Push a plot's nominal timestamps far out so ripening doesn't interfere with the test. */
    private static void parkRipening(Plot p) {
        p.readyAtMillis = Long.MAX_VALUE / 4;
        p.witherAtMillis = Long.MAX_VALUE / 4 + FarmState.WITHER_GRACE_SECONDS * 1000L;
    }

    @Test
    void moistureDecaysMonotonicallyAndClamps() {
        FarmState farm = new FarmState(2, 2, 100);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        Plot p = farm.plot(0, 0);
        parkRipening(p);
        assertTrue(farm.water(0, 0, 0));
        assertEquals(FarmState.MOISTURE_MAX, p.moisture, 0f);

        float prev = p.moisture;
        long dryMillis = FarmState.MOISTURE_DRY_SECONDS * 1000L;
        long t = 0;
        while (t < dryMillis) {
            t += 60_000L; // one-minute steps across the full ~3h dry-down
            farm.tick(t);
            assertTrue(p.moisture <= prev, "moisture must never increase");
            assertTrue(p.moisture >= 0f && p.moisture <= FarmState.MOISTURE_MAX,
                    "moisture must stay clamped to 0..100");
            prev = p.moisture;
        }
        assertEquals(0f, p.moisture, 0f); // fully dry after ~3 game-hours
        assertFalse(p.watered, "legacy wet mirror clears when soil is dry");

        // Further ticks keep it pinned at zero (no negative drift).
        farm.tick(t + 3_600_000L);
        assertEquals(0f, p.moisture, 0f);
    }

    @Test
    void drySoilGrowsMuchSlowerThanWet() {
        FarmState farm = new FarmState(2, 2, 100);
        farm.plow(0, 0); // wet plot
        farm.plow(1, 0); // dry plot
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(1, 0, CropType.WHEAT, 0));
        Plot wet = farm.plot(0, 0);
        Plot dry = farm.plot(1, 0);
        assertTrue(farm.water(0, 0, 0));

        // Same interval for both plots (3/4 of a 60s wheat crop).
        long midTime = (wet.readyAtMillis - wet.plantedAtMillis) * 3 / 4;
        farm.tick(midTime);

        assertTrue(wet.growthProgress(midTime) > dry.growthProgress(midTime),
                "wet soil must out-progress dry soil over the same interval");
        assertEquals(PlotState.GROWING, wet.state);
        assertEquals(PlotState.GROWING, dry.state);

        // When the kept-wet crop ripens (nominal pace plus a hair of decay debt),
        // the dry one is far behind: its ready time has accrued heavy stall debt.
        farm.tick(wet.readyAtMillis);
        assertEquals(PlotState.READY, wet.state);
        assertEquals(PlotState.GROWING, dry.state);
        assertTrue(dry.readyAtMillis - wet.readyAtMillis >= 30_000L,
                "dry crop should fall far behind the wet one on a 60s crop");
    }

    @Test
    void reWateringTopsUpAfterDecay() {
        FarmState farm = new FarmState(2, 2, 100);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        Plot p = farm.plot(0, 0);
        parkRipening(p);

        assertTrue(farm.water(0, 0, 0));
        long t30min = 30 * 60_000L;
        farm.tick(t30min); // ~17 moisture lost over half an hour
        assertTrue(p.moisture < FarmState.MOISTURE_MAX, "soil should have dried a bit");

        assertTrue(farm.water(0, 0, t30min), "re-watering partially dry soil is allowed");
        assertEquals(FarmState.MOISTURE_MAX, p.moisture, 0f);

        // Immediately saturated -> no-op, moisture untouched.
        assertFalse(farm.water(0, 0, t30min));
        assertEquals(FarmState.MOISTURE_MAX, p.moisture, 0f);
    }

    @Test
    void wateringGuardsRejectNonGrowingAndSaturatedPlots() {
        FarmState farm = new FarmState(2, 2, 100);
        assertFalse(farm.water(0, 0, 0), "grass cannot be watered");

        farm.plow(0, 0);
        assertFalse(farm.water(0, 0, 0), "plowed-but-unplanted soil cannot be watered");
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        assertTrue(farm.water(0, 0, 0));
        assertFalse(farm.water(0, 0, 0), "saturated soil is a no-op");

        // Ripen on schedule (wet soil grows at nominal pace) and confirm READY rejects watering.
        farm.tick(farm.plot(0, 0).readyAtMillis);
        assertEquals(PlotState.READY, farm.plot(0, 0).state);
        assertFalse(farm.water(0, 0, farm.plot(0, 0).readyAtMillis), "READY plots cannot be watered");
    }

    @Test
    void offlineProgressDecaysMoistureAndRespectsWitherGrace() {
        FarmState farm = new FarmState(2, 2, 100);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        Plot p = farm.plot(0, 0);
        assertTrue(farm.water(0, 0, 0));

        // Short offline gap (still growing): moisture decayed during the offline tick.
        farm.applyOfflineProgress(0, 45_000L);
        assertEquals(PlotState.GROWING, p.state);
        assertTrue(p.moisture < FarmState.MOISTURE_MAX, "moisture must decay while offline");
        assertTrue(p.moisture > 0f, "a short gap should not fully dry the soil");

        // A crop left dry offline ripens on schedule and only withers after the full grace.
        FarmState farm2 = new FarmState(2, 2, 100);
        farm2.plow(0, 0);
        farm2.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm2.plant(0, 0, CropType.WHEAT, 0)); // never watered -> dry soil
        Plot q = farm2.plot(0, 0);
        long nominalReady = q.readyAtMillis;   // plant + growTime
        long nominalWither = q.witherAtMillis; // ready + WITHER_GRACE_SECONDS

        // Huge offline jump past ripening: must NOT wither instantly beyond grace rules.
        farm2.applyOfflineProgress(0, nominalReady + 1_000L);
        assertEquals(PlotState.READY, q.state);

        // Past ready+grace it withers exactly per the existing rules.
        farm2.applyOfflineProgress(nominalReady + 1_000L, nominalWither);
        assertEquals(PlotState.WITHERED, q.state);
    }

    @Test
    void harvestResetsSoilMoistureToExactlyZero() {
        FarmState farm = new FarmState(2, 2, 100);
        assertTrue(farm.plow(0, 0));
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        Plot p = farm.plot(0, 0);
        assertTrue(farm.water(0, 0, 0));

        // Ripen on schedule: the READY transition happens before this tick's decay, so the
        // finished crop still carries residual moisture into the harvest.
        farm.tick(p.readyAtMillis);
        assertEquals(PlotState.READY, p.state);
        assertTrue(p.moisture > 0f, "test needs a wet crop at harvest time");

        assertEquals(1, farm.harvest(0, 0, p.readyAtMillis));
        assertEquals(PlotState.PLOWED, p.state);
        assertEquals(0f, p.moisture, 0f); // residual moisture must not survive onto tilled soil
        assertFalse(p.watered, "legacy mirror clears with the reset");
    }

    @Test
    void clearingWitheredPlotAlsoResetsSoilMoisture() {
        FarmState farm = new FarmState(2, 2, 100);
        assertTrue(farm.plow(0, 0));
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        Plot p = farm.plot(0, 0);
        assertTrue(farm.water(0, 0, 0));

        // Ripen wet, then let the full grace window lapse into WITHERED. Moisture freezes at
        // ripening (decay only runs while GROWING), so the withered plot keeps residual moisture.
        farm.tick(p.readyAtMillis);
        assertEquals(PlotState.READY, p.state);
        farm.tick(p.witherAtMillis);
        assertEquals(PlotState.WITHERED, p.state);
        assertTrue(p.moisture > 0f, "test needs residual moisture on the withered plot");

        assertEquals(0, farm.harvest(0, 0, p.witherAtMillis)); // clearing yields nothing
        assertEquals(PlotState.PLOWED, p.state);
        assertEquals(0f, p.moisture, 0f);
        assertFalse(p.watered);
    }

    @Test
    void recentlyHarvestedFarmReloadsDryAfterV2RoundTrip(@TempDir Path dir) throws Exception {
        // Regression guard for the deferred review follow-up: harvest used to leave residual
        // moisture on the returned-to-PLOWED plot, so a save v2 round-trip reloaded it "wet".
        Path slot = dir.resolve("farm.save.json");
        FarmState farm = new FarmState(2, 2, 100);
        assertTrue(farm.plow(0, 0));
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        Plot p = farm.plot(0, 0);
        assertTrue(farm.water(0, 0, 0));
        farm.tick(p.readyAtMillis); // READY with residual moisture
        assertEquals(1, farm.harvest(0, 0, p.readyAtMillis));

        long savedAt = p.readyAtMillis;
        FarmSave.save(farm, slot, savedAt);
        FarmState loaded = FarmSave.loadWithBackup(slot, savedAt); // load at the save instant: no offline progress
        Plot q = loaded.plot(0, 0);
        assertEquals(PlotState.PLOWED, q.state);
        assertEquals(0f, q.moisture, 0f); // harvested soil reloads dry, not "wet"
        assertFalse(q.watered);
    }
}
