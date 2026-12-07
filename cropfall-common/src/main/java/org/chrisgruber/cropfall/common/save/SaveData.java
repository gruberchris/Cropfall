package org.chrisgruber.cropfall.common.save;

import java.util.ArrayList;
import java.util.List;
import org.chrisgruber.cropfall.common.sim.CropQuality;
import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.chrisgruber.cropfall.common.sim.Plot;
import org.chrisgruber.cropfall.common.sim.PlotState;

/**
 * Versioned DTO for atomic JSON saves.
 *
 * <p>Schema history:
 * <ul>
 *   <li><b>v1</b> (legacy): plots carry a boolean {@code watered} flag only — no moisture, no
 *       inventory. Migrated on load: watered -> saturated soil, dry -> empty; inventory starts
 *       empty.</li>
 *   <li><b>v2</b>: adds per-plot {@code moisture} (float 0..{@link FarmState#MOISTURE_MAX}) and an
 *       {@code inventory} array of {@code {"crop": "<CropType name>", "units": n}} entries in
 *       CropType ordinal order, written only for crops with units &gt; 0. The legacy
 *       {@code watered} flag is still emitted as a derived convenience ({@code moisture > 0}) for
 *       old tooling, but loading ignores it: the mirror is always re-derived from moisture.</li>
 *   <li><b>v3</b>: adds per-plot {@code fertilized} boolean and quality-aware inventory entries 
 *       with optional {@code "quality": "NORMAL"|"HIGH"} field (defaults to NORMAL when absent for 
 *       v2 compatibility). Also persists {@code fertilizerBags} count at the top level.</li>
 *   <li><b>v4</b>: adds the watering-can water level ({@code canWater}, 0..CAN_CAPACITY; values
 *       outside that range are clamped on load) and a {@code seeds} list of seed-packet counts
 *       (same tolerant entry shape as the produce inventory; the quality field is ignored — seeds
 *       are always NORMAL). Older files migrate to a FULL can and an EMPTY seed store — the
 *       mechanics arrive with old saves stocked/wallet-ready, never punishing progress.</li>
 * </ul>
 *
 * <p>Farm expansion ({@link FarmState#expand()}) needs NO schema change: {@code width}/{@code depth}
 * already persist the current extent and every tile (including freshly claimed GRASS ring tiles)
 * gets a plot row, so an expanded farm saves and reloads at its grown size with all plot state
 * intact. Older, smaller saves simply load at their recorded extent.
 *
 * <p>Load tolerance (corrupt saves must never crash the loader): missing/empty inventory is fine
 * (v1 files) and explicit JSON nulls for {@code plots}/{@code inventory} are tolerated, unknown
 * crop names are skipped, non-positive units are skipped (not clamped — a
 * negative count is corrupt data, zero is a no-op anyway), and moisture values outside
 * 0..{@link FarmState#MOISTURE_MAX} (including NaN) are sanitized into that range. Versions below
 * 1 or above {@link FarmState#SAVE_VERSION} are rejected with {@link IllegalStateException};
 * {@code FarmSave.loadWithBackup}'s .bak fallback keeps corrupt/future saves recoverable.
 */
public final class SaveData {
    public int version = FarmState.SAVE_VERSION;
    public int width;
    public int depth;
    public long coins;
    public long xp;
    public int level;
    public long savedAtMillis;
    public List<PlotDto> plots = new ArrayList<>();
    /** Produce counts, v2 only. Absent (v1 files) or empty -> empty inventory after load. */
    public List<InventoryEntryDto> inventory = new ArrayList<>();
    /** Fertilizer bags held by player, v3 only. Absent in v1/v2 -> 0 after load. */
    public long fertilizerBags = 0;
    /**
     * Watering-can water level, v4 only. Absent in older files (Gson keeps this initializer) or
     * out of range -> clamped into [0, {@link FarmState#CAN_CAPACITY}] on load; pre-v4 files get
     * a full can via the version check in {@link #toFarmState}.
     */
    public int canWater = FarmState.CAN_CAPACITY;
    /**
     * Seed-packet counts held by the player, v4 only. Same entry shape as {@link #inventory}
     * (the quality field is ignored on load — seeds are always NORMAL). Absent/null in older or
     * hand-edited files -> empty seed store after load.
     */
    public List<InventoryEntryDto> seeds = new ArrayList<>();

    public static final class PlotDto {
        public int x;
        public int z;
        public PlotState state;
        public CropType crop;
        public long plantedAtMillis;
        /** Legacy flag (v1). v2 writes it derived from moisture and ignores it on load. */
        public boolean watered;
        /** Soil moisture 0..MOISTURE_MAX, v2 only. Absent in v1 files (Gson default: 0). */
        public float moisture;
        public long readyAtMillis;
        public long witherAtMillis;
        /** Fertilized flag, v3 only. Absent in v1/v2 -> false after load. */
        public boolean fertilized;
    }

    /** One inventory row: crop name + unit count + optional quality (v3). Unknown names skipped on load. */
    public static final class InventoryEntryDto {
        public String crop;
        public long units;
        /** Quality tier, v3 only. Absent or null -> NORMAL (v2 compatibility). */
        public String quality;
    }

