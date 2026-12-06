package org.chrisgruber.cropfall.client.audio;

import java.util.Random;

/**
 * Pure scheduling logic for the B4 ambience layer: day/night weight crossfades, the SFX ducking
 * curve and seeded music-note planning. No LWJGL, no state — every method is a pure function so
 * tests can pin exact values. {@link SoundManager} owns the OpenAL side and calls into here once
 * per frame from updateAmbience().
 */
final class AmbientScheduler {

    private AmbientScheduler() {
    }

    /** Mirrors VulkanRenderer.calculateDayLighting's cycle: 0=midnight, .25=sunrise, .5=noon. */
    static final long DAY_CYCLE_MS = 120_000L;

    // ---- day/night weights ----

    /** True during the night half of the cycle (matches the renderer's moon/star window). */
    static boolean isNight(float timeOfDay) {
        return timeOfDay < 0.25f || timeOfDay >= 0.75f;
    }

    /**
     * Bird activity 0..1: fades in after sunrise, out before sunset, zero at night. The smoothstep
     * bands straddle the sunrise/sunset instants so dawn/dusk chirping overlaps the light change.
     */
    static float birdWeight(float timeOfDay) {
        float rise = smoothstep(0.23f, 0.31f, timeOfDay);
        float fall = 1.0f - smoothstep(0.69f, 0.77f, timeOfDay);
        return rise * fall;
    }

    /**
     * Cricket activity 0..1: the complement of birds scaled by darkness — peaks deep at night,
     * fades through dusk/dawn as birds take over. Zero at midday.
     */
    static float cricketWeight(float timeOfDay) {
        float darkness = Math.min(1.0f, smoothstep(0.68f, 0.78f, timeOfDay)
                + (1.0f - smoothstep(0.22f, 0.32f, timeOfDay)));
        return (1.0f - birdWeight(timeOfDay)) * darkness;
    }

    // ---- ducking ----

    /** Duck hold: ambience stays at DUCK_GAIN this long after a game sound fires. */
    static final long DUCK_HOLD_MS = 250L;
    /** Full recovery time from the duck floor back to unity. */
    static final long DUCK_RECOVER_MS = 1100L;
    /** Gain floor while ducked (game SFX stay clearly on top). */
    static final float DUCK_GAIN = 0.45f;

    /**
     * Ambience gain multiplier after a game sound at t=0: holds {@link #DUCK_GAIN} for
     * {@link #DUCK_HOLD_MS}, then smoothsteps back to 1 by {@link #DUCK_RECOVER_MS}. Negative or
     * huge ages clamp to the ends (never ducks before it starts, fully recovered after).
     */
    static float duckGain(long msSinceDuck) {
        if (msSinceDuck <= DUCK_HOLD_MS) return DUCK_GAIN;
        if (msSinceDuck >= DUCK_RECOVER_MS) return 1.0f;
        double t = Math.max(0.0, Math.min(1.0, (msSinceDuck - DUCK_HOLD_MS) / (double) (DUCK_RECOVER_MS - DUCK_HOLD_MS)));
        float k = (float) (t * t * (3.0 - 2.0 * t));
        return DUCK_GAIN + (1.0f - DUCK_GAIN) * k;
    }

    // ---- music note planning ----

    /** Day scale: major pentatonic (bright, pastoral). Night: minor pentatonic (moody). */
    static final int[] DAY_DEGREES = {0, 2, 4, 7, 9};
    static final int[] NIGHT_DEGREES = {0, 3, 5, 7, 10};

    /** Root of the music bed: A3 (220 Hz) — sits well under the SFX band. */
    static final double ROOT_HZ = 220.0;

    /** One planned note: when it fires and which scale degree to play. */
    record Note(long delayMs, int degree) {
    }

    /** Frequency of a (possibly octave-wrapped) scale degree in Hz. */
    static double noteHz(boolean night, int degree) {
        int[] scale = night ? NIGHT_DEGREES : DAY_DEGREES;
        int len = scale.length;
        int octaves = Math.floorDiv(degree, len);
        int step = scale[Math.floorMod(degree, len)];
        return ROOT_HZ * Math.pow(2.0, (step + 12L * octaves) / 12.0);
    }

    /**
     * Plan the next note from a seeded Random: degree random-walks by -1/0/+1 within [-2, 9]
     * (two octaves of pentatonic), and the delay is drawn from a band — sparse daytime notes,
     * sparser and longer-spaced at night. Deterministic for a given seed + state.
     */
    static Note nextNote(Random rnd, boolean night, int currentDegree) {
        int step = switch (rnd.nextInt(10)) {
            case 0, 1 -> -1;      // 20% down
            case 2, 3, 4, 5, 6, 7 -> 0; // 60% repeat
            default -> 1;         // 20% up
        };
        int degree = Math.max(-2, Math.min(9, currentDegree + step));
        long delayMs = night
                ? 2600L + (long) (rnd.nextDouble() * 5400.0)  // 2.6-8.0 s at night
                : 1800L + (long) (rnd.nextDouble() * 4200.0); // 1.8-6.0 s by day
        return new Note(delayMs, degree);
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = Math.max(0.0f, Math.min(1.0f, (x - e0) / (e1 - e0)));
        return t * t * (3.0f - 2.0f * t);
    }
}
