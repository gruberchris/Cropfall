package org.chrisgruber.cropfall.client.audio;

import java.nio.ShortBuffer;
import java.util.Random;

/**
 * Pure-Java procedural SFX synthesis (no asset files, no LWJGL state needed).
 * All sounds are short, punchy mono-16 samples at {@link #RATE} Hz, built once at startup.
 */
final class SoundSynth {
    static final int RATE = 22050;
    /** Peak amplitude for synthesized samples (of Short.MAX_VALUE ~32767). */
    static final double PEAK = 14000;

    private SoundSynth() {
    }

    /**
     * Synthesize one sound by id. Each call returns a fresh buffer. The result is HEAP-backed
     * (synthesis stays pure Java, no LWJGL): never pass it directly to an LWJGL native call such
     * as {@code AL10.alBufferData} — heap buffers resolve to invalid native pointers and crash
     * OpenAL. Copy to direct memory first (see {@link SoundManager#toDirect}).
     */
    static ShortBuffer synthesize(SoundManager.SoundId id) {
        return switch (id) {
            case PLOW -> plow();
            case PLANT -> plant();
            case WATER -> water();
            case HARVEST -> harvest();
            case DENIED -> denied();
            case UI_CLICK -> uiClick();
            case LEVEL_UP -> levelUp();
            case SELL -> sell();
            case FERTILIZE -> fertilize();
        };
    }

    // ---- individual sounds ----

    /** Low thud (descending sine) + filtered noise scrape. ~350 ms. */
    private static ShortBuffer plow() {
        int n = ms(350);
        double[] s = new double[n];
        // Thud: 95 Hz -> 42 Hz sweep, fast exponential decay.
        for (int i = 0; i < n; i++) {
            double t = (double) i / RATE;
            double freq = 95 - 53 * Math.min(1.0, t / 0.18);
            double env = Math.exp(-t * 14);
            s[i] += Math.sin(2 * Math.PI * freq * t) * env;
        }
        // Scrape: low-passed noise with a slower swell-decay envelope.
        Random rnd = new Random(7);
        double lp = 0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / RATE;
            lp += 0.12 * (rnd.nextDouble() * 2 - 1 - lp); // one-pole lowpass ~ dull scrape
            double env = Math.min(1.0, t / 0.03) * Math.exp(-t * 6);
            s[i] += lp * env * 0.8;
        }
        return toSamples(s, n);
    }

    /** Soft pop (short descending blip) + tiny rustle tick. ~200 ms. */
    private static ShortBuffer plant() {
        int n = ms(200);
        double[] s = new double[n];
        // Pop: 340 Hz -> 190 Hz, very fast decay.
        for (int i = 0; i < n; i++) {
            double t = (double) i / RATE;
            double freq = 340 - 150 * Math.min(1.0, t / 0.07);
            double env = Math.exp(-t * 26);
            s[i] += Math.sin(2 * Math.PI * freq * t) * env;
        }
        // Rustle tick: brief bright noise burst starting at 60 ms.
        Random rnd = new Random(11);
        int start = ms(60);
        for (int i = start; i < n; i++) {
            double t = (double) (i - start) / RATE;
            s[i] += (rnd.nextDouble() * 2 - 1) * Math.exp(-t * 45) * 0.35;
        }
        return toSamples(s, n);
    }

    /** Noise splash + two descending droplet blips. ~450 ms. */
    private static ShortBuffer water() {
        int n = ms(450);
        double[] s = new double[n];
        // Splash: low-passed noise, quick attack then decay.
        Random rnd = new Random(3);
        double lp = 0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / RATE;
            lp += 0.25 * (rnd.nextDouble() * 2 - 1 - lp);
            double env = Math.min(1.0, t / 0.01) * Math.exp(-t * 9);
            s[i] += lp * env * 0.9;
        }
        // Droplet blips at 120 ms and 260 ms: sine with pitch dropping ~40%.
        droplet(s, ms(120), 880, 70);
        droplet(s, ms(260), 620, 70);
        return toSamples(s, n);
    }

    private static void droplet(double[] s, int start, double freqHz, int lenMs) {
        int end = Math.min(s.length, start + ms(lenMs));
        for (int i = start; i < end; i++) {
            double t = (double) (i - start) / RATE;
            double freq = freqHz * (1 - 0.4 * Math.min(1.0, t / (lenMs / 1000.0)));
            double env = Math.exp(-t * 30);
            s[i] += Math.sin(2 * Math.PI * freq * t) * env * 0.7;
        }
    }

    /** Bright coin chime: 3-note ascending arpeggio (C6-E6-G6). ~380 ms. */
    private static ShortBuffer harvest() {
        double[] notes = {1046.5, 1318.5, 1568.0};
        int noteMs = 110;
        int n = ms(noteMs * notes.length + 60);
        double[] s = new double[n];
        for (int k = 0; k < notes.length; k++) {
            coinNote(s, ms(noteMs * k), notes[k], noteMs);
        }
        return toSamples(s, n);
    }

    private static void coinNote(double[] s, int start, double freqHz, int lenMs) {
        int end = Math.min(s.length, start + ms(lenMs));
        for (int i = start; i < end; i++) {
            double t = (double) (i - start) / RATE;
            // Fundamental + quiet octave harmonic for a metallic chime.
            double env = Math.exp(-t * 16);
            s[i] += (Math.sin(2 * Math.PI * freqHz * t)
                    + 0.3 * Math.sin(2 * Math.PI * freqHz * 2 * t)) * env * 0.55;
        }
    }

    /** Dull short buzz for failed actions: ~110 Hz square-ish, 180 ms. */
    private static ShortBuffer denied() {
        int n = ms(180);
        double[] s = new double[n];
        for (int i = 0; i < n; i++) {
            double t = (double) i / RATE;
            double phase = 2 * Math.PI * 110 * t;
            // Square-ish via odd harmonics, kept dull by rolling off amplitude.
            double v = Math.sin(phase) + Math.sin(3 * phase) / 3.0;
            double env = Math.min(1.0, t / 0.005) * Math.exp(-t * 8);
            s[i] += v * env * 0.5;
        }
        return toSamples(s, n);
    }

    /** Very short tick for hotbar/selection clicks: bright blip + tiny noise. ~45 ms. */
    private static ShortBuffer uiClick() {
        int n = ms(45);
        double[] s = new double[n];
        Random rnd = new Random(5);
        for (int i = 0; i < n; i++) {
            double t = (double) i / RATE;
            double env = Math.exp(-t * 90);
            s[i] += Math.sin(2 * Math.PI * 1800 * t) * env * 0.6;
            s[i] += (rnd.nextDouble() * 2 - 1) * env * 0.25;
        }
        return toSamples(s, n);
    }

    /** Bright two-note "ka-ching" for market sales: G6 -> C7, distinct from the harvest arpeggio. ~320 ms. */
    private static ShortBuffer sell() {
        int noteMs = 90;
        int n = ms(noteMs + 190);
        double[] s = new double[n];
        coinNote(s, 0, 1568.0, noteMs + 40);
        coinNote(s, ms(noteMs), 2093.0, 150);
        return toSamples(s, n);
    }

    /**
     * Fertilizer sprinkle: a soft earthy thump under two short filtered-noise shakers — reads as
     * "tossing granules on soil", distinct from water's droplets and plant's rustle. ~340 ms.
     */
    private static ShortBuffer fertilize() {
        int n = ms(340);
        double[] s = new double[n];
        Random rnd = new Random(11);
        // Thump: 150 -> 70 Hz sweep with a fast decay (soil being enriched).
        for (int i = 0; i < n; i++) {
            double t = (double) i / RATE;
            double freq = 150 - 80 * Math.min(1.0, t / 0.12);
            s[i] += Math.sin(2 * Math.PI * freq * t) * Math.exp(-t * 16) * 0.45;
        }
        // Two granule shakers: low-passed noise bursts with quick attacks (a "chk-chk" sprinkle).
        shake(s, rnd, ms(50), 0.8);
        shake(s, rnd, ms(170), 0.6);
        return toSamples(s, n);
    }

    private static void shake(double[] s, Random rnd, int start, double gain) {
        int end = Math.min(s.length, start + ms(90));
        double lp = 0;
        for (int i = start; i < end; i++) {
            double t = (double) (i - start) / RATE;
            lp += 0.4 * (rnd.nextDouble() * 2 - 1 - lp); // mild low-pass: granules, not hiss
            double env = Math.min(1.0, t / 0.006) * Math.exp(-t * 26);
            s[i] += lp * env * gain;
        }
    }

    /** Short 4-note fanfare: C5-E5-G5-C6. ~620 ms. */
    private static ShortBuffer levelUp() {
        double[] notes = {523.25, 659.25, 783.99, 1046.5};
        int noteMs = 130;
        int n = ms(noteMs * notes.length + 120);
        double[] s = new double[n];
        for (int k = 0; k < notes.length; k++) {
            fanfareNote(s, ms(noteMs * k), notes[k], noteMs, k == notes.length - 1 ? 2.2 : 1.0);
        }
        return toSamples(s, n);
    }

    private static void fanfareNote(double[] s, int start, double freqHz, int lenMs, double sustain) {
        int end = Math.min(s.length, start + ms((int) (lenMs * sustain)));
        for (int i = start; i < end; i++) {
            double t = (double) (i - start) / RATE;
            // Attack-sustain-decay envelope so notes ring rather than click.
            double env = Math.min(1.0, t / 0.008) * Math.exp(-t * (sustain > 1 ? 4 : 12));
            s[i] += (Math.sin(2 * Math.PI * freqHz * t)
                    + 0.35 * Math.sin(2 * Math.PI * freqHz * 2 * t)) * env * 0.5;
        }
    }

    // ---- helpers (package-private: AmbientSynth reuses them) ----

    static int ms(int millis) {
        return RATE * millis / 1000;
    }

    /** Normalize to PEAK and convert to a mono-16 ShortBuffer (heap-backed; see synthesize()). */
    static ShortBuffer toSamples(double[] s, int n) {
        double max = 0;
        for (double v : s) max = Math.max(max, Math.abs(v));
        double scale = max > 0 ? PEAK / max : 0;
        ShortBuffer buf = ShortBuffer.wrap(new short[n]);
        for (int i = 0; i < n; i++) {
            buf.put(i, (short) Math.round(s[i] * scale));
        }
        return buf;
    }
}
