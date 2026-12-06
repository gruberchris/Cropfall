package org.chrisgruber.cropfall.client.graphics;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/**
 * Headless behavior pins for the A3.13 effect pools: every burst stays inside the shared quad
 * budget, expires exactly on schedule, ripple rings are the only sub-1.0 alpha writers, and
 * fireflies obey the night rule + rate limit + cap. All assertions are invariant-based (the
 * emitters use Math.random for spread), never exact positions.
 */
class EffectManagerTest {

    private static final int VF = FarmMeshBuilder.VERTEX_FLOATS;

    /** Emits into a budget-sized scratch buffer; returns the quads written and the raw floats. */
    private record Emit(int quads, float[] v) {}

    private static Emit emit(EffectManager em, long nowMillis) {
        float[] v = new float[EffectManager.EFFECT_QUAD_BUDGET * 4 * VF];
        int[] idx = new int[EffectManager.EFFECT_QUAD_BUDGET * 6];
        int[] cursor = {0, 0};
        assertDoesNotThrow(() -> em.emit(v, idx, cursor, nowMillis), "emit must fit the budget buffer");
        return new Emit(cursor[0] / (4 * VF), v);
    }

    /** Counts vertices whose alpha lane is strictly below 1.0 (ripple-ring dashes). */
    private static int translucentVerts(Emit e) {
        int n = 0;
        for (int i = 9; i < e.quads() * 4 * VF; i += VF) {
            if (e.v()[i] < 1.0f) n++;
        }
        return n;
    }

    @Test
    void emptyManagerEmitsNothing() {
        assertEquals(0, emit(new EffectManager(), 1_000L).quads());
    }

    @Test
    void harvestSparklesExpireExactlyOnSchedule() {
        EffectManager em = new EffectManager();
        em.spawnHarvest(0f, 0f, 1_000L);
        Emit live = emit(em, 1_800L); // 8 particles x 5 cube quads, still within the 900 ms life
        assertEquals(40, live.quads());
        assertEquals(0, translucentVerts(live), "particles are opaque cubes");

        EffectManager em2 = new EffectManager();
        em2.spawnHarvest(0f, 0f, 1_000L);
        emit(em2, 1_901L); // first emit past expiry deactivates them ...
        assertEquals(0, emit(em2, 1_902L).quads()); // ... and nothing comes back
    }

    @Test
    void everyActionBurstStaysWithinBudgetAndIsOpaque() {
        EffectManager em = new EffectManager();
        long now = 5_000L;
        em.spawnPlow(0f, 0f, now);       // 5 crumbs + 3 dust puffs
        em.spawnPlantLeaves(1f, 0f, now); // 7 leaf flecks
        em.spawnWaterSplash(2f, 0f, now); // ring + 8 + 4 droplets
        em.spawnWitherPuff(3f, 0f, now);  // 6 gray motes
        Emit e = emit(em, now + 100);
        assertEquals((5 + 3 + 7 + 8 + 4 + 6) * 5 + EffectManager.RING_SEGMENTS, e.quads());
        // Only the ring's dashes are translucent; every particle cube stays opaque.
        assertEquals(EffectManager.RING_SEGMENTS * 4, translucentVerts(e));
    }

    @Test
    void rippleRingExpandsAndFadesThenExpires() {
        EffectManager em = new EffectManager();
        em.spawnWaterSplash(0f, 0f, 1_000L);

        // Mid-life: the ring's dashes sit at a larger radius later in its life.
        Emit early = emit(em, 1_050L);
        Emit late = emit(em, 1_600L);
        float maxRadiusEarly = 0f;
        float maxRadiusLate = 0f;
        for (int i = 0; i < early.quads() * 4 * VF; i += VF) {
            if (early.v()[i + 9] < 1.0f) maxRadiusEarly = Math.max(maxRadiusEarly, Math.abs(early.v()[i]));
        }
        for (int i = 0; i < late.quads() * 4 * VF; i += VF) {
            if (late.v()[i + 9] < 1.0f) maxRadiusLate = Math.max(maxRadiusLate, Math.abs(late.v()[i]));
        }
        assertTrue(maxRadiusLate > maxRadiusEarly, "ring must expand over its life");

        // Past RING_DURATION_MS the ring is gone (droplets expired too by 1_701 ms).
        assertEquals(0, emit(em, 1_800L).quads());
    }

    @Test
    void firefliesAreNightOnlyRateLimitedAndCapped() {
        EffectManager em = new EffectManager();
        // Daytime (any t in [0.25, 0.75)): nothing, ever.
        for (long t = 1_000L; t < 60_000L; t += 500) {
            em.tickAmbient(0.5f, 10f, 10f, t);
        }
        assertEquals(0, emit(em, 60_000L).quads(), "day must never spawn fireflies");

        // Night edges follow the AmbientScheduler rule: 0.24 and 0.75 are night, 0.25/0.74 are not.
        EffectManager edge = new EffectManager();
        edge.tickAmbient(0.24f, 10f, 10f, 1_000L);
        assertTrue(emit(edge, 1_000L).quads() > 0, "t=0.24 must be night");
        EffectManager edge2 = new EffectManager();
        edge2.tickAmbient(0.75f, 10f, 10f, 1_000L);
        assertTrue(emit(edge2, 1_000L).quads() > 0, "t=0.75 must be night");

        // Rate limit: within the spawn interval only the first call produces a firefly.
        EffectManager rl = new EffectManager();
        rl.tickAmbient(0.85f, 10f, 10f, 2_000L);
        int one = emit(rl, 2_000L).quads();
        assertEquals(EffectManager.CUBE_QUADS, one, "first night tick spawns exactly one firefly");
        rl.tickAmbient(0.85f, 10f, 10f, 2_000L + EffectManager.FIREFLY_SPAWN_INTERVAL_MS - 1);
        assertEquals(one, emit(rl, 2_000L + EffectManager.FIREFLY_SPAWN_INTERVAL_MS - 1).quads(),
                "no second firefly inside the rate-limit window");

        // Cap: hammering past the interval never exceeds FIREFLY_MAX_ACTIVE concurrent drifters.
        EffectManager cap = new EffectManager();
        int maxQuads = 0;
        for (long t = 2_000L; t <= 30_000L; t += 100) {
            cap.tickAmbient(0.85f, 10f, 10f, t);
            maxQuads = Math.max(maxQuads, emit(cap, t).quads());
        }
        assertTrue(maxQuads <= EffectManager.FIREFLY_MAX_ACTIVE * EffectManager.CUBE_QUADS,
                "firefly cap breached: " + maxQuads / EffectManager.CUBE_QUADS + " active drifters");
        assertTrue(maxQuads > 0);
    }

    @Test
    void saturatedPoolsNeverExceedTheQuadBudget() {
        EffectManager em = new EffectManager();
        long now = 9_000L;
        // Overfill every pool: way more bursts than slots exist.
        for (int i = 0; i < 60; i++) {
            em.spawnHarvest(i * 0.1f, i * 0.2f, now);
            em.spawnWaterSplash(i * 0.3f, -i * 0.1f, now);
            em.spawnPlow(-i * 0.2f, i * 0.1f, now);
            em.spawnPlantLeaves(i * 0.15f, i * 0.25f, now);
            em.spawnWitherPuff(-i * 0.1f, -i * 0.3f, now);
        }
        for (long t = now; t < now + 10_000L; t += 400) {
            em.tickAmbient(0.9f, 12f, 12f, t); // fireflies compete for the same pool
        }
        Emit e = emit(em, now + 50);
        assertTrue(e.quads() <= EffectManager.EFFECT_QUAD_BUDGET,
                "emitted " + e.quads() + " > budget " + EffectManager.EFFECT_QUAD_BUDGET);
    }
}
