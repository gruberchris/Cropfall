package org.chrisgruber.cropfall.common.sim;

/**
 * Deterministic weather system for the farm simulation. Weather changes on a fixed schedule
 * (every {@link #WEATHER_PERIOD_MILLIS}) and affects crop growth, moisture decay, and wither risk.
 * 
 * <p>Weather states:
 * <ul>
 *   <li><b>SUNNY</b>: Normal conditions. No effects.</li>
 *   <li><b>RAIN</b>: Free watering (moisture stays at max), growth bonus (+25% speed).</li>
 *   <li><b>DROUGHT</b>: Moisture decays 2x faster, no growth penalty beyond dry soil.</li>
 *   <li><b>STORM</b>: Risk of wither on READY crops (10% chance per tick interval).</li>
 * </ul>
 * 
 * <p>The weather cycle is deterministic: same timeMillis always yields the same weather state,
 * making it testable and reproducible across saves. No persistence needed — weather is derived
 * purely from the clock.
 */
public final class Weather {
    
    /** Weather period: changes every 24 hours of real time. Long enough that unit tests 
     *  (which run in simulated seconds/minutes/hours) never cross a weather boundary. */
    public static final long WEATHER_PERIOD_MILLIS = 24L * 60L * 60L * 1000L;
    
    /** Growth speed multiplier during rain (25% bonus on top of moisture-based scaling). */
    public static final float RAIN_GROWTH_BONUS = 1.25f;
    
    /** Moisture decay multiplier during drought (2x faster drying). */
    public static final float DROUGHT_DECAY_MULTIPLIER = 2.0f;
    
    /** Chance per tick that a storm withers a READY crop (10% per second of storm exposure). */
    public static final float STORM_WITHER_CHANCE_PER_SECOND = 0.10f;
    
    private Weather() {}
    
    /**
     * Current weather state at the given time. Deterministic: cycles through SUNNY → RAIN → 
     * DROUGHT → STORM in order, each lasting {@link #WEATHER_PERIOD_MILLIS}.
     * 
     * @param nowMillis current game time (milliseconds since epoch or sim start)
     * @return the weather state active at this time
     */
    public static State state(long nowMillis) {
        // Cycle through 4 states: each occupies one quarter of a 4-period cycle.
        // Period index = floor(now / WEATHER_PERIOD), mod 4 selects the state.
        long periodIndex = Math.floorDiv(nowMillis, WEATHER_PERIOD_MILLIS);
        int phase = (int) Math.floorMod(periodIndex, 4L);
        return switch (phase) {
            case 0 -> State.SUNNY;
            case 1 -> State.RAIN;
            case 2 -> State.DROUGHT;
            default -> State.STORM;
        };
    }
    
    /**
     * Time remaining until the next weather change, in milliseconds.
     * 
     * @param nowMillis current game time
     * @return milliseconds until state changes (always > 0)
     */
    public static long millisUntilNextChange(long nowMillis) {
        long periodIndex = Math.floorDiv(nowMillis, WEATHER_PERIOD_MILLIS);
        long nextPeriodStart = (periodIndex + 1) * WEATHER_PERIOD_MILLIS;
        return nextPeriodStart - nowMillis;
    }
    
    /** Weather states. */
    public enum State {
        SUNNY("Sunny", "Normal growing conditions"),
        RAIN("Rain", "Crops watered automatically, +25% growth speed"),
        DROUGHT("Drought", "Soil dries 2x faster"),
        STORM("Storm", "Risk of crop wither!");
        
        private final String displayName;
        private final String description;
        
        State(String displayName, String description) {
            this.displayName = displayName;
            this.description = description;
        }
        
        public String displayName() {
            return displayName;
        }
        
        public String description() {
            return description;
        }
    }
}
