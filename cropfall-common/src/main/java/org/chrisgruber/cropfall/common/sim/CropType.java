package org.chrisgruber.cropfall.common.sim;

/** Crop definitions for MVP. Times are in seconds at 1x speed. */
public enum CropType {
    WHEAT(10, 60, 25, 10, 1, "Wheat"),
    CARROT(25, 180, 60, 25, 2, "Carrot"),
    PUMPKIN(60, 420, 150, 60, 3, "Pumpkin");

    public final long seedCost;
    public final long growTimeSeconds;
    public final long yieldCoins;
    public final long xpReward;
    public final int requiredLevel;
    public final String displayName;

    CropType(long seedCost, long growTimeSeconds, long yieldCoins, long xpReward, int requiredLevel, String displayName) {
        this.seedCost = seedCost;
        this.growTimeSeconds = growTimeSeconds;
        this.yieldCoins = yieldCoins;
        this.xpReward = xpReward;
        this.requiredLevel = requiredLevel;
        this.displayName = displayName;
    }
}
