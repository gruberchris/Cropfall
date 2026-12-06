package org.chrisgruber.cropfall.common.sim;

/** Single farm plot. Mutable; owned by FarmState. Timestamps are epoch-millis. */
public final class Plot {
    public final int x;
    public final int z;
    public PlotState state = PlotState.GRASS;
    public CropType crop;
    public long plantedAtMillis;
    /**
     * Soil moisture 0..100 (see FarmState.MOISTURE_MAX). Decays linearly while GROWING;
     * growth speed scales with it. Persisted exactly in save v2; save-v1 files derive it from
     * the legacy watered flag on load — see SaveData.toFarmState.
     */
    public float moisture = 0f;
    /**
     * Legacy mirror of {@code moisture > 0}, maintained by FarmState for client/server
     * rendering until those migrate to moisture. Save v2 still writes it as a derived
     * convenience for old tooling, but loading always re-derives it from moisture — correctness
     * never depends on the persisted flag. Gameplay code must read {@link #moisture} instead.
     */
    public boolean watered;
    public long readyAtMillis;
    public long witherAtMillis;
    /**
     * True when fertilizer has been applied to this plot's current crop (save v3).
     * Fertilized crops yield {@link CropQuality#HIGH} produce when harvested.
     * Reset to false on harvest or wither-clear. Not persisted in save v1/v2.
     */
    public boolean fertilized = false;

    public Plot(int x, int z) {
        this.x = x;
        this.z = z;
    }

    /** 0..1 growth progress at now; 1 when READY. */
    public float growthProgress(long nowMillis) {
        if (state != PlotState.GROWING && state != PlotState.READY) return 0f;
        if (crop == null) return 0f;
        long total = Math.max(1, readyAtMillis - plantedAtMillis);
        long done = Math.min(nowMillis, readyAtMillis) - plantedAtMillis;
        return Math.min(1f, Math.max(0f, done / (float) total));
    }
}
