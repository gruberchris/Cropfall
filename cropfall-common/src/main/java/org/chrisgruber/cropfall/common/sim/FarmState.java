package org.chrisgruber.cropfall.common.sim;

import java.util.ArrayList;
import java.util.List;

/**
 * Headless farm simulation. No LWJGL imports allowed here (server-ready rule).
 * Fixed-step tick: call {@link #tick(long)} from game loop at ~20 Hz with nowMillis.
 */
public final class FarmState {
    /**
     * Save schema version. v1: legacy shape (boolean watered flag, no moisture/inventory).
     * v2: persists per-plot moisture and the produce inventory; v1 files are migrated on load
     * (watered -> saturated/dry soil, empty inventory). See {@code SaveData.toFarmState}.
     */
    public static final int SAVE_VERSION = 2;
    public static final long WITHER_GRACE_SECONDS = 300;

    /** Soil moisture scale: 0 (bone dry) .. MOISTURE_MAX (saturated). */
    public static final float MOISTURE_MAX = 100f;
    /** Linear decay: saturated soil dries to empty in ~3 game-hours of sim time. */
    public static final long MOISTURE_DRY_SECONDS = 3 * 3600;
    /** Moisture lost per simulated millisecond while GROWING (MOISTURE_MAX / dry seconds). */
    static final float MOISTURE_DECAY_PER_MILLI = MOISTURE_MAX / (float) (MOISTURE_DRY_SECONDS * 1000L);
    /** Below this residual, snap to exactly 0 so float dust can't keep soil "wet" forever. */
    static final float MOISTURE_EPSILON = 0.01f;
    /** Growth speed multiplier on fully dry soil: crops greatly slow (4x longer) but never stall outright. */
    public static final float GROWTH_SCALE_DRY = 0.25f;
    /** Growth speed multiplier on saturated soil: nominal growTimeSeconds pace. */
    public static final float GROWTH_SCALE_WET = 1.0f;

