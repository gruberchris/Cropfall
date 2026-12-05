package org.chrisgruber.cropfall.common.sim;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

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
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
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
}
