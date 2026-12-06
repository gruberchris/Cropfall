package org.chrisgruber.cropfall.common.sim;

/**
 * Crop quality tiers determined by fertilization. Higher quality crops sell for more coins
 * and grant more XP when harvested. Quality is persisted per inventory entry in save v3.
 * 
 * <p>Quality affects:
 * <ul>
 *   <li><b>Sell price</b>: {@link #priceMultiplier()} scales the market price</li>
 *   <li><b>XP reward</b>: {@link #xpMultiplier()} scales the crop's base XP reward</li>
 * </ul>
 */
public enum CropQuality {
    /** Normal quality (unfertilized). Base price and XP. */
    NORMAL(1.0, 1.0),
    /** High quality (fertilized). +50% price, +25% XP. */
    HIGH(1.5, 1.25);
    
    private final double priceMultiplier;
    private final double xpMultiplier;
    
    CropQuality(double priceMultiplier, double xpMultiplier) {
        this.priceMultiplier = priceMultiplier;
        this.xpMultiplier = xpMultiplier;
    }
    
    /**
     * Multiplier applied to the market base price when selling this quality.
     * NORMAL = 1.0x, HIGH = 1.5x.
     */
    public double priceMultiplier() {
        return priceMultiplier;
    }
    
    /**
     * Multiplier applied to the crop's base XP reward when harvesting this quality.
     * NORMAL = 1.0x, HIGH = 1.25x.
     */
    public int xpMultiplier() {
        // Return as integer multiplier (percentage points): NORMAL=100, HIGH=125
        return (int) Math.round(xpMultiplier * 100);
    }
    
    /**
     * Calculate the sell price for one unit of this quality at the given market price.
     * Rounds to nearest long, minimum 1 coin.
     * 
     * @param basePrice the market's base price per unit (before quality scaling)
     * @return final price after applying quality multiplier
     */
    public long applyToPrice(long basePrice) {
        return Math.max(1L, Math.round(basePrice * priceMultiplier));
    }
}
