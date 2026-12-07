package org.chrisgruber.cropfall.client.engine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.chrisgruber.cropfall.common.sim.Plot;

/**
 * A3.12 wither warning: watches READY plots and toasts once per crop instance when it enters the
 * final {@link #WARN_WINDOW_MS} before its grace period ends ({@code readyAtMillis + 300 s}).
 *
 * <p>Each crop instance is keyed by its {@code readyAtMillis}, so the same ripening batch never
 * re-toasts, and a freshly planted crop (new readyAt) always gets its own warning. The tracked-key
 * map is bounded: past {@link #MAX_TRACKED} entries it clears, which can only ever re-toast a
 * crop whose warning is long expired — far better than growing forever in a session that never
 * ends. Times are SIM millis (the same clock the sim stamps readyAt/witherAt with), not the
 * renderer's visual clock.
 */
public final class WitherWatcher {

    /** Warn when a READY crop has this little or less left before it withers. */
    public static final long WARN_WINDOW_MS = 60_000L;

    /** Bound on the warned-key map; exceeding it clears (see class javadoc). */
    private static final int MAX_TRACKED = 128;

    /** readyAtMillis -> crop display name of every instance already warned about. */
    private final Map<Long, String> warned = new HashMap<>();

    /**
     * Scans the farm and returns toast messages for READY crops within the warn window that have
     * not been announced yet. Plots past their wither time (grace not yet ticked) still warn —
     * they are about to die, which is exactly when the player wants to know.
     */
    public List<String> poll(FarmState farm, long nowMillis) {
        List<String> out = new ArrayList<>();
        for (int[] rc : farm.readyPlots()) {
            Plot p = farm.plot(rc[0], rc[1]);
            long msLeft = p.witherAtMillis - nowMillis;
            if (msLeft > WARN_WINDOW_MS) continue; // not urgent yet
            if (warned.containsKey(p.readyAtMillis)) continue; // already announced this instance
            String cropName = p.crop != null ? p.crop.displayName.toUpperCase() : "CROP";
            warned.put(p.readyAtMillis, cropName);
            long secLeft = Math.max(0, msLeft + 999) / 1000;
            out.add(cropName + " WITHERS IN " + secLeft + "S");
        }
        if (warned.size() > MAX_TRACKED) warned.clear();
        return out;
    }
}