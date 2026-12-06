package org.chrisgruber.cropfall.client.engine;

import org.chrisgruber.cropfall.common.sim.CropType;

/** Selected tool + crop. Owned by FarmGame, rendered into the window title HUD. */
public final class InputState {
    public enum Tool { PLOW, PLANT, WATER, HARVEST, ACT }

    public Tool tool = Tool.ACT;
    public CropType crop = CropType.WHEAT;
    public int selX = 0;
    public int selZ = 0;
    public boolean hasSelection = false;
    /** True while the market sell panel overlay is open (toggled with S). */
    public boolean sellPanelOpen = false;

    public void cycleCrop(int dir) {
        CropType[] all = CropType.values();
        crop = all[(crop.ordinal() + dir + all.length) % all.length];
    }

    public String hudText(long coins, long xp, int level) {
        return "coins=" + coins + " xp=" + xp + " lvl=" + level
                + " | tool=" + tool + (tool == Tool.PLANT || tool == Tool.ACT ? " crop=" + crop : "");
    }
}
