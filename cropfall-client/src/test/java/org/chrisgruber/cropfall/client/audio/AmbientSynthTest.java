package org.chrisgruber.cropfall.client.audio;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.ShortBuffer;
import org.junit.jupiter.api.Test;

class AmbientSynthTest {

    @Test
    void windLoopHasExpectedLengthAndIsDeterministic() {
        ShortBuffer a = AmbientSynth.windLoop(101);
        ShortBuffer b = AmbientSynth.windLoop(101);
        assertEquals(SoundSynth.ms(AmbientSynth.WIND_LOOP_MS), a.remaining());
        assertEquals(a.remaining(), b.remaining());
        for (int i = 0; i < a.remaining(); i++) {
            assertEquals(a.get(i), b.get(i), "wind loop must be deterministic per seed at " + i);
        }
    }

    @Test
    void windLoopSeamIsCrossfaded() {
        // The tail is blended into the head, so the sample just before the loop point should
        // nearly equal its crossfade target (the head sample it was mixed toward): no seam click.
        ShortBuffer w = AmbientSynth.windLoop(101);
        int n = w.remaining();
        int fade = SoundSynth.ms(AmbientSynth.WIND_FADE_MS);
        short[] samples = new short[n];
        for (int i = 0; i < n; i++) {
            samples[i] = w.get(i);
        }
        // Peak for scale.
        int peak = 0;
        for (short s : samples) peak = Math.max(peak, Math.abs(s));
        assertTrue(peak > 100, "wind loop should have audible energy");

        // Continuity across the seam: |s[n-1] -> s[0]| must be small relative to the peak.
        double seamStep = Math.abs((double) samples[n - 1] - samples[0]);
        assertTrue(seamStep < peak * 0.25, "loop seam step too large: " + seamStep + " vs peak " + peak);

        // And the crossfade target itself: last sample ≈ the head sample it blends toward.
        double blendErr = Math.abs((double) samples[n - 1] - samples[fade - 1]);
        assertTrue(blendErr < peak * 0.25, "tail not blended into head: err=" + blendErr);
    }

    @Test
    void oneShotsHaveLengthFiniteSamplesAndEnergy() {
        ShortBuffer bird = AmbientSynth.birdChirp(200);
        assertEquals(SoundSynth.ms(350), bird.remaining());
        ShortBuffer cricket = AmbientSynth.cricketPulse(300);
        assertEquals(SoundSynth.ms(300), cricket.remaining());

        for (ShortBuffer buf : new ShortBuffer[]{bird, cricket}) {
            double energy = 0;
            int peak = 0;
            for (int i = 0; i < buf.remaining(); i++) {
                short s = buf.get(i);
                assertTrue(s != Short.MIN_VALUE, "no clipped samples");
                energy += (double) s * s;
                peak = Math.max(peak, Math.abs(s));
            }
            assertTrue(peak > 500, "one-shot should be audible, peak=" + peak);
            assertTrue(energy > 0);
        }

        // Different seeds -> different chirps (variety), same seed -> identical.
        ShortBuffer bird2 = AmbientSynth.birdChirp(217);
        boolean differs = false;
        for (int i = 0; i < Math.min(bird.remaining(), bird2.remaining()); i++) {
            if (bird.get(i) != bird2.get(i)) {
                differs = true;
                break;
            }
        }
        assertTrue(differs, "different seeds should produce different chirps");
    }

    @Test
    void pluckDecaysAndIsDeterministic() {
        ShortBuffer p = AmbientSynth.pluck(220.0, 950, 400);
        assertEquals(SoundSynth.ms(950), p.remaining());

        int quarter = p.remaining() / 4;
        double earlyEnergy = 0;
        double lateEnergy = 0;
        for (int i = 0; i < quarter; i++) {
            earlyEnergy += Math.pow(p.get(i), 2);
        }
        for (int i = p.remaining() - quarter; i < p.remaining(); i++) {
            lateEnergy += Math.pow(p.get(i), 2);
        }
        assertTrue(earlyEnergy > lateEnergy * 4, "Karplus-Strong pluck must decay: early="
                + earlyEnergy + " late=" + lateEnergy);

        ShortBuffer q = AmbientSynth.pluck(220.0, 950, 400);
        for (int i = 0; i < p.remaining(); i++) {
            assertEquals(p.get(i), q.get(i), "pluck must be deterministic per seed at " + i);
        }
    }

    @Test
    void pluckPitchTracksFrequency() {
        // Karplus-Strong rings at its delay-line period: the autocorrelation peak of an octave-up
        // pluck sits at half the lag of the root's. (Zero-crossing rate is useless here — the
        // noise excitation is broadband and dominates it.)
        double lowHz = dominantHz(AmbientSynth.pluck(220.0, 400, 1));
        double highHz = dominantHz(AmbientSynth.pluck(440.0, 400, 1));
        assertTrue(lowHz > 150 && lowHz < 300, "root pluck should ring near 220 Hz, got " + lowHz);
        assertTrue(highHz > 350 && highHz < 600, "octave pluck should ring near 440 Hz, got " + highHz);
    }

    /** Dominant frequency via the strongest autocorrelation lag in [20, 400] samples. */
    private static double dominantHz(ShortBuffer buf) {
        int n = Math.min(buf.remaining(), SoundSynth.ms(300)); // skip the excitation transient tail
        short[] s = new short[n];
        for (int i = 0; i < n; i++) {
            s[i] = buf.get(i);
        }
        double bestCorr = -1;
        int bestLag = 0;
        for (int lag = 20; lag <= Math.min(400, n / 2); lag++) {
            double corr = 0;
            for (int i = 0; i + lag < n; i++) {
                corr += (double) s[i] * s[i + lag];
            }
            if (corr > bestCorr) {
                bestCorr = corr;
                bestLag = lag;
            }
        }
        assertTrue(bestLag > 0, "no autocorrelation peak found");
        return SoundSynth.RATE / (double) bestLag;
    }
}
