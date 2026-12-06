package org.chrisgruber.cropfall.client.graphics;

/**
 * High-performance, zero-allocation particle effect manager.
 * Uses fixed-size circular pools so no per-frame GC allocations occur.
 *
 * <p>A3.13 variety: every sim action gets its own burst — plow throws soil crumbs plus slow dust
 * puffs, plant pops a leaf burst, water raises an expanding ripple ring with outward droplets,
 * harvest sparkles (the old 3D diamond badges are gone: "+N" feedback is screen-space text via
 * {@code HudMotion} floating labels now), and clearing a withered plot crumbles to gray. At night
 * {@link #tickAmbient} drifts capped, twinkling fireflies over the farm.
 */
public final class EffectManager {
    private static final int MAX_PARTICLES = 256;

    /** Quads one particle cube costs: {@link #emitSmallCube} draws 5 faces (no bottom). */
    static final int CUBE_QUADS = 5;

    /** A3.13 ripple rings on watering: flat dashed circles that expand and fade on the ground. */
    static final int MAX_RINGS = 6;
    static final int RING_SEGMENTS = 16;
    static final long RING_DURATION_MS = 700;

    /** A3.13 night fireflies: rate-limited spawns, hard cap on concurrently active drifters. */
    static final int FIREFLY_MAX_ACTIVE = 20;
    static final long FIREFLY_SPAWN_INTERVAL_MS = 350;

    /**
     * Worst-case quads {@link #emit} can write in one frame with every pool slot active:
     * particles (5 quads each) + ripple rings (one flat dash quad per segment). FarmMeshBuilder
     * reserves exactly this much slack on top of the per-plot scene budget, and VulkanRenderer
     * sizes its fixed buffers from the combined total — the emitters have no bounds checks, so
     * these constants are the only thing standing between a busy frame and an
     * ArrayIndexOutOfBoundsException mid-render.
     */
    public static final int EFFECT_QUAD_BUDGET = MAX_PARTICLES * CUBE_QUADS + MAX_RINGS * RING_SEGMENTS;

    private static final class Particle {
        boolean active;
        float x, y, z;
        float vx, vy, vz;
        float r, g, b;
        float size;
        long spawnTime;
        long duration;
        /** Per-particle gravity multiplier: 1 = normal fall, &lt;1 floats (leaves, dust, fireflies). */
        float gravityScale = 1f;
        /** True for ambient fireflies (cap counting + twinkle); never set by action bursts. */
        boolean ambient;
    }

    private static final class RippleRing {
        boolean active;
        float x, z;
        long spawnTime;
    }

    private final Particle[] particles = new Particle[MAX_PARTICLES];
    private final RippleRing[] rings = new RippleRing[MAX_RINGS];
    private int particleCursor = 0;
    private int ringCursor = 0;
    /** Wall/visual millis of the last firefly spawn; -1 = none yet (rate-limit gate). */
    private long lastFireflySpawnMs = -1;

    public EffectManager() {
        for (int i = 0; i < MAX_PARTICLES; i++) particles[i] = new Particle();
        for (int i = 0; i < MAX_RINGS; i++) rings[i] = new RippleRing();
    }

    /** Claims the next particle-pool slot and resets the per-spawn fields the pool reuse would leak. */
    private Particle nextParticle() {
        Particle p = particles[particleCursor];
        particleCursor = (particleCursor + 1) % MAX_PARTICLES;
        p.active = true;
        p.gravityScale = 1f;
        p.ambient = false;
        return p;
    }

