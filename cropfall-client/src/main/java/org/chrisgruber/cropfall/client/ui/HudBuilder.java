package org.chrisgruber.cropfall.client.ui;

import java.util.ArrayList;
import java.util.List;
import org.chrisgruber.cropfall.client.engine.InputState;
import org.chrisgruber.cropfall.client.engine.InputState.Tool;
import org.chrisgruber.cropfall.client.graphics.FarmMeshBuilder;
import org.chrisgruber.cropfall.common.sim.CropQuality;
import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.chrisgruber.cropfall.common.sim.Market;
import org.chrisgruber.cropfall.common.sim.Plot;
import org.chrisgruber.cropfall.common.sim.PlotState;
import org.chrisgruber.cropfall.common.sim.Weather;

/**
 * Procedural in-engine 2D HUD builder.
 * Generates orthographic screen-space quads for:
 * - Top status bar: Coins, Level & XP progress, Active Tool mode, and Day/Night Clock
 * - Bottom-left: Active Seed & Crop selector card + watering-can gauge (Tier-1 #1)
 * - Bottom-center: 5-slot interactive hotbar + Quick Controls legend strip
 * - Bottom-right: Selected Plot inspector card (status, crop, soil moisture + needs-water cue, timer, action prompt)
 * - Center overlay (only while open): Market sell panel with per-crop prices and click-to-sell rows
 */
public final class HudBuilder {
    public static final int SLOT_W = 84;
    public static final int SLOT_H = 74;
    public static final int SLOT_GAP = 12;
    public static final int TOTAL_SLOTS = 5;
    public static final int HOTBAR_TOTAL_W = TOTAL_SLOTS * SLOT_W + (TOTAL_SLOTS - 1) * SLOT_GAP;

    /**
     * Vertex budget for one HUD build. Raised 1200 -> 1600 with the market sell panel, then
     * 1600 -> 2048 after measurement: the old "~820-quad base + ~470 panel ~= 1290" estimate was
     * wrong (measured baseline is 855). Then 2048 -> 3584 for the A3.12 motion layers, which add
     * a bounded but large worst case on top of the static HUD: TOAST_MAX toasts x (backing +
     * TOAST_MAX_CHARS text) plus LABEL_MAX floating labels x LABEL_MAX_CHARS plus SLOT_COUNT slot
     * pulses — the vector font costs up to 7 quads per character ('Q'). Then 3584 -> 5120 with
     * Tier-1 #2, which both grew the static HUD (seed-shop section in the sell panel, seed-count
     * line on the seed card) and exposed that the motion pin had never measured toast geometry at
     * all: a just-pushed toast sits at fade-in alpha 0 and zero-alpha toasts are skipped, so the
     * saturation test must age the motion state before building (see its javadoc). Measured worst
     * cases — all pinned by HudBuilderTest's saturation tests, which any future HUD addition must
     * re-run and re-measure against:
     * <ul>
     *   <li>Honest reachable state (static HUD) — 64x64 farm, coins 12,345,678, level 99, ACT tool
     *       + PUMPKIN seed card, GROWING+NEEDS-WATER inspector at (63,63), sell panel with every
     *       crop row and the full seed shelf — emits <b>2105</b> quads.</li>
     *   <li>Absurd long-session numbers (static HUD) — coins 9,999,999,999 + stacks of 999,999 —
     *       emit <b>2347</b>.</li>
     *   <li>Motion worst case — the absurd skeleton plus max-length 'Q'-glyph toasts/labels (aged
     *       past toast fade-in so they actually paint) and all slot pulses live — emits
     *       <b>4761</b>; 5120 leaves ~7.5% headroom over it.</li>
     * </ul>
     * (Tier-1 #1 added the watering-can gauge: a constant +77 quads across every case.)
     * Overflow can no longer surface as a raw ArrayIndexOutOfBoundsException: {@link #emitQuad2D}
     * tripwires with exact counts. Public because VulkanRenderer sizes its fixed buffers from this
     * plus {@code FarmMeshBuilder.MAX_SCENE_QUADS}; keep them in sync when touching either budget.
     */
    public static final int MAX_HUD_QUADS = 5120;

    /** Float capacity of one build's vertex array ({@link #MAX_HUD_QUADS} quads); the tripwire bound. */
    private static final int MAX_BUILD_FLOATS = MAX_HUD_QUADS * 4 * FarmMeshBuilder.VERTEX_FLOATS;

    /**
     * Soil moisture (0..{@link FarmState#MOISTURE_MAX}) below which a GROWING plot's inspector
     * shows an explicit NEEDS WATER cue. Anchor: at 25/100 the sim's growth scale is already
     * down to ~0.44x nominal ({@code GROWTH_SCALE_DRY + (WET-DRY) * 0.25}), i.e. crops take
     * more than twice as long — low enough that watering visibly matters, high enough that the
     * cue fires well before bone dry. Strictly-below comparison: exactly 25 does not trigger.
     */
    public static final float NEEDS_WATER_MOISTURE = 25f;

    /** Inspector moisture-tint endpoints: dry soil reads warm orange-red, saturated cool blue. */
    private static final float[] MOIST_TINT_DRY = {0.98f, 0.45f, 0.15f};
    private static final float[] MOIST_TINT_WET = {0.30f, 0.75f, 1.00f};

    /** Bright alarm tone for the NEEDS WATER cue (distinct from the dry-end tint by context). */
    private static final float[] NEEDS_WATER_RGB = {1.00f, 0.42f, 0.18f};

    /**
     * Watering-can gauge tints: at/above half full reads cool blue (same hue as saturated soil),
     * below half amber, empty the wither-red alarm. Pure so tests pin the thresholds.
     */
    private static final float[] CAN_TINT_LOW = {0.98f, 0.75f, 0.25f};
    private static final float[] CAN_TINT_EMPTY = {0.95f, 0.35f, 0.30f};

    /** Gauge tint for a water level: blue at/above half capacity, amber below, red at zero. */
    static float[] canTint(int canWater) {
        if (canWater <= 0) return CAN_TINT_EMPTY;
        float frac = Math.min(1f, canWater / (float) FarmState.CAN_CAPACITY);
        return frac >= 0.5f ? MOIST_TINT_WET : CAN_TINT_LOW;
    }

    private HudBuilder() {}

    /**
     * True when a GROWING plot's soil is below {@link #NEEDS_WATER_MOISTURE} and the player
     * should be prompted to water it. Non-GROWING plots never need water (residual moisture on
     * READY/WITHERED soil has no gameplay meaning), so they are excluded here — callers get a
     * single safe predicate instead of re-deriving state + threshold checks.
     */
    static boolean needsWater(Plot p) {
        return p.state == PlotState.GROWING && p.moisture < NEEDS_WATER_MOISTURE;
    }

    /** Moisture as a 0..1 fraction of {@link FarmState#MOISTURE_MAX}, defensively clamped. */
    static float moistureFraction(Plot p) {
        return Math.min(1f, Math.max(0f, p.moisture / FarmState.MOISTURE_MAX));
    }

    public static int hotbarStartX(int screenW) {
        return Math.max(10, (screenW - HOTBAR_TOTAL_W) / 2);
    }

    public static int hotbarStartY(int screenH) {
        return Math.max(10, screenH - SLOT_H - 18);
    }

    /** Returns clicked hotbar slot index (0..4) or -1 if mouse is outside hotbar. */
    public static int getClickedSlot(double mx, double my, int screenW, int screenH) {
        int startX = hotbarStartX(screenW);
        int startY = hotbarStartY(screenH);
        if (my < startY || my > startY + SLOT_H) return -1;
        for (int i = 0; i < TOTAL_SLOTS; i++) {
            int sx = startX + i * (SLOT_W + SLOT_GAP);
            if (mx >= sx && mx <= sx + SLOT_W) return i;
        }
        return -1;
    }

    // ---- Market Sell Panel ----

    /** Sell panel width in pixels. */
    public static final int SELL_PANEL_W = 380;
    /** Height of one produce row (and of the sell-all row). */
    static final int SELL_ROW_H = 28;
    /** Height of the panel's title bar. */
    static final int SELL_TITLE_H = 24;
    /** Bottom padding inside the panel below the last row. */
    private static final int SELL_PAD = 6;
    /** Vertical gap between the panel bottom and the quick-controls legend strip top. */
    private static final int SELL_PANEL_GAP = 6;
    /** Gap separating the seed-shop section from the fertilizer buy row above it. */
    static final int SEED_SECTION_GAP = 4;
    /** Height of the "SEED SHOP" section header strip inside the panel. */
    static final int SEED_HEADER_H = 18;

    /** One clickable produce row: crop plus its top y (row spans [y, y + {@link #SELL_ROW_H})). */
    record SellRow(CropType crop, int y) {}

    /**
     * Full sell-panel geometry for one (screenW, screenH, farm) snapshot. Shared by the painter
     * and {@link #hitTestSellPanel} so pixels and hit regions can never drift apart. Produce rows
     * exist only for crops with stock, in CropType ordinal order; {@code sellAllY} is -1 when the
     * barn is empty (no rows, no sell-all row — just the message body). The fertilizer buy row
     * always exists ({@code buyFertY}): buying supplies is independent of holding produce. The
     * seed-shop section ({@code seedHeaderY} + one {@code seedRows} entry per CropType, ordinal
     * order) always exists too — seeds are the planting input, never optional (Tier-1 #2).
     */
    record SellPanelLayout(int x, int y, int w, int h, List<SellRow> rows, int sellAllY, int buyFertY,
                           int seedHeaderY, List<SellRow> seedRows) {}

    /** Computes the panel layout. On very short screens the top clamps at y=58 (below the status bar). */
    static SellPanelLayout sellPanelLayout(int screenW, int screenH, FarmState farm) {
        int w = SELL_PANEL_W;
        int x = Math.max(10, (screenW - w) / 2);
        List<CropType> held = new ArrayList<>();
        for (CropType crop : CropType.values()) {
            if (farm.inventory.count(crop) > 0) held.add(crop);
        }
        int nSeeds = CropType.values().length; // one seed row per crop, always present
        int contentTop; // first row's y; title bar plus a 2px seam above it
        int h;
        if (held.isEmpty()) {
            h = SELL_TITLE_H + 56 + SELL_ROW_H + SEED_SECTION_GAP + SEED_HEADER_H + nSeeds * SELL_ROW_H;
        } else {
            h = SELL_TITLE_H + 2 + (held.size() + 2) * SELL_ROW_H
                    + SEED_SECTION_GAP + SEED_HEADER_H + nSeeds * SELL_ROW_H + SELL_PAD;
        }
        int bottom = hotbarStartY(screenH) - 24 /* legend strip */ - SELL_PANEL_GAP;
        int y = Math.max(58, bottom - h);
        contentTop = y + SELL_TITLE_H + 2;
        List<SellRow> rows = new ArrayList<>();
        for (int i = 0; i < held.size(); i++) {
            rows.add(new SellRow(held.get(i), contentTop + i * SELL_ROW_H));
        }
        int sellAllY = held.isEmpty() ? -1 : contentTop + held.size() * SELL_ROW_H;
        // Empty barn: the buy row sits just below the two message lines (which end ~TITLE+40).
        int buyFertY = held.isEmpty() ? y + SELL_TITLE_H + 46 : sellAllY + SELL_ROW_H;
        // Seed shop: header strip under the fertilizer row, then one row per crop in ordinal order.
        int seedHeaderY = buyFertY + SELL_ROW_H + SEED_SECTION_GAP;
        List<SellRow> seedRows = new ArrayList<>();
        CropType[] all = CropType.values();
        for (int i = 0; i < nSeeds; i++) {
            seedRows.add(new SellRow(all[i], seedHeaderY + SEED_HEADER_H + i * SELL_ROW_H));
        }
        return new SellPanelLayout(x, y, w, h, rows, sellAllY, buyFertY, seedHeaderY, seedRows);
    }

    /** What a click while the panel is open means. */
    public enum SellClickAction {
        /** Outside the panel: dismiss it (the click itself is swallowed — no world action). */
        OUTSIDE_PANEL,
        /** Inside the panel but not on a row (title bar / padding / seed header): ignore. */
        DEAD_ZONE,
        /** On a produce row: sell that crop's whole stack at market price. */
        SELL_CROP,
        /** On the sell-all row: sell everything held. */
        SELL_ALL,
        /** On the fertilizer buy row: purchase one bag at {@link FarmState#FERTILIZER_BAG_PRICE}. */
        BUY_FERTILIZER,
        /** On a seed-shop row: purchase one packet ({@link FarmState#SEED_PACKET_SIZE} seeds). */
        BUY_SEEDS
    }

    /** Result of {@link #hitTestSellPanel}; {@code crop} is null unless action is SELL_CROP or BUY_SEEDS. */
    public record SellClick(SellClickAction action, CropType crop) {}

    /** Maps a cursor position to a sell-panel click using the same layout the painter uses. */
    public static SellClick hitTestSellPanel(double mx, double my, int screenW, int screenH, FarmState farm) {
        SellPanelLayout l = sellPanelLayout(screenW, screenH, farm);
        if (mx < l.x() || mx > l.x() + l.w() || my < l.y() || my > l.y() + l.h()) {
            return new SellClick(SellClickAction.OUTSIDE_PANEL, null);
        }
        for (SellRow row : l.rows()) {
            if (my >= row.y() && my < row.y() + SELL_ROW_H) {
                return new SellClick(SellClickAction.SELL_CROP, row.crop());
            }
        }
        if (l.sellAllY() >= 0 && my >= l.sellAllY() && my < l.sellAllY() + SELL_ROW_H) {
            return new SellClick(SellClickAction.SELL_ALL, null);
        }
        if (my >= l.buyFertY() && my < l.buyFertY() + SELL_ROW_H) {
            return new SellClick(SellClickAction.BUY_FERTILIZER, null);
        }
        for (SellRow row : l.seedRows()) {
            if (my >= row.y() && my < row.y() + SELL_ROW_H) {
                return new SellClick(SellClickAction.BUY_SEEDS, row.crop());
            }
        }
        return new SellClick(SellClickAction.DEAD_ZONE, null);
    }

    public static FarmMeshBuilder.MeshData build(int screenW, int screenH, FarmState farm,
                                                 InputState input, long nowMillis) {
        return build(screenW, screenH, farm, input, nowMillis, null, null);
    }

    /** One projected floating label in screen pixels (see {@code Camera.projectToScreen}). */
    public record ScreenLabel(String text, float x, float y, float r, float g, float b, float alpha) {}

    /**
     * A3.12 motion-aware build. {@code motion} drives the intro fade/slide, coin tick-up display,
     * eased XP fill, toast stack and hotbar pulses; {@code labels} are pre-projected world-anchored
     * texts (the renderer projects them with the frame's view-projection). Both may be null — then
     * this is byte-for-byte the old static HUD.
     */
    public static FarmMeshBuilder.MeshData build(int screenW, int screenH, FarmState farm,
                                                 InputState input, long nowMillis,
                                                 HudMotion motion, List<ScreenLabel> labels) {
        float[] v = new float[MAX_HUD_QUADS * 4 * FarmMeshBuilder.VERTEX_FLOATS];
        int[] idx = new int[MAX_HUD_QUADS * 6];
        int[] cursor = {0, 0};

        // A3.12 motion context: putV (the single vertex write point) reads these, so every emitter
        // — rects, borders, diamonds and the vector font alike — fades/slides without signature
        // churn. Reset on EVERY build call, so a tripwire throw mid-build can never leak state.
        float introP = motion == null ? 1f : motion.introProgress();
        alphaScale = introP * introP * (3f - 2f * introP); // smoothstep fade-in over the intro
        ySlide = bottomIntroSlide(introP);

        // 1. Top Status Bar: Coins, Level, XP, Active Tool, Clock
        buildTopBar(v, idx, cursor, screenW, screenH, farm, input, nowMillis, motion);

        // 2-4. Bottom row slides up into place during the intro; top bar and overlays do not.
        ySlide = bottomIntroSlide(introP);
        buildSeedCard(v, idx, cursor, screenW, screenH, input, farm);
        buildCanGauge(v, idx, cursor, screenH, farm);
        buildHotbarAndControls(v, idx, cursor, screenW, screenH, input, farm, motion);
        buildPlotInspectorCard(v, idx, cursor, screenW, screenH, farm, input, nowMillis);

        // 5. Center Overlay (only while open): Market Sell Panel — drawn last so it sits on top.
        ySlide = 0f;
        if (input.sellPanelOpen) {
            buildSellPanel(v, idx, cursor, screenW, screenH, farm, nowMillis);
        }

        // 6. A3.12 motion layers: toast stack under the status bar, then floating labels on top.
        if (motion != null) {
            buildToasts(v, idx, cursor, screenW, motion);
        }
        if (labels != null && !labels.isEmpty()) {
            buildLabels(v, idx, cursor, labels);
        }

        // Trim unused vertices/indices
        float[] vv = new float[cursor[0]];
        System.arraycopy(v, 0, vv, 0, cursor[0]);
        int[] ii = new int[cursor[1]];
        System.arraycopy(idx, 0, ii, 0, cursor[1]);
        return new FarmMeshBuilder.MeshData(vv, ii);
    }

    /** Bottom-row intro slide: 24 px at progress 0 easing to exactly 0 (quadratic ease-out). */
    private static float bottomIntroSlide(float introP) {
        float q = 1f - introP;
        return q * q * 24f;
    }

    /** A3.12 toast stack: dark-backed centered messages under the status bar, oldest on top. */
    private static void buildToasts(float[] v, int[] idx, int[] cursor, int sw, HudMotion motion) {
        float prevAlpha = alphaScale;
        for (int i = 0; i < motion.activeToastCount(); i++) {
            float a = motion.toastAlpha(i);
            if (a <= 0f) continue;
            String text = motion.toastText(i);
            int tw = textWidth(text, 12);
            int bw = tw + 24;
            int bx = Math.max(8, (sw - bw) / 2);
            int by = 60 + i * 30;
            alphaScale = prevAlpha * a;
            emitRect(v, idx, cursor, bx, by, bw, 24, 0.06f, 0.08f, 0.11f); // readability backing
            emitCenteredText(v, idx, cursor, text, bx, by, bw, 24, 12, 1.0f, 0.92f, 0.55f);
        }
        alphaScale = prevAlpha;
    }

    /** A3.12 floating labels: world-anchored texts already projected to screen pixels by the renderer. */
    private static void buildLabels(float[] v, int[] idx, int[] cursor, List<ScreenLabel> labels) {
        float prevAlpha = alphaScale;
        for (ScreenLabel l : labels) {
            if (l.alpha() <= 0f || l.text().isEmpty()) continue;
            int tw = textWidth(l.text(), 13);
            alphaScale = prevAlpha * l.alpha();
            emitText(v, idx, cursor, l.text(), Math.round(l.x() - tw / 2f), Math.round(l.y() - 7f),
                    13, l.r(), l.g(), l.b());
        }
        alphaScale = prevAlpha;
    }

    // ---- 1. Top Status Bar ----

    private static void buildTopBar(float[] v, int[] idx, int[] cursor, int sw, int sh,
                                    FarmState farm, InputState input, long nowMillis,
                                    HudMotion motion) {
        int barY = 14;
        int barH = 38;

        // --- COINS PANEL (Top Left) ---
        int coinX = 20, coinW = 150;
        emitRect(v, idx, cursor, coinX, barY, coinW, barH, 0.08f, 0.10f, 0.14f);
        emitBorder(v, idx, cursor, coinX, barY, coinW, barH, 2, 0.25f, 0.30f, 0.38f);
        emitDiamond(v, idx, cursor, coinX + 18, barY + 19, 10, 1.0f, 0.82f, 0.15f);
        emitDiamond(v, idx, cursor, coinX + 18, barY + 19, 5, 0.85f, 0.65f, 0.10f);
        // A3.12: the tick-up display value when motion is active (seeded equal to the balance on
        // load, so this never differs from farm.coins except mid-animation).
        emitText(v, idx, cursor, "$" + (motion != null ? motion.displayedCoins() : farm.coins),
                coinX + 36, barY + 11, 15, 1.0f, 0.88f, 0.25f);

        // --- LEVEL & XP PANEL (Top Center-Left) ---
        int xpX = 180, xpW = 230;
        emitRect(v, idx, cursor, xpX, barY, xpW, barH, 0.08f, 0.10f, 0.14f);
        emitBorder(v, idx, cursor, xpX, barY, xpW, barH, 2, 0.25f, 0.30f, 0.38f);
        // Level Badge
        emitRect(v, idx, cursor, xpX + 6, barY + 6, 64, 26, 0.18f, 0.30f, 0.55f);
        emitText(v, idx, cursor, "L" + farm.level, xpX + 16, barY + 11, 15, 0.95f, 0.95f, 1.0f);
        // XP Progress Bar Trough
        int pTroughX = xpX + 76, pTroughY = barY + 12, pTroughW = 144, pTroughH = 14;
        emitRect(v, idx, cursor, pTroughX, pTroughY, pTroughW, pTroughH, 0.14f, 0.16f, 0.20f);
        // XP Fill (A3.12: eased fraction when motion is active; snaps on level wrap)
        float xpProgress = motion != null ? motion.xpFraction() : (farm.xp % 100) / 100.0f;
        int fillW = (int) (pTroughW * Math.min(1.0f, Math.max(0.05f, xpProgress)));
        emitRect(v, idx, cursor, pTroughX, pTroughY, fillW, pTroughH, 0.20f, 0.82f, 0.35f);
        emitBorder(v, idx, cursor, pTroughX, pTroughY, pTroughW, pTroughH, 1, 0.35f, 0.40f, 0.48f);

        // --- ACTIVE TOOL / MODE PILL (Top Center) ---
        String toolStr = activeToolLabel(input);
        int toolTextSize = 13;
        int textW = textWidth(toolStr, toolTextSize);
        int toolW = Math.max(260, textW + 48); // 24px padding on each side
        int toolX = (sw - toolW) / 2;
        emitRect(v, idx, cursor, toolX, barY, toolW, barH, 0.08f, 0.11f, 0.16f);
        emitBorder(v, idx, cursor, toolX, barY, toolW, barH, 2, 0.28f, 0.52f, 0.82f);
        emitCenteredText(v, idx, cursor, toolStr, toolX, barY, toolW, barH, toolTextSize, 0.45f, 0.95f, 1.0f);

        // --- DAY/NIGHT CLOCK PANEL (Top Right) ---
        int clockW = 140;
        int clockX = sw - clockW - 20;
        emitRect(v, idx, cursor, clockX, barY, clockW, barH, 0.08f, 0.10f, 0.14f);
        emitBorder(v, idx, cursor, clockX, barY, clockW, barH, 2, 0.25f, 0.30f, 0.38f);
        // Sun / Moon Icon
        float t = (nowMillis % 120_000L) / 120_000.0f;
        double angle = 2.0 * Math.PI * (t - 0.25);
        boolean isDay = Math.sin(angle) > 0;
        if (isDay) {
            emitDiamond(v, idx, cursor, clockX + 18, barY + 19, 9, 1.0f, 0.88f, 0.20f);
            emitDiamond(v, idx, cursor, clockX + 18, barY + 19, 4, 1.0f, 0.65f, 0.10f);
        } else {
            emitDiamond(v, idx, cursor, clockX + 18, barY + 19, 8, 0.70f, 0.85f, 1.0f);
            emitDiamond(v, idx, cursor, clockX + 16, barY + 19, 6, 0.08f, 0.10f, 0.14f);
        }
        int totalMinutes = (int) (t * 24 * 60);
        int hours = (totalMinutes / 60) % 24;
        int minutes = totalMinutes % 60;
        String timeStr = String.format("%02d:%02d", hours, minutes);
        emitText(v, idx, cursor, timeStr, clockX + 40, barY + 11, 15, 0.90f, 0.92f, 0.95f);

        // --- WEATHER BADGE (between tool pill and clock; skipped when space is tight) ---
        int weatherW = 170;
        int weatherX = sw - clockW - 20 - weatherW - 10;
        if (weatherX >= xpX + xpW + 10 && weatherX >= toolX + toolW + 10) {
            Weather.State weather = Weather.state(nowMillis);
            emitRect(v, idx, cursor, weatherX, barY, weatherW, barH, 0.08f, 0.10f, 0.14f);
            float[] wTint = weatherTint(weather);
            emitBorder(v, idx, cursor, weatherX, barY, weatherW, barH, 2,
                    wTint[0] * 0.55f, wTint[1] * 0.55f, wTint[2] * 0.55f);
            // State glyph: a diamond in the state color (abstract per-state marker, not a sun/moon
            // clone — the clock panel owns those).
            emitDiamond(v, idx, cursor, weatherX + 18, barY + 19, 9, wTint[0], wTint[1], wTint[2]);
            emitDiamond(v, idx, cursor, weatherX + 18, barY + 19, 4, 0.08f, 0.10f, 0.14f);
            // Line 1: state name in the tint; line 2: countdown to the next change, dimmer.
            emitText(v, idx, cursor, weather.displayName().toUpperCase(),
                    weatherX + 34, barY + 6, 12, wTint[0], wTint[1], wTint[2]);
            String until = formatDuration(Weather.millisUntilNextChange(nowMillis)) + " LEFT";
            emitText(v, idx, cursor, until, weatherX + 34, barY + 22, 10, 0.65f, 0.72f, 0.82f);
        }
    }

    /** Badge tint per weather state: sunny gold, rain blue, drought orange-red, storm violet. */
    private static float[] weatherTint(Weather.State weather) {
        return switch (weather) {
            case SUNNY -> new float[]{1.00f, 0.85f, 0.25f};
            case RAIN -> new float[]{0.35f, 0.65f, 1.00f};
            case DROUGHT -> new float[]{0.98f, 0.55f, 0.20f};
            case STORM -> new float[]{0.72f, 0.55f, 0.95f};
        };
    }

    /** Compact duration for the weather countdown: "23H 59M", "42M 5S" or "8S" (never negative). */
    static String formatDuration(long millis) {
        long totalSec = Math.max(0, millis + 999) / 1000;
        long hours = totalSec / 3600;
        long minutes = (totalSec % 3600) / 60;
        long seconds = totalSec % 60;
        if (hours > 0) return hours + "H " + minutes + "M";
        if (minutes > 0) return minutes + "M " + seconds + "S";
        return seconds + "S";
    }

    private static String activeToolLabel(InputState input) {
        return switch (input.tool) {
            case PLOW -> "TOOL: PLOW [1]";
            case PLANT -> "TOOL: PLANT " + input.crop.displayName.toUpperCase();
            case WATER -> "TOOL: WATER [SPACE]";
            case HARVEST -> "TOOL: HARVEST [5]";
            case ACT -> "TOOL: SMART ACT [SPACE]";
        };
    }

    // ---- 2. Bottom-Left: Selected Seed / Crop Selector Card ----

    private static void buildSeedCard(float[] v, int[] idx, int[] cursor, int sw, int sh,
                                      InputState input, FarmState farm) {
        int cardX = 20;
        int cardY = hotbarStartY(sh);
        int cardW = 200;
        int cardH = SLOT_H;

        // Card background & double border
        emitRect(v, idx, cursor, cardX, cardY, cardW, cardH, 0.09f, 0.11f, 0.16f);
        emitBorder(v, idx, cursor, cardX, cardY, cardW, cardH, 2, 0.28f, 0.36f, 0.48f);

        // Header: SEED [C] TO CYCLE
        emitRect(v, idx, cursor, cardX + 4, cardY + 4, cardW - 8, 18, 0.14f, 0.18f, 0.26f);
        emitText(v, idx, cursor, "SEED [C] TO CYCLE", cardX + 10, cardY + 8, 10, 0.55f, 0.80f, 1.0f);

        // Crop Display Name
        CropType crop = input.crop;
        emitText(v, idx, cursor, crop.displayName.toUpperCase(), cardX + 12, cardY + 28, 15, 1.0f, 0.88f, 0.25f);

        // Level requirement & held-seed count (Tier-1 #2): planting consumes seeds bought at the
        // market [S], so this is the supply readout for the selected crop. Red at zero — an empty
        // seed store is a hard planting blocker, not a nudge. Size 10 keeps even a three-digit
        // count clear of the mini icon (which starts at x+160).
        long seedCount = farm.seeds.count(crop);
        String info = "LVL " + crop.requiredLevel + " | SEEDS:" + seedCount;
        emitText(v, idx, cursor, info, cardX + 12, cardY + 48, 10,
                seedCount > 0 ? 0.75f : 0.95f,
                seedCount > 0 ? 0.82f : 0.45f,
                seedCount > 0 ? 0.90f : 0.35f);

        // Fertilizer bag count: the always-visible supply readout for [F] (buy more in the market
        // panel [S]). Green when stocked, dim gray at zero — a nudge, not an alarm. Second line so
        // the seed count above keeps the full width; ends at +71, inside the card's 2px border.
        String bags = "BAGS:" + farm.fertilizerBags;
        emitText(v, idx, cursor, bags, cardX + 12, cardY + 62, 9,
                farm.fertilizerBags > 0 ? 0.45f : 0.45f,
                farm.fertilizerBags > 0 ? 0.90f : 0.50f,
                farm.fertilizerBags > 0 ? 0.55f : 0.60f);

        // Mini preview icon on the right side
        emitMiniCropIcon(v, idx, cursor, crop, cardX + cardW - 32, cardY + 44);
    }

    private static void emitMiniCropIcon(float[] v, int[] idx, int[] cursor, CropType crop, int cx, int cy) {
        switch (crop) {
            case WHEAT -> {
                emitRect(v, idx, cursor, cx - 3, cy - 8, 2, 16, 0.92f, 0.78f, 0.22f);
                emitRect(v, idx, cursor, cx + 3, cy - 6, 2, 16, 0.92f, 0.78f, 0.22f);
                emitDiamond(v, idx, cursor, cx - 2, cy - 10, 4, 0.98f, 0.86f, 0.28f);
                emitDiamond(v, idx, cursor, cx + 4, cy - 8, 4, 0.98f, 0.86f, 0.28f);
            }
            case CARROT -> {
                emitRect(v, idx, cursor, cx - 3, cy - 2, 6, 12, 1.0f, 0.52f, 0.10f);
                emitRect(v, idx, cursor, cx - 5, cy - 8, 10, 6, 0.16f, 0.72f, 0.20f);
            }
            case PUMPKIN -> {
                emitRect(v, idx, cursor, cx - 8, cy - 4, 16, 12, 0.96f, 0.48f, 0.08f);
                emitRect(v, idx, cursor, cx - 1, cy - 8, 3, 4, 0.35f, 0.55f, 0.18f);
            }
        }
    }

    // ---- 2b. Bottom-Left (right of the seed card): Watering-Can Gauge ----

    /**
     * Tier-1 #1 watering-can readout: header, n/CAPACITY count and a fill bar, all tinted by
     * {@link #canTint}. Sits immediately right of the seed card in the bottom-left resource
     * cluster; clicking the world pond refills (wired in FarmGame). Empty reads as the alarm red
     * — the denied-watering toast explains where to refill.
     */
    private static void buildCanGauge(float[] v, int[] idx, int[] cursor, int sh, FarmState farm) {
        int cardX = 230; // seed card ends at 220 (x=20 + w=200); 10px gutter like the top bar's
        int cardY = hotbarStartY(sh);
        int cardW = 130;
        int cardH = SLOT_H;

        emitRect(v, idx, cursor, cardX, cardY, cardW, cardH, 0.09f, 0.11f, 0.16f);
        emitBorder(v, idx, cursor, cardX, cardY, cardW, cardH, 2, 0.28f, 0.36f, 0.48f);

        // Header strip, same style as the seed card's ("SEED [C] TO CYCLE").
        emitRect(v, idx, cursor, cardX + 4, cardY + 4, cardW - 8, 18, 0.14f, 0.18f, 0.26f);
        emitText(v, idx, cursor, "WATERING CAN", cardX + 10, cardY + 8, 10, 0.55f, 0.80f, 1.0f);

        // Count readout + fill bar (trough always; fill only when water remains — an empty bar
        // reads as bone dry, same convention as the inspector's moisture bar).
        float[] tint = canTint(farm.canWater);
        String count = farm.canWater + "/" + FarmState.CAN_CAPACITY;
        emitText(v, idx, cursor, count, cardX + 12, cardY + 28, 15, tint[0], tint[1], tint[2]);

        float frac = Math.min(1f, Math.max(0f, farm.canWater / (float) FarmState.CAN_CAPACITY));
        int barX = cardX + 12;
        int barW = cardW - 24;
        emitRect(v, idx, cursor, barX, cardY + 52, barW, 6, 0.14f, 0.16f, 0.20f);
        if (frac > 0f) {
            emitRect(v, idx, cursor, barX, cardY + 52, barW * frac, 6, tint[0], tint[1], tint[2]);
        }
    }

    // ---- 3. Bottom-Center: Hotbar + Quick Controls Legend ----

    private static void buildHotbarAndControls(float[] v, int[] idx, int[] cursor, int sw, int sh,
                                               InputState input, FarmState farm, HudMotion motion) {
        int startX = hotbarStartX(sw);
        int startY = hotbarStartY(sh);

        // --- Controls Legend Strip (directly above hotbar) ---
        String legend = "1-5 TOOL | C CROP | TAB SEL | SPACE ACT | H HARVEST ALL | S SELL | E EXPAND | F FERTILIZE";
        int legSize = 10;
        int legTw = textWidth(legend, legSize);
        int stripW = Math.max(HOTBAR_TOTAL_W + 40, legTw + 24);
        int stripX = (sw - stripW) / 2;
        int stripY = startY - 24;
        int stripH = 18;
        emitRect(v, idx, cursor, stripX, stripY, stripW, stripH, 0.06f, 0.08f, 0.11f);
        emitBorder(v, idx, cursor, stripX, stripY, stripW, stripH, 1, 0.20f, 0.26f, 0.35f);
        emitCenteredText(v, idx, cursor, legend, stripX, stripY, stripW, stripH, legSize, 0.65f, 0.75f, 0.88f);

        // --- 5 Interactive Hotbar Slots ---
        for (int i = 0; i < TOTAL_SLOTS; i++) {
            int sx = startX + i * (SLOT_W + SLOT_GAP);
            boolean active = isSlotActive(i, input);

            if (active) {
                emitRect(v, idx, cursor, sx, startY, SLOT_W, SLOT_H, 0.22f, 0.26f, 0.36f);
                emitBorder(v, idx, cursor, sx, startY, SLOT_W, SLOT_H, 3, 1.0f, 0.85f, 0.20f);
            } else {
                emitRect(v, idx, cursor, sx, startY, SLOT_W, SLOT_H, 0.10f, 0.12f, 0.16f);
                emitBorder(v, idx, cursor, sx, startY, SLOT_W, SLOT_H, 2, 0.26f, 0.30f, 0.38f);
            }

            // Key Number Badge: [1] .. [5]
            emitRect(v, idx, cursor, sx + 5, startY + 5, 18, 18, 0.06f, 0.08f, 0.10f);
            emitText(v, idx, cursor, String.valueOf(i + 1), sx + 9, startY + 7, 13,
                    active ? 1.0f : 0.70f, active ? 0.90f : 0.75f, active ? 0.30f : 0.80f);

            // Slot Icon in Center
            int iconCx = sx + SLOT_W / 2;
            int iconCy = startY + 35;
            emitSlotIcon(v, idx, cursor, i, iconCx, iconCy);

            // Slot Label at Bottom
            String label = slotLabel(i);
            emitCenteredText(v, idx, cursor, label, sx, startY + 52, SLOT_W, 16, 11,
                    active ? 1.0f : 0.80f, active ? 0.95f : 0.82f, active ? 0.35f : 0.85f);

            // A3.12 slot pulse: a gold flash overlay that decays to exactly zero over ~200 ms
            // when the tool is chosen by key (1-5) or hotbar click. One quad, motion-only.
            if (motion != null) {
                float pu = motion.slotPulse(i);
                if (pu > 0f) {
                    float prevAlpha = alphaScale;
                    alphaScale = prevAlpha * pu * 0.35f;
                    emitRect(v, idx, cursor, sx, startY, SLOT_W, SLOT_H, 1.0f, 0.85f, 0.25f);
                    alphaScale = prevAlpha;
                }
            }
        }
    }

    private static boolean isSlotActive(int slot, InputState input) {
        if (slot == 0) return input.tool == Tool.PLOW;
        if (slot == 1) return input.tool == Tool.PLANT && input.crop == CropType.WHEAT;
        if (slot == 2) return input.tool == Tool.PLANT && input.crop == CropType.CARROT;
        if (slot == 3) return input.tool == Tool.PLANT && input.crop == CropType.PUMPKIN;
        if (slot == 4) return input.tool == Tool.HARVEST || input.tool == Tool.ACT;
        return false;
    }

    private static String slotLabel(int slot) {
        return switch (slot) {
            case 0 -> "PLOW";
            case 1 -> "WHEAT";
            case 2 -> "CARROT";
            case 3 -> "PUMPKIN";
            case 4 -> "HARVEST";
            default -> "";
        };
    }

    private static void emitSlotIcon(float[] v, int[] idx, int[] cursor, int slot, int cx, int cy) {
        switch (slot) {
            case 0 -> {
                emitRect(v, idx, cursor, cx - 10, cy - 8, 4, 18, 0.55f, 0.38f, 0.18f);
                emitRect(v, idx, cursor, cx - 6, cy + 4, 16, 5, 0.75f, 0.78f, 0.82f);
            }
            case 1 -> {
                emitRect(v, idx, cursor, cx - 6, cy - 8, 3, 16, 0.92f, 0.78f, 0.22f);
                emitRect(v, idx, cursor, cx + 2, cy - 6, 3, 16, 0.92f, 0.78f, 0.22f);
                emitDiamond(v, idx, cursor, cx - 5, cy - 10, 5, 0.98f, 0.86f, 0.28f);
                emitDiamond(v, idx, cursor, cx + 3, cy - 8, 5, 0.98f, 0.86f, 0.28f);
            }
            case 2 -> {
                emitRect(v, idx, cursor, cx - 5, cy - 2, 10, 14, 1.0f, 0.52f, 0.10f);
                emitRect(v, idx, cursor, cx - 3, cy + 12, 6, 4, 1.0f, 0.52f, 0.10f);
                emitRect(v, idx, cursor, cx - 7, cy - 9, 14, 7, 0.16f, 0.72f, 0.20f);
            }
            case 3 -> {
                emitRect(v, idx, cursor, cx - 11, cy - 5, 22, 16, 0.96f, 0.48f, 0.08f);
                emitRect(v, idx, cursor, cx - 14, cy - 3, 28, 12, 0.96f, 0.48f, 0.08f);
                emitRect(v, idx, cursor, cx - 2, cy - 11, 4, 6, 0.35f, 0.55f, 0.18f);
            }
            case 4 -> {
                emitDiamond(v, idx, cursor, cx, cy, 11, 1.0f, 0.85f, 0.18f);
                emitDiamond(v, idx, cursor, cx, cy, 6, 1.0f, 0.95f, 0.50f);
            }
        }
    }

    // ---- 4. Bottom-Right: Selected Plot Inspector Card ----

    private static void buildPlotInspectorCard(float[] v, int[] idx, int[] cursor, int sw, int sh,
                                               FarmState farm, InputState input, long nowMillis) {
        int cardW = 250;
        int cardH = SLOT_H;
        int cardX = sw - cardW - 20;
        int cardY = hotbarStartY(sh);

        emitRect(v, idx, cursor, cardX, cardY, cardW, cardH, 0.09f, 0.11f, 0.16f);
        emitBorder(v, idx, cursor, cardX, cardY, cardW, cardH, 2, 0.28f, 0.36f, 0.48f);

        if (!input.hasSelection || input.selX < 0 || input.selX >= farm.width
                || input.selZ < 0 || input.selZ >= farm.depth) {
            emitRect(v, idx, cursor, cardX + 4, cardY + 4, cardW - 8, 18, 0.14f, 0.18f, 0.26f);
            emitText(v, idx, cursor, "PLOT INSPECTOR", cardX + 10, cardY + 8, 10, 0.55f, 0.80f, 1.0f);
            emitText(v, idx, cursor, "NO SELECTION", cardX + 12, cardY + 28, 14, 0.65f, 0.70f, 0.80f);
            emitText(v, idx, cursor, "CLICK TILE OR TAB", cardX + 12, cardY + 50, 11, 0.45f, 0.55f, 0.68f);
            return;
        }

        int px = input.selX;
        int pz = input.selZ;
        Plot plot = farm.plot(px, pz);

        // Header: PLOT [X, Z]
        emitRect(v, idx, cursor, cardX + 4, cardY + 4, cardW - 8, 18, 0.14f, 0.18f, 0.26f);
        String head = "PLOT [" + px + "," + pz + "]";
        emitText(v, idx, cursor, head, cardX + 10, cardY + 8, 10, 0.55f, 0.80f, 1.0f);

        switch (plot.state) {
            case GRASS -> {
                emitText(v, idx, cursor, "GRASS", cardX + 12, cardY + 28, 14, 0.30f, 0.85f, 0.40f);
                emitText(v, idx, cursor, "[SPACE] TO PLOW", cardX + 12, cardY + 50, 11, 0.90f, 0.92f, 0.95f);
            }
            case PLOWED -> {
                emitText(v, idx, cursor, "TILLED SOIL", cardX + 12, cardY + 28, 14, 0.90f, 0.70f, 0.35f);
                emitText(v, idx, cursor, "[SPACE] PLANT " + input.crop.displayName.toUpperCase(),
                        cardX + 12, cardY + 50, 11, 1.0f, 0.88f, 0.25f);
            }
            case GROWING -> {
                String cropName = plot.crop != null ? plot.crop.displayName.toUpperCase() : "CROP";

                // Moisture readout replaces the old binary [W]/[DRY] label: exact percentage in a
                // level tint (dry warm orange-red -> saturated cool blue), plus a thin bar under
                // the text row for at-a-glance fill level. Crop name stays gold like the seed card.
                float frac = moistureFraction(plot);
                float mr = MOIST_TINT_DRY[0] + (MOIST_TINT_WET[0] - MOIST_TINT_DRY[0]) * frac;
                float mg = MOIST_TINT_DRY[1] + (MOIST_TINT_WET[1] - MOIST_TINT_DRY[1]) * frac;
                float mb = MOIST_TINT_DRY[2] + (MOIST_TINT_WET[2] - MOIST_TINT_DRY[2]) * frac;

                emitText(v, idx, cursor, cropName, cardX + 12, cardY + 28, 13, 1.0f, 0.88f, 0.25f);
                String moist = "MOIST " + Math.round(frac * 100) + "%";
                int moistX = cardX + 12 + textWidth(cropName, 13) + 8;
                emitText(v, idx, cursor, moist, moistX, cardY + 28, 13, mr, mg, mb);

                // Fertilized cue: this crop will yield HIGH quality at harvest. Small green tag
                // after the moisture readout (worst case "PUMPKIN MOIST 100% FERT" still fits the
                // card's inner width). Unfertilized plots get no tag — absence reads as normal.
                if (plot.fertilized) {
                    emitText(v, idx, cursor, "FERT", moistX + textWidth(moist, 13) + 6,
                            cardY + 30, 10, 0.45f, 0.95f, 0.50f);
                }

                // Moisture bar: dark trough across the card's inner width, tinted fill by level.
                // Zero moisture emits only the trough (an empty bar reads as bone dry).
                int barX = cardX + 12;
                int barW = cardW - 24;
                emitRect(v, idx, cursor, barX, cardY + 43, barW, 4, 0.14f, 0.16f, 0.20f);
                if (frac > 0f) {
                    emitRect(v, idx, cursor, barX, cardY + 43, barW * frac, 4, mr, mg, mb);
                }

                long remSec = Math.max(0, (plot.readyAtMillis - nowMillis + 999) / 1000);
                String timeText;
                if (remSec > 86400) {
                    timeText = ">24H TO READY";
                } else if (remSec >= 60) {
                    timeText = (remSec / 60) + "M " + (remSec % 60) + "S TO READY";
                } else {
                    timeText = remSec + "S TO READY";
                }
                if (needsWater(plot)) {
                    // Explicit cue while growth is already slowed to <=~0.44x; timer stays visible.
                    emitText(v, idx, cursor, "NEEDS WATER", cardX + 12, cardY + 50, 11,
                            NEEDS_WATER_RGB[0], NEEDS_WATER_RGB[1], NEEDS_WATER_RGB[2]);
                    emitText(v, idx, cursor, timeText,
                            cardX + 12 + textWidth("NEEDS WATER", 11) + 8, cardY + 50, 11,
                            0.85f, 0.90f, 0.95f);
                } else {
                    emitText(v, idx, cursor, timeText, cardX + 12, cardY + 50, 11,
                            0.85f, 0.90f, 0.95f);
                }
            }
            case READY -> {
                String cropName = plot.crop != null ? plot.crop.displayName.toUpperCase() : "CROP";
                emitText(v, idx, cursor, "READY TO HARVEST", cardX + 12, cardY + 28, 13, 1.0f, 0.85f, 0.20f);
                // Harvest yields produce for the barn, not coins (inventory change): show what the
                // action actually grants; selling happens through the market panel [S]. A fertilized
                // plot previews its HIGH-quality yield so the bag's payoff is visible pre-harvest.
                String gain = "[SPACE] +1 " + cropName + (plot.fertilized ? " (HIGH)" : "");
                emitText(v, idx, cursor, gain, cardX + 12, cardY + 50, 11,
                        plot.fertilized ? 0.55f : 0.95f, plot.fertilized ? 0.95f : 0.95f,
                        plot.fertilized ? 0.60f : 1.0f);
            }
            case WITHERED -> {
                emitText(v, idx, cursor, "WITHERED (DEAD)", cardX + 12, cardY + 28, 13, 0.95f, 0.35f, 0.30f);
                emitText(v, idx, cursor, "[SPACE] CLEAR PLOT", cardX + 12, cardY + 50, 11, 0.90f, 0.90f, 0.95f);
            }
        }
    }

    // ---- 5. Center Overlay: Market Sell Panel ----

    /** Price-multiplier thresholds vs base value: at/above reads "good time to sell", at/below "weak". */
    private static final double SELL_PRICE_GOOD = 1.05;
    private static final double SELL_PRICE_WEAK = 0.95;

    private static void buildSellPanel(float[] v, int[] idx, int[] cursor, int sw, int sh,
                                       FarmState farm, long nowMillis) {
        SellPanelLayout l = sellPanelLayout(sw, sh, farm);
        Market market = new Market(); // stateless beyond its seed; default seed for normal play

        // Panel backdrop + gold-ish border (market theme) and title bar.
        emitRect(v, idx, cursor, l.x(), l.y(), l.w(), l.h(), 0.07f, 0.09f, 0.13f);
        emitBorder(v, idx, cursor, l.x(), l.y(), l.w(), l.h(), 2, 0.55f, 0.45f, 0.18f);
        emitRect(v, idx, cursor, l.x() + 2, l.y() + 2, l.w() - 4, SELL_TITLE_H - 4, 0.14f, 0.18f, 0.26f);
        emitText(v, idx, cursor, "MARKET PRICES [S] CLOSE", l.x() + 10, l.y() + 7, 10, 1.0f, 0.85f, 0.30f);

        if (l.rows().isEmpty()) {
            emitCenteredText(v, idx, cursor, "NO PRODUCE TO SELL",
                    l.x(), l.y() + SELL_TITLE_H + 8, l.w(), 16, 13, 0.65f, 0.70f, 0.80f);
            emitCenteredText(v, idx, cursor, "[H] HARVEST READY CROPS FIRST",
                    l.x(), l.y() + SELL_TITLE_H + 30, l.w(), 14, 10, 0.45f, 0.55f, 0.68f);
            // The buy rows still show with an empty barn: supplies are independent of produce.
            emitFertilizerBuyRow(v, idx, cursor, l, farm);
            emitSeedShopSection(v, idx, cursor, l, farm);
            return;
        }

        for (SellRow row : l.rows()) {
            long count = farm.inventory.count(row.crop());
            long highCount = farm.inventory.count(row.crop(), CropQuality.HIGH);
            long price = market.priceUnit(row.crop(), nowMillis);
            double mult = market.multiplier(row.crop(), nowMillis);

            // Row backdrop + crop icon.
            emitRect(v, idx, cursor, l.x() + 6, row.y(), l.w() - 12, SELL_ROW_H - 2, 0.10f, 0.12f, 0.17f);
            emitMiniCropIcon(v, idx, cursor, row.crop(), l.x() + 22, row.y() + SELL_ROW_H / 2 - 1);

            // Name (gold), stack count with the HIGH-quality split when any is held, per-unit
            // price tinted by market level, right-aligned quality-aware total. The total comes
            // from quoteSellHeld — the same computation sell() pays — so the preview never lies.
            String name = row.crop().displayName.toUpperCase();
            int tx = l.x() + 36;
            emitText(v, idx, cursor, name, tx, row.y() + 7, 12, 1.0f, 0.88f, 0.25f);
            tx += textWidth(name, 12) + 8;
            String countStr = highCount > 0 ? "X" + count + " (" + highCount + " HIGH)" : "X" + count;
            emitText(v, idx, cursor, countStr, tx, row.y() + 7, 12, 0.90f, 0.92f, 0.95f);
            tx += textWidth(countStr, 12) + 10;

            float[] tint = mult >= SELL_PRICE_GOOD ? new float[]{0.35f, 0.90f, 0.45f}
                    : mult <= SELL_PRICE_WEAK ? new float[]{0.98f, 0.50f, 0.25f}
                    : new float[]{0.85f, 0.90f, 0.95f};
            emitText(v, idx, cursor, "$" + price + " EA", tx, row.y() + 7, 12, tint[0], tint[1], tint[2]);

            String totalStr = "$" + farm.quoteSellHeld(row.crop(), nowMillis);
            emitText(v, idx, cursor, totalStr, l.x() + l.w() - 12 - textWidth(totalStr, 12),
                    row.y() + 7, 12, 0.55f, 0.85f, 1.00f);
        }

        // Sell-all row: gold-bordered strip; clicking it sells the whole barn at current prices.
        long sum = 0;
        for (SellRow row : l.rows()) {
            sum += farm.quoteSellHeld(row.crop(), nowMillis);
        }
        int allY = l.sellAllY();
        emitRect(v, idx, cursor, l.x() + 6, allY, l.w() - 12, SELL_ROW_H - 2, 0.16f, 0.20f, 0.28f);
        emitBorder(v, idx, cursor, l.x() + 6, allY, l.w() - 12, SELL_ROW_H - 2, 1, 0.75f, 0.60f, 0.22f);
        emitCenteredText(v, idx, cursor, "SELL ALL $" + sum,
                l.x() + 6, allY, l.w() - 12, SELL_ROW_H - 2, 12, 1.0f, 0.85f, 0.30f);

        emitFertilizerBuyRow(v, idx, cursor, l, farm);
        emitSeedShopSection(v, idx, cursor, l, farm);
    }

    /**
     * Fertilizer buy row at the panel's bottom: green-bordered strip, always present (even with an
     * empty barn — buying supplies is independent of holding produce). Shows the bag price and the
     * held count; dims to gray-green when coins cannot afford it. Clicking maps to
     * {@link SellClickAction#BUY_FERTILIZER} via {@link #hitTestSellPanel}.
     */
    private static void emitFertilizerBuyRow(float[] v, int[] idx, int[] cursor,
                                             SellPanelLayout l, FarmState farm) {
        boolean affordable = farm.coins >= FarmState.FERTILIZER_BAG_PRICE;
        int y = l.buyFertY();
        emitRect(v, idx, cursor, l.x() + 6, y, l.w() - 12, SELL_ROW_H - 2, 0.10f, 0.15f, 0.12f);
        emitBorder(v, idx, cursor, l.x() + 6, y, l.w() - 12, SELL_ROW_H - 2, 1,
                affordable ? 0.35f : 0.28f, affordable ? 0.75f : 0.34f, affordable ? 0.40f : 0.28f);
        String label = "BUY FERTILIZER $" + FarmState.FERTILIZER_BAG_PRICE
                + " | HELD:" + farm.fertilizerBags;
        emitCenteredText(v, idx, cursor, label,
                l.x() + 6, y, l.w() - 12, SELL_ROW_H - 2, 12,
                affordable ? 0.55f : 0.45f, affordable ? 0.95f : 0.50f, affordable ? 0.60f : 0.45f);
    }

    /**
     * Tier-1 #2 seed shop: a small header strip plus one buy row per CropType (always all of
     * them — seeds are the planting input, so the shelf never empties of options). Each row shows
     * the crop icon, name, packet price ({@link FarmState#SEED_PACKET_SIZE} x seedCost) and held
     * count; the border/text dim when coins cannot afford the packet. Clicking maps to
     * {@link SellClickAction#BUY_SEEDS} with the row's crop via {@link #hitTestSellPanel}.
     */
    private static void emitSeedShopSection(float[] v, int[] idx, int[] cursor,
                                            SellPanelLayout l, FarmState farm) {
        // Header strip: dim gold label on the panel backdrop, left-aligned like the title bar's.
        emitText(v, idx, cursor, "SEED SHOP", l.x() + 10, l.seedHeaderY() + 4, 10, 0.85f, 0.70f, 0.30f);

        for (SellRow row : l.seedRows()) {
            long packetCost = (long) FarmState.SEED_PACKET_SIZE * row.crop().seedCost;
            boolean affordable = farm.coins >= packetCost;
            int y = row.y();
            emitRect(v, idx, cursor, l.x() + 6, y, l.w() - 12, SELL_ROW_H - 2, 0.10f, 0.13f, 0.16f);
            emitBorder(v, idx, cursor, l.x() + 6, y, l.w() - 12, SELL_ROW_H - 2, 1,
                    affordable ? 0.30f : 0.26f, affordable ? 0.55f : 0.32f, affordable ? 0.75f : 0.40f);
            emitMiniCropIcon(v, idx, cursor, row.crop(), l.x() + 22, y + SELL_ROW_H / 2 - 1);

            String name = row.crop().displayName.toUpperCase();
            int tx = l.x() + 36;
            emitText(v, idx, cursor, name, tx, y + 7, 12, 1.0f, 0.88f, 0.25f);
            tx += textWidth(name, 12) + 10;

            String price = "x" + FarmState.SEED_PACKET_SIZE + " $" + packetCost;
            emitText(v, idx, cursor, price, tx, y + 7, 12,
                    affordable ? 0.60f : 0.45f, affordable ? 0.85f : 0.50f, affordable ? 1.00f : 0.60f);

            // Held count right-aligned: the supply readout that tells the player when to restock.
            String held = "HELD:" + farm.seeds.count(row.crop());
            emitText(v, idx, cursor, held, l.x() + l.w() - 12 - textWidth(held, 12), y + 7, 12,
                    farm.seeds.count(row.crop()) > 0 ? 0.55f : 0.95f,
                    farm.seeds.count(row.crop()) > 0 ? 0.85f : 0.40f,
                    farm.seeds.count(row.crop()) > 0 ? 1.00f : 0.35f);
        }
    }

    // ---- 2D Primitive Emitters ----

    private static void emitRect(float[] v, int[] idx, int[] cursor,
                                 float x, float y, float w, float h,
                                 float r, float g, float b) {
        emitQuad2D(v, idx, cursor, x, y, x + w, y, x, y + h, x + w, y + h, r, g, b);
    }

    private static void emitBorder(float[] v, int[] idx, int[] cursor,
                                   float x, float y, float w, float h, int th,
                                   float r, float g, float b) {
        emitRect(v, idx, cursor, x, y, w, th, r, g, b); // top
        emitRect(v, idx, cursor, x, y + h - th, w, th, r, g, b); // bottom
        emitRect(v, idx, cursor, x, y + th, th, h - 2 * th, r, g, b); // left
        emitRect(v, idx, cursor, x + w - th, y + th, th, h - 2 * th, r, g, b); // right
    }

    private static void emitDiamond(float[] v, int[] idx, int[] cursor,
                                    float cx, float cy, float rad,
                                    float r, float g, float b) {
        emitQuad2D(v, idx, cursor,
                cx, cy - rad,
                cx + rad, cy,
                cx - rad, cy,
                cx, cy + rad,
                r, g, b);
    }

    private static void emitQuad2D(float[] v, int[] idx, int[] cursor,
                                   float x0, float y0,
                                   float x1, float y1,
                                   float x2, float y2,
                                   float x3, float y3,
                                   float r, float g, float b) {
        // Tripwire (mirrors VulkanRenderer.uploadCombinedMesh's pre-map check): build() sizes its
        // arrays for exactly MAX_HUD_QUADS quads and every emitter funnels through here — the only
        // write path into v/idx — so a budget breach would otherwise surface as a raw
        // ArrayIndexOutOfBoundsException mid-frame. Fail loudly with exact numbers instead. One
        // int compare per quad, no allocation; the element name isn't available this deep, so the
        // quad's screen position is the cheap hint.
        if (cursor[0] + 4 * FarmMeshBuilder.VERTEX_FLOATS > MAX_BUILD_FLOATS) {
            throw new IllegalStateException("HUD exceeds quad budget: emitted " + (cursor[0] / (4 * FarmMeshBuilder.VERTEX_FLOATS))
                    + "/" + MAX_HUD_QUADS + " quads, next at (" + x0 + "," + y0 + ")"
                    + " — re-measure with HudBuilderTest's saturation tests before raising the cap");
        }
        int base = cursor[0] / FarmMeshBuilder.VERTEX_FLOATS;
        int vc = cursor[0];
        int vf = FarmMeshBuilder.VERTEX_FLOATS;
        putV(v, vc, x0, y0, r, g, b);
        putV(v, vc + vf, x1, y1, r, g, b);
        putV(v, vc + 2 * vf, x2, y2, r, g, b);
        putV(v, vc + 3 * vf, x3, y3, r, g, b);

        int ic = cursor[1];
        idx[ic] = base;
        idx[ic + 1] = base + 1;
        idx[ic + 2] = base + 2;
        idx[ic + 3] = base + 2;
        idx[ic + 4] = base + 1;
        idx[ic + 5] = base + 3;

        cursor[0] += 4 * FarmMeshBuilder.VERTEX_FLOATS;
        cursor[1] += 6;
    }

    /**
     * A3.12 motion context read by {@link #putV}: a global alpha multiplier (intro fade, toast /
     * label / pulse fades) and a y-offset (bottom-row intro slide). Set at the top of EVERY build
     * call — with no motion they are exactly 1.0 / 0, so the static HUD is byte-identical to the
     * pre-motion one. Single-threaded by construction: builds never nest or run concurrently.
     */
    private static float alphaScale = 1f;
    private static float ySlide = 0f;

    /** Single vertex write point for HUD quads: alpha and slide come from the motion context. */
    private static void putV(float[] v, int o, float x, float y, float r, float g, float b) {
        v[o] = x;
        v[o + 1] = y + ySlide;
        v[o + 2] = 0.0f;
        v[o + 3] = r;
        v[o + 4] = g;
        v[o + 5] = b;
        v[o + 6] = 0.0f;
        v[o + 7] = 0.0f;
        v[o + 8] = 1.0f;
        v[o + 9] = alphaScale;
    }

    // ---- Vector Segment Font Renderer ----

    public static int textWidth(String text, int size) {
        if (text == null || text.isEmpty()) return 0;
        int charW = size * 5 / 8;
        int spacing = Math.max(2, size / 4);
        return text.length() * (charW + spacing) - spacing;
    }

    private static void emitCenteredText(float[] v, int[] idx, int[] cursor, String text,
                                         int boxX, int boxY, int boxW, int boxH, int size,
                                         float r, float g, float b) {
        int tw = textWidth(text, size);
        int tx = boxX + (boxW - tw) / 2;
        int ty = boxY + (boxH - size) / 2;
        emitText(v, idx, cursor, text, tx, ty, size, r, g, b);
    }

    private static void emitText(float[] v, int[] idx, int[] cursor, String text,
                                 int x, int y, int size, float r, float g, float b) {
        if (text == null || text.isEmpty()) return;
        int cx = x;
        int charW = size * 5 / 8;
        int spacing = Math.max(2, size / 4);

        for (int i = 0; i < text.length(); i++) {
            char c = Character.toUpperCase(text.charAt(i));
            emitChar(v, idx, cursor, c, cx, y, charW, size, r, g, b);
            cx += charW + spacing;
        }
    }

