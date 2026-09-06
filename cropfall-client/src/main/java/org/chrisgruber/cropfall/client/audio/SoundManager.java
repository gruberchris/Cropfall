package org.chrisgruber.cropfall.client.audio;

import java.nio.ShortBuffer;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC;
import org.lwjgl.openal.ALC10;
import org.lwjgl.system.MemoryStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Procedural click/chime via OpenAL with silent fallback.
 * A missing audio device must never prevent the game from starting (Equilinox lesson).
 */
public final class SoundManager {
    private static final Logger log = LoggerFactory.getLogger(SoundManager.class);

    private long device = 0;
    private long context = 0;
    private int buffer;
    private int source;
    private boolean silent = true;

    public void init() {
        try {
            device = ALC10.alcOpenDevice((String) null);
            if (device == 0) {
                log.warn("no audio device; running silent");
                return;
            }
            context = ALC10.alcCreateContext(device, (int[]) null);
            if (context == 0) {
                closeQuietly();
                log.warn("audio context failed; running silent");
                return;
            }
            ALC10.alcMakeContextCurrent(context);
            AL.createCapabilities(ALC.createCapabilities(device));
            try (MemoryStack stack = MemoryStack.stackPush()) {
                ShortBuffer tone = makeTone(stack, 660, 90);
                buffer = AL10.alGenBuffers();
                AL10.alBufferData(buffer, AL10.AL_FORMAT_MONO16, tone, 22050);
                source = AL10.alGenSources();
            }
            silent = false;
            log.info("audio ready");
        } catch (Throwable t) {
            log.warn("audio init failed; running silent", t);
            closeQuietly();
        }
    }

    private static ShortBuffer makeTone(MemoryStack stack, int freqHz, int ms) {
        int rate = 22050;
        int n = rate * ms / 1000;
        ShortBuffer buf = stack.mallocShort(n);
        for (int i = 0; i < n; i++) {
            double env = 1.0 - (double) i / n;
            buf.put(i, (short) (Math.sin(2 * Math.PI * freqHz * i / rate) * 12000 * env));
        }
        return buf;
    }

    /** freqHz varies by action; no-op when silent. */
    public void play(int freqHz) {
        if (silent) return;
        try {
            AL10.alSourcef(source, AL10.AL_PITCH, freqHz / 660f);
            AL10.alSourcePlay(source);
        } catch (Throwable t) {
            log.warn("audio play failed; muting", t);
            silent = true;
        }
    }

    public void cleanup() {
        try {
            if (!silent) {
                AL10.alDeleteSources(source);
                AL10.alDeleteBuffers(buffer);
            }
        } catch (Throwable ignored) {
        }
        closeQuietly();
    }

    private void closeQuietly() {
        try {
            if (context != 0) {
                ALC10.alcMakeContextCurrent(0);
                ALC10.alcDestroyContext(context);
                context = 0;
            }
            if (device != 0) {
                ALC10.alcCloseDevice(device);
                device = 0;
            }
        } catch (Throwable ignored) {
        }
        silent = true;
    }
}