    /** Golden harvest sparkle burst (8 particles). Yield feedback is a floating label, not a badge. */
    public void spawnHarvest(float wx, float wz, long nowMillis) {
        for (int i = 0; i < 8; i++) {
            Particle p = nextParticle();
            p.x = wx;
            p.y = 0.35f;
            p.z = wz;
            double ang = i * (Math.PI / 4.0) + (Math.random() * 0.3 - 0.15);
            float spd = 0.45f + (float) Math.random() * 0.35f;
            p.vx = (float) Math.cos(ang) * spd;
            p.vy = 0.85f + (float) Math.random() * 0.45f;
            p.vz = (float) Math.sin(ang) * spd;
            p.r = 1.0f;
            p.g = 0.78f + (float) Math.random() * 0.20f;
            p.b = 0.15f;
            p.size = 0.055f;
            p.spawnTime = nowMillis;
            p.duration = 900;
        }
    }

    /** Plow: 5 brown soil crumbs bouncing plus 3 slow tan dust puffs (A3.13 dust trail). */
    public void spawnPlow(float wx, float wz, long nowMillis) {
        for (int i = 0; i < 5; i++) {
            Particle p = nextParticle();
            p.x = wx + (float) (Math.random() * 0.3 - 0.15);
            p.y = 0.05f;
            p.z = wz + (float) (Math.random() * 0.3 - 0.15);
            p.vx = (float) (Math.random() * 0.4 - 0.2);
            p.vy = 0.45f + (float) Math.random() * 0.35f;
            p.vz = (float) (Math.random() * 0.4 - 0.2);
            p.r = 0.44f;
            p.g = 0.28f;
            p.b = 0.14f;
            p.size = 0.045f;
            p.spawnTime = nowMillis;
            p.duration = 600;
        }
        for (int i = 0; i < 3; i++) {
            Particle p = nextParticle();
            p.x = wx + (float) (Math.random() * 0.4 - 0.2);
            p.y = 0.08f;
            p.z = wz + (float) (Math.random() * 0.4 - 0.2);
            p.vx = (float) (Math.random() * 0.24 - 0.12);
            p.vy = 0.16f + (float) Math.random() * 0.14f;
            p.vz = (float) (Math.random() * 0.24 - 0.12);
            p.r = 0.72f;
            p.g = 0.63f;
            p.b = 0.46f;
            p.gravityScale = 0.12f; // dust hangs and drifts instead of falling
            p.size = 0.085f;
            p.spawnTime = nowMillis;
            p.duration = 950;
        }
    }

    /** Plant: a burst of leaf-green/amber flecks that flutter down slowly (A3.13 leaf burst). */
    public void spawnPlantLeaves(float wx, float wz, long nowMillis) {
        for (int i = 0; i < 7; i++) {
            Particle p = nextParticle();
            double ang = Math.random() * Math.PI * 2.0;
            float spd = 0.18f + (float) Math.random() * 0.30f;
            p.x = wx + (float) (Math.random() * 0.2 - 0.1);
            p.y = 0.18f;
            p.z = wz + (float) (Math.random() * 0.2 - 0.1);
            p.vx = (float) Math.cos(ang) * spd;
            p.vy = 0.55f + (float) Math.random() * 0.40f;
            p.vz = (float) Math.sin(ang) * spd;
            boolean amber = i % 3 == 0; // every third fleck is autumn-amber for variety
            p.r = amber ? 0.85f : 0.30f + (float) Math.random() * 0.20f;
            p.g = amber ? 0.65f : 0.62f + (float) Math.random() * 0.20f;
            p.b = amber ? 0.18f : 0.15f;
            p.gravityScale = 0.35f; // leaves flutter, they do not drop like stones
            p.size = 0.05f;
            p.spawnTime = nowMillis;
            p.duration = 850;
        }
    }

