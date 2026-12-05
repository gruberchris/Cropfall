package org.chrisgruber.cropfall.common.save;

import java.util.ArrayList;
import java.util.List;
import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.chrisgruber.cropfall.common.sim.Plot;
import org.chrisgruber.cropfall.common.sim.PlotState;

/** Versioned DTO for atomic JSON saves. */
public final class SaveData {
    public int version = FarmState.SAVE_VERSION;
    public int width;
    public int depth;
    public long coins;
    public long xp;
    public int level;
    public long savedAtMillis;
    public List<PlotDto> plots = new ArrayList<>();

    public static final class PlotDto {
        public int x;
        public int z;
        public PlotState state;
        public CropType crop;
        public long plantedAtMillis;
        public boolean watered;
        public long readyAtMillis;
        public long witherAtMillis;
    }

    public static SaveData from(FarmState farm, long nowMillis) {
        SaveData s = new SaveData();
        s.width = farm.width;
        s.depth = farm.depth;
        s.coins = farm.coins;
        s.xp = farm.xp;
        s.level = farm.level;
        s.savedAtMillis = nowMillis;
        for (int x = 0; x < farm.width; x++) {
            for (int z = 0; z < farm.depth; z++) {
                Plot p = farm.plots[x][z];
                PlotDto d = new PlotDto();
                d.x = x;
                d.z = z;
                d.state = p.state;
                d.crop = p.crop;
                d.plantedAtMillis = p.plantedAtMillis;
                d.watered = p.watered;
                d.readyAtMillis = p.readyAtMillis;
                d.witherAtMillis = p.witherAtMillis;
                s.plots.add(d);
            }
        }
        return s;
    }

    public FarmState toFarmState() {
        if (version != FarmState.SAVE_VERSION) {
            throw new IllegalStateException("unsupported save version " + version);
        }
        FarmState farm = new FarmState(width, depth, coins);
        farm.xp = xp;
        farm.level = Math.max(1, level);
        for (PlotDto d : plots) {
            Plot p = farm.plot(d.x, d.z);
            p.state = d.state;
            p.crop = d.crop;
            p.plantedAtMillis = d.plantedAtMillis;
            p.watered = d.watered;
            // Save v1 has no moisture field. Derive initial moisture from the legacy flag so
            // loaded soil matches the serialized view (wet save -> saturated soil). Real
            // moisture persistence lands with save v2; schema stays untouched here.
            p.moisture = d.watered ? FarmState.MOISTURE_MAX : 0f;
            p.readyAtMillis = d.readyAtMillis;
            p.witherAtMillis = d.witherAtMillis;
        }
        return farm;
    }
}
