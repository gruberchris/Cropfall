package org.chrisgruber.cropfall.client.graphics;

import static org.junit.jupiter.api.Assertions.*;
import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.chrisgruber.cropfall.common.sim.PlotState;
import org.junit.jupiter.api.Test;

class CropAnimTest {

    // ---- pop curves ----

    @Test
    void popWindowsRejectNegativeAndExpiredAges() {
        assertNull(CropAnim.plantPop(-1), "clock-shifted (negative) ages must never pop");
        assertNull(CropAnim.plantPop(CropAnim.PLANT_POP_MS), "window end is exclusive");
        assertNull(CropAnim.ripenPop(-5));
        assertNull(CropAnim.ripenPop(CropAnim.RIPEN_POP_MS + 1000));
    }

    @Test
    void popRisesWithOvershootThenSettlesToExactlyOne() {
        // Start below 1 (stretched-in sprout), overshoot above 1 near the knee, settle to 1.
        float[] start = CropAnim.plantPop(0);
        assertNotNull(start);
        assertTrue(start[1] < 1.0f, "pop should start compressed, got sY=" + start[1]);

        float peak = 0;
        for (long ms = 0; ms < CropAnim.PLANT_POP_MS; ms += 5) {
            float[] s = CropAnim.plantPop(ms);
            assertNotNull(s);
            peak = Math.max(peak, s[1]);
            assertTrue(Float.isFinite(s[0]) && Float.isFinite(s[1]));
            // Horizontal counter-squash stays in the clamp band.
            assertTrue(s[0] >= 0.7f && s[0] <= 1.3f, "sXZ out of clamp: " + s[0]);
        }
        assertTrue(peak > 1.05f, "plant pop should visibly overshoot, peak=" + peak);

        // Last frame before expiry is seamless (settled at ~1).
        float[] last = CropAnim.plantPop(CropAnim.PLANT_POP_MS - 1);
        assertEquals(1.0f, last[1], 0.02f);

        // Ripen pop overshoots harder than the plant pop.
        float ripenPeak = 0;
        for (long ms = 0; ms < CropAnim.RIPEN_POP_MS; ms += 5) {
            ripenPeak = Math.max(ripenPeak, CropAnim.ripenPop(ms)[1]);
        }
        assertTrue(ripenPeak > peak, "ripen pop (" + ripenPeak + ") should exceed plant pop (" + peak + ")");
    }

    // ---- ghost squash curve ----

    @Test
    void ghostScaleSquashesThenShrinksAway() {
        assertNull(CropAnim.ghostScale(-0.1f));
        assertNull(CropAnim.ghostScale(1.0f));
        assertNull(CropAnim.ghostScale(Float.NaN), "NaN t must not animate");

        float[] t0 = CropAnim.ghostScale(0.0f);
        assertEquals(1.0f, t0[1], 1e-6f);
        assertEquals(1.0f, t0[0], 1e-6f);

        // Squash phase: flattens and spreads outward.
        float[] squash = CropAnim.ghostScale(0.5f);
        assertTrue(squash[1] < t0[1], "ghost should flatten during squash");
        assertTrue(squash[0] > t0[0], "ghost should spread during squash");

        // Shrink phase: monotonic collapse toward zero, never negative.
        float prevY = Float.MAX_VALUE;
        for (float t = 0.6f; t < 1.0f; t += 0.02f) {
            float[] s = CropAnim.ghostScale(t);
            assertTrue(s[1] >= 0.02f && s[1] <= prevY + 1e-6f, "shrink phase must be monotonic at t=" + t);
            prevY = s[1];
        }
    }

    // ---- ghost tracking via frame diffing ----

    @Test
    void harvestOfReadyCropSpawnsOneGhostThatExpires() {
        FarmState farm = new FarmState(2, 2, 500);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1); // planting consumes a held seed now
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        long readyAt = farm.plot(0, 0).readyAtMillis;
        farm.tick(readyAt + 100);
        assertEquals(PlotState.READY, farm.plot(0, 0).state);

        CropAnim anim = new CropAnim();
        anim.update(farm, readyAt + 100); // baseline observation: nothing harvested yet
        assertTrue(anim.activeGhosts(readyAt + 100).isEmpty());

        farm.harvest(0, 0, readyAt + 200);
        assertEquals(PlotState.PLOWED, farm.plot(0, 0).state);
        anim.update(farm, readyAt + 200);
        var ghosts = anim.activeGhosts(readyAt + 200);
        assertEquals(1, ghosts.size());
        assertEquals(CropType.WHEAT, ghosts.get(0).crop());

        // Still live just inside the window, gone just outside it.
        assertEquals(1, anim.activeGhosts(readyAt + 200 + CropAnim.GHOST_MS).size());
        assertTrue(anim.activeGhosts(readyAt + 200 + CropAnim.GHOST_MS + 1).isEmpty());
    }

    @Test
    void nonHarvestTransitionsNeverSpawnGhosts() {
        FarmState farm = new FarmState(2, 2, 500);
        CropAnim anim = new CropAnim();
        anim.update(farm, 0);
        farm.plow(0, 0);          // GRASS -> PLOWED: no crop, no ghost
        farm.seeds.add(CropType.WHEAT, 1);
        farm.plant(0, 0, CropType.WHEAT, 10); // PLOWED -> GROWING: planting is not harvesting
        anim.update(farm, 20);
        assertTrue(anim.activeGhosts(20).isEmpty());

        long readyAt = farm.plot(0, 0).readyAtMillis;
        farm.tick(readyAt + 100); // GROWING -> READY
        anim.update(farm, readyAt + 100);
        assertTrue(anim.activeGhosts(readyAt + 100).isEmpty());

        // Withering a READY crop (no harvest) must not ghost either.
        farm.tick(farm.plot(0, 0).witherAtMillis + 100);
        anim.update(farm, farm.plot(0, 0).witherAtMillis + 100);
        assertTrue(anim.activeGhosts(farm.plot(0, 0).witherAtMillis + 100).isEmpty());
    }

    @Test
    void ghostRingCapsAtMaxGhosts() {
        // Harvest more crops in one frame than the ring holds: oldest slots are evicted.
        int n = CropAnim.MAX_GHOSTS + 4;
        FarmState farm = new FarmState((int) Math.ceil(Math.sqrt(n)), (int) Math.ceil(Math.sqrt(n)), 100_000);
        for (int x = 0; x < farm.width; x++) {
            for (int z = 0; z < farm.depth; z++) {
                farm.plow(x, z);
                farm.seeds.add(CropType.WHEAT, 1);
                farm.plant(x, z, CropType.WHEAT, 0);
            }
        }
        long readyAt = farm.plot(0, 0).readyAtMillis;
        farm.tick(readyAt + 100);

        CropAnim anim = new CropAnim();
        anim.update(farm, readyAt + 100); // baseline: everything READY, no ghosts yet
        for (int x = 0; x < farm.width; x++) {
            for (int z = 0; z < farm.depth; z++) {
                farm.harvest(x, z, readyAt + 200);
            }
        }
        anim.update(farm, readyAt + 200);
        assertEquals(CropAnim.MAX_GHOSTS, anim.activeGhosts(readyAt + 200).size());
        assertTrue(anim.ghostCount() <= CropAnim.MAX_GHOSTS);
    }
}
