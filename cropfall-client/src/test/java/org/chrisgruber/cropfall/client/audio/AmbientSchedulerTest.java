package org.chrisgruber.cropfall.client.audio;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Random;
import org.junit.jupiter.api.Test;

class AmbientSchedulerTest {

    @Test
    void isNightMatchesRendererDayBoundaries() {
        assertTrue(AmbientScheduler.isNight(0.0f));   // midnight
        assertTrue(AmbientScheduler.isNight(0.2499f));
        assertFalse(AmbientScheduler.isNight(0.25f)); // sunrise: day begins
        assertFalse(AmbientScheduler.isNight(0.5f));  // noon
        assertFalse(AmbientScheduler.isNight(0.7499f));
        assertTrue(AmbientScheduler.isNight(0.75f));  // sunset: night begins
    }

    @Test
    void birdAndCricketWeightsCrossfadeWithTimeOfDay() {
        // Birds peak at midday, silent at night.
        assertEquals(1.0f, AmbientScheduler.birdWeight(0.5f), 1e-6f);
        assertEquals(0.0f, AmbientScheduler.birdWeight(0.0f), 1e-6f);
        assertEquals(0.0f, AmbientScheduler.birdWeight(0.9f), 1e-6f);

        // Crickets peak deep at night, silent at midday.
        assertTrue(AmbientScheduler.cricketWeight(0.0f) > 0.95f);
        assertEquals(0.0f, AmbientScheduler.cricketWeight(0.5f), 1e-6f);

        // Both stay in [0,1] across the whole cycle.
        for (float t = 0.0f; t < 1.0f; t += 0.01f) {
            float b = AmbientScheduler.birdWeight(t);
            float c = AmbientScheduler.cricketWeight(t);
            assertTrue(b >= 0.0f && b <= 1.0f, "bird weight out of range at t=" + t);
            assertTrue(c >= 0.0f && c <= 1.0f, "cricket weight out of range at t=" + t);
        }

        // Dawn/dusk overlap: during the transition bands both can be partially active.
        float dawnBird = AmbientScheduler.birdWeight(0.27f);
        float dawnCricket = AmbientScheduler.cricketWeight(0.27f);
        assertTrue(dawnBird > 0.0f && dawnCricket > 0.0f, "dawn should crossfade, not switch");
    }

    @Test
    void duckGainHoldsThenRecovers() {
        assertEquals(AmbientScheduler.DUCK_GAIN, AmbientScheduler.duckGain(0), 1e-6f);
        assertEquals(AmbientScheduler.DUCK_GAIN, AmbientScheduler.duckGain(-500), 1e-6f);
        assertEquals(AmbientScheduler.DUCK_GAIN, AmbientScheduler.duckGain(AmbientScheduler.DUCK_HOLD_MS), 1e-6f);
        assertEquals(1.0f, AmbientScheduler.duckGain(AmbientScheduler.DUCK_RECOVER_MS), 1e-6f);
        assertEquals(1.0f, AmbientScheduler.duckGain(AmbientScheduler.DUCK_RECOVER_MS + 99_999), 1e-6f);

        // Monotonic recovery between hold and full.
        float prev = 0;
        for (long ms = AmbientScheduler.DUCK_HOLD_MS; ms <= AmbientScheduler.DUCK_RECOVER_MS; ms += 25) {
            float g = AmbientScheduler.duckGain(ms);
            assertTrue(g >= prev - 1e-6f, "duck recovery must be monotonic at " + ms);
            assertTrue(g >= AmbientScheduler.DUCK_GAIN && g <= 1.0f);
            prev = g;
        }
    }

    @Test
    void noteHzWrapsOctavesAndScales() {
        // Root: degree 0 is the root itself in both scales.
        assertEquals(AmbientScheduler.ROOT_HZ, AmbientScheduler.noteHz(false, 0), 1e-9);
        assertEquals(AmbientScheduler.ROOT_HZ, AmbientScheduler.noteHz(true, 0), 1e-9);

        // One full scale length up = one octave (degree 5 in a 5-note scale).
        assertEquals(AmbientScheduler.ROOT_HZ * 2, AmbientScheduler.noteHz(false, 5), 1e-6);
        assertEquals(AmbientScheduler.ROOT_HZ * 2, AmbientScheduler.noteHz(true, 5), 1e-6);

        // Negative degrees wrap downward without NaN.
        double low = AmbientScheduler.noteHz(false, -1);
        assertTrue(low > 0 && low < AmbientScheduler.ROOT_HZ, "degree -1 should be below the root");

        // Day and night scales differ (major vs minor pentatonic thirds).
        assertNotEquals(AmbientScheduler.noteHz(false, 1), AmbientScheduler.noteHz(true, 1));
    }

    @Test
    void nextNoteIsSeededDeterministicAndInBands() {
        Random a = new Random(42);
        Random b = new Random(42);
        int degreeA = 0;
        int degreeB = 0;
        for (int i = 0; i < 200; i++) {
            boolean night = i % 2 == 1;
            AmbientScheduler.Note na = AmbientScheduler.nextNote(a, night, degreeA);
            AmbientScheduler.Note nb = AmbientScheduler.nextNote(b, night, degreeB);
            assertEquals(na, nb, "seeded scheduling must be deterministic");
            degreeA = na.degree();
            degreeB = nb.degree();

            // Degree random-walks by at most one step and stays clamped.
            assertTrue(degreeA >= -2 && degreeA <= 9, "degree out of clamp: " + degreeA);
            // Delay bands: day 1.8-6.0 s, night 2.6-8.0 s.
            if (night) {
                assertTrue(na.delayMs() >= 2600 && na.delayMs() < 8000, "night delay out of band: " + na.delayMs());
            } else {
                assertTrue(na.delayMs() >= 1800 && na.delayMs() < 6000, "day delay out of band: " + na.delayMs());
            }
        }
    }

    @Test
    void nextNoteWalksStaysLocal() {
        // Repeated notes dominate (60%): most steps keep the degree unchanged.
        Random rnd = new Random(7);
        int degree = 3;
        int repeats = 0;
        int moves = 0;
        for (int i = 0; i < 500; i++) {
            int next = AmbientScheduler.nextNote(rnd, false, degree).degree();
            if (next == degree) repeats++;
            else {
                moves++;
                assertEquals(1, Math.abs(next - degree), "walk must step by at most one");
            }
            degree = next;
        }
        assertTrue(repeats > moves, "repeat should be the most common move");
    }
}
