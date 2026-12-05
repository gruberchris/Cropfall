package org.chrisgruber.cropfall.common.save;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.chrisgruber.cropfall.common.sim.FarmState;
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
        farm.applyOfflineProgress(Math.min(data.savedAtMillis, nowMillis), nowMillis);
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