    /**
     * Water: an expanding ripple ring on the ground plus 8 outward droplets and 4 center drops
     * (A3.13 splash ring). Replaces the old plain droplet burst.
     */
    public void spawnWaterSplash(float wx, float wz, long nowMillis) {
        RippleRing r = rings[ringCursor];
        ringCursor = (ringCursor + 1) % MAX_RINGS;
        r.active = true;
        r.x = wx;
        r.z = wz;
        r.spawnTime = nowMillis;

        for (int i = 0; i < 8; i++) { // outward ring of droplets
            Particle p = nextParticle();
            double ang = i * (Math.PI / 4.0) + (Math.random() * 0.2 - 0.1);
            float spd = 0.85f + (float) Math.random() * 0.35f;
            p.x = wx + (float) Math.cos(ang) * 0.10f;
            p.y = 0.12f;
            p.z = wz + (float) Math.sin(ang) * 0.10f;
            p.vx = (float) Math.cos(ang) * spd;
            p.vy = 0.40f + (float) Math.random() * 0.25f;
            p.vz = (float) Math.sin(ang) * spd;
            p.r = 0.30f;
            p.g = 0.60f;
            p.b = 0.98f;
            p.size = 0.038f;
            p.spawnTime = nowMillis;
            p.duration = 600;
        }
        for (int i = 0; i < 4; i++) { // center drops falling back down
            Particle p = nextParticle();
            p.x = wx + (float) (Math.random() * 0.2 - 0.1);
            p.y = 0.20f;
            p.z = wz + (float) (Math.random() * 0.2 - 0.1);
            p.vx = (float) (Math.random() * 0.16 - 0.08);
            p.vy = 0.30f + (float) Math.random() * 0.20f;
            p.vz = (float) (Math.random() * 0.16 - 0.08);
            p.r = 0.25f;
            p.g = 0.55f;
            p.b = 0.95f;
            p.size = 0.035f;
            p.spawnTime = nowMillis;
            p.duration = 650;
        }
    }

    /** Withered-plot clear: a crumble of gray dust (A3.13). */
    public void spawnWitherPuff(float wx, float wz, long nowMillis) {
        for (int i = 0; i < 6; i++) {
            Particle p = nextParticle();
            double ang = Math.random() * Math.PI * 2.0;
            float spd = 0.15f + (float) Math.random() * 0.25f;
            p.x = wx + (float) (Math.random() * 0.3 - 0.15);
            p.y = 0.10f;
            p.z = wz + (float) (Math.random() * 0.3 - 0.15);
            p.vx = (float) Math.cos(ang) * spd;
            p.vy = 0.20f + (float) Math.random() * 0.30f;
            p.vz = (float) Math.sin(ang) * spd;
            float shade = 0.36f + (float) Math.random() * 0.14f;
            p.r = shade;
            p.g = shade * 0.94f;
            p.b = shade * 0.88f;
            p.gravityScale = 0.75f;
            p.size = 0.05f;
            p.spawnTime = nowMillis;
            p.duration = 750;
        }
    }

    /**
     * A3.13 night ambience: drifts at most one twinkling firefly over the farm per
     * {@link #FIREFLY_SPAWN_INTERVAL_MS}, never more than {@link #FIREFLY_MAX_ACTIVE} active.
     * Call once per frame with the visual clock's time-of-day in [0,1) and the farm's half-extents
     * in world units. The night rule (t &lt; 0.25 || t &gt;= 0.75) matches AmbientScheduler's, so
     * fireflies and crickets always agree on what "night" means. Daytime calls are a no-op.
     */
    public void tickAmbient(float timeOfDay, float halfW, float halfD, long nowMillis) {
        if (timeOfDay >= 0.25f && timeOfDay < 0.75f) return; // day: no fireflies
        if (lastFireflySpawnMs >= 0 && nowMillis - lastFireflySpawnMs < FIREFLY_SPAWN_INTERVAL_MS) {
            return; // rate limit
        }
        int active = 0;
        for (Particle p : particles) {
            if (p.active && p.ambient) active++;
        }
        if (active >= FIREFLY_MAX_ACTIVE) return;

        lastFireflySpawnMs = nowMillis;
        Particle p = nextParticle();
        p.ambient = true;
        p.x = (float) (Math.random() * 2.0 - 1.0) * (halfW + 1.5f);
        p.y = 0.3f + (float) Math.random() * 1.1f;
        p.z = (float) (Math.random() * 2.0 - 1.0) * (halfD + 1.5f);
        p.vx = (float) (Math.random() * 0.12 - 0.06); // near-weightless drift
        p.vy = (float) (Math.random() * 0.06 - 0.03);
        p.vz = (float) (Math.random() * 0.12 - 0.06);
        p.gravityScale = 0.02f;
        p.r = 0.72f;
        p.g = 0.95f;
        p.b = 0.35f; // yellow-green glow
        p.size = 0.045f;
        p.spawnTime = nowMillis;
        p.duration = 5000 + (long) (Math.random() * 4000);
    }

