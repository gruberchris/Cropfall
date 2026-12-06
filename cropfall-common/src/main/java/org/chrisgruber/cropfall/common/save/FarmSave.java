package org.chrisgruber.cropfall.common.save;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.chrisgruber.cropfall.common.sim.Plot;
import org.chrisgruber.cropfall.common.sim.PlotState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Atomic versioned saves: write to .tmp, fsync-ish flush, then atomic rename.
 * Keeps a single .bak of the previous good save. Never writes on the render thread.
 */
public final class FarmSave {
    private static final Logger log = LoggerFactory.getLogger(FarmSave.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private FarmSave() {}

    public static void save(FarmState farm, Path slot, long nowMillis) throws IOException {
        SaveData data = SaveData.from(farm, nowMillis);
        String json = GSON.toJson(data);
        Path tmp = slot.resolveSibling(slot.getFileName() + ".tmp");
        Path bak = slot.resolveSibling(slot.getFileName() + ".bak");
        Files.writeString(tmp, json, StandardCharsets.UTF_8);
        if (Files.exists(slot)) {
            Files.copy(slot, bak, StandardCopyOption.REPLACE_EXISTING);
        }
        try {
            Files.move(tmp, slot, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException atomicFail) {
            log.warn("atomic move not supported, falling back to replace", atomicFail);
            Files.move(tmp, slot, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static FarmState load(Path slot, long nowMillis) throws IOException {
        String json = Files.readString(slot, StandardCharsets.UTF_8);
        SaveData data = GSON.fromJson(json, SaveData.class);
        FarmState farm = data.toFarmState();
        // Clamp the offline baseline to nowMillis: a corrupt future-dated savedAtMillis (e.g.
        // Long.MAX_VALUE) must not seed the tick baseline beyond any real clock, which would
        // freeze decay/debt/ripening forever (every live tick would see dt <= 0).
        long savedBaseline = Math.min(data.savedAtMillis, nowMillis);
        farm.applyOfflineProgress(savedBaseline, nowMillis);

        // Offline wither fairness: the 5-minute READY grace must not burn while the player is
        // away. The offline tick can (a) wither a plot that was READY at save time once its
        // deadline passed, or (b) ripen a GROWING crop and wither it in the same iteration when
        // readyAt + grace already lies in the past — both happen with zero chance to harvest.
        // Any plot that was NOT yet WITHERED in the save and ends up WITHERED after the tick is
        // restored to READY with its deadline pushed forward by the offline duration, so the
        // remaining grace survives intact (a crop ripening offline always keeps a full grace).
        // Plots already WITHERED at save time stay WITHERED: the player saw them that way.
        long offlineMs = nowMillis - savedBaseline;
        if (offlineMs > 0 && data.plots != null) {
            for (SaveData.PlotDto d : data.plots) {
                if (d.state == PlotState.WITHERED) continue; // already withered in the save
                Plot p = farm.plot(d.x, d.z);
                if (p.state == PlotState.WITHERED) {
                    p.state = PlotState.READY;
                    p.witherAtMillis += offlineMs;
                    farm.version++;
                }
            }
        }
        return farm;
    }

    /** Try primary slot, fall back to .bak. Throws if both are unreadable. */
    public static FarmState loadWithBackup(Path slot, long nowMillis) throws IOException {
        try {
            return load(slot, nowMillis);
        } catch (IOException | RuntimeException primaryFail) {
            Path bak = slot.resolveSibling(slot.getFileName() + ".bak");
            log.warn("primary save unreadable, trying backup", primaryFail);
            return load(bak, nowMillis);
        }
    }
}
