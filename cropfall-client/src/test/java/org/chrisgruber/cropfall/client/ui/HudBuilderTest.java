package org.chrisgruber.cropfall.client.ui;

import static org.junit.jupiter.api.Assertions.*;

import org.chrisgruber.cropfall.client.engine.InputState;
import org.chrisgruber.cropfall.client.engine.InputState.Tool;
import org.chrisgruber.cropfall.client.graphics.FarmMeshBuilder;
import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.chrisgruber.cropfall.common.sim.Plot;
import org.chrisgruber.cropfall.common.sim.PlotState;
import org.junit.jupiter.api.Test;

class HudBuilderTest {

    @Test
    void hudMeshLayoutAndIndices() {
        FarmState farm = new FarmState(4, 4, 500);
        InputState input = new InputState();
        var hudMesh = HudBuilder.build(1280, 720, farm, input, 10_000L);

        assertTrue(hudMesh.vertices().length > 0);
        assertEquals(0, hudMesh.vertices().length % (4 * FarmMeshBuilder.VERTEX_FLOATS));
        assertEquals(0, hudMesh.indices().length % 6);

        int maxVert = hudMesh.vertices().length / FarmMeshBuilder.VERTEX_FLOATS - 1;
        for (int i : hudMesh.indices()) {
            assertTrue(i >= 0 && i <= maxVert);
        }
    }

    @Test
    void hotbarClickDetection() {
        int sw = 1280;
        int sh = 720;
        int startX = HudBuilder.hotbarStartX(sw);
        int startY = HudBuilder.hotbarStartY(sh);

        // Click on each slot center
        for (int i = 0; i < HudBuilder.TOTAL_SLOTS; i++) {
            double mx = startX + i * (HudBuilder.SLOT_W + HudBuilder.SLOT_GAP) + HudBuilder.SLOT_W / 2.0;
            double my = startY + HudBuilder.SLOT_H / 2.0;
            assertEquals(i, HudBuilder.getClickedSlot(mx, my, sw, sh));
        }

        // Outside hotbar
        assertEquals(-1, HudBuilder.getClickedSlot(10, 10, sw, sh));
        assertEquals(-1, HudBuilder.getClickedSlot(startX - 50, startY, sw, sh));
        assertEquals(-1, HudBuilder.getClickedSlot(startX, startY - 50, sw, sh));
    }

    @Test
    void buildsCleanlyForAllToolsAndCropStates() {
        FarmState farm = new FarmState(5, 5, 1000);
        // Set up various plot states
        farm.plow(0, 0); // PLOWED
        farm.plow(0, 1);
        farm.seeds.add(CropType.WHEAT, 3); // planting consumes held seeds now
        farm.plant(0, 1, CropType.WHEAT, 1_000L); // GROWING dry
        farm.plow(0, 2);
        farm.seeds.add(CropType.CARROT, 1);
        farm.plant(0, 2, CropType.CARROT, 1_000L);
        farm.water(0, 2, 2_000L); // GROWING watered
        farm.plow(0, 3);
        farm.plant(0, 3, CropType.WHEAT, 1_000L);
        farm.tick(1_000L + 60_000L); // READY
        farm.plow(0, 4);
        farm.plant(0, 4, CropType.WHEAT, 1_000L);
        farm.tick(1_000L + 60_000L + FarmState.WITHER_GRACE_SECONDS * 1000L); // WITHERED

        InputState input = new InputState();

        // Test each tool mode and each plot inspection
        for (Tool tool : Tool.values()) {
            input.tool = tool;
            for (CropType crop : CropType.values()) {
                input.crop = crop;
                for (int z = 0; z < 5; z++) {
                    input.selX = 0;
                    input.selZ = z;
                    input.hasSelection = true;
                    var mesh = HudBuilder.build(1280, 720, farm, input, 10_000L);
                    assertTrue(mesh.vertices().length > 0);
                    assertTrue(mesh.indices().length > 0);
                }
            }
        }

        // Test without selection
        input.hasSelection = false;
        var noSelMesh = HudBuilder.build(1280, 720, farm, input, 10_000L);
        assertTrue(noSelMesh.vertices().length > 0);
    }

    @Test
    void needsWaterOnlyForDryGrowingPlots() {
        FarmState farm = new FarmState(2, 2, 500);
        assertFalse(HudBuilder.needsWater(farm.plot(0, 0)), "GRASS never needs water");

        assertTrue(farm.plow(0, 0));
        assertFalse(HudBuilder.needsWater(farm.plot(0, 0)), "PLOWED soil never needs water");

        farm.seeds.add(CropType.WHEAT, 1);
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        Plot g = farm.plot(0, 0);
        assertTrue(HudBuilder.needsWater(g), "freshly planted dry soil needs water");

        // Threshold is strictly-below: exactly NEEDS_WATER_MOISTURE does not cue.
        g.moisture = HudBuilder.NEEDS_WATER_MOISTURE;
        assertFalse(HudBuilder.needsWater(g));
        g.moisture = HudBuilder.NEEDS_WATER_MOISTURE - 0.1f;
        assertTrue(HudBuilder.needsWater(g));

        farm.water(0, 0, 0);
        assertFalse(HudBuilder.needsWater(g), "watered soil does not need water");

        // Residual moisture on a ripe plot must NOT cue (no misleading prompt post-ripening).
        g.state = PlotState.READY;
        g.moisture = 10f;
        assertFalse(HudBuilder.needsWater(g));

        // Withered plots keep that same frozen residual and must not cue either: dead crops
        // are never watered, so a prompt there would be misleading just like on READY.
        g.state = PlotState.WITHERED;
        assertFalse(HudBuilder.needsWater(g));
    }

    @Test
    void moistureFractionClampsToUnitRange() {
        FarmState farm = new FarmState(1, 1, 0);
        Plot p = farm.plot(0, 0);
        assertEquals(0f, HudBuilder.moistureFraction(p), 0f);
        p.moisture = FarmState.MOISTURE_MAX;
        assertEquals(1f, HudBuilder.moistureFraction(p), 0f);
        // Defensive clamps: the sim never produces out-of-range moisture, but a negative or
        // over-max value must not yield negative bar widths or >1 fills.
        p.moisture = -5f;
        assertEquals(0f, HudBuilder.moistureFraction(p), 0f);
        p.moisture = 150f;
        assertEquals(1f, HudBuilder.moistureFraction(p), 0f);
    }

