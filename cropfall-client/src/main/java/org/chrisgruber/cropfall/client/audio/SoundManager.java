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
 * <p>
 * B4 adds an ambience layer on top: a seamless looping wind bed plus scheduled bird chirps,
 * cricket trills and pentatonic plucked notes (day major / night minor), crossfaded by the
 * in-game time of day via {@link AmbientScheduler}. The game loop calls
 * {@link #updateAmbience(long)} once per frame; level-up fanfares duck the bed briefly.
 */
public final class SoundManager {
    private static final Logger log = LoggerFactory.getLogger(SoundManager.class);

    /** Distinct game actions with their own synthesized sound. */
    public enum SoundId { PLOW, PLANT, WATER, HARVEST, DENIED, UI_CLICK, LEVEL_UP, SELL, FERTILIZE }

    /** Number of OpenAL sources available for concurrent playback. */
    private static final int SOURCE_POOL_SIZE = 8;

    // ---- B4 ambience gains (folded with master volume + duck per play) ----
    static final float WIND_GAIN = 0.10f;
    static final float BIRD_GAIN = 0.22f;
    static final float CRICKET_GAIN = 0.16f;
    static final float MUSIC_GAIN = 0.30f;

    private long device = 0;
    private long context = 0;
    private final Map<SoundId, Integer> buffers = new EnumMap<>(SoundId.class);
    private final int[] sources = new int[SOURCE_POOL_SIZE];
    private int nextSource = 0;
    private float masterVolume = 1.0f;
    private boolean silent = true;

    // ---- B4 ambience state (all render-thread; updateAmbience is the only mutator) ----
    private int windBuffer = 0;
    private final int[] birdBuffers = new int[3];
    private final int[] cricketBuffers = new int[2];
    private final int[] dayPlucks = new int[AmbientScheduler.DAY_DEGREES.length];
    private final int[] nightPlucks = new int[AmbientScheduler.NIGHT_DEGREES.length];
    private int windSource = 0; // dedicated looping source (0 = not created)
    private boolean musicOn = true;
    private boolean ambientOk = true; // cleared if the ambience path ever throws
    /** Set by play(LEVEL_UP); stamped with a time in updateAmbience to start the duck. */
    private boolean pendingDuck = false;
    private long duckStartMillis = Long.MIN_VALUE / 4;
    private final java.util.Random ambRnd = new java.util.Random(0xC0FFEEL);
    private int musicDegree = 0;
    private long nextMusicAtMillis = -1; // -1 = (re)schedule on the next update
    private long nextBirdAtMillis = -1;
    private long nextCricketAtMillis = -1;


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
                buffers.put(id, uploadSamples(SoundSynth.synthesize(id)));
            }
            synthesizeAmbient();
            for (int i = 0; i < sources.length; i++) {
                int source = AL10.alGenSources();
                AL10.alSourcef(source, AL10.AL_GAIN, masterVolume);
                sources[i] = source;
            }
            // Dedicated looping wind bed: never stolen by the SFX pool, gain follows master+duck.
            windSource = AL10.alGenSources();
            AL10.alSourcei(windSource, AL10.AL_BUFFER, windBuffer);
            AL10.alSourcef(windSource, AL10.AL_LOOPING, AL10.AL_TRUE);
            AL10.alSourcef(windSource, AL10.AL_GAIN, WIND_GAIN * masterVolume);
            AL10.alSourcePlay(windSource);
            silent = false;
            log.info("audio ready: {} sounds, {} pooled sources, ambience (wind/birds/crickets/music{})",
                    buffers.size(), sources.length, musicOn ? "" : ", music off");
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
            if (windSource != 0) {
                // Duck is re-applied every frame by updateAmbience; this keeps mute instant.
                AL10.alSourcef(windSource, AL10.AL_GAIN, WIND_GAIN * masterVolume);
            }
        } catch (Throwable t) {
            log.warn("audio volume update failed", t);
        }
    }

    /** Play a synthesized sound on a free pooled source; no-op when silent. */
    public void play(SoundId id) {
        if (silent || id == null) return;
        // The level-up fanfare is long and celebratory: duck the ambience bed under it so the
        // payoff lands. Shorter SFX are transient enough not to need ducking.
        if (id == SoundId.LEVEL_UP) pendingDuck = true;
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

    /** Toggle the ambient music bed (M key). Safe while silent. */
    public void toggleMusic() {
        musicOn = !musicOn;
        nextMusicAtMillis = -1; // reschedule fresh when re-enabled
        log.info("ambient music {}", musicOn ? "on" : "off");
    }

    /** True when the music bed is enabled (HUD/debug readout). */
    public boolean isMusicOn() {
        return musicOn;
    }

    /**
     * Per-frame ambience update: crossfades bird/cricket activity with the in-game time of day,
     * schedules one-shot chirps/trills and plucked notes from seeded bands, and applies the duck
     * curve after fanfares. Call once per frame BEFORE render; never throws (ambience failures
     * degrade to silence without touching the SFX path).
     */
    public void updateAmbience(long nowMillis) {
        if (silent || !ambientOk) return;
        try {
            float t = (nowMillis % AmbientScheduler.DAY_CYCLE_MS) / (float) AmbientScheduler.DAY_CYCLE_MS;
            boolean night = AmbientScheduler.isNight(t);

            if (pendingDuck) {
                duckStartMillis = nowMillis;
                pendingDuck = false;
            }
            float duck = AmbientScheduler.duckGain(nowMillis - duckStartMillis);
            AL10.alSourcef(windSource, AL10.AL_GAIN, WIND_GAIN * masterVolume * duck);

            float birdW = AmbientScheduler.birdWeight(t);
            float cricketW = AmbientScheduler.cricketWeight(t);

            if (nextBirdAtMillis < 0) nextBirdAtMillis = nowMillis + 2500;
            if (nowMillis >= nextBirdAtMillis) {
                if (birdW > 0.15f) {
                    playAmbient(birdBuffers[ambRnd.nextInt(birdBuffers.length)],
                            BIRD_GAIN * birdW * duck, 0.92f + ambRnd.nextFloat() * 0.2f);
                }
                nextBirdAtMillis = nowMillis + 2500L + (long) (ambRnd.nextDouble() * 6500.0);
            }

            if (nextCricketAtMillis < 0) nextCricketAtMillis = nowMillis + 3500;
            if (nowMillis >= nextCricketAtMillis) {
                if (cricketW > 0.15f) {
                    playAmbient(cricketBuffers[ambRnd.nextInt(cricketBuffers.length)],
                            CRICKET_GAIN * cricketW * duck, 0.96f + ambRnd.nextFloat() * 0.08f);
                }
                nextCricketAtMillis = nowMillis + 3000L + (long) (ambRnd.nextDouble() * 6000.0);
            }

            if (musicOn) {
                if (nextMusicAtMillis < 0) nextMusicAtMillis = nowMillis + 1200;
                if (nowMillis >= nextMusicAtMillis) {
                    AmbientScheduler.Note note = AmbientScheduler.nextNote(ambRnd, night, musicDegree);
                    musicDegree = note.degree();
                    int[] bank = night ? nightPlucks : dayPlucks;
                    playAmbient(bank[Math.floorMod(note.degree(), bank.length)],
                            MUSIC_GAIN * duck, 1.0f);
                    nextMusicAtMillis = nowMillis + note.delayMs();
                }
            } else {
                nextMusicAtMillis = -1;
            }
        } catch (Throwable t2) {
            log.warn("ambience update failed; muting ambience only", t2);
            ambientOk = false;
        }
    }

    /** Synthesize the B4 buffer set: wind loop, chirp/trill variants, day/night pluck banks. */
    private void synthesizeAmbient() {
        windBuffer = uploadSamples(AmbientSynth.windLoop(101));
        for (int i = 0; i < birdBuffers.length; i++) {
            birdBuffers[i] = uploadSamples(AmbientSynth.birdChirp(200 + i * 17));
        }
        for (int i = 0; i < cricketBuffers.length; i++) {
            cricketBuffers[i] = uploadSamples(AmbientSynth.cricketPulse(300 + i * 29));
        }
        // Pluck banks: one buffer per scale degree, longer ring for the low root.
        for (int d = 0; d < dayPlucks.length; d++) {
            dayPlucks[d] = uploadSamples(AmbientSynth.pluck(
                    AmbientScheduler.noteHz(false, d), d == 0 ? 1400 : 950, 400 + d));
            nightPlucks[d] = uploadSamples(AmbientSynth.pluck(
                    AmbientScheduler.noteHz(true, d), d == 0 ? 1600 : 1100, 500 + d));
        }
    }

    /** Upload heap samples to a fresh OpenAL buffer (direct-memory copy; see {@link #toDirect}). */
    private int uploadSamples(ShortBuffer samples) {
        int buffer = AL10.alGenBuffers();
        ShortBuffer direct = toDirect(samples);
        try {
            AL10.alBufferData(buffer, AL10.AL_FORMAT_MONO16, direct, SoundSynth.RATE);
        } finally {
            MemoryUtil.memFree(direct);
        }
        return buffer;
    }

    /** One-shot ambience voice on the shared pool at an explicit gain/pitch. */
    private void playAmbient(int buffer, float gain, float pitch) {
        if (buffer == 0 || gain <= 0.001f) return;
        int source = acquireSource();
        AL10.alSourceStop(source);
        AL10.alSourcei(source, AL10.AL_BUFFER, buffer);
        AL10.alSourcef(source, AL10.AL_PITCH, pitch);
        AL10.alSourcef(source, AL10.AL_GAIN, gain * masterVolume);
        AL10.alSourcePlay(source);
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
                if (windSource != 0) {
                    AL10.alSourceStop(windSource);
                    AL10.alDeleteSources(windSource);
                    windSource = 0;
                }
                for (Integer buffer : buffers.values()) {
                    AL10.alDeleteBuffers(buffer);
                }
                if (windBuffer != 0) AL10.alDeleteBuffers(windBuffer);
                for (int b : birdBuffers) if (b != 0) AL10.alDeleteBuffers(b);
                for (int b : cricketBuffers) if (b != 0) AL10.alDeleteBuffers(b);
                for (int b : dayPlucks) if (b != 0) AL10.alDeleteBuffers(b);
                for (int b : nightPlucks) if (b != 0) AL10.alDeleteBuffers(b);
            }
        } catch (Throwable ignored) {
        }
        buffers.clear();
        windBuffer = 0;
        java.util.Arrays.fill(birdBuffers, 0);
        java.util.Arrays.fill(cricketBuffers, 0);
        java.util.Arrays.fill(dayPlucks, 0);
        java.util.Arrays.fill(nightPlucks, 0);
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