    /** Emits 3D particle boxes and ripple-ring dashes into vertex buffers. */
    public void emit(float[] v, int[] idx, int[] cursor, long nowMillis) {
        float gravity = 1.6f;

        // Render active particles
        for (Particle p : particles) {
            if (!p.active) continue;
            long elapsed = nowMillis - p.spawnTime;
            if (elapsed > p.duration) {
                p.active = false;
                continue;
            }
            float dt = elapsed / 1000.0f;
            float curX = p.x + p.vx * dt;
            float curY = Math.max(0.01f, p.y + p.vy * dt - 0.5f * gravity * p.gravityScale * dt * dt);
            float curZ = p.z + p.vz * dt;
            float scale = p.size * (1.0f - (float) elapsed / p.duration);
            if (p.ambient) {
                // Firefly twinkle: each drifts at its own phase derived from its spawn time, so a
                // swarm never pulses in unison.
                float phase = (p.spawnTime % 2000) / 2000.0f * (float) (Math.PI * 2.0);
                scale *= 0.45f + 0.55f * (0.5f + 0.5f * (float) Math.sin(elapsed * 0.011f + phase));
            }

            emitSmallCube(v, idx, cursor, curX, curY, curZ, scale, p.r, p.g, p.b);
        }

        // Render active ripple rings: dashed circles expanding with an ease-out and fading alpha.
        for (RippleRing r : rings) {
            if (!r.active) continue;
            long elapsed = nowMillis - r.spawnTime;
            if (elapsed > RING_DURATION_MS) {
                r.active = false;
                continue;
            }
            float t = (float) elapsed / RING_DURATION_MS;
            float radius = 0.15f + 0.45f * (1f - (1f - t) * (1f - t)); // easeOutQuad expansion
            float alpha = 0.55f * (1f - t); // fade to nothing exactly at expiry
            for (int s = 0; s < RING_SEGMENTS; s++) {
                double ang = s * (Math.PI * 2.0 / RING_SEGMENTS);
                emitFlatDash(v, idx, cursor,
                        r.x + (float) Math.cos(ang) * radius, 0.03f,
                        r.z + (float) Math.sin(ang) * radius,
                        0.05f, 0.62f, 0.82f, 1.0f, alpha);
            }
        }
    }

    private static void emitSmallCube(float[] v, int[] idx, int[] cursor,
                                      float cx, float cy, float cz, float s,
                                      float r, float g, float b) {
        float h = s / 2.0f;
        float x0 = cx - h, x1 = cx + h;
        float y0 = cy - h, y1 = cy + h;
        float z0 = cz - h, z1 = cz + h;

        // Top face (+Y)
        emitQuad(v, idx, cursor, x0, y1, z0, x1, y1, z0, x0, y1, z1, x1, y1, z1, 0f, 1f, 0f, r, g, b);
        // Front face (+Z)
        emitQuad(v, idx, cursor, x0, y0, z1, x1, y0, z1, x0, y1, z1, x1, y1, z1, 0f, 0f, 1f, r * 0.9f, g * 0.9f, b * 0.9f);
        // Back face (-Z)
        emitQuad(v, idx, cursor, x1, y0, z0, x0, y0, z0, x1, y0, z0, x1, y1, z0, 0f, 0f, -1f, r * 0.75f, g * 0.75f, b * 0.75f);
        // Right face (+X)
        emitQuad(v, idx, cursor, x1, y0, z1, x1, y0, z0, x1, y1, z1, x1, y1, z0, 1f, 0f, 0f, r * 0.85f, g * 0.85f, b * 0.85f);
        // Left face (-X)
        emitQuad(v, idx, cursor, x0, y0, z0, x0, y0, z1, x0, y1, z0, x0, y1, z1, -1f, 0f, 0f, r * 0.70f, g * 0.70f, b * 0.70f);
    }

