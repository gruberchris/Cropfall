package org.chrisgruber.cropfall.common.sim;

/**
 * Deterministic market pricing for crop produce. Headless: no LWJGL, no wall-clock reads —
 * the caller passes a time value (milliseconds of game time) and gets a price back.
 *
 * <p><b>Fluctuation model.</b> The sell price per unit is {@code baseValue * multiplier}, where
 * {@code baseValue} is the crop's {@link CropType#yieldCoins} (the coin value of one harvested
 * unit, so a market price near 1.0x means "sell at fair value"). The multiplier combines:
 * <ul>
 *   <li>a smooth sine wave with period {@value #WAVE_PERIOD_DAYS} days and amplitude
 *       {@value #WAVE_AMPLITUDE} (so prices swing slowly between roughly 0.7x and 1.3x), and</li>
 *   <li>a deterministic per-day-bucket jitter of up to ±{@value #JITTER_AMPLITUDE}, hashed from
 *       the market seed, the crop ordinal and the day index (a step change once per day).</li>
 * </ul>
 * The result is clamped to [{@value #MIN_MULTIPLIER}x, {@value #MAX_MULTIPLIER}x] of base value,
 * so prices are always bounded away from zero and stay in a sensible band. Prices are rounded to
 * whole coins with a floor of 1 coin per unit.
 *
 * <p><b>Determinism.</b> Same (seed, crop, timeMillis) always yields the same price; there is no
 * hidden state or clock. The {@code seed} field lets tests and future saves pin prices; use
 * {@link #DEFAULT_SEED} for normal play.
 */
public final class Market {

    /** Default market seed; override via constructor to pin/alter price series (tests, saves). */
    public static final long DEFAULT_SEED = 0xC0FFEE123L;

    /** Length of one fluctuation day in the caller's time base (milliseconds). */
    public static final long DAY_MILLIS = 24L * 60L * 60L * 1000L;

    /** Period of the smooth sine wave, in days. */
    public static final double WAVE_PERIOD_DAYS = 4.0;

    /** Amplitude of the sine wave around 1.0x base value. */
    public static final double WAVE_AMPLITUDE = 0.3;

    /** Max absolute jitter added per day bucket (step change once per day). */
    public static final double JITTER_AMPLITUDE = 0.15;

    /** Lower bound of the price multiplier relative to base value. */
    public static final double MIN_MULTIPLIER = 0.6;

    /** Upper bound of the price multiplier relative to base value. */
    public static final double MAX_MULTIPLIER = 1.6;

    private final long seed;

    public Market() {
        this(DEFAULT_SEED);
    }

    public Market(long seed) {
        this.seed = seed;
    }

    /** Current sell price in coins per unit for {@code crop} at the given game time (ms). */
    public static long price(CropType crop, long timeMillis) {
        return new Market(DEFAULT_SEED).priceUnit(crop, timeMillis);
    }

    /** Current sell price in coins per unit for {@code crop} at the given game time (ms). */
    public long priceUnit(CropType crop, long timeMillis) {
        double multiplier = multiplier(crop, timeMillis);
        return Math.max(1L, Math.round(crop.yieldCoins * multiplier));
    }

    /** Current price multiplier relative to base value ({@link CropType#yieldCoins}), in [MIN, MAX]. */
    public double multiplier(CropType crop, long timeMillis) {
        double days = (double) timeMillis / DAY_MILLIS;
        double wave = WAVE_AMPLITUDE * Math.sin(2.0 * Math.PI * days / WAVE_PERIOD_DAYS);
        long dayBucket = Math.floorDiv(timeMillis, DAY_MILLIS);
        double jitter = (hash(seed, crop.ordinal(), dayBucket) - 0.5) * 2.0 * JITTER_AMPLITUDE;
        double m = 1.0 + wave + jitter;
        return clamp(m, MIN_MULTIPLIER, MAX_MULTIPLIER);
    }

    /** Deterministic hash of (seed, cropOrdinal, dayBucket) mapped to [0, 1). */
    private static double hash(long seed, int cropOrdinal, long dayBucket) {
        long h = seed;
        h ^= cropOrdinal + 0x9E3779B97F4A7C15L + (h << 6) + (h >>> 2);
        h ^= dayBucket * 0xBF58476D1CE4E5B9L;
        // splitmix64 finalizer for good bit mixing
        h ^= h >>> 30;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 27;
        h *= 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return (h >>> 11) / (double) (1L << 53); // [0, 1)
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