    public final int width;
    public final int depth;
    public final Plot[][] plots;
    public long coins;
    public long xp;
    public int level = 1;
    /** Harvest produce lives here until sold. Persisted in save v2 (see {@code SaveData}). */
    public final Inventory inventory = new Inventory();
    /** Bumped on every visual change; renderer rebuilds mesh when this differs. Not serialized. */
    public transient long version = 0;
    /**
     * End of the last processed tick interval; drives per-tick moisture decay and growth debt.
     * Not serialized: {@link #applyOfflineProgress} seeds it from savedAtMillis on load so
     * persisted state is never re-decayed for time before the save point.
     */
    private long lastTickMillis = Long.MIN_VALUE;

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
        p.moisture = 0f;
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
        p.moisture = 0f; // freshly tilled soil is dry; the player must water it
        p.watered = false;
        long growMs = crop.growTimeSeconds * 1000L;
        p.readyAtMillis = nowMillis + growMs;
        p.witherAtMillis = nowMillis + growMs + WITHER_GRACE_SECONDS * 1000L;
        version++;
        return true;
    }

    /**
     * Tops soil moisture up to {@link #MOISTURE_MAX}. Repeatable: re-watering a partially
     * dry GROWING plot is allowed, but watering saturated soil (or any non-GROWING plot)
     * is a no-op returning false. No timestamp surgery anymore — growth speed scales with
     * moisture continuously in {@link #tick(long)} instead of the old one-shot 25% cut.
     * nowMillis is unused (top-up is absolute) but kept for API stability.
     */
    public boolean water(int x, int z, long nowMillis) {
        Plot p = plot(x, z);
        if (p.state != PlotState.GROWING || p.moisture >= MOISTURE_MAX) return false;
        p.moisture = MOISTURE_MAX;
        p.watered = true;
        version++;
        return true;
    }

    /**
     * Harvest a READY plot into the inventory, or clear a WITHERED one.
     * Returns units harvested: 1 for a ready crop, 0 otherwise (including withered clears).
     * NOTE: harvest no longer converts yield directly to coins; sell produce via {@link #sell}.
     * Both outcomes return the plot to PLOWED and reset soil moisture to exactly 0 (with the
     * legacy mirror cleared alongside): residual moisture from the finished crop must not
     * survive onto freshly tilled soil, or a save v2 round-trip would reload it "wet".
     */
    public long harvest(int x, int z, long nowMillis) {
        Plot p = plot(x, z);
        if (p.state == PlotState.READY && p.crop != null) {
            inventory.add(p.crop, 1);
            xp = saturatingAdd(xp, p.crop.xpReward);
            updateLevel();
            p.state = PlotState.PLOWED;
            p.crop = null;
            p.moisture = 0f; // returned-to-tilled soil starts dry (save v2 persists moisture exactly)
            p.watered = false;
            version++;
            return 1;
        }
        if (p.state == PlotState.WITHERED) {
            // Clearing a withered plot returns it to plowed, no yield.
            p.state = PlotState.PLOWED;
            p.crop = null;
            p.moisture = 0f; // same reset as the READY branch: cleared soil reloads dry
            p.watered = false;
            version++;
        }
        return 0;
    }

    /**
     * Sell {@code units} of a crop at {@code pricePerUnit} coins each. Callers pass the current
     * market price from {@link Market}; {@link #sellHeld} and {@link #sellEverything} wire that
     * up for whole-stack sales. Fails cleanly: returns 0 and changes nothing when the player owns
     * fewer units, or on non-positive units / negative price. Coins use the same saturating-add
     * guard as elsewhere. Returns coins earned.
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

    /**
     * Sell every unit held of {@code crop} at its current market price ({@link Market#price},
     * default seed). Convenience wrapper over {@link #sell}: returns coins earned, or 0 when the
     * barn holds none (no inventory change, no version bump).
     */
    public long sellHeld(CropType crop, long timeMillis) {
        return sell(crop, inventory.count(crop), Market.price(crop, timeMillis));
    }

    /**
     * Sell every unit of every crop held at current market prices, in CropType ordinal order.
     * Returns total coins earned; 0 when the barn is empty (nothing mutates). Each crop is priced
     * independently at {@code timeMillis}, so one call is deterministic for a given (barn, time).
     */
    public long sellEverything(long timeMillis) {
        long total = 0;
        for (CropType crop : CropType.values()) {
            total += sellHeld(crop, timeMillis);
        }
        return total;
    }

    /**
     * Advance moisture decay, growth-rate scaling and state transitions. Safe to call at 20 Hz.
     *
     * <p>Mechanics per GROWING plot per tick interval [max(lastTick, plantedAt), now]:
     * <ol>
     *   <li>State transitions are checked FIRST against the current (already debt-adjusted)
     *       timestamps. A crop whose ready time has passed ripens before this interval's
     *       decay/debt is applied — this keeps exact-boundary ticks deterministic and the
     *       wither-grace rules bit-for-bit intact.</li>
     *   <li>Moisture decays linearly (clamped to 0) while GROWING only.</li>
     *   <li>Growth speed scales linearly with post-decay moisture between
     *       {@link #GROWTH_SCALE_DRY} and {@link #GROWTH_SCALE_WET}. Time lost versus nominal
     *       pace is added as "debt" to readyAtMillis/witherAtMillis (equally, so the grace
     *       window stays relative to actual ripening). Wet soil at fine tick granularity
     *       accrues ~0 debt, i.e. nominal growTimeSeconds; dry soil takes ~4x longer.</li>
     * </ol>
     *
     * <p>Approximation notes (documented choices):
     * <ul>
     *   <li>A crop that would ripen mid-interval ripens at the next boundary check — bounded
     *       by one tick of dt. Debt is truncated to whole millis per tick.</li>
     *   <li>Coarse/offline ticks (e.g. a single large {@link #applyOfflineProgress} jump)
     *       under-apply dry slowdown: a crop past its nominal readyAt ripens immediately via
     *       rule 1. That is deliberate — it guarantees a dry crop never withers beyond the
     *       existing grace rules (READY → WITHER_GRACE_SECONDS → WITHERED). Persisted moisture
     *       (save v2) decays only over [savedAt, now] thanks to the baseline seeding in
     *       {@link #applyOfflineProgress}, so offline soil state starts from the exact saved value.</li>
     *   <li>Deterministic: only float/long arithmetic on passed-in nowMillis; no wall clock.</li>
     * </ul>
     */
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
                if (p.state != PlotState.GROWING) continue;

                // Interval since the last processed tick, but never before this crop existed.
                long dt = nowMillis - Math.max(lastTickMillis, p.plantedAtMillis);
                if (dt <= 0) continue;

                float m = p.moisture - MOISTURE_DECAY_PER_MILLI * dt;
                if (m < MOISTURE_EPSILON) m = 0f; // snap out of float dust
                boolean wasWet = p.watered;
                p.moisture = m;
                p.watered = m > 0f; // legacy mirror for client/server rendering
                if (wasWet != p.watered) version++;

                float scale = GROWTH_SCALE_DRY + (GROWTH_SCALE_WET - GROWTH_SCALE_DRY) * (m / MOISTURE_MAX);
                long debt = (long) (dt * (1f - scale)); // >= 0 since scale <= GROWTH_SCALE_WET
                if (debt > 0) {
                    p.readyAtMillis += debt;
                    p.witherAtMillis += debt; // keep grace relative to actual ripening
                }
            }
        }
        lastTickMillis = Math.max(lastTickMillis, nowMillis);
    }

    /**
     * Apply offline progress between lastSavedMillis and nowMillis. Seeds the tick baseline to
     * {@code max(lastTickMillis, lastSavedMillis)} first, then delegates to a single
     * {@link #tick(long)}: moisture decays for still-growing plots and crops follow the normal
     * ripen/wither rules (see tick's approximation notes). The seeding is what makes offline
     * progress correct once state is persisted (save v2 keeps exact moisture): decay and growth
     * debt apply only to [lastSaved, now], never re-applying time already reflected in the
     * loaded values. Live-play {@link #tick(long)} semantics are untouched.
     */
    public void applyOfflineProgress(long lastSavedMillis, long nowMillis) {
        lastTickMillis = Math.max(lastTickMillis, lastSavedMillis);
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