    public static SaveData from(FarmState farm, long nowMillis) {
        SaveData s = new SaveData();
        s.width = farm.width;
        s.depth = farm.depth;
        s.coins = farm.coins;
        s.xp = farm.xp;
        s.level = farm.level;
        s.savedAtMillis = nowMillis;
        s.fertilizerBags = farm.fertilizerBags;
        s.canWater = farm.canWater;
        for (int x = 0; x < farm.width; x++) {
            for (int z = 0; z < farm.depth; z++) {
                Plot p = farm.plots[x][z];
                PlotDto d = new PlotDto();
                d.x = x;
                d.z = z;
                d.state = p.state;
                d.crop = p.crop;
                d.plantedAtMillis = p.plantedAtMillis;
                d.moisture = p.moisture;
                // Legacy convenience for old tooling: derived from moisture, never trusted on load.
                d.watered = p.moisture > 0f;
                d.readyAtMillis = p.readyAtMillis;
                d.witherAtMillis = p.witherAtMillis;
                d.fertilized = p.fertilized;
                s.plots.add(d);
            }
        }
        // Deterministic ordinal order; zero-count crops are omitted to keep saves compact.
        // v3: emit separate entries for NORMAL and HIGH quality when both are held.
        for (CropType crop : CropType.values()) {
            long normalUnits = farm.inventory.count(crop, CropQuality.NORMAL);
            if (normalUnits > 0) {
                InventoryEntryDto e = new InventoryEntryDto();
                e.crop = crop.name();
                e.units = normalUnits;
                e.quality = CropQuality.NORMAL.name();
                s.inventory.add(e);
            }
            long highUnits = farm.inventory.count(crop, CropQuality.HIGH);
            if (highUnits > 0) {
                InventoryEntryDto e = new InventoryEntryDto();
                e.crop = crop.name();
                e.units = highUnits;
                e.quality = CropQuality.HIGH.name();
                s.inventory.add(e);
            }
        }
        // v4: seed packets, same deterministic ordinal order and zero-omission as produce. The
        // quality field stays null — seeds have no quality tier and the loader ignores it anyway.
        for (CropType crop : CropType.values()) {
            long held = farm.seeds.count(crop);
            if (held > 0) {
                InventoryEntryDto e = new InventoryEntryDto();
                e.crop = crop.name();
                e.units = held;
                s.seeds.add(e);
            }
        }
        return s;
    }

    public FarmState toFarmState() {
        if (version < 1 || version > FarmState.SAVE_VERSION) {
            throw new IllegalStateException("unsupported save version " + version);
        }
        FarmState farm = new FarmState(width, depth, coins);
        farm.xp = xp;
        farm.level = Math.max(1, level);
        // v3: load fertilizer bags (absent in v1/v2 -> 0).
        if (version >= 3) {
            farm.fertilizerBags = Math.max(0, fertilizerBags);
        }
        // v4: load the watering-can level. Pre-v4 files migrate to a FULL can (the mechanic
        // arrives stocked, never punishing old saves); v4 values are clamped into range so a
        // corrupt negative/oversized number can neither grant infinite water nor break the HUD.
        farm.canWater = version >= 4
                ? Math.max(0, Math.min(FarmState.CAN_CAPACITY, canWater))
                : FarmState.CAN_CAPACITY;
        // Explicit JSON nulls overwrite the field initializers with null (Gson behavior), so both
        // collections are guarded: null plots -> constructor-default all-GRASS farm at saved
        // width/depth; null inventory -> empty. Tolerant load, not a .bak fallback trigger.
        if (plots != null) {
            for (PlotDto d : plots) {
                Plot p = farm.plot(d.x, d.z);
                p.state = d.state;
                p.crop = d.crop;
                p.plantedAtMillis = d.plantedAtMillis;
                if (version == 1) {
                    // v1 migration: no moisture field existed. Derive it from the legacy flag so
                    // loaded soil matches the serialized view (wet save -> saturated soil).
                    p.moisture = d.watered ? FarmState.MOISTURE_MAX : 0f;
                } else {
                    p.moisture = sanitizeMoisture(d.moisture);
                }
                // The wet mirror is always derived from moisture, never trusted from the file.
                p.watered = p.moisture > 0f;
                p.readyAtMillis = d.readyAtMillis;
                p.witherAtMillis = d.witherAtMillis;
                // v3: load fertilized flag (absent in v1/v2 -> false).
                if (version >= 3) {
                    p.fertilized = d.fertilized;
                }
            }
        }
        if (inventory != null) {
            for (InventoryEntryDto e : inventory) {
                CropType crop = parseCrop(e.crop);
                if (crop == null || e.units <= 0) continue; // unknown names and non-positive units skipped
                // v3: parse quality field (absent/null -> NORMAL for v2 compatibility).
                CropQuality quality = CropQuality.NORMAL;
                if (version >= 3 && e.quality != null) {
                    try {
                        quality = CropQuality.valueOf(e.quality);
                    } catch (IllegalArgumentException ignored) {
                        // Unknown quality name -> default to NORMAL.
                    }
                }
                farm.inventory.add(crop, quality, e.units);
            }
        }
        // v4: load the seed store with the same tolerance as produce (unknown crop names and
        // non-positive units skipped; explicit JSON null tolerated). Pre-v4 files simply have no
        // seeds key, leaving the store empty — the player buys packets with existing coins.
        if (version >= 4 && seeds != null) {
            for (InventoryEntryDto e : seeds) {
                CropType crop = parseCrop(e.crop);
                if (crop == null || e.units <= 0) continue;
                farm.seeds.add(crop, e.units); // always NORMAL: the quality field is ignored here
            }
        }
        return farm;
    }

    /** Clamp persisted moisture into 0..MOISTURE_MAX; NaN/negative/zero collapse to dry soil. */
    private static float sanitizeMoisture(float m) {
        if (Float.isNaN(m) || m <= 0f) return 0f;
        return Math.min(m, FarmState.MOISTURE_MAX);
    }

    /** Exact enum-name lookup; null for unknown names so corrupt entries are skipped, not fatal. */
    private static CropType parseCrop(String name) {
        if (name == null) return null;
        for (CropType crop : CropType.values()) {
            if (crop.name().equals(name)) return crop;
        }
        return null;
    }
}
