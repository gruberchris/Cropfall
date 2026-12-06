package org.chrisgruber.cropfall.common.sim;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Per-CropType produce counts with quality tracking. Headless (no LWJGL). Persisted in save v3 — 
 * see {@code SaveData}. Iteration order is deterministic: {@link EnumMap} walks keys in CropType 
 * ordinal order, so tests and UI see a stable ordering.
 * 
 * <p>Save v2 compatibility: when loading v2 saves (which have no quality field), all produce is 
 * treated as {@link CropQuality#NORMAL}. When saving to v3, quality is persisted per entry.
 */
public final class Inventory {
    private final Map<CropType, Long> normalCounts = new EnumMap<>(CropType.class);
    private final Map<CropType, Long> highCounts = new EnumMap<>(CropType.class);

    /** Add produce of a specific quality. Zero is a no-op; negative throws. */
    public void add(CropType crop, CropQuality quality, long units) {
        if (units < 0) throw new IllegalArgumentException("units must be >= 0");
        if (units == 0) return;
        Map<CropType, Long> target = (quality == CropQuality.HIGH) ? highCounts : normalCounts;
        target.merge(crop, units, Long::sum);
    }

    /** Add produce of NORMAL quality (backward compatibility). */
    public void add(CropType crop, long units) {
        add(crop, CropQuality.NORMAL, units);
    }

    /** Units held for a crop of any quality; 0 when absent. */
    public long count(CropType crop) {
        return count(crop, CropQuality.NORMAL) + count(crop, CropQuality.HIGH);
    }

    /** Units held for a crop of a specific quality; 0 when absent. */
    public long count(CropType crop, CropQuality quality) {
        Map<CropType, Long> source = (quality == CropQuality.HIGH) ? highCounts : normalCounts;
        return source.getOrDefault(crop, 0L);
    }

    /**
     * Remove up to {@code units} of a crop, preferring HIGH quality first. Fails cleanly: returns 
     * false and changes nothing when the player owns fewer than {@code units}. Zero is a no-op success.
     */
    public boolean remove(CropType crop, long units) {
        if (units < 0) throw new IllegalArgumentException("units must be >= 0");
        if (units == 0) return true;
        
        // Remove from HIGH quality first (more valuable), then NORMAL.
        long highHeld = count(crop, CropQuality.HIGH);
        long fromHigh = Math.min(units, highHeld);
        long fromNormal = units - fromHigh;
        
        if (fromNormal > count(crop, CropQuality.NORMAL)) return false; // not enough total
        
        removeExact(crop, CropQuality.HIGH, fromHigh);
        removeExact(crop, CropQuality.NORMAL, fromNormal);
        return true;
    }

    private void removeExact(CropType crop, CropQuality quality, long units) {
        if (units == 0) return;
        Map<CropType, Long> target = (quality == CropQuality.HIGH) ? highCounts : normalCounts;
        long held = target.getOrDefault(crop, 0L);
        long left = held - units;
        if (left == 0) target.remove(crop);
        else target.put(crop, left);
    }

    /** Drop everything. */
    public void clear() {
        normalCounts.clear();
        highCounts.clear();
    }

    /** True when no produce of any kind is held. */
    public boolean isEmpty() {
        return totalUnits() == 0;
    }

    /** Total units across all crops and qualities (deterministic sum order). */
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
