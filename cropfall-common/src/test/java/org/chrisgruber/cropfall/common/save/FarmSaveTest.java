package org.chrisgruber.cropfall.common.save;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.chrisgruber.cropfall.common.sim.PlotState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FarmSaveTest {
    @Test
    void roundtripAndOfflineProgress(@TempDir Path dir) throws Exception {
        Path slot = dir.resolve("farm.save.json");
        FarmState farm = new FarmState(3, 3, 200);
        farm.plow(0, 0);
        farm.plant(0, 0, CropType.WHEAT, 0);
        FarmSave.save(farm, slot, 0);
        assertTrue(java.nio.file.Files.exists(slot));
        // Reload 61s later: wheat (60s) should be READY via offline progress.
        FarmState loaded = FarmSave.loadWithBackup(slot, 61_000);
        assertEquals(PlotState.READY, loaded.plot(0, 0).state);
        assertEquals(farm.coins, loaded.coins);
    }

    @Test
    void corruptPrimaryFallsBackToBackup(@TempDir Path dir) throws Exception {
        Path slot = dir.resolve("farm.save.json");
        FarmState farm = new FarmState(2, 2, 200);
        FarmSave.save(farm, slot, 0);
        FarmSave.save(farm, slot, 1); // second save creates .bak
        java.nio.file.Files.writeString(slot, "not-json{{{");
        FarmState loaded = FarmSave.loadWithBackup(slot, 1);
        assertEquals(2, loaded.width);
    }
}