    @Test
    void growingInspectorMoistureReadoutBuildsCleanlyAndDeterministically() {
        FarmState farm = new FarmState(2, 2, 500);
        assertTrue(farm.plow(0, 0));
        farm.seeds.add(CropType.WHEAT, 1); // planting consumes a held seed now
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0)); // GROWING dry -> NEEDS WATER cue path
        Plot p = farm.plot(0, 0);

        InputState input = new InputState();
        input.hasSelection = true;
        input.selX = 0;
        input.selZ = 0;

        // Dry: cue text present, bar trough only (no fill quad at zero moisture).
        var dryMesh = HudBuilder.build(1280, 720, farm, input, 30_000L);
        assertValidHudMesh(dryMesh);

        // Mid levels with identically shaped digits ("MOIST 30%" vs "MOIST 50%"): no cue,
        // partial bar fill. Same element count — the bar reacts via width/color, never geometry.
        // (Count equality is only asserted across same-digit-shape readouts: this segment font
        // draws different digits with different rect counts, e.g. '9' has more segments than '3'.)
        p.moisture = 30f;
        var midMesh = HudBuilder.build(1280, 720, farm, input, 30_000L);
        assertValidHudMesh(midMesh);

        p.moisture = 50f;
        var highMesh = HudBuilder.build(1280, 720, farm, input, 30_000L);
        assertValidHudMesh(highMesh);
        assertEquals(midMesh.vertices().length, highMesh.vertices().length);

        // The dry inspector carries the NEEDS WATER cue text: strictly more geometry than the
        // cue-free mid-level card (which only adds a single fill quad in exchange).
        assertTrue(dryMesh.vertices().length > midMesh.vertices().length,
                "NEEDS WATER cue should add visible geometry to the dry inspector");

        // Saturated reads "MOIST 100%" — one digit longer than two-digit levels, so its mesh is
        // legitimately larger; it must still build cleanly and deterministically.
        p.moisture = FarmState.MOISTURE_MAX;
        var wetMesh = HudBuilder.build(1280, 720, farm, input, 30_000L);
        assertValidHudMesh(wetMesh);

        // Deterministic for identical inputs (vector HUD has no wall-clock dependence here).
        var wetAgain = HudBuilder.build(1280, 720, farm, input, 30_000L);
        assertArrayEquals(wetMesh.vertices(), wetAgain.vertices());
        assertArrayEquals(wetMesh.indices(), wetAgain.indices());
    }

    @Test
    void moistureBarQuadsArePinnedInGeometry() {
        FarmState farm = new FarmState(2, 2, 500);
        assertTrue(farm.plow(0, 0));
        farm.seeds.add(CropType.WHEAT, 1); // planting consumes a held seed now
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0)); // GROWING dry -> NEEDS WATER cue path
        Plot p = farm.plot(0, 0);

        InputState input = new InputState();
        input.hasSelection = true;
        input.selX = 0;
        input.selZ = 0;

        // m=0 emits the trough only (fraction 0 skips the fill); m=6 adds exactly one narrow
        // fill quad. Both levels sit below the needs-water threshold, so both cards carry the
        // identical cue and timer text, and "MOIST 0%" vs "MOIST 6%" draw digits with equal
        // rect counts ('0' and '6' masks are both 6 segments) — the vertex delta is therefore
        // exactly one fill quad, with no digit-shape correction needed.
        var dryMesh = HudBuilder.build(1280, 720, farm, input, 30_000L);
        p.moisture = 6f;
        var dampMesh = HudBuilder.build(1280, 720, farm, input, 30_000L);

        assertEquals(dryMesh.vertices().length + 4 * FarmMeshBuilder.VERTEX_FLOATS,
                dampMesh.vertices().length, "the fill quad must be the only geometry difference");

        // Direct geometric pin on the bar row itself: exactly one quad (the trough) when dry,
        // two (trough + fill) when damp. Deleting either emitRect in HudBuilder's GROWING case
        // drops one of these counts and fails this test.
        int barY = HudBuilder.hotbarStartY(720) + 43; // inspector card row: cardY + 43, height 4
        assertEquals(1, countQuadsInRow(dryMesh, barY), "trough quad missing at moisture 0");
        assertEquals(2, countQuadsInRow(dampMesh, barY), "fill quad missing at moisture 6");
    }

    /** Counts quads whose y extent lies exactly in the inspector's moisture-bar row [barY, barY+4]. */
    private static int countQuadsInRow(FarmMeshBuilder.MeshData mesh, int barY) {
        float[] v = mesh.vertices();
        int stride = 4 * FarmMeshBuilder.VERTEX_FLOATS;
        int count = 0;
        for (int q = 0; q * stride < v.length; q++) {
            float ymin = Float.MAX_VALUE;
            float ymax = -Float.MAX_VALUE;
            for (int i = 0; i < 4; i++) {
                float y = v[q * stride + i * FarmMeshBuilder.VERTEX_FLOATS + 1];
                ymin = Math.min(ymin, y);
                ymax = Math.max(ymax, y);
            }
            if (ymin == barY && ymax == barY + 4) count++;
        }
        return count;
    }

    // ---- Market sell panel (U-SELL-UI) ----

    @Test
    void sellPanelRowsFollowInventoryAndHitTestMapsClicks() {
        FarmState farm = new FarmState(4, 4, 100);
        farm.inventory.add(CropType.WHEAT, 2);
        farm.inventory.add(CropType.PUMPKIN, 1); // CARROT deliberately left at zero: no row for it

        var l = HudBuilder.sellPanelLayout(1280, 720, farm);
        assertEquals(2, l.rows().size());
        assertEquals(CropType.WHEAT, l.rows().get(0).crop(), "rows follow CropType ordinal order");
        assertEquals(CropType.PUMPKIN, l.rows().get(1).crop());
        assertTrue(l.sellAllY() > 0);
        // Panel sits above the quick-controls legend strip and never under the top status bar.
        assertTrue(l.y() >= 58);
        assertTrue(l.y() + l.h() <= HudBuilder.hotbarStartY(720) - 24,
                "panel must not overlap the legend strip / hotbar");

        int sw = 1280;
        int sh = 720;
        int midX = l.x() + l.w() / 2;

        var wheatClick = HudBuilder.hitTestSellPanel(midX, l.rows().get(0).y(), sw, sh, farm);
        assertEquals(HudBuilder.SellClickAction.SELL_CROP, wheatClick.action());
        assertEquals(CropType.WHEAT, wheatClick.crop(), "row top edge is inclusive");

        var pumpkinClick = HudBuilder.hitTestSellPanel(midX, l.rows().get(1).y() + HudBuilder.SELL_ROW_H - 1, sw, sh, farm);
        assertEquals(HudBuilder.SellClickAction.SELL_CROP, pumpkinClick.action());
        assertEquals(CropType.PUMPKIN, pumpkinClick.crop(), "row bottom edge is exclusive");

        var sellAllClick = HudBuilder.hitTestSellPanel(midX, l.sellAllY() + 2, sw, sh, farm);
        assertEquals(HudBuilder.SellClickAction.SELL_ALL, sellAllClick.action());

        // The fertilizer buy row sits directly below the sell-all row and maps to BUY_FERTILIZER.
        assertTrue(l.buyFertY() > l.sellAllY(), "buy row must sit below the sell-all row");
        var buyClick = HudBuilder.hitTestSellPanel(midX, l.buyFertY() + 2, sw, sh, farm);
        assertEquals(HudBuilder.SellClickAction.BUY_FERTILIZER, buyClick.action());
        assertNull(buyClick.crop(), "buy row carries no crop");

        // Title bar and padding are dead zones: clicks there neither sell nor dismiss.
        var titleClick = HudBuilder.hitTestSellPanel(midX, l.y() + 4, sw, sh, farm);
        assertEquals(HudBuilder.SellClickAction.DEAD_ZONE, titleClick.action());

        // Outside the panel in any direction dismisses it.
        assertEquals(HudBuilder.SellClickAction.OUTSIDE_PANEL,
                HudBuilder.hitTestSellPanel(5, 5, sw, sh, farm).action());
        assertEquals(HudBuilder.SellClickAction.OUTSIDE_PANEL,
                HudBuilder.hitTestSellPanel(midX, l.y() + l.h() + 1, sw, sh, farm).action());
        assertEquals(HudBuilder.SellClickAction.OUTSIDE_PANEL,
                HudBuilder.hitTestSellPanel(l.x() - 1, l.y() + l.h() / 2.0, sw, sh, farm).action());
    }

    @Test
    void emptyBarnStillOffersFertilizerBuyRow() {
        FarmState farm = new FarmState(4, 4, 100); // no produce at all
        var l = HudBuilder.sellPanelLayout(1280, 720, farm);
        assertTrue(l.rows().isEmpty());
        assertEquals(-1, l.sellAllY(), "no sell-all row without produce");
        assertTrue(l.buyFertY() > l.y() + HudBuilder.SELL_TITLE_H,
                "buy row must sit inside the message body area");
        assertTrue(l.buyFertY() + HudBuilder.SELL_ROW_H <= l.y() + l.h(),
                "buy row must fit within the panel");

        var click = HudBuilder.hitTestSellPanel(l.x() + l.w() / 2.0, l.buyFertY() + 2, 1280, 720, farm);
        assertEquals(HudBuilder.SellClickAction.BUY_FERTILIZER, click.action());

        // And the panel with the buy row still builds a valid mesh (message + buy row).
        InputState input = new InputState();
        input.sellPanelOpen = true;
        assertValidHudMesh(HudBuilder.build(1280, 720, farm, input, 30_000L));
    }

    /**
     * Tier-1 #2 seed shop geometry: one buy row per CropType in ordinal order — always present,
     * even with an empty barn and an empty seed store (seeds are the planting input, never
     * optional). Rows map to BUY_SEEDS carrying their crop; the header strip between the
     * fertilizer row and the first seed row is a dead zone. Pre-existing mappings (produce rows,
     * sell-all, fertilizer) must survive the taller panel untouched.
     */
    @Test
    void seedShopSectionAlwaysPresentAndHitsMapToBuySeeds() {
        FarmState farm = new FarmState(4, 4, 100); // empty barn AND empty seed store
        var l = HudBuilder.sellPanelLayout(1280, 720, farm);

        assertEquals(CropType.values().length, l.seedRows().size());
        for (int i = 0; i < CropType.values().length; i++) {
            assertEquals(CropType.values()[i], l.seedRows().get(i).crop(), "seed rows follow ordinal order");
        }

        // Section order: fertilizer buy row -> seed header -> seed rows, all inside the panel.
        assertTrue(l.buyFertY() > 0);
        assertTrue(l.seedHeaderY() >= l.buyFertY() + HudBuilder.SELL_ROW_H,
                "seed header must sit below the fertilizer row");
        int lastSeedBottom = l.seedRows().get(l.seedRows().size() - 1).y() + HudBuilder.SELL_ROW_H;
        assertTrue(lastSeedBottom <= l.y() + l.h(), "seed rows must fit within the panel");

        int sw = 1280;
        int sh = 720;
        int midX = l.x() + l.w() / 2;

        // Each seed row maps to BUY_SEEDS with its crop; top edge inclusive, bottom exclusive.
        for (var row : l.seedRows()) {
            var top = HudBuilder.hitTestSellPanel(midX, row.y(), sw, sh, farm);
            assertEquals(HudBuilder.SellClickAction.BUY_SEEDS, top.action());
            assertEquals(row.crop(), top.crop());
            var bottom = HudBuilder.hitTestSellPanel(midX, row.y() + HudBuilder.SELL_ROW_H - 1, sw, sh, farm);
            assertEquals(HudBuilder.SellClickAction.BUY_SEEDS, bottom.action());
            assertEquals(row.crop(), bottom.crop());
        }

        // The header strip itself is a dead zone: no accidental purchase between rows.
        var header = HudBuilder.hitTestSellPanel(midX, l.seedHeaderY() + 2, sw, sh, farm);
        assertEquals(HudBuilder.SellClickAction.DEAD_ZONE, header.action());

        // Pre-existing mappings survive the taller panel: produce row, sell-all and fertilizer.
        farm.inventory.add(CropType.WHEAT, 1);
        var l2 = HudBuilder.sellPanelLayout(sw, sh, farm);
        assertEquals(1, l2.rows().size());
        assertEquals(HudBuilder.SellClickAction.SELL_CROP,
                HudBuilder.hitTestSellPanel(midX, l2.rows().get(0).y(), sw, sh, farm).action());
        assertEquals(HudBuilder.SellClickAction.SELL_ALL,
                HudBuilder.hitTestSellPanel(midX, l2.sellAllY() + 2, sw, sh, farm).action());
        assertEquals(HudBuilder.SellClickAction.BUY_FERTILIZER,
                HudBuilder.hitTestSellPanel(midX, l2.buyFertY() + 2, sw, sh, farm).action());

        // And the stocked panel builds a valid mesh with the whole seed shelf painted.
        InputState input = new InputState();
        input.sellPanelOpen = true;
        assertValidHudMesh(HudBuilder.build(sw, sh, farm, input, 30_000L));
    }

    @Test
    void weatherBadgeAndFertilizerCuesBuildCleanly() {
        FarmState farm = new FarmState(4, 4, 500);
        InputState input = new InputState();
        input.hasSelection = true;
        input.selX = 0;
        input.selZ = 0;

        // Every weather state must paint the badge without throwing (tint + name + countdown).
        long period = org.chrisgruber.cropfall.common.sim.Weather.WEATHER_PERIOD_MILLIS;
        for (int phase = 0; phase < 4; phase++) {
            final long now = period * phase + 1_000L;
            var mesh = assertDoesNotThrow(() -> HudBuilder.build(1280, 720, farm, input, now));
            assertValidHudMesh(mesh);
        }

        // Narrow windows skip the badge (overlap guard) but still build cleanly.
        assertValidHudMesh(HudBuilder.build(640, 720, farm, input, 1_000L));

        // Fertilized GROWING plot (FERT tag) and fertilized READY plot ((HIGH) preview) both paint.
        farm.level = 3; // pumpkin needs level 3
        assertTrue(farm.plow(0, 0));
        farm.seeds.add(CropType.PUMPKIN, 1); // planting consumes a held seed now
        assertTrue(farm.plant(0, 0, CropType.PUMPKIN, 0));
        farm.fertilizerBags = 2;
        assertTrue(farm.fertilize(0, 0));
        assertValidHudMesh(HudBuilder.build(1280, 720, farm, input, 30_000L));

        farm.tick(farm.plot(0, 0).readyAtMillis);
        assertEquals(PlotState.READY, farm.plot(0, 0).state);
        assertValidHudMesh(HudBuilder.build(1280, 720, farm, input, farm.plot(0, 0).readyAtMillis));

        // formatDuration boundaries: hour+/minute+/second-only forms, ceil-rounded so a live
        // countdown never reads "0S" while time remains; never negative.
        assertEquals("23H 59M", HudBuilder.formatDuration((23 * 3600 + 59 * 60 + 30) * 1000L));
        assertEquals("42M 5S", HudBuilder.formatDuration((42 * 60 + 5) * 1000L));
        assertEquals("8S", HudBuilder.formatDuration(8_000L));
        assertEquals("9S", HudBuilder.formatDuration(8_400L), "partial seconds round up");
        assertEquals("0S", HudBuilder.formatDuration(-5_000L));
    }

    @Test
    void sellPanelClampsTopOnVeryShortScreens() {
        FarmState farm = new FarmState(4, 4, 100);
        farm.inventory.add(CropType.WHEAT, 1);
        farm.inventory.add(CropType.CARROT, 1);
        farm.inventory.add(CropType.PUMPKIN, 1);
        // 200px-tall window: the natural position would push the panel under the status bar.
        var l = HudBuilder.sellPanelLayout(1280, 200, farm);
        assertEquals(58, l.y(), "panel top clamps below the status bar on short screens");
    }

    @Test
    void sellPanelBuildsDeterministicallyAndScalesWithStock() {
        FarmState farm = new FarmState(4, 4, 100);
        InputState input = new InputState();
        input.hasSelection = true;
        input.selX = 0;
        input.selZ = 0;
        input.sellPanelOpen = true;

        // Empty barn: message-only panel still builds a valid mesh.
        var emptyMesh = HudBuilder.build(1280, 720, farm, input, 30_000L);
        assertValidHudMesh(emptyMesh);

        // Full stock on the selected GROWING plot: worst-case HUD load (panel + inspector bar).
        farm.inventory.add(CropType.WHEAT, 12);
        farm.inventory.add(CropType.CARROT, 7);
        farm.inventory.add(CropType.PUMPKIN, 3);
        var fullMesh = HudBuilder.build(1280, 720, farm, input, 30_000L);
        assertValidHudMesh(fullMesh);
        assertTrue(fullMesh.vertices().length > emptyMesh.vertices().length,
                "rows + sell-all row add geometry over the empty-barn message");

        // Deterministic for identical inputs: prices derive only from (seed, crop, nowMillis).
        var fullAgain = HudBuilder.build(1280, 720, farm, input, 30_000L);
        assertArrayEquals(fullMesh.vertices(), fullAgain.vertices());
        assertArrayEquals(fullMesh.indices(), fullAgain.indices());

        // Closing the panel removes exactly the overlay: back to the base HUD geometry.
        input.sellPanelOpen = false;
        var closedMesh = HudBuilder.build(1280, 720, farm, input, 30_000L);
        assertValidHudMesh(closedMesh);
        assertTrue(closedMesh.vertices().length < fullMesh.vertices().length);

        // A different instant repaints (prices may shift) but stays a valid mesh.
        input.sellPanelOpen = true;
        var laterMesh = HudBuilder.build(1280, 720, farm, input, 30_000L + HudBuilder.SELL_ROW_H);
        assertValidHudMesh(laterMesh);
    }

    // ---- Worst-case HUD saturation (pins HudBuilder.MAX_HUD_QUADS) ----

    /**
     * Tier-1 #1 gauge tint thresholds: blue at/above half capacity, amber below half, alarm red
     * at zero. The half boundary is inclusive-blue (exactly 10/20 reads "fine"), and defensive
     * clamping keeps a corrupt negative level in the empty band instead of indexing garbage.
     */
    @Test
    void canGaugeTintThresholds() {
        int cap = FarmState.CAN_CAPACITY;
        float[] blue = HudBuilder.canTint(cap);
        assertEquals(0.30f, blue[0], 1e-6f); // saturated-soil blue
        assertEquals(0.75f, blue[1], 1e-6f);
        assertEquals(1.00f, blue[2], 1e-6f);

        assertArrayEquals(blue, HudBuilder.canTint(cap / 2), "exactly half reads blue");
        assertArrayEquals(blue, HudBuilder.canTint(cap - 1));

        float[] amber = HudBuilder.canTint(cap / 2 - 1);
        assertEquals(0.98f, amber[0], 1e-6f); // low amber
        assertEquals(0.75f, amber[1], 1e-6f);
        assertEquals(0.25f, amber[2], 1e-6f);
        assertArrayEquals(amber, HudBuilder.canTint(1));

        float[] red = HudBuilder.canTint(0);
        assertEquals(0.95f, red[0], 1e-6f); // empty alarm red
        assertEquals(0.35f, red[1], 1e-6f);
        assertEquals(0.30f, red[2], 1e-6f);
        assertArrayEquals(red, HudBuilder.canTint(-3), "corrupt negative levels clamp into the empty band");
    }

    /**
     * Honest reachable worst case, built entirely through the public sim API: max-extent farm,
     * ACT tool (longest pill label), PUMPKIN seed card (its longer name beats WHEAT's extra icon
     * quads), GROWING+NEEDS-WATER inspector on a freshly planted dry pumpkin at the far corner —
     * the only reachable dry state (moisture snaps to 0, so no bar fill quad; timer "7M 0S TO
     * READY") — and the sell panel open with every crop row + sell-all + fertilizer buy row.
     * Measured 1786 quads after the Tier-1 #1 watering-can gauge (+77 over the 1709 measured
     * when the weather badge / fertilizer integration landed). (A forced moisture-24 "cue + fill"
     * card measures ~24 more but is unreachable in play: 100->25 decay takes ~8100s while crops
     * ripen within ~1680s.)
     *
     * <p>Tier-1 #2 re-measured 1786 -> 2105 (+319): the sell panel grew a seed-shop section (header
     * strip + one buy row per crop, each with icon/name/price/held text) and the seed card's info
     * line became "LVL n | SEEDS:x" with the bag count on its own smaller second line.
     */
    @Test
    void honestReachableWorstCaseStaysWithinHudBudget() {
        long now = 30_000L;
        FarmState farm = new FarmState(64, 64, 12_345_678L);
        farm.level = 99; // pumpkin needs level 3
        InputState input = new InputState();
        input.tool = Tool.ACT;
        input.crop = CropType.PUMPKIN;
        input.hasSelection = true;
        input.selX = 63;
        input.selZ = 63;
        input.sellPanelOpen = true;
        farm.inventory.add(CropType.WHEAT, 4096);
        farm.inventory.add(CropType.CARROT, 4096);
        farm.inventory.add(CropType.PUMPKIN, 4096);
        farm.seeds.add(CropType.PUMPKIN, 5); // one bought packet; planting leaves SEEDS:4
        assertTrue(farm.plow(63, 63));
        assertTrue(farm.plant(63, 63, CropType.PUMPKIN, now));

        var mesh = assertDoesNotThrow(() -> HudBuilder.build(1280, 720, farm, input, now),
                "worst-case HUD build must not throw");
        assertValidHudMesh(mesh);
        int quads = mesh.vertices().length / (4 * FarmMeshBuilder.VERTEX_FLOATS);
        assertTrue(quads <= HudBuilder.MAX_HUD_QUADS,
                "honest worst case emitted " + quads + " quads, budget is " + HudBuilder.MAX_HUD_QUADS);
        assertEquals(2105, quads,
                "HUD geometry changed — re-measure the worst case and update this pin"
                        + " (and MAX_HUD_QUADS headroom)");
    }

    /**
     * Absurd long-session numbers on the same structural skeleton: 10-digit coins and 6-digit
     * stacks grow every count/price/total text. Measured 1902 quads after the Tier-1 #1
     * watering-can gauge (+77 over the 1825 measured when the weather badge / fertilizer
     * integration landed; the old 1589 fit within 11 of the pre-2048 cap; Long-scale text
     * overflowed 1600 outright). Must build cleanly under the cap. (An earlier direct-field-poke
     * variant measured one quad more: plant() deducts the seed cost, turning one coin '9' into a
     * '3', and this segment font draws '9' with one more rect than '3'.)
     *
     * <p>Tier-1 #2 re-measured 1902 -> 2347 (+445): the seed-shop section's held counts and packet
     * prices join the absurd-digit inflation (6-digit HELD on every row), and planting no longer
     * deducts coins so the coin readout keeps all ten '9's — the costliest digit in this font.
     */
    @Test
    void absurdLongSessionNumbersStaysWithinHudBudget() {
        long now = 30_000L;
        FarmState farm = new FarmState(64, 64, 9_999_999_999L);
        farm.level = 99;
        InputState input = new InputState();
        input.tool = Tool.ACT;
        input.crop = CropType.PUMPKIN;
        input.hasSelection = true;
        input.selX = 63;
        input.selZ = 63;
        input.sellPanelOpen = true;
        farm.inventory.add(CropType.WHEAT, 999_999L);
        farm.inventory.add(CropType.CARROT, 999_999L);
        farm.inventory.add(CropType.PUMPKIN, 999_999L);
        for (CropType c : CropType.values()) farm.seeds.add(c, 999_999L); // absurd seed stacks too
        assertTrue(farm.plow(63, 63));
        assertTrue(farm.plant(63, 63, CropType.PUMPKIN, now));

        var mesh = assertDoesNotThrow(() -> HudBuilder.build(1280, 720, farm, input, now),
                "absurd-numbers HUD build must not throw");
        assertValidHudMesh(mesh);
        int quads = mesh.vertices().length / (4 * FarmMeshBuilder.VERTEX_FLOATS);
        assertTrue(quads <= HudBuilder.MAX_HUD_QUADS,
                "absurd-numbers case emitted " + quads + " quads, budget is " + HudBuilder.MAX_HUD_QUADS);
        assertEquals(2347, quads,
                "HUD geometry changed — re-measure the worst case and update this pin"
                        + " (and MAX_HUD_QUADS headroom)");
    }

    private static void assertValidHudMesh(FarmMeshBuilder.MeshData mesh) {
        assertTrue(mesh.vertices().length > 0);
        assertEquals(0, mesh.vertices().length % (4 * FarmMeshBuilder.VERTEX_FLOATS));
        assertEquals(0, mesh.indices().length % 6);
        int maxVert = mesh.vertices().length / FarmMeshBuilder.VERTEX_FLOATS - 1;
        for (int i : mesh.indices()) {
            assertTrue(i >= 0 && i <= maxVert, "Index " + i + " out of range [0, " + maxVert + "]");
        }
    }

    // ---- A3.12 motion layers ----

    /**
     * Motion worst case: the absurd-numbers skeleton PLUS every motion layer at its bound —
     * TOAST_MAX toasts of TOAST_MAX_CHARS most-expensive-glyph text, LABEL_MAX floating labels of
     * LABEL_MAX_CHARS, and all SLOT_COUNT pulses live. The vector font's costliest glyph is 'Q'
     * (mask 0x3F = 6 rects plus the tail stroke = 7), so this pins the true ceiling the tripwire
     * must never reach. Labels are pre-projected here exactly as VulkanRenderer.projectLabels does.
     *
     * <p>The motion state is aged once ({@code update(0.3f)}) before building: a just-pushed toast
     * sits at fade-in alpha 0 and {@link HudBuilder} skips zero-alpha toasts, so an un-aged push
     * would silently measure ZERO toast geometry — the pin must cover what real frames paint (all
     * four toasts fully opaque well inside their 3.8s life, pulses still live). This caught a real
     * undercount: with Tier-1 #2's longer toast texts the true worst case exceeded the old cap.
     */
    @Test
    void motionWorstCaseStaysWithinHudBudget() {
        long now = 30_000L;
        FarmState farm = new FarmState(64, 64, 9_999_999_999L);
        farm.level = 99;
        InputState input = new InputState();
        input.tool = Tool.ACT;
        input.crop = CropType.PUMPKIN;
        input.hasSelection = true;
        input.selX = 63;
        input.selZ = 63;
        input.sellPanelOpen = true;
        farm.inventory.add(CropType.WHEAT, 999_999L);
        farm.inventory.add(CropType.CARROT, 999_999L);
        farm.inventory.add(CropType.PUMPKIN, 999_999L);
        for (CropType c : CropType.values()) farm.seeds.add(c, 999_999L); // absurd seed stacks too
        assertTrue(farm.plow(63, 63));
        assertTrue(farm.plant(63, 63, CropType.PUMPKIN, now));

        HudMotion motion = new HudMotion();
        String worstToast = "Q".repeat(HudMotion.TOAST_MAX_CHARS);
        String worstLabel = "Q".repeat(HudMotion.LABEL_MAX_CHARS);
        for (int i = 0; i < HudMotion.TOAST_MAX; i++) motion.pushToast(worstToast);
        for (int i = 0; i < HudMotion.LABEL_MAX; i++) {
            motion.pushLabel(0f, 1f, 0f, worstLabel, 1f, 0.88f, 0.25f);
        }
        for (int i = 0; i < HudMotion.SLOT_COUNT; i++) motion.pulseSlot(i);
        motion.update(0.3f); // age past the 0.25s toast fade-in so every toast actually paints

        java.util.List<HudBuilder.ScreenLabel> labels = new java.util.ArrayList<>();
        for (int i = 0; i < motion.activeLabelCount(); i++) {
            labels.add(new HudBuilder.ScreenLabel(motion.labelText(i), 100f + i * 40f, 300f,
                    motion.labelR(i), motion.labelG(i), motion.labelB(i), motion.labelAlpha(i)));
        }

        var mesh = assertDoesNotThrow(() -> HudBuilder.build(1280, 720, farm, input, now, motion, labels),
                "motion worst-case HUD build must not throw");
        assertValidHudMesh(mesh);
        int quads = mesh.vertices().length / (4 * FarmMeshBuilder.VERTEX_FLOATS);
        assertTrue(quads <= HudBuilder.MAX_HUD_QUADS,
                "motion worst case emitted " + quads + " quads, budget is " + HudBuilder.MAX_HUD_QUADS);
        assertEquals(4761, quads,
                "HUD geometry changed — re-measure the motion worst case and update this pin"
                        + " (and MAX_HUD_QUADS headroom)");
    }

    /**
     * Motion build alpha/slide pins: with a fresh motion (intro progress 0) every vertex fades in
     * from alpha 0 and the bottom row starts slid down; once the intro completes the static-HUD
     * geometry is untouched (alpha back to 1, slide back to 0 — toasts/labels/pulses aside).
     */
    @Test
    void motionIntroFadesAndSlidesThenSettles() {
        long now = 30_000L;
        FarmState farm = new FarmState(4, 4, 500);
        InputState input = new InputState();

        HudMotion motion = new HudMotion(); // session time 0: intro progress 0
        var fresh = HudBuilder.build(1280, 720, farm, input, now, motion, null);
        for (int i = 9; i < fresh.vertices().length; i += FarmMeshBuilder.VERTEX_FLOATS) {
            assertEquals(0f, fresh.vertices()[i], 1e-6f, "intro frame 0 must be fully transparent");
        }

        // Step past the intro: every vertex is opaque again (no slide assertion needed — slide
        // only moves y, and alpha settling proves the motion context reset cleanly).
        for (int i = 0; i < 60; i++) motion.update(1f / 60f);
        var settled = HudBuilder.build(1280, 720, farm, input, now, motion, null);
        boolean sawOpaque = false;
        for (int i = 9; i < settled.vertices().length; i += FarmMeshBuilder.VERTEX_FLOATS) {
            assertEquals(1f, settled.vertices()[i], 1e-6f, "post-intro HUD must be fully opaque");
            sawOpaque = true;
        }
        assertTrue(sawOpaque);

        // The no-motion overload is byte-identical to the pre-motion static HUD (alpha always 1).
        var statik = HudBuilder.build(1280, 720, farm, input, now);
        for (int i = 9; i < statik.vertices().length; i += FarmMeshBuilder.VERTEX_FLOATS) {
            assertEquals(1f, statik.vertices()[i], 1e-6f);
        }
    }
}
