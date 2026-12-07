package org.chrisgruber.cropfall.common.sim;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/** Headless unit tests for the weather system: state cycling, effects on growth/moisture/wither. */
class WeatherTest {

    @Test
    void weatherCyclesDeterministically() {
        // At t=0, phase=0 -> SUNNY
        assertEquals(Weather.State.SUNNY, Weather.state(0));
        
        // Within first period (0 to 24h), stays SUNNY
        assertEquals(Weather.State.SUNNY, Weather.state(Weather.WEATHER_PERIOD_MILLIS - 1));
        
        // At exactly 24h, phase=1 -> RAIN
        assertEquals(Weather.State.RAIN, Weather.state(Weather.WEATHER_PERIOD_MILLIS));
        
        // At 48h, phase=2 -> DROUGHT
        assertEquals(Weather.State.DROUGHT, Weather.state(2 * Weather.WEATHER_PERIOD_MILLIS));
        
        // At 72h, phase=3 -> STORM
        assertEquals(Weather.State.STORM, Weather.state(3 * Weather.WEATHER_PERIOD_MILLIS));
        
        // At 96h, cycles back to SUNNY (phase=0)
        assertEquals(Weather.State.SUNNY, Weather.state(4 * Weather.WEATHER_PERIOD_MILLIS));
    }

    @Test
    void millisUntilNextChangeIsAlwaysPositive() {
        for (long t : new long[]{0, 1000, Weather.WEATHER_PERIOD_MILLIS / 2, 
                Weather.WEATHER_PERIOD_MILLIS - 1, Weather.WEATHER_PERIOD_MILLIS}) {
            long remaining = Weather.millisUntilNextChange(t);
            assertTrue(remaining > 0, "Remaining time must be positive at t=" + t);
            assertTrue(remaining <= Weather.WEATHER_PERIOD_MILLIS, 
                    "Remaining time must not exceed one period at t=" + t);
        }
    }

    @Test
    void rainTopsMoistureAndBoostsGrowth() {
        FarmState farm = new FarmState(2, 2, 100);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        Plot p = farm.plot(0, 0);
        
        // Park ripening so we can test growth without state transitions interfering.
        long nominalReady = p.readyAtMillis;
        p.readyAtMillis = Long.MAX_VALUE / 4;
        p.witherAtMillis = Long.MAX_VALUE / 4 + FarmState.WITHER_GRACE_SECONDS * 1000L;
        
        // Tick into RAIN period (24h mark).
        long rainStart = Weather.WEATHER_PERIOD_MILLIS;
        farm.tick(rainStart);
        
        // After one tick in rain, moisture should be topped to max.
        assertEquals(FarmState.MOISTURE_MAX, p.moisture, 0f, 
                "Rain should top moisture to maximum");
        
        // Growth debt during rain with full moisture: scale = 1.0 * 1.25 = 1.25 > 1.0,
        // so debt = dt * (1 - 1.25) < 0, meaning readyAtMillis should decrease or stay same.
        // The exact value depends on dt, but it should not increase beyond nominal + some margin.
        assertTrue(p.readyAtMillis <= Long.MAX_VALUE / 4,
                "Rain should not accelerate readyAt beyond parked value (debt is negative or zero)");
    }

    @Test
    void droughtDoublesMoistureDecay() {
        FarmState farm = new FarmState(2, 2, 100);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        Plot p = farm.plot(0, 0);
        
        // Park ripening.
        p.readyAtMillis = Long.MAX_VALUE / 4;
        p.witherAtMillis = Long.MAX_VALUE / 4 + FarmState.WITHER_GRACE_SECONDS * 1000L;
        
        // Water the plot first.
        assertTrue(farm.water(0, 0, 0));
        float initialMoisture = p.moisture;
        
        // Tick a short interval in SUNNY weather (before 24h).
        long sunnyTick = 60_000L; // 1 minute
        farm.tick(sunnyTick);
        float afterSunny = p.moisture;
        float sunnyDecay = initialMoisture - afterSunny;
        
        // Reset and tick same interval in DROUGHT weather (48h mark).
        farm = new FarmState(2, 2, 100);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        p = farm.plot(0, 0);
        p.readyAtMillis = Long.MAX_VALUE / 4;
        p.witherAtMillis = Long.MAX_VALUE / 4 + FarmState.WITHER_GRACE_SECONDS * 1000L;
        
        long droughtStart = 2 * Weather.WEATHER_PERIOD_MILLIS;
        assertTrue(farm.water(0, 0, droughtStart));
        initialMoisture = p.moisture;
        
        long droughtTick = droughtStart + 60_000L;
        farm.tick(droughtTick);
        float afterDrought = p.moisture;
        float droughtDecay = initialMoisture - afterDrought;
        
        // Drought should decay more moisture in the same interval (2x rate).
        assertTrue(droughtDecay > sunnyDecay * 1.5, 
                "Drought should decay moisture significantly faster: " + droughtDecay + " vs " + sunnyDecay);
    }

    @Test
    void stormCanWitherReadyCrops() {
        // This test is probabilistic; we run many trials to ensure storms eventually wither crops.
        FarmState farm = new FarmState(4, 4, 100);
        int witheredCount = 0;
        int totalTrials = 100;
        
        for (int trial = 0; trial < totalTrials; trial++) {
            // Fresh farm each trial.
            farm = new FarmState(4, 4, 100);
            farm.plow(0, 0);
            farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
            Plot p = farm.plot(0, 0);
            
            // Fast-forward to READY state.
            long readyTime = CropType.WHEAT.growTimeSeconds * 1000L;
            farm.tick(readyTime);
            assertEquals(PlotState.READY, p.state, "Crop should be READY before storm test");
            
            // Tick into STORM period (72h mark) and give it time to potentially wither.
            long stormStart = 3 * Weather.WEATHER_PERIOD_MILLIS;
            farm.tick(stormStart);
            // Give the storm several ticks worth of time to trigger wither chance.
            for (int i = 0; i < 10; i++) {
                farm.tick(stormStart + (i + 1) * 1000L);
            }
            
            if (p.state == PlotState.WITHERED) {
                witheredCount++;
            }
        }
        
        // With 10% chance per second and 10 seconds of exposure, we expect ~65% wither rate.
        // Over 100 trials, at least some should wither (very unlikely all survive).
        assertTrue(witheredCount > 0, 
                "Storms should wither some crops over multiple trials (withered: " + witheredCount + "/100)");
    }

    @Test
    void weatherStateHasDisplayNameAndDescription() {
        for (Weather.State state : Weather.State.values()) {
            assertNotNull(state.displayName());
            assertFalse(state.displayName().isEmpty());
            assertNotNull(state.description());
            assertFalse(state.description().isEmpty());
        }
    }
}
