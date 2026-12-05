package org.chrisgruber.cropfall.client.audio;

import java.nio.ShortBuffer;
import java.util.EnumMap;
import java.util.Map;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC;
import org.lwjgl.openal.ALC10;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Small procedural SFX mixer over OpenAL with silent fallback.
 * <p>
 * All sounds are synthesized at startup into cached buffers (zero asset files) and played
 * through a pool of sources so several sounds can overlap (e.g. harvest-all cascades).
 * A missing/broken audio device must NEVER prevent the game from starting: every failure
 * path logs a warning and degrades to silent no-ops (Equilinox lesson). {@link #cleanup()}
 * is safe to call at any time, including twice or when init failed.
 */
public final class SoundManager {
    private static final Logger log = LoggerFactory.getLogger(SoundManager.class);

    /** Distinct game actions with their own synthesized sound. */
    public enum SoundId { PLOW, PLANT, WATER, HARVEST, DENIED, UI_CLICK, LEVEL_UP, SELL }

    /** Number of OpenAL sources available for concurrent playback. */
    private static final int SOURCE_POOL_SIZE = 8;

    private long device = 0;
    private long context = 0;
    private final Map<SoundId, Integer> buffers = new EnumMap<>(SoundId.class);
    private final int[] sources = new int[SOURCE_POOL_SIZE];
    private int nextSource = 0;
    private float masterVolume = 1.0f;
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
            for (SoundId id : SoundId.values()) {
                ShortBuffer samples = SoundSynth.synthesize(id);
                int buffer = AL10.alGenBuffers();
                ShortBuffer direct = toDirect(samples);
                try {
                    AL10.alBufferData(buffer, AL10.AL_FORMAT_MONO16, direct, SoundSynth.RATE);
                } finally {
                    MemoryUtil.memFree(direct);
                }
                buffers.put(id, buffer);
            }
            for (int i = 0; i < sources.length; i++) {
                int source = AL10.alGenSources();
                AL10.alSourcef(source, AL10.AL_GAIN, masterVolume);
                sources[i] = source;
            }
            silent = false;
            log.info("audio ready: {} sounds, {} pooled sources", buffers.size(), sources.length);
        } catch (Throwable t) {
            log.warn("audio init failed; running silent", t);
            closeQuietly();
        }
    }

    /**
     * Copy synthesized samples into a DIRECT ShortBuffer suitable for {@link AL10#alBufferData}.
     * <p>
     * LWJGL native calls dereference the buffer's memory address; a heap-backed ShortBuffer
     * (what {@link SoundSynth} returns) resolves to an invalid pointer, and OpenAL then crashes
     * the JVM in memmove. The copy lives in native memory and must stay alive for the duration
     * of the upload: the caller owns the result and MUST free it with {@link MemoryUtil#memFree}.
     */
    static ShortBuffer toDirect(ShortBuffer samples) {
        ShortBuffer direct = MemoryUtil.memAllocShort(samples.remaining());
        try {
            direct.put(samples).flip(); // position=0, limit=n so remaining() is the sample count
        } catch (RuntimeException e) {
            MemoryUtil.memFree(direct);
            throw e;
        }
        return direct;
    }

    /** Master volume hook (0..1). Applied to newly played sources; safe while silent. */
    public void setMasterVolume(float volume) {
        masterVolume = Math.max(0f, Math.min(1f, volume));
        if (silent) return;
        try {
            for (int source : sources) {
                AL10.alSourcef(source, AL10.AL_GAIN, masterVolume);
            }
        } catch (Throwable t) {
            log.warn("audio volume update failed", t);
        }
    }

    /** Play a synthesized sound on a free pooled source; no-op when silent. */
    public void play(SoundId id) {
        if (silent || id == null) return;
        Integer buffer = buffers.get(id);
        if (buffer == null) return;
        try {
            int source = acquireSource();
            AL10.alSourceStop(source);
            AL10.alSourcei(source, AL10.AL_BUFFER, buffer);
            AL10.alSourcef(source, AL10.AL_PITCH, 1.0f);
            AL10.alSourcef(source, AL10.AL_GAIN, masterVolume);
            AL10.alSourcePlay(source);
        } catch (Throwable t) {
            log.warn("audio play failed; muting", t);
            silent = true;
        }
    }

    /** Prefer an idle source so overlapping sounds do not cut each other off. */
    private int acquireSource() {
        for (int i = 0; i < sources.length; i++) {
            int candidate = sources[(nextSource + i) % sources.length];
            if (AL10.alGetSourcei(candidate, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) {
                nextSource = (nextSource + i + 1) % sources.length;
                return candidate;
            }
        }
        // All busy: steal the round-robin source (oldest-ish) rather than drop the sound.
        int stolen = sources[nextSource];
        nextSource = (nextSource + 1) % sources.length;
        return stolen;
    }

    public void cleanup() {
        try {
            if (!silent) {
                for (int source : sources) {
                    AL10.alDeleteSources(source);
                }
                for (Integer buffer : buffers.values()) {
                    AL10.alDeleteBuffers(buffer);
                }
            }
        } catch (Throwable ignored) {
        }
        buffers.clear();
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
