package org.chrisgruber.cropfall.common.sim;

import java.util.ArrayList;
import java.util.List;

/**
 * Headless farm simulation. No LWJGL imports allowed here (server-ready rule).
 * Fixed-step tick: call {@link #tick(long)} from game loop at ~20 Hz with nowMillis.
 * The farm starts at whatever extent it is constructed with and can grow one ring per side via
 * {@link #expand()} up to {@link #MAX_FARM_SIZE}; saves persist the current extent, so expanded
 * farms round-trip through the unchanged v2 schema with no migration.
 */
public final class FarmState {
    /**
     * Save schema version. v1: legacy shape (boolean watered flag, no moisture/inventory).
     * v2: persists per-plot moisture and the produce inventory; v1 files are migrated on load
     * (watered -> saturated/dry soil, empty inventory). See {@code SaveData.toFarmState}.
     * v3: adds per-plot fertilized flag, quality-aware inventory entries, and fertilizer bag count.
     * v4: adds the watering-can water level ({@link #canWater}) and the seed store ({@link #seeds});
     * older files migrate to a full can and an empty seed store.
     */
    public static final int SAVE_VERSION = 4;
    public static final long WITHER_GRACE_SECONDS = 300;

    /** Hard cap per axis: the constructor rejects larger farms and {@link #expand()} stops here. */
    public static final int MAX_FARM_SIZE = 64;

    /**
     * Coins charged per newly claimed tile when expanding (see {@link #expansionCost()}).
     * Calibration anchor: the first ring on a fresh 20x20 farm claims 84 tiles = 420 coins,
     * roughly two dozen wheat cycles of profit — an early-game goal, not a wall.
     */
    public static final long EXPANSION_COST_PER_TILE = 5;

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

    /**
     * Coins charged per fertilizer bag purchased via {@link #buyFertilizerBag()}. Calibration:
     * a bag upgrades one harvest to {@link CropQuality#HIGH} (+50% sell price), so it always pays
     * for itself on pumpkin (base yield 150) within a single application, while wheat (yield 25)
     * needs a few cycles — an investment decision, not a no-brainer.
     */
    public static final long FERTILIZER_BAG_PRICE = 40;

    /**
     * Water units the watering can holds when full. Every successful {@link #water} consumes one;
     * an empty can refuses to water until refilled at the pond ({@link #refillCan()}, free and
     * instant). Calibration: 20 charges cover a focused early-game session (a wheat field's first
     * rings) without micromanagement, while making the pond trip a real — if trivial — loop beat.
     */
    public static final int CAN_CAPACITY = 20;

    /**
     * Seeds per packet bought through {@link #buySeeds} from the market panel. Calibration: one
     * wheat packet (5 x 10 = 50 coins) pays for itself inside a single wheat cycle's sell value,
     * so buying ahead is an investment decision rather than a tax; the sim API takes explicit unit
     * counts and this constant is only the client-facing bundle size.
     */
    public static final int SEED_PACKET_SIZE = 5;

    /**
     * Current farm extent. NOT final: {@link #expand()} grows the farm by one ring on every side
     * (up to {@link #MAX_FARM_SIZE}) and reallocates {@link #plots}. Readers must not cache these
     * across an expand() call; the single-threaded input loop makes that a non-issue in practice.
     */
    public int width;
    public int depth;
    /**
     * Plot grid, indexed [x][z] over the CURRENT extent. The array reference is replaced by
     * {@link #expand()}; existing plots are copied (re-indexed +1 on each axis) so their world
     * positions — which the client derives from (x, z) and the centered extent formula — stay
     * bit-identical across an expansion.
     */
    public Plot[][] plots;
    public long coins;
    public long xp;
    public int level = 1;
    /** Harvest produce lives here until sold. Persisted in save v2 (see {@code SaveData}). */
    public final Inventory inventory = new Inventory();
    /**
     * Fertilizer bags held by the player. Each bag upgrades one GROWING plot's crop quality
     * by one tier when applied via {@link #fertilize(int, int)}. Persisted in save v3.
     */
    public long fertilizerBags = 0;
    /**
     * Water units left in the watering can (0..{@link #CAN_CAPACITY}). Every successful
     * {@link #water} consumes one; {@link #refillCan()} tops it back up at the pond.
     * Persisted in save v4; older saves migrate to a full can.
     */
    public int canWater = CAN_CAPACITY;
    /**
     * Seed packets held by the player, per crop (always NORMAL quality — seeds have no quality
     * tier). {@link #plant} consumes one seed of the planted crop instead of charging coins;
     * {@link #buySeeds} is the acquisition path. Persisted in save v4; older saves migrate to an
     * empty store (the player buys packets with existing coins). Reuses {@link Inventory} because
     * seeds are per-crop counts too — the quality dimension simply stays at NORMAL.
     */
    public final Inventory seeds = new Inventory();
    /**
     * Monotonic counter bumped by every state-changing sim action (plow/plant/water/harvest/
     * sell/expand, plus tick-driven ripen/wither and moisture-mirror transitions). Not serialized.
     * Rendering does NOT consult it: VulkanRenderer rebuilds the scene mesh and HUD from live
     * farm state every frame. The client's only reader is FarmGame's per-frame change check,
     * which refreshes the window title when a sim step mutated state.
     */
    public transient long version = 0;
    /**
     * End of the last processed tick interval; drives per-tick moisture decay and growth debt.
     * Not serialized: {@link #applyOfflineProgress} seeds it from savedAtMillis on load so
     * persisted state is never re-decayed for time before the save point.
     */
    private long lastTickMillis = Long.MIN_VALUE;

