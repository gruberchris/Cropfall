package org.chrisgruber.cropfall.client.graphics;

/**
 * High-performance, zero-allocation particle and floating popup effect manager.
 * Uses fixed-size circular pools so no per-frame GC allocations occur.
 */
public final class EffectManager {
    private static final int MAX_PARTICLES = 256;
    private static final int MAX_BADGES = 64;

    /** Quads one particle/badge cube costs: {@link #emitSmallCube} draws 5 faces (no bottom). */
    private static final int CUBE_QUADS = 5;
    /** Cubes per floating badge: main diamond plus two accent wings. */
    private static final int BADGE_CUBES = 3;

    /**
     * Worst-case quads {@link #emit} can write in one frame with every pool slot active:
     * particles (5 quads each) + badges (3 cubes each). FarmMeshBuilder reserves exactly this much
     * slack on top of the per-plot scene budget, and VulkanRenderer sizes its fixed buffers from
     * the combined total — the emitters have no bounds checks, so these constants are the only
     * thing standing between a busy frame and an ArrayIndexOutOfBoundsException mid-render.
     */
    public static final int EFFECT_QUAD_BUDGET = MAX_PARTICLES * CUBE_QUADS + MAX_BADGES * BADGE_CUBES * CUBE_QUADS;

    private static final class Particle {
        boolean active;
        float x, y, z;
        float vx, vy, vz;
        float r, g, b;
        float size;
        long spawnTime;
        long duration;
    }

    private static final class FloatingBadge {
        boolean active;
        float x, y, z;
        float r, g, b;
        long amount;
        long spawnTime;
        long duration;
    }

    private final Particle[] particles = new Particle[MAX_PARTICLES];
    private final FloatingBadge[] badges = new FloatingBadge[MAX_BADGES];
    private int particleCursor = 0;
    private int badgeCursor = 0;

    public EffectManager() {
        for (int i = 0; i < MAX_PARTICLES; i++) particles[i] = new Particle();
        for (int i = 0; i < MAX_BADGES; i++) badges[i] = new FloatingBadge();
    }

    public void spawnHarvest(float wx, float wz, long coins, long xp, long nowMillis) {
        // Floating badge drifting upward
        FloatingBadge b = badges[badgeCursor];
        badgeCursor = (badgeCursor + 1) % MAX_BADGES;
        b.active = true;
        b.x = wx;
        b.y = 0.6f;
        b.z = wz;
        b.r = 1.0f;
        b.g = 0.84f;
        b.b = 0.15f;
        b.amount = coins;
        b.spawnTime = nowMillis;
        b.duration = 1200;

        // Burst of 8 golden harvest sparkles
        for (int i = 0; i < 8; i++) {
            Particle p = particles[particleCursor];
            particleCursor = (particleCursor + 1) % MAX_PARTICLES;
            p.active = true;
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

    public void spawnPlow(float wx, float wz, long nowMillis) {
        // 5 brown soil crumbs bouncing
        for (int i = 0; i < 5; i++) {
            Particle p = particles[particleCursor];
            particleCursor = (particleCursor + 1) % MAX_PARTICLES;
            p.active = true;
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
    }

    public void spawnWater(float wx, float wz, long nowMillis) {
        // 6 blue water droplets
        for (int i = 0; i < 6; i++) {
            Particle p = particles[particleCursor];
            particleCursor = (particleCursor + 1) % MAX_PARTICLES;
            p.active = true;
            p.x = wx + (float) (Math.random() * 0.4 - 0.2);
            p.y = 0.15f;
            p.z = wz + (float) (Math.random() * 0.4 - 0.2);
            p.vx = (float) (Math.random() * 0.3 - 0.15);
            p.vy = 0.55f + (float) Math.random() * 0.35f;
            p.vz = (float) (Math.random() * 0.3 - 0.15);
            p.r = 0.25f;
            p.g = 0.55f;
            p.b = 0.95f;
            p.size = 0.040f;
            p.spawnTime = nowMillis;
            p.duration = 650;
        }
    }

    /** Emits 3D particle boxes and floating badge indicators into vertex buffers. */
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
            float curY = Math.max(0.01f, p.y + p.vy * dt - 0.5f * gravity * dt * dt);
            float curZ = p.z + p.vz * dt;
            float scale = p.size * (1.0f - (float) elapsed / p.duration);

            emitSmallCube(v, idx, cursor, curX, curY, curZ, scale, p.r, p.g, p.b);
        }

        // Render active floating badges (rising golden star/coin badge)
        for (FloatingBadge b : badges) {
            if (!b.active) continue;
            long elapsed = nowMillis - b.spawnTime;
            if (elapsed > b.duration) {
                b.active = false;
                continue;
            }
            float t = (float) elapsed / b.duration;
            float curY = b.y + 0.55f * t; // Drifts upward
            float sz = 0.10f * (1.0f - 0.25f * t);

            // Emit a prominent golden floating diamond / 3D badge
            emitSmallCube(v, idx, cursor, b.x, curY, b.z, sz, b.r, b.g, b.b);
            // Smaller accent wings on the badge
            emitSmallCube(v, idx, cursor, b.x - sz * 0.8f, curY, b.z, sz * 0.55f, 1.0f, 0.95f, 0.40f);
            emitSmallCube(v, idx, cursor, b.x + sz * 0.8f, curY, b.z, sz * 0.55f, 1.0f, 0.95f, 0.40f);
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
        emitQuad(v, idx, cursor, x1, y0, z0, x0, y0, z0, x1, y1, z0, x0, y1, z0, 0f, 0f, -1f, r * 0.75f, g * 0.75f, b * 0.75f);
        // Right face (+X)
        emitQuad(v, idx, cursor, x1, y0, z1, x1, y0, z0, x1, y1, z1, x1, y1, z0, 1f, 0f, 0f, r * 0.85f, g * 0.85f, b * 0.85f);
        // Left face (-X)
        emitQuad(v, idx, cursor, x0, y0, z0, x0, y0, z1, x0, y1, z0, x0, y1, z1, -1f, 0f, 0f, r * 0.70f, g * 0.70f, b * 0.70f);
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

    /** Single vertex write point for particles/badges: alpha is always 1.0 (opaque cubes). */
    private static void putV(float[] v, int o, float x, float y, float z,
                             float r, float g, float b, float nx, float ny, float nz) {
        v[o] = x; v[o + 1] = y; v[o + 2] = z;
        v[o + 3] = r; v[o + 4] = g; v[o + 5] = b;
        v[o + 6] = nx; v[o + 7] = ny; v[o + 8] = nz;
        v[o + 9] = 1.0f;
    }
}