    private static void emitChar(float[] v, int[] idx, int[] cursor, char c,
                                 int x, int y, int w, int h, float r, float g, float b) {
        if (c == ' ') return;
        int th = Math.max(2, h / 7);
        int halfH = h / 2;

        int mask = 0;
        switch (c) {
            case '0' -> mask = 0x3F;
            case '1' -> mask = 0x06;
            case '2' -> mask = 0x5B;
            case '3' -> mask = 0x4F;
            case '4' -> mask = 0x66;
            case '5' -> mask = 0x6D;
            case '6' -> mask = 0x7D;
            case '7' -> mask = 0x07;
            case '8' -> mask = 0x7F;
            case '9' -> mask = 0x6F;
            case 'A' -> mask = 0x77;
            case 'B' -> mask = 0x7C;
            case 'C' -> mask = 0x39;
            case 'D' -> mask = 0x5E;
            case 'E' -> mask = 0x79;
            case 'F' -> mask = 0x71;
            case 'G' -> mask = 0x3D;
            case 'H' -> mask = 0x76;
            case 'I' -> {
                emitRect(v, idx, cursor, x + w / 2 - th / 2, y, th, h, r, g, b);
                return;
            }
            case 'J' -> mask = 0x1E;
            case 'K' -> {
                emitRect(v, idx, cursor, x, y, th, h, r, g, b);
                emitRect(v, idx, cursor, x + th, y + halfH - th, w - th, th, r, g, b);
                emitRect(v, idx, cursor, x + w - th, y, th, halfH, r, g, b);
                emitRect(v, idx, cursor, x + w - th, y + halfH, th, halfH, r, g, b);
                return;
            }
            case 'L' -> mask = 0x38;
            case 'M' -> {
                emitRect(v, idx, cursor, x, y, th, h, r, g, b);
                emitRect(v, idx, cursor, x + w - th, y, th, h, r, g, b);
                emitRect(v, idx, cursor, x, y, w, th, r, g, b);
                emitRect(v, idx, cursor, x + w / 2 - th / 2, y, th, halfH, r, g, b);
                return;
            }
            case 'N' -> {
                emitRect(v, idx, cursor, x, y, th, h, r, g, b);
                emitRect(v, idx, cursor, x + w - th, y, th, h, r, g, b);
                emitRect(v, idx, cursor, x, y, w, th, r, g, b);
                return;
            }
            case 'O' -> mask = 0x3F;
            case 'P' -> mask = 0x73;
            case 'Q' -> {
                mask = 0x3F;
                emitRect(v, idx, cursor, x + w - th - 2, y + h - th - 2, th + 3, th + 3, r, g, b);
            }
            case 'R' -> {
                emitRect(v, idx, cursor, x, y, th, h, r, g, b);
                emitRect(v, idx, cursor, x, y, w, th, r, g, b);
                emitRect(v, idx, cursor, x + w - th, y, th, halfH, r, g, b);
                emitRect(v, idx, cursor, x, y + halfH - th / 2, w, th, r, g, b);
                emitRect(v, idx, cursor, x + w / 2, y + halfH, th, halfH, r, g, b);
                return;
            }
            case 'S' -> mask = 0x6D;
            case 'T' -> {
                emitRect(v, idx, cursor, x, y, w, th, r, g, b);
                emitRect(v, idx, cursor, x + w / 2 - th / 2, y, th, h, r, g, b);
                return;
            }
            case 'U' -> mask = 0x3E;
            case 'V' -> {
                emitRect(v, idx, cursor, x, y, th, h - th, r, g, b);
                emitRect(v, idx, cursor, x + w - th, y, th, h - th, r, g, b);
                emitRect(v, idx, cursor, x + th, y + h - th, w - 2 * th, th, r, g, b);
                return;
            }
            case 'W' -> {
                emitRect(v, idx, cursor, x, y, th, h, r, g, b);
                emitRect(v, idx, cursor, x + w - th, y, th, h, r, g, b);
                emitRect(v, idx, cursor, x + w / 2 - th / 2, y + halfH, th, halfH, r, g, b);
                emitRect(v, idx, cursor, x, y + h - th, w, th, r, g, b);
                return;
            }
            case 'X' -> {
                emitRect(v, idx, cursor, x, y, th, halfH, r, g, b);
                emitRect(v, idx, cursor, x + w - th, y, th, halfH, r, g, b);
                emitRect(v, idx, cursor, x + th, y + halfH - th / 2, w - 2 * th, th, r, g, b);
                emitRect(v, idx, cursor, x, y + halfH, th, halfH, r, g, b);
                emitRect(v, idx, cursor, x + w - th, y + halfH, th, halfH, r, g, b);
                return;
            }
            case 'Y' -> mask = 0x6E;
            case 'Z' -> mask = 0x5B;
            case '%' -> {
                // Two corner blocks plus stepped diagonal dots (axis-aligned approximation
                // of the slash, matching this font's rect-only style).
                int bw = Math.max(2, w / 2);
                int bh = Math.max(2, h / 4);
                emitRect(v, idx, cursor, x, y, bw, bh, r, g, b); // top-left block
                emitRect(v, idx, cursor, x + w - bw, y + h - bh, bw, bh, r, g, b); // bottom-right block
                int d = th; // diagonal dot size ~ stroke thickness
                for (int i = 1; i <= 3; i++) {
                    emitRect(v, idx, cursor, x + w * i / 4f - d / 2f, y + h * (4 - i) / 4f - d / 2f, d, d, r, g, b);
                }
            }
            case '$' -> {
                mask = 0x6D;
                emitRect(v, idx, cursor, x + w / 2 - 1, y - 2, 2, h + 4, r, g, b);
            }
            case ':' -> {
                emitRect(v, idx, cursor, x + w / 2 - 1, y + h / 4, 3, 3, r, g, b);
                emitRect(v, idx, cursor, x + w / 2 - 1, y + h * 3 / 4, 3, 3, r, g, b);
                return;
            }
            case '-' -> mask = 0x40;
            case '+' -> {
                mask = 0x40;
                emitRect(v, idx, cursor, x + w / 2 - th / 2, y + 2, th, h - 4, r, g, b);
            }
            case '[' -> {
                int armW = Math.max(2, w / 2);
                emitRect(v, idx, cursor, x + 2, y, th, h, r, g, b);
                emitRect(v, idx, cursor, x + 2, y, armW, th, r, g, b);
                emitRect(v, idx, cursor, x + 2, y + h - th, armW, th, r, g, b);
                return;
            }
            case ']' -> {
                int armW = Math.max(2, w / 2);
                emitRect(v, idx, cursor, x + w - th - 2, y, th, h, r, g, b);
                emitRect(v, idx, cursor, x + w - armW - 2, y, armW, th, r, g, b);
                emitRect(v, idx, cursor, x + w - armW - 2, y + h - th, armW, th, r, g, b);
                return;
            }
            case '/' -> {
                emitRect(v, idx, cursor, x + w - th, y, th, halfH, r, g, b);
                emitRect(v, idx, cursor, x, y + halfH, th, halfH, r, g, b);
                emitRect(v, idx, cursor, x, y + halfH - th / 2, w, th, r, g, b);
                return;
            }
            case '|' -> {
                emitRect(v, idx, cursor, x + w / 2 - th / 2, y, th, h, r, g, b);
                return;
            }
            case '!' -> {
                emitRect(v, idx, cursor, x + w / 2 - th / 2, y, th, h - 4, r, g, b);
                emitRect(v, idx, cursor, x + w / 2 - th / 2, y + h - 2, th, 2, r, g, b);
                return;
            }
            case ',' -> {
                emitRect(v, idx, cursor, x + w / 2 - 1, y + h - 4, 2, 4, r, g, b);
                return;
            }
            case '.' -> {
                emitRect(v, idx, cursor, x + w / 2 - 1, y + h - 3, 3, 3, r, g, b);
                return;
            }
            default -> {
                return;
            }
        }

        if ((mask & 0x01) != 0) emitRect(v, idx, cursor, x, y, w, th, r, g, b);
        if ((mask & 0x02) != 0) emitRect(v, idx, cursor, x + w - th, y, th, halfH, r, g, b);
        if ((mask & 0x04) != 0) emitRect(v, idx, cursor, x + w - th, y + halfH, th, halfH, r, g, b);
        if ((mask & 0x08) != 0) emitRect(v, idx, cursor, x, y + h - th, w, th, r, g, b);
        if ((mask & 0x10) != 0) emitRect(v, idx, cursor, x, y + halfH, th, halfH, r, g, b);
        if ((mask & 0x20) != 0) emitRect(v, idx, cursor, x, y, th, halfH, r, g, b);
        if ((mask & 0x40) != 0) emitRect(v, idx, cursor, x, y + halfH - th / 2, w, th, r, g, b);
    }
}
