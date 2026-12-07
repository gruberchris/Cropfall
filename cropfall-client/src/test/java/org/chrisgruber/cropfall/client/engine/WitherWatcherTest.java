package org.chrisgruber.cropfall.client.engine;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.chrisgruber.cropfall.common.sim.Plot;
import org.chrisgruber.cropfall.common.sim.PlotState;
import org.junit.jupiter.api.Test;

/**
 * Behavior pins for the A3.12 wither-warning scanner: window boundary, one-toast-per-crop-instance,
 * non-READY exclusion, past-due urgency, and the bounded warned-key map.
 */
class WitherWatcherTest {

    /** Grows a wheat plot to READY through the public sim API; returns its ready/wither stamps. */
    private record Ripened(long readyAt, long witherAt) {}

    private static Ripened ripenWheat(FarmState farm, int x, int z, long plantAt) {
        // A harvested plot is already PLOWED — only fresh GRASS needs (and accepts) plowing.
        if (farm.plot(x, z).state == PlotState.GRASS) {
            assertTrue(farm.plow(x, z));
        }
        farm.seeds.add(CropType.WHEAT, 1); // planting consumes a held seed now
        assertTrue(farm.plant(x, z, CropType.WHEAT, plantAt));
        assertTrue(farm.water(x, z, plantAt)); // nominal growth pace: readyAt stays exact
        farm.tick(farm.plot(x, z).readyAtMillis);
        assertEquals(PlotState.READY, farm.plot(x, z).state);
        Plot p = farm.plot(x, z);
        return new Ripened(p.readyAtMillis, p.witherAtMillis);
    }

    @Test
    void warnsExactlyOncePerCropInstanceInsideTheWindow() {
        FarmState farm = new FarmState(2, 2, 100);
        WitherWatcher watcher = new WitherWatcher();
        Ripened r = ripenWheat(farm, 0, 0, 0);

        // Outside the window: silence, just before and well after ripening.
        assertTrue(watcher.poll(farm, r.readyAt()).isEmpty());
        assertTrue(watcher.poll(farm, r.witherAt() - WitherWatcher.WARN_WINDOW_MS - 1).isEmpty(),
                "one millisecond past the window must not warn yet");

        // Exactly on the boundary: one toast, with the seconds countdown in the message.
        List<String> msgs = watcher.poll(farm, r.witherAt() - WitherWatcher.WARN_WINDOW_MS);
        assertEquals(1, msgs.size());
        assertEquals("WHEAT WITHERS IN 60S", msgs.get(0));

        // Same instance polled again (and every frame after): never re-toasted.
        assertTrue(watcher.poll(farm, r.witherAt() - 30_000).isEmpty(), "must warn once per instance");
        assertTrue(watcher.poll(farm, r.witherAt()).isEmpty());

        // A freshly planted crop is a NEW instance (new readyAt) and gets its own warning.
        farm.harvest(0, 0, r.readyAt());
        // Plant at the harvest instant — sim time never runs backwards between crops.
        Ripened r2 = ripenWheat(farm, 0, 0, r.readyAt());
        assertNotEquals(r.readyAt(), r2.readyAt(), "replanted crop must have a fresh readyAt");
        List<String> second = watcher.poll(farm, r2.witherAt() - 10_000);
        assertEquals(1, second.size());
        assertEquals("WHEAT WITHERS IN 10S", second.get(0));
    }

    @Test
    void ignoresNonReadyPlotsAndStillWarnsForPastDueOnes() {
        FarmState farm = new FarmState(2, 2, 100);
        WitherWatcher watcher = new WitherWatcher();

        // A GROWING crop whose (future) wither stamp is inside the window must stay silent:
        // only READY plots are about to die.
        assertTrue(farm.plow(1, 1));
        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(1, 1, CropType.WHEAT, 0));
        Plot growing = farm.plot(1, 1);
        assertTrue(watcher.poll(farm, growing.witherAtMillis - 10_000).isEmpty(),
                "GROWING plots must never trigger the warning");

        // READY but past its wither stamp (grace not ticked yet): still urgent — warn.
        Ripened r = ripenWheat(farm, 0, 0, 0);
        List<String> msgs = watcher.poll(farm, r.witherAt() + 5_000);
        assertEquals(1, msgs.size());
        assertTrue(msgs.get(0).endsWith("IN 0S"), "past-due countdown floors at 0: " + msgs.get(0));
    }

    @Test
    void warnedMapIsBoundedSoLongSessionsCannotGrowItForever() {
        // 144 plots, every one READY with a distinct readyAt inside the window: the first poll
        // warns all of them but the map clears past MAX_TRACKED (128), so the very next poll
        // warns again — proof the map cannot grow without bound.
        FarmState farm = new FarmState(12, 12, 100);
        WitherWatcher watcher = new WitherWatcher();
        long base = 1_000_000L;
        for (int x = 0; x < farm.width; x++) {
            for (int z = 0; z < farm.depth; z++) {
                Plot p = farm.plot(x, z);
                p.state = PlotState.READY;
                p.crop = CropType.WHEAT;
                p.readyAtMillis = base + x * 1000L + z; // distinct per plot
                p.witherAtMillis = base + 30_000L;      // all inside the window
            }
        }
        assertEquals(farm.width * farm.depth, watcher.poll(farm, base).size());
        assertEquals(farm.width * farm.depth, watcher.poll(farm, base).size(),
                "map must have cleared past its bound (re-warn is acceptable; unbounded growth is not)");

        // And the common case stays quiet: with the map cleared, a single remaining instance
        // warns once more and then never again.
        FarmState small = new FarmState(1, 1, 100);
        WitherWatcher w2 = new WitherWatcher();
        Ripened r = ripenWheat(small, 0, 0, 0);
        assertEquals(1, w2.poll(small, r.witherAt() - 5_000).size());
        assertTrue(w2.poll(small, r.witherAt() - 4_000).isEmpty());
    }
}