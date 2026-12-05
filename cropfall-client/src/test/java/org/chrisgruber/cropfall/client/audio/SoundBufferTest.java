package org.chrisgruber.cropfall.client.audio;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.ShortBuffer;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

/**
 * Headless regression tests for the SFX buffer pipeline (no OpenAL device required).
 * <p>
 * Guards the startup-crash fix: buffers uploaded via {@code AL10.alBufferData} must be DIRECT
 * with correct position/limit. Heap-backed ShortBuffers resolve to invalid native pointers, so
 * OpenAL crashes the JVM in memmove when given one.
 */
class SoundBufferTest {
    @Test
    void synthesizedSamplesAreWellFormed() {
        for (SoundManager.SoundId id : SoundManager.SoundId.values()) {
            ShortBuffer s = SoundSynth.synthesize(id);
            assertNotNull(s, () -> id + " produced no buffer");
            assertEquals(0, s.position(), () -> id + " must start at position 0");
            assertTrue(s.remaining() > 0, () -> id + " has no samples");
        }
    }

    @Test
    void uploadCopyIsDirectWithExactCapacityAndLimit() {
        for (SoundManager.SoundId id : SoundManager.SoundId.values()) {
            ShortBuffer s = SoundSynth.synthesize(id);
            int n = s.remaining();
            ShortBuffer direct = SoundManager.toDirect(s);
            try {
                assertTrue(direct.isDirect(), () -> id + " upload buffer must be direct");
                assertEquals(0, direct.position(), () -> id + " upload buffer position must be 0");
                assertEquals(n, direct.limit(), () -> id + " limit must equal sample count");
                assertEquals(n, direct.remaining(), () -> id + " remaining must equal sample count");
                s.rewind(); // compare contents against the pristine synthesis output
                for (int i = 0; i < n; i++) {
                    final int idx = i;
                    assertEquals(s.get(idx), direct.get(idx), () -> id + " sample mismatch at " + idx);
                }
            } finally {
                MemoryUtil.memFree(direct);
            }
        }
    }
}