    public FarmState(int width, int depth, long startingCoins) {
        if (width <= 0 || depth <= 0 || width > MAX_FARM_SIZE || depth > MAX_FARM_SIZE) {
            throw new IllegalArgumentException("farm must be 1.." + MAX_FARM_SIZE + " per axis");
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

    /** True when {@link #expand()} could grow the farm: both axes have room for one more ring. */
    public boolean canExpand() {
        return width + 2 <= MAX_FARM_SIZE && depth + 2 <= MAX_FARM_SIZE;
    }

    /**
     * Coins for the next ring purchase, derived purely from the current extent — nothing extra is
     * persisted, so saves of any size round-trip through the unchanged v2 schema. A ring adds one
     * tile column/row on every side: {@code (w+2)(d+2) - w*d = 2w + 2d + 4} new tiles, each at
     * {@link #EXPANSION_COST_PER_TILE}. The cost therefore escalates with farm size (every ring
     * costs more than the last) without any hidden counter. Meaningless once {@link #canExpand()}
     * is false — callers must check that first.
     */
    public long expansionCost() {
        return EXPANSION_COST_PER_TILE * (2L * width + 2L * depth + 4L);
    }

    /**
     * Buy the next land ring: grows the farm by one tile on every side (width/depth +2) and claims
     * it as fresh GRASS soil. Existing plots are re-indexed +1 on each axis into a new grid, so
     * their world positions stay bit-identical (the client centers the extent formula on the farm)
     * and every field — state, crop, moisture, timestamps — carries over exactly.
     *
     * <p>Fails cleanly with no mutation (coins, plots, version untouched) when the farm is at the
     * {@link #MAX_FARM_SIZE} cap on either axis or coins are short of {@link #expansionCost()}.
     * On success deducts the cost and bumps {@link #version} once. Note: ring growth needs room on
     * BOTH axes, so an odd-sized farm at 63 is stuck even though one axis alone could grow — a
     * deliberate simplification (rings stay symmetric).
     */
    public boolean expand() {
        if (!canExpand()) return false;
        long cost = expansionCost();
        if (coins < cost) return false;
        coins -= cost;
        int newWidth = width + 2;
        int newDepth = depth + 2;
        // Fresh default soil everywhere first (x/z are final, so every tile needs its own object);
        // the old plots' fields then overwrite their shifted positions.
        Plot[][] grown = new Plot[newWidth][newDepth];
        for (int x = 0; x < newWidth; x++) {
            for (int z = 0; z < newDepth; z++) {
                grown[x][z] = new Plot(x, z);
            }
        }
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < depth; z++) {
                Plot old = plots[x][z];
                Plot p = grown[x + 1][z + 1]; // re-indexed +1 per axis: world positions stay exact
                p.state = old.state;
                p.crop = old.crop;
                p.plantedAtMillis = old.plantedAtMillis;
                p.moisture = old.moisture;
                p.watered = old.watered;
                p.readyAtMillis = old.readyAtMillis;
                p.witherAtMillis = old.witherAtMillis;
            }
        }
        plots = grown;
        width = newWidth;
        depth = newDepth;
        version++;
        return true;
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

    /**
     * Plant {@code crop} on a PLOWED plot by consuming ONE held seed of it — planting no longer
     * charges coins directly (seeds are bought as packets via {@link #buySeeds} first; the old
     * auto-charge is gone). The level gate is checked before the seed so an under-levelled crop
     * never eats stock. Fails cleanly with no mutation (state, seeds, coins and version untouched)
     * when the plot is not PLOWED, the crop's {@link CropType#requiredLevel} is above the farm
     * level, or the seed store holds none of that crop — the client turns the last case into a
     * "buy at market" toast. Freshly planted soil is dry: the player must water it.
     */
    public boolean plant(int x, int z, CropType crop, long nowMillis) {
        Plot p = plot(x, z);
        if (p.state != PlotState.PLOWED) return false;
        if (crop.requiredLevel > level) return false;
        if (seeds.count(crop) <= 0) return false; // no seeds held: buy packets at the market
        seeds.remove(crop, 1);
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
     * Buy {@code units} seeds of {@code crop} at {@link CropType#seedCost} each (the market
     * panel's seed shop sells packets of {@link #SEED_PACKET_SIZE}). Fails cleanly — no coins
     * deducted, no seeds added, no version bump — on non-positive unit counts or insufficient
     * coins; there is no partial purchase. This is the only way seeds enter the store.
     */
    public boolean buySeeds(CropType crop, int units) {
        if (crop == null || units <= 0) return false;
        long cost = (long) units * crop.seedCost;
        if (coins < cost) return false;
        coins -= cost;
        seeds.add(crop, units);
        version++;
        return true;
    }

    /**
     * Tops soil moisture up to {@link #MOISTURE_MAX} using one unit of watering-can water.
     * Repeatable: re-watering a partially dry GROWING plot is allowed, but watering saturated
     * soil (or any non-GROWING plot) is a no-op returning false — and so is watering with an
     * empty can ({@link #canWater} == 0), which the player refills at the pond via
     * {@link #refillCan()}. The can charge is consumed ONLY on a successful watering: every
     * refusal path leaves water, moisture and version untouched. No timestamp surgery — growth
     * speed scales with moisture continuously in {@link #tick(long)}. nowMillis is unused
     * (top-up is absolute) but kept for API stability.
     */
    public boolean water(int x, int z, long nowMillis) {
        Plot p = plot(x, z);
        if (p.state != PlotState.GROWING || p.moisture >= MOISTURE_MAX) return false;
        if (canWater <= 0) return false; // empty can: refill at the pond first
        p.moisture = MOISTURE_MAX;
        p.watered = true;
        canWater--;
        version++;
        return true;
    }

    /**
     * Refill the watering can to {@link #CAN_CAPACITY} (the pond interaction). Returns false —
     * with no mutation and no version bump — when the can is already full, so callers can tell
     * "did refill" from "was already full" for feedback purposes. Free and instant by design:
     * the cost of refilling is the walk to the pond, not coins.
     */
    public boolean refillCan() {
        if (canWater >= CAN_CAPACITY) return false;
        canWater = CAN_CAPACITY;
        version++;
        return true;
    }

    /**
     * Apply fertilizer to a GROWING plot. Consumes one fertilizer bag from inventory and marks
     * the plot as fertilized (persisted in save v3). Fertilized crops yield higher quality produce
     * when harvested (see {@link CropQuality}).
     * 
     * <p>Fails cleanly (returns false, no mutation) when:
     * <ul>
     *   <li>The plot is not GROWING</li>
     *   <li>The player has no fertilizer bags ({@link #fertilizerBags} == 0)</li>
     * </ul>
     * 
     * @param x plot X coordinate
     * @param z plot Z coordinate
     * @return true if fertilizer was applied successfully
     */
    public boolean fertilize(int x, int z) {
        Plot p = plot(x, z);
        if (p.state != PlotState.GROWING) return false;
        if (fertilizerBags <= 0) return false;
        if (p.fertilized) return false; // already fertilized
        
        fertilizerBags--;
        p.fertilized = true;
        version++;
        return true;
    }

    /**
     * Buy one fertilizer bag for {@link #FERTILIZER_BAG_PRICE} coins. Fails cleanly (returns
     * false, no mutation) when coins are insufficient — the acquisition path for bags consumed
     * by {@link #fertilize(int, int)}.
     *
     * @return true if a bag was purchased and deducted from coins
     */
    public boolean buyFertilizerBag() {
        if (coins < FERTILIZER_BAG_PRICE) return false;
        coins -= FERTILIZER_BAG_PRICE;
        fertilizerBags++;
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
     * 
     * <p>Fertilized crops yield {@link CropQuality#HIGH} quality produce (worth more when sold);
     * unfertilized crops yield {@link CropQuality#NORMAL}. Quality is persisted per inventory entry.
     */
    public long harvest(int x, int z, long nowMillis) {
        Plot p = plot(x, z);
        if (p.state == PlotState.READY && p.crop != null) {
            CropQuality quality = p.fertilized ? CropQuality.HIGH : CropQuality.NORMAL;
            inventory.add(p.crop, quality, 1);
            // Apply quality XP multiplier: NORMAL=1.0x, HIGH=1.25x.
            long xpGain = Math.round(p.crop.xpReward * quality.xpMultiplier() / 100.0);
            xp = saturatingAdd(xp, xpGain);
            updateLevel();
            p.state = PlotState.PLOWED;
            p.crop = null;
            p.moisture = 0f; // returned-to-tilled soil starts dry (save v2 persists moisture exactly)
            p.watered = false;
            p.fertilized = false; // reset for next crop
            version++;
            return 1;
        }
        if (p.state == PlotState.WITHERED) {
            // Clearing a withered plot returns it to plowed, no yield.
            p.state = PlotState.PLOWED;
            p.crop = null;
            p.moisture = 0f; // same reset as the READY branch: cleared soil reloads dry
            p.watered = false;
            p.fertilized = false;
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
     * 
     * <p>Quality-aware selling: when the inventory holds both NORMAL and HIGH quality produce,
     * this sells HIGH first (more valuable). The {@code pricePerUnit} is the base market price;
     * actual payout scales by {@link CropQuality#priceMultiplier()}.
     */
    public long sell(CropType crop, long units, long pricePerUnit) {
        if (units <= 0 || pricePerUnit < 0) return 0;
        
        // Calculate how many of each quality we'll sell (HIGH first). Must happen BEFORE the
        // removal below: after remove() the inventory only holds what is LEFT.
        long highHeld = inventory.count(crop, CropQuality.HIGH);
        long fromHigh = Math.min(units, highHeld);
        
        if (!inventory.remove(crop, units)) return 0; // not enough total
        
        long gross = grossFor(fromHigh, units - fromHigh, pricePerUnit);
        
        coins = saturatingAdd(coins, gross);
        version++;
        return gross;
    }

    /**
     * Coins earned by selling {@code fromHigh} HIGH-quality and {@code fromNormal} NORMAL-quality
     * units at the given base market price. Shared by {@link #sell} and {@link #quoteSellHeld} so
     * a HUD preview can never drift from the actual payout.
     */
    private static long grossFor(long fromHigh, long fromNormal, long pricePerUnit) {
        long highGross = CropQuality.HIGH.applyToPrice(pricePerUnit) * fromHigh;
        long normalGross = pricePerUnit * fromNormal;
        return saturatingAdd(highGross, normalGross);
    }

    /**
     * Non-mutating preview of what {@link #sellHeld(CropType, long)} would pay right now for the
     * whole held stack of {@code crop} at its current market price: 0 when the barn holds none.
     * Mirrors sell()'s HIGH-first split exactly (same helper), so the number shown in the UI is
     * bit-identical to the payout. Quality-aware: HIGH units earn
     * {@link CropQuality#priceMultiplier()} times the base price.
     */
    public long quoteSellHeld(CropType crop, long timeMillis) {
        long total = inventory.count(crop);
        if (total == 0) return 0;
        long highHeld = inventory.count(crop, CropQuality.HIGH);
        long fromHigh = Math.min(total, highHeld);
        return grossFor(fromHigh, total - fromHigh, Market.price(crop, timeMillis));
    }

    /**
     * Sell every unit held of {@code crop} at its current market price ({@link Market#price},
     * default seed). Convenience wrapper over {@link #sell}: returns coins earned, or 0 when the
     * barn holds none (no inventory change, no version bump). Quality-scaled: HIGH quality produce
     * earns {@link CropQuality#priceMultiplier()} times the base market price.
     */
    public long sellHeld(CropType crop, long timeMillis) {
        return sell(crop, inventory.count(crop), Market.price(crop, timeMillis));
    }

    /**
     * Sell every unit of every crop held at current market prices, in CropType ordinal order.
     * Returns total coins earned; 0 when the barn is empty (nothing mutates). Each crop is priced
     * independently at {@code timeMillis}, so one call is deterministic for a given (barn, time).
     * Quality-scaled: HIGH quality produce earns more per unit than NORMAL.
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
     * <p><b>Weather effects</b> (see {@link Weather}):
     * <ul>
     *   <li><b>RAIN</b>: GROWING plots' moisture is topped to max every tick; growth speed gets a 
     *       +25% bonus on top of moisture-based scaling.</li>
     *   <li><b>DROUGHT</b>: Moisture decays 2x faster than normal.</li>
     *   <li><b>STORM</b>: READY crops have a 10% chance per second of withering (checked each tick).</li>
     * </ul>
     * 
     * <p>Mechanics per GROWING plot per tick interval [max(lastTick, plantedAt), now]:
     * <ol>
     *   <li>State transitions are checked FIRST against the current (already debt-adjusted)
     *       timestamps. A crop whose ready time has passed ripens before this interval's
     *       decay/debt is applied — this keeps exact-boundary ticks deterministic and the
     *       wither-grace rules bit-for-bit intact.</li>
     *   <li>Moisture decays linearly (clamped to 0) while GROWING only, scaled by weather.</li>
     *   <li>Growth speed scales linearly with post-decay moisture between
     *       {@link #GROWTH_SCALE_DRY} and {@link #GROWTH_SCALE_WET}, plus weather bonus. Time lost 
     *       versus nominal pace is added as "debt" to readyAtMillis/witherAtMillis (equally, so the 
     *       grace window stays relative to actual ripening). Wet soil at fine tick granularity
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
        Weather.State weather = Weather.state(nowMillis);
        
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < depth; z++) {
                Plot p = plots[x][z];
                if (p.state == PlotState.GROWING && nowMillis >= p.readyAtMillis) {
                    p.state = PlotState.READY;
                    version++;
                }
                
                // Storm wither risk: READY crops have a chance to wither early during storms.
                if (weather == Weather.State.STORM && p.state == PlotState.READY) {
                    // 10% chance per second of exposure; tick is ~50ms, so scale by dt.
                    long dt = nowMillis - Math.max(lastTickMillis, p.plantedAtMillis);
                    if (dt > 0) {
                        float witherChance = Weather.STORM_WITHER_CHANCE_PER_SECOND * (dt / 1000.0f);
                        // Deterministic pseudo-random based on plot position and time.
                        long hash = (x * 73856093L) ^ (z * 19349663L) ^ nowMillis;
                        hash = (hash >>> 16) ^ hash;
                        hash *= 0x45d9f3bL;
                        hash = (hash >>> 16) ^ hash;
                        float roll = (hash & 0x7fffffff) / (float) 0x7fffffff;
                        if (roll < witherChance) {
                            p.state = PlotState.WITHERED;
                            version++;
                        }
                    }
                }
                
                if (p.state == PlotState.READY && nowMillis >= p.witherAtMillis) {
                    p.state = PlotState.WITHERED;
                    version++;
                }
                if (p.state != PlotState.GROWING) continue;

                // Interval since the last processed tick, but never before this crop existed.
                long dt = nowMillis - Math.max(lastTickMillis, p.plantedAtMillis);
                if (dt <= 0) continue;

                // Weather: RAIN tops moisture to max every tick.
                float m;
                if (weather == Weather.State.RAIN) {
                    m = MOISTURE_MAX; // free watering
                } else {
                    // DROUGHT doubles decay rate.
                    float decayMult = (weather == Weather.State.DROUGHT) 
                            ? Weather.DROUGHT_DECAY_MULTIPLIER : 1.0f;
                    m = p.moisture - MOISTURE_DECAY_PER_MILLI * dt * decayMult;
                }
                
                if (m < MOISTURE_EPSILON) m = 0f; // snap out of float dust
                boolean wasWet = p.watered;
                p.moisture = m;
                p.watered = m > 0f; // legacy mirror for client/server rendering
                if (wasWet != p.watered) version++;

                // Growth speed: moisture-based scaling + weather bonus.
                float scale = GROWTH_SCALE_DRY + (GROWTH_SCALE_WET - GROWTH_SCALE_DRY) * (m / MOISTURE_MAX);
                if (weather == Weather.State.RAIN) {
                    scale *= Weather.RAIN_GROWTH_BONUS; // +25% during rain
                }
                long debt = (long) (dt * (1f - scale)); // >= 0 since scale <= GROWTH_SCALE_WET (or rain bonus)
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
