package org.chrisgruber.cropfall.common.sim;

/** Single farm plot. Mutable; owned by FarmState. Timestamps are epoch-millis. */
public final class Plot {
    public final int x;
    public final int z;
    public PlotState state = PlotState.GRASS;
    public CropType crop;
    public long plantedAtMillis;
    public boolean watered;
    public long readyAtMillis;
    public long witherAtMillis;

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