    /** One flat horizontal dash quad with explicit alpha — the ripple ring's building block. */
    private static void emitFlatDash(float[] v, int[] idx, int[] cursor,
                                     float cx, float y, float cz, float half,
                                     float r, float g, float b, float alpha) {
        int base = cursor[0] / FarmMeshBuilder.VERTEX_FLOATS;
        int vc = cursor[0];
        int vf = FarmMeshBuilder.VERTEX_FLOATS;
        putVA(v, vc, cx - half, y, cz - half, r, g, b, 0f, 1f, 0f, alpha);
        putVA(v, vc + vf, cx + half, y, cz - half, r, g, b, 0f, 1f, 0f, alpha);
        putVA(v, vc + 2 * vf, cx - half, y, cz + half, r, g, b, 0f, 1f, 0f, alpha);
        putVA(v, vc + 3 * vf, cx + half, y, cz + half, r, g, b, 0f, 1f, 0f, alpha);

        int ic = cursor[1];
        idx[ic] = base;
        idx[ic + 1] = base + 1;
        idx[ic + 2] = base + 2;
        idx[ic + 3] = base + 2;
        idx[ic + 4] = base + 1;
        idx[ic + 5] = base + 3;

        cursor[0] += 4 * vf;
        cursor[1] += 6;
    }

    private static void emitQuad(float[] v, int[] idx, int[] cursor,
                                 float x0, float y0, float z0,
                                 float x1, float y1, float z1,
                                 float x2, float y2, float z2,
                                 float x3, float y3, float z3,
                                 float nx, float ny, float nz,
                                 float r, float g, float b) {
        int base = cursor[0] / FarmMeshBuilder.VERTEX_FLOATS;
        int vc = cursor[0];
        int vf = FarmMeshBuilder.VERTEX_FLOATS;
        putV(v, vc, x0, y0, z0, r, g, b, nx, ny, nz);
        putV(v, vc + vf, x1, y1, z1, r, g, b, nx, ny, nz);
        putV(v, vc + 2 * vf, x2, y2, z2, r, g, b, nx, ny, nz);
        putV(v, vc + 3 * vf, x3, y3, z3, r, g, b, nx, ny, nz);

        int ic = cursor[1];
        idx[ic] = base;
        idx[ic + 1] = base + 1;
        idx[ic + 2] = base + 2;
        idx[ic + 3] = base + 2;
        idx[ic + 4] = base + 1;
        idx[ic + 5] = base + 3;

        cursor[0] += 4 * vf;
        cursor[1] += 6;
    }

    /** Opaque vertex write (alpha 1.0): every particle cube is solid. */
    private static void putV(float[] v, int o, float x, float y, float z,
                             float r, float g, float b, float nx, float ny, float nz) {
        putVA(v, o, x, y, z, r, g, b, nx, ny, nz, 1.0f);
    }

    /** Single vertex write point with explicit alpha (ripple rings fade; particles stay opaque). */
    private static void putVA(float[] v, int o, float x, float y, float z,
                              float r, float g, float b, float nx, float ny, float nz, float alpha) {
        v[o] = x; v[o + 1] = y; v[o + 2] = z;
        v[o + 3] = r; v[o + 4] = g; v[o + 5] = b;
        v[o + 6] = nx; v[o + 7] = ny; v[o + 8] = nz;
        v[o + 9] = alpha;
    }
}
