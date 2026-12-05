package org.chrisgruber.cropfall.common.sim;

import java.util.ArrayList;
import java.util.List;

/**
 * Headless farm simulation. No LWJGL imports allowed here (server-ready rule).
 * Fixed-step tick: call {@link #tick(long)} from game loop at ~20 Hz with nowMillis.
 */
public final class FarmState {
    public static final int SAVE_VERSION = 1;
    public static final long WITHER_GRACE_SECONDS = 300;

    public final int width;
    public final int depth;
    public final Plot[][] plots;
    public long coins;
    public long xp;
    public int level = 1;
    /** Harvest produce lives here until sold. Not serialized yet (save v2 is a later wave). */
    public final Inventory inventory = new Inventory();
    /** Bumped on every visual change; renderer rebuilds mesh when this differs. Not serialized. */
    public transient long version = 0;

    public FarmState(int width, int depth, long startingCoins) {
        if (width <= 0 || depth <= 0 || width > 64 || depth > 64) {
            throw new IllegalArgumentException("farm must be 1..64 per axis");
        }
        this.width = width;
        this.depth = depth;
        this.coins = startingCoins;
        this.plots = new Plot[width][depth];
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < depth; z++) {
                plots[x][z] = new Plot(x, z);
            }
        }
    }

    public Plot plot(int x, int z) {
        if (x < 0 || z < 0 || x >= width || z >= depth) throw new IllegalArgumentException("plot out of bounds");
        return plots[x][z];
    }

    public boolean plow(int x, int z) {
        Plot p = plot(x, z);
        if (p.state != PlotState.GRASS) return false;
        p.state = PlotState.PLOWED;
        p.crop = null;
        p.watered = false;
        version++;
        return true;
    }

    public boolean plant(int x, int z, CropType crop, long nowMillis) {
        Plot p = plot(x, z);
        if (p.state != PlotState.PLOWED) return false;
        if (crop.requiredLevel > level) return false;
        if (coins < crop.seedCost) return false;
        coins -= crop.seedCost;
        p.crop = crop;
        p.state = PlotState.GROWING;
        p.plantedAtMillis = nowMillis;
        p.watered = false;
        long growMs = crop.growTimeSeconds * 1000L;
        p.readyAtMillis = nowMillis + growMs;
        p.witherAtMillis = nowMillis + growMs + WITHER_GRACE_SECONDS * 1000L;
        version++;
        return true;
    }

    public boolean water(int x, int z, long nowMillis) {
        Plot p = plot(x, z);
        if (p.state != PlotState.GROWING || p.watered) return false;
        p.watered = true;
        // Watering cuts remaining time by 25%.
        long remaining = Math.max(0, p.readyAtMillis - nowMillis);
        long saved = remaining / 4;
        p.readyAtMillis -= saved;
        p.witherAtMillis -= saved;
        version++;
        return true;
    }

    /**
     * Harvest a READY plot into the inventory, or clear a WITHERED one.
     * Returns units harvested: 1 for a ready crop, 0 otherwise (including withered clears).
     * NOTE: harvest no longer converts yield directly to coins; sell produce via {@link #sell}.
     */
    public long harvest(int x, int z, long nowMillis) {
        Plot p = plot(x, z);
        if (p.state == PlotState.READY && p.crop != null) {
            inventory.add(p.crop, 1);
            xp = saturatingAdd(xp, p.crop.xpReward);
            updateLevel();
            p.state = PlotState.PLOWED;
            p.crop = null;
            p.watered = false;
            version++;
            return 1;
        }
        if (p.state == PlotState.WITHERED) {
            // Clearing a withered plot returns it to plowed, no yield.
            p.state = PlotState.PLOWED;
            p.crop = null;
            p.watered = false;
            version++;
        }
        return 0;
    }

    /**
     * Sell {@code units} of a crop at {@code pricePerUnit} coins each (price passed in for now;
     * market pricing is a later wave). Fails cleanly: returns 0 and changes nothing when the
     * player owns fewer units, or on non-positive units / negative price. Coins use the same
     * saturating-add guard as elsewhere. Returns coins earned.
     */
    public long sell(CropType crop, long units, long pricePerUnit) {
        if (units <= 0 || pricePerUnit < 0) return 0;
        if (!inventory.remove(crop, units)) return 0;
        // Guard against overflow before the saturating add.
        long gross = pricePerUnit > Long.MAX_VALUE / units ? Long.MAX_VALUE : units * pricePerUnit;
        coins = saturatingAdd(coins, gross);
        version++;
        return gross;
    }

    /** Advance growth/wither transitions. Safe to call at 20 Hz. */
    public void tick(long nowMillis) {
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < depth; z++) {
                Plot p = plots[x][z];
                if (p.state == PlotState.GROWING && nowMillis >= p.readyAtMillis) {
                    p.state = PlotState.READY;
                    version++;
                }
                if (p.state == PlotState.READY && nowMillis >= p.witherAtMillis) {
                    p.state = PlotState.WITHERED;
                    version++;
                }
            }
        }
    }

    /** Apply offline progress between lastSavedMillis and nowMillis. */
    public void applyOfflineProgress(long lastSavedMillis, long nowMillis) {
        if (nowMillis > lastSavedMillis) {
            tick(nowMillis);
        }
    }

    public List<int[]> readyPlots() {
        List<int[]> out = new ArrayList<>();
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < depth; z++) {
                if (plots[x][z].state == PlotState.READY) out.add(new int[]{x, z});
            }
        }
        return out;
    }

    private void updateLevel() {
        // Level thresholds: level n needs n*100 cumulative xp. Simple loop, levels are small.
        while (xp >= level * 100L) {
            level++;
        }
    }

    static long saturatingAdd(long a, long b) {
        // Guard the Equilinox-class 2.1B overflow: saturate at Long.MAX_VALUE.
        if (b > 0 && a > Long.MAX_VALUE - b) return Long.MAX_VALUE;
        return a + b;
    }
}
