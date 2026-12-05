package org.chrisgruber.cropfall.common.sim;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Per-CropType produce counts. Headless (no LWJGL). Not serialized yet (save v2 is a later wave).
 * Iteration order is deterministic: {@link EnumMap} walks keys in CropType ordinal order,
 * so tests and UI see a stable ordering.
 */
public final class Inventory {
    private final Map<CropType, Long> counts = new EnumMap<>(CropType.class);

    /** Add produce. Zero is a no-op; negative throws. */
    public void add(CropType crop, long units) {
        if (units < 0) throw new IllegalArgumentException("units must be >= 0");
        if (units == 0) return;
        counts.merge(crop, units, Long::sum);
    }

    /** Units held for a crop; 0 when absent. */
    public long count(CropType crop) {
        return counts.getOrDefault(crop, 0L);
    }

    /**
     * Remove up to {@code units} of a crop. Fails cleanly: returns false and changes
     * nothing when the player owns fewer than {@code units}. Zero is a no-op success.
     */
    public boolean remove(CropType crop, long units) {
        if (units < 0) throw new IllegalArgumentException("units must be >= 0");
        if (units == 0) return true;
        long held = count(crop);
        if (held < units) return false;
        long left = held - units;
        if (left == 0) counts.remove(crop);
        else counts.put(crop, left);
        return true;
    }

    /** Drop everything. */
    public void clear() {
        counts.clear();
    }

    /** True when no produce of any kind is held. */
    public boolean isEmpty() {
        return counts.isEmpty();
    }

    /** Total units across all crops (deterministic sum order). */
    public long totalUnits() {
        long total = 0;
        for (CropType crop : CropType.values()) total += count(crop);
        return total;
    }

    /** Unmodifiable snapshot in CropType ordinal order, including zero entries. */
    public Map<CropType, Long> snapshot() {
        Map<CropType, Long> out = new EnumMap<>(CropType.class);
        for (CropType crop : CropType.values()) out.put(crop, count(crop));
        return Collections.unmodifiableMap(out);
    }
}
