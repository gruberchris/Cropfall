package org.chrisgruber.cropfall.client.audio;

import java.nio.ShortBuffer;
import java.util.Random;

/**
 * Pure-Java synthesis for the B4 ambience layer: a seamless wind loop, bird chirps, cricket
 * trills and Karplus-Strong plucked notes. Same contract as {@link SoundSynth} — heap-backed
 * mono-16 buffers at {@link SoundSynth#RATE}, never passed to LWJGL native calls directly.
 * <p>
 * Everything is deterministic per seed so tests can pin exact samples, and every generator is a
 * pure function of its parameters (no shared state).
 */
final class AmbientSynth {

    private AmbientSynth() {
    }

    /** Wind loop length in millis; the tail crossfades into the head for seamless looping. */
    static final int WIND_LOOP_MS = 6000;
    /** Crossfade window at the loop seam (tail overlaps head). */
    static final int WIND_FADE_MS = 800;

    /**
     * Seamless wind bed: low-passed noise with a slow gust envelope. The last {@link #WIND_FADE_MS}
     * are crossfaded against the first samples so an OpenAL looping source has no seam click —
     * the loop point is amplitude- and spectrum-matched by construction.
     */
    static ShortBuffer windLoop(long seed) {
        int n = SoundSynth.ms(WIND_LOOP_MS);
        int fade = SoundSynth.ms(WIND_FADE_MS);
        double[] s = new double[n];
        Random rnd = new Random(seed);
        // Two one-pole lowpass stages for a soft "distant wind" hiss; gusts via slow sine LFOs.
        double lp1 = 0;
        double lp2 = 0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / SoundSynth.RATE;
            lp1 += 0.045 * (rnd.nextDouble() * 2 - 1 - lp1);
            lp2 += 0.06 * (lp1 - lp2);
            double gust = 0.55 + 0.30 * Math.sin(2 * Math.PI * t / 4.7)
                    + 0.15 * Math.sin(2 * Math.PI * t / 1.9 + 1.3);
            s[i] += lp2 * gust;
        }
        // Crossfade the tail into the head: sample i in [n-fade, n) blends toward s[i-(n-fade)].
        for (int i = n - fade; i < n; i++) {
            double k = (double) (i - (n - fade)) / fade; // 0..1 across the fade
            double head = s[i - (n - fade)];
            s[i] = s[i] * (1.0 - k) + head * k;
        }
        return SoundSynth.toSamples(s, n);
    }

    /** Bird chirp: 2-4 short FM sweeps with random-ish pitch centers. ~350 ms. */
    static ShortBuffer birdChirp(long seed) {
        Random rnd = new Random(seed);
        int n = SoundSynth.ms(350);
        double[] s = new double[n];
        int chirps = 2 + rnd.nextInt(3);
        double cursor = 0.01; // seconds; tiny lead-in so the first sweep has an attack
        for (int c = 0; c < chirps && cursor < 0.30; c++) {
            double len = 0.045 + rnd.nextDouble() * 0.05;
            double f0 = 2100 + rnd.nextDouble() * 1600; // 2.1-3.7 kHz bird range
            double sweep = (rnd.nextBoolean() ? 1 : -1) * (400 + rnd.nextDouble() * 900);
            int start = (int) (cursor * SoundSynth.RATE);
            int end = Math.min(n, start + (int) (len * SoundSynth.RATE));
            for (int i = start; i < end; i++) {
                double t = (double) (i - start) / SoundSynth.RATE;
                double k = t / len;
                // FM-ish: carrier with a decaying vibrato term + Hann-shaped amplitude.
                double freq = f0 + sweep * k + 260 * Math.sin(2 * Math.PI * 55 * t);
                double env = Math.sin(Math.PI * k);
                s[i] += Math.sin(2 * Math.PI * freq * t) * env * 0.8;
            }
            cursor += len + 0.02 + rnd.nextDouble() * 0.05;
        }
        return SoundSynth.toSamples(s, n);
    }

    /** Cricket pulse: amplitude-gated high tone in a fast trill. ~300 ms. */
    static ShortBuffer cricketPulse(long seed) {
        Random rnd = new Random(seed);
        int n = SoundSynth.ms(300);
        double[] s = new double[n];
        double freq = 4100 + rnd.nextDouble() * 700; // 4.1-4.8 kHz cricket band
        double trillHz = 22 + rnd.nextDouble() * 8;   // 22-30 pulses/s
        for (int i = 0; i < n; i++) {
            double t = (double) i / SoundSynth.RATE;
            // Gate: sharp on/off square-ish trill with a soft overall envelope.
            double gate = Math.max(0, Math.sin(2 * Math.PI * trillHz * t));
            gate *= gate;
            double env = Math.min(1.0, t / 0.01) * Math.exp(-t * 5);
            s[i] += Math.sin(2 * Math.PI * freq * t) * gate * env * 0.7;
        }
        return SoundSynth.toSamples(s, n);
    }

    /**
     * One plucked music note via Karplus-Strong: a burst of noise into a averaged-delay feedback
     * loop with damping — the classic string synthesis that reads as a gentle harp/guitar pluck.
     */
    static ShortBuffer pluck(double freqHz, int lenMs, long seed) {
        int n = SoundSynth.ms(lenMs);
        double[] s = new double[n];
        int period = Math.max(2, (int) (SoundSynth.RATE / freqHz));
        double[] delayLine = new double[period];
        Random rnd = new Random(seed);
        for (int i = 0; i < period; i++) {
            delayLine[i] = rnd.nextDouble() * 2 - 1; // excitation burst
        }
        double damp = 0.996; // longer ring for slower/lower notes would need per-freq tuning
        int idx = 0;
        for (int i = 0; i < n; i++) {
            double cur = delayLine[idx];
            double next = delayLine[(idx + 1) % period];
            delayLine[idx] = damp * 0.5 * (cur + next); // averaging lowpass = string damping
            idx = (idx + 1) % period;
            // Soft attack so the excitation burst does not click.
            double attack = Math.min(1.0, i / (SoundSynth.RATE * 0.004));
            s[i] += cur * attack;
        }
        return SoundSynth.toSamples(s, n);
    }
}
