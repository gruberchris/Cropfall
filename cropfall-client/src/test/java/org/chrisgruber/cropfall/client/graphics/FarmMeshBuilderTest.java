package org.chrisgruber.cropfall.client.graphics;

import static org.junit.jupiter.api.Assertions.*;
import org.chrisgruber.cropfall.client.ui.HudBuilder;
import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.chrisgruber.cropfall.common.sim.Plot;
import org.chrisgruber.cropfall.common.sim.PlotState;
import org.junit.jupiter.api.Test;

class FarmMeshBuilderTest {
    @Test
    void meshLayoutAndIndices() {
        FarmState farm = new FarmState(4, 4, 500);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1); // planting consumes a held seed now
        farm.plant(0, 0, CropType.WHEAT, 0);
        var mesh = FarmMeshBuilder.build(farm, -1, -1, 0);

        // Vertices must be multiples of 4 vertices * VERTEX_FLOATS floats (pos+rgb+normal+alpha)
        assertEquals(0, mesh.vertices().length % (4 * FarmMeshBuilder.VERTEX_FLOATS));
        // Indices must be multiples of 6 (2 triangles per quad)
        assertEquals(0, mesh.indices().length % 6);

        int maxVert = mesh.vertices().length / FarmMeshBuilder.VERTEX_FLOATS - 1;
        for (int i : mesh.indices()) {
            assertTrue(i >= 0 && i <= maxVert, "Index " + i + " out of range [0, " + maxVert + "]");
        }

        // Check finite coordinates and valid normals
        for (int v = 0; v < mesh.vertices().length; v += FarmMeshBuilder.VERTEX_FLOATS) {
            float x = mesh.vertices()[v];
            float y = mesh.vertices()[v + 1];
            float z = mesh.vertices()[v + 2];
            float r = mesh.vertices()[v + 3];
            float g = mesh.vertices()[v + 4];
            float b = mesh.vertices()[v + 5];
            float nx = mesh.vertices()[v + 6];
            float ny = mesh.vertices()[v + 7];
            float nz = mesh.vertices()[v + 8];

            assertTrue(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z));
            assertTrue(r >= 0f && g >= 0f && b >= 0f);
            float normLen = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            assertTrue(normLen > 0.5f && normLen < 1.5f, "Normal length should be approximately 1, got " + normLen);
        }
    }

    @Test
    void cropStagesGenerateDistinctGeometry() {
        for (CropType crop : CropType.values()) {
            FarmState farm = new FarmState(2, 2, 500);
            farm.level = 10;
            farm.plow(0, 0);
            farm.seeds.add(crop, 1); // planting consumes a held seed now
            boolean planted = farm.plant(0, 0, crop, 0);
            assertTrue(planted, "Should plant " + crop + " at level 10");

            // Sprout stage (early)
            var sproutMesh = FarmMeshBuilder.build(farm, -1, -1, 0);
            assertTrue(sproutMesh.vertices().length > 0);

            // Mid growth stage
            long midTime = (farm.plot(0, 0).readyAtMillis - farm.plot(0, 0).plantedAtMillis) * 3 / 4;
            farm.tick(midTime);
            var midMesh = FarmMeshBuilder.build(farm, -1, -1, midTime);
            assertTrue(midMesh.vertices().length >= sproutMesh.vertices().length);

            // Ready stage
            farm.tick(farm.plot(0, 0).readyAtMillis + 100);
            assertEquals(PlotState.READY, farm.plot(0, 0).state);
            var readyMesh = FarmMeshBuilder.build(farm, -1, -1, farm.plot(0, 0).readyAtMillis + 100);
            assertTrue(readyMesh.vertices().length > sproutMesh.vertices().length,
                    crop + " ready stage should have richer 3D geometry than sprout");

            // Withered stage
            farm.tick(farm.plot(0, 0).witherAtMillis + 100);
            assertEquals(PlotState.WITHERED, farm.plot(0, 0).state);
            var witheredMesh = FarmMeshBuilder.build(farm, -1, -1, farm.plot(0, 0).witherAtMillis + 100);
            assertTrue(witheredMesh.vertices().length > 0);
        }
    }

    @Test
    void wateredSoilIsDarker() {
        FarmState farm = new FarmState(2, 2, 500);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1); // planting consumes a held seed now
        farm.plant(0, 0, CropType.WHEAT, 0);
        float[] dryColor = FarmMeshBuilder.groundColor(farm.plot(0, 0), 0, false);
        boolean watered = farm.water(0, 0, 0);
        assertTrue(watered);
        float[] wetColor = FarmMeshBuilder.groundColor(farm.plot(0, 0), 0, false);

        assertTrue(wetColor[0] < dryColor[0]);
        assertTrue(wetColor[1] < dryColor[1]);
    }

    @Test
    void soilDarkensContinuouslyWithMoisture() {
        FarmState farm = new FarmState(2, 2, 500);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1); // planting consumes a held seed now
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        Plot p = farm.plot(0, 0);

        // Fixed nowMillis keeps the growth-stage base tint constant: only moisture varies.
        float[] prev = null;
        for (float m : new float[]{0f, 25f, 50f, 75f, FarmState.MOISTURE_MAX}) {
            p.moisture = m;
            float[] c = FarmMeshBuilder.groundColor(p, 0L, false);
            if (prev != null) {
                for (int i = 0; i < 3; i++) {
                    assertTrue(c[i] < prev[i],
                            "soil must darken strictly as moisture rises (m=" + m + ", channel " + i + ")");
                }
            }
            prev = c;
        }

        // Saturated endpoint reproduces the legacy binary wet-sheen look exactly:
        // shade = 1 - MOISTURE_WET_DARKEN applied to the dry (jittered) tone.
        p.moisture = 0f;
        float[] dry = FarmMeshBuilder.groundColor(p, 0L, false);
        p.moisture = FarmState.MOISTURE_MAX;
        float[] wet = FarmMeshBuilder.groundColor(p, 0L, false);
        for (int i = 0; i < 3; i++) {
            assertEquals(dry[i] * (1f - FarmMeshBuilder.MOISTURE_WET_DARKEN), wet[i], 1e-6f);
        }
    }

    @Test
    void moistureTintOnlyAppliesToTilledAndGrowingSoil() {
        FarmState farm = new FarmState(2, 2, 500);

        // GRASS with forced residual moisture renders unchanged: the tint gate excludes grass.
        Plot grass = farm.plot(1, 1);
        float[] grassDry = FarmMeshBuilder.groundColor(grass, 0L, false);
        grass.moisture = FarmState.MOISTURE_MAX;
        assertArrayEquals(grassDry, FarmMeshBuilder.groundColor(grass, 0L, false));

        // A READY plot freezes its moisture at ripening (decay only runs while GROWING); that
        // residual must NOT read as wet soil — ripe crops on dark "wet" ground would mislead.
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1); // planting consumes a held seed now
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        Plot p = farm.plot(0, 0);
        assertTrue(farm.water(0, 0, 0));
        farm.tick(p.readyAtMillis); // READY transition happens before this tick's decay
        assertEquals(PlotState.READY, p.state);
        assertTrue(p.moisture > 0f, "test needs residual moisture on the ripe plot");
        float[] readyResidual = FarmMeshBuilder.groundColor(p, p.readyAtMillis, false);
        p.moisture = 0f;
        assertArrayEquals(readyResidual, FarmMeshBuilder.groundColor(p, p.readyAtMillis, false));

        // WITHERED plots freeze the same residual at ripening: dead crops get no wet tint
        // either (the gate is PLOWED||GROWING only). Restore the frozen value first — it was
        // zeroed above for the READY comparison.
        p.moisture = FarmState.MOISTURE_MAX;
        farm.tick(p.witherAtMillis);
        assertEquals(PlotState.WITHERED, p.state);
        assertTrue(p.moisture > 0f, "test needs residual moisture on the withered plot");
        float[] witheredResidual = FarmMeshBuilder.groundColor(p, p.witherAtMillis, false);
        p.moisture = 0f;
        assertArrayEquals(witheredResidual, FarmMeshBuilder.groundColor(p, p.witherAtMillis, false));
    }

    @Test
    void mixedMoistureFieldBuildsDeterministicallyWithoutGeometryChanges() {
        FarmState farm = new FarmState(4, 4, 500);
        for (int x = 0; x < 4; x++) {
            assertTrue(farm.plow(x, 0));
        }
        // Vary moisture across tilled plots: dry, partial, saturated.
        farm.plot(1, 0).moisture = 37.5f;
        farm.plot(2, 0).moisture = FarmState.MOISTURE_MAX;

        var a = FarmMeshBuilder.build(farm, -1, -1, 5_000L);
        var b = FarmMeshBuilder.build(farm, -1, -1, 5_000L);
        assertArrayEquals(a.vertices(), b.vertices());
        assertArrayEquals(a.indices(), b.indices());

        // Moisture changes color only: quad count must be identical to an all-dry field
        // with the same tilled layout.
        FarmState dryFarm = new FarmState(4, 4, 500);
        for (int x = 0; x < 4; x++) {
            assertTrue(dryFarm.plow(x, 0));
        }
        var dryMesh = FarmMeshBuilder.build(dryFarm, -1, -1, 5_000L);
        assertEquals(a.vertices().length, dryMesh.vertices().length);
    }

    @Test
    void worldToPlotRoundtrip() {
        FarmState farm = new FarmState(20, 20, 200);
        for (int x = 0; x < 20; x += 7) {
            for (int z = 0; z < 20; z += 5) {
                int[] got = FarmMeshBuilder.worldToPlot(farm, FarmMeshBuilder.centerX(farm, x), FarmMeshBuilder.centerZ(farm, z));
                assertNotNull(got);
                assertEquals(x, got[0]);
                assertEquals(z, got[1]);
            }
        }
        assertNull(FarmMeshBuilder.worldToPlot(farm, 1000f, 1000f));
    }

    @Test
    void groundJitterIsDeterministicAndVariesPerPlot() {
        FarmState farm = new FarmState(4, 4, 500);

        // Same inputs -> identical mesh (stable across frames)
        var a = FarmMeshBuilder.build(farm, -1, -1, 1234L);
        var b = FarmMeshBuilder.build(farm, -1, -1, 1234L);
        assertArrayEquals(a.vertices(), b.vertices());
        assertArrayEquals(a.indices(), b.indices());

        // Jitter stays within +/-5% of the base color and differs between plots
        float[] base = {0.15f, 0.42f, 0.15f}; // GRASS
        boolean anyDifferent = false;
        for (int x = 0; x < 4; x++) {
            for (int z = 0; z < 4; z++) {
                float[] c = FarmMeshBuilder.groundColor(farm.plot(x, z), 0, false);
                for (int i = 0; i < 3; i++) {
                    assertTrue(c[i] >= base[i] * 0.95f - 1e-6f && c[i] <= base[i] * 1.05f + 1e-6f,
                            "Jittered color out of +/-5% band at (" + x + "," + z + ")");
                }
                if (c[0] != base[0] || c[1] != base[1] || c[2] != base[2]) anyDifferent = true;
            }
        }
        assertTrue(anyDifferent, "Per-plot ground colors should not all be identical");

        // Jitter is a pure function of (x,z)
        assertEquals(FarmMeshBuilder.plotJitter(3, 7), FarmMeshBuilder.plotJitter(3, 7), 0f);
    }

    @Test
    void selectedPlotColorPulsesWithTime() {
        FarmState farm = new FarmState(2, 2, 500);
        var plot = farm.plot(1, 1);

        // Pulse period is ~1600ms; quarter-period samples land on different brightness levels
        float[] atZero = FarmMeshBuilder.groundColor(plot, 0L, true);
        float[] atQuarter = FarmMeshBuilder.groundColor(plot, 400L, true);

        // Deterministic for the same timestamp
        assertArrayEquals(atZero, FarmMeshBuilder.groundColor(plot, 0L, true));

        boolean differs = false;
        for (int i = 0; i < 3; i++) {
            if (atZero[i] != atQuarter[i]) differs = true;
        }
        assertTrue(differs, "Selected plot color should vary with nowMillis");

        // Selection still brightens relative to unselected on average
        float[] plain = FarmMeshBuilder.groundColor(plot, 0L, false);
        assertTrue(atZero[1] > plain[1]);
    }

    @Test
    void tilledPlotsGetFurrowsAndSelectionRingWithoutOverflow() {
        FarmState farm = new FarmState(8, 8, 500);
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) {
                farm.plow(x, z);
            }
        }
        // Selected plot exercises the pulsing ring path too
        var mesh = FarmMeshBuilder.build(farm, 3, 5, 700L);

        assertEquals(0, mesh.vertices().length % (4 * FarmMeshBuilder.VERTEX_FLOATS));
        int maxVert = mesh.vertices().length / FarmMeshBuilder.VERTEX_FLOATS - 1;
        for (int i : mesh.indices()) {
            assertTrue(i >= 0 && i <= maxVert, "Index " + i + " out of range");
        }

        // Furrows add geometry: per tilled plot 3 ridge quads, plus the selection ring's 4 quads,
        // plus the pond's animated water stripes (WATER_QUADS, emitted every frame).
        // Total = skirt(1) + grounds(64) + furrows(192) + ring(4) + water(3).
        int plowedQuads = mesh.vertices().length / (4 * FarmMeshBuilder.VERTEX_FLOATS);
        assertEquals(1 + 64 + 64 * 3 + 4 + FarmMeshBuilder.WATER_QUADS, plowedQuads);

        // Stress the budget: a full farm of ready wheat (heaviest crop geometry) must not overflow
        FarmState big = new FarmState(20, 20, 10_000_000);
        big.level = 10;
        big.seeds.add(CropType.WHEAT, 400); // every plot plants one held seed
        for (int x = 0; x < 20; x++) {
            for (int z = 0; z < 20; z++) {
                big.plow(x, z);
                assertTrue(big.plant(x, z, CropType.WHEAT, 0));
            }
        }
        long readyTime = big.plot(0, 0).readyAtMillis + 100;
        big.tick(readyTime);
        var stressMesh = FarmMeshBuilder.build(big, 0, 0, readyTime);
        assertTrue(stressMesh.vertices().length > 0);
    }

    /** Fills every EffectManager pool slot so emit() writes its full worst-case quad budget. */
    private static EffectManager fullyActiveEffects(long nowMillis) {
        EffectManager effects = new EffectManager();
        // Saturate both pools exactly: 20 harvest bursts (160 particles) + 8 water splashes
        // (96 particles and all 6 ripple rings) fill the 256-slot particle pool and ring pool.
        for (int i = 0; i < 20; i++) {
            effects.spawnHarvest(i * 0.01f, i * 0.02f, nowMillis);
        }
        for (int i = 0; i < 8; i++) {
            effects.spawnWaterSplash(i * 0.05f, i * 0.05f, nowMillis);
        }
        return effects;
    }

    /**
     * A3 alpha-channel pin: scene geometry AND effect particles are opaque, so every vertex's
     * trailing alpha lane must be exactly 1.0 — the pipelines blend by src-alpha now and any
     * sub-1.0 write would make crops/soil/particles translucent. (Ripple rings are the one
     * intentional sub-1.0 writer; they are not spawned here.)
     */
    @Test
    void sceneAndEffectGeometryWritesOpaqueAlpha() {
        FarmState farm = new FarmState(4, 4, 500);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1); // planting consumes a held seed now
        farm.plant(0, 0, CropType.WHEAT, 0);
        long now = 1_000L;
        EffectManager effects = new EffectManager();
        for (int i = 0; i < 4; i++) {
            effects.spawnHarvest(i * 0.1f, 0f, now); // particles only — opaque cubes
        }
        var mesh = FarmMeshBuilder.build(farm, 0, 0, -1, -1, effects, null, now);
        assertEquals(0, mesh.vertices().length % FarmMeshBuilder.VERTEX_FLOATS);
        for (int i = 9; i < mesh.vertices().length; i += FarmMeshBuilder.VERTEX_FLOATS) {
            assertEquals(1.0f, mesh.vertices()[i], "scene/effect vertex alpha must be opaque 1.0");
        }
    }

    /**
     * Absolute worst case: a max-size (64x64) farm fully planted with the heaviest crop geometry
     * (wheat READY), one selected plot (ring quads) and every effect pool slot active. Must not
     * overflow the builder's allocation, and must stay within MAX_SCENE_QUADS — the constant
     * VulkanRenderer sizes its fixed buffers from.
     */
    @Test
    void maxSizeFarmWithFullEffectsStaysWithinSceneBudget() {
        FarmState farm = new FarmState(FarmState.MAX_FARM_SIZE, FarmState.MAX_FARM_SIZE, 1_000_000);
        farm.seeds.add(CropType.WHEAT, FarmState.MAX_FARM_SIZE * FarmState.MAX_FARM_SIZE); // one held seed per plot
        for (int x = 0; x < farm.width; x++) {
            for (int z = 0; z < farm.depth; z++) {
                assertTrue(farm.plow(x, z));
                assertTrue(farm.plant(x, z, CropType.WHEAT, 0));
            }
        }
        long readyTime = farm.plot(0, 0).readyAtMillis + 100; // single tick ripens everything (rule 1)
        farm.tick(readyTime);

        EffectManager effects = fullyActiveEffects(readyTime);
        var mesh = FarmMeshBuilder.build(farm, 0, 0, effects, readyTime);

        int quads = mesh.vertices().length / (4 * FarmMeshBuilder.VERTEX_FLOATS);
        assertTrue(quads > 0);
        assertTrue(quads <= FarmMeshBuilder.MAX_SCENE_QUADS,
                "scene emitted " + quads + " quads, budget is " + FarmMeshBuilder.MAX_SCENE_QUADS);
        int maxVert = mesh.vertices().length / FarmMeshBuilder.VERTEX_FLOATS - 1;
        for (int i : mesh.indices()) {
            assertTrue(i >= 0 && i <= maxVert, "Index " + i + " out of range");
        }
    }

    /**
     * Regression: the old flat +400 effect slack was below what the pools can write, so a small
     * farm with saturated effects would throw ArrayIndexOutOfBoundsException mid-frame. A tiny
     * farm with every pool slot active must build cleanly within the corrected budget.
     */
    @Test
    void tinyFarmWithFullEffectsDoesNotOverflow() {
        FarmState farm = new FarmState(2, 2, 500);
        long now = 1_000L;
        EffectManager effects = fullyActiveEffects(now);
        var mesh = FarmMeshBuilder.build(farm, 0, 0, effects, now);

        int quads = mesh.vertices().length / (4 * FarmMeshBuilder.VERTEX_FLOATS);
        assertTrue(quads <= FarmMeshBuilder.MAX_SCENE_QUADS);
        // Sanity: the effect geometry really is in there (skirt + 4 grounds alone would be 5).
        assertTrue(quads > 1 + EffectManager.EFFECT_QUAD_BUDGET / 2,
                "expected near-full effect budget in mesh, got " + quads + " quads");
    }

    /**
     * Drift guard: VulkanRenderer's fixed buffers are sized from the shared scene+HUD budgets.
     * The old renderer hardcoded its own per-plot figure (32) that predated the rich crop models;
     * this assertion fails loudly if either side is ever re-hardcoded smaller than the other.
     */
    @Test
    void vulkanBuffersCoverWorstCaseSceneAndHud() {
        long worstCaseQuads = FarmMeshBuilder.MAX_SCENE_QUADS + HudBuilder.MAX_HUD_QUADS;
        long worstCaseVerts = worstCaseQuads * 4L * FarmMeshBuilder.VERTEX_FLOATS * Float.BYTES;
        long worstCaseIdx = worstCaseQuads * 6L * Integer.BYTES;
        assertTrue(VulkanRenderer.VERTEX_BUFFER_SIZE >= worstCaseVerts,
                "vertex buffer " + VulkanRenderer.VERTEX_BUFFER_SIZE + " < worst case " + worstCaseVerts);
        assertTrue(VulkanRenderer.INDEX_BUFFER_SIZE >= worstCaseIdx,
                "index buffer " + VulkanRenderer.INDEX_BUFFER_SIZE + " < worst case " + worstCaseIdx);
    }

    // ---- A2.9 hover highlight ----

    @Test
    void hoverRingAddsFourQuadsOnlyOnHoveredNonSelectedPlot() {
        FarmState farm = new FarmState(4, 4, 500);
        long t = 700L;
        int base = quads(FarmMeshBuilder.build(farm, -1, -1, -1, -1, null, null, t));

        // Hovering any plot adds exactly the ring's 4 quads.
        int hovered = quads(FarmMeshBuilder.build(farm, -1, -1, 2, 2, null, null, t));
        assertEquals(base + 4, hovered);

        // Hovering the SELECTED plot adds nothing: the selection pulse owns that plot.
        int selOnly = quads(FarmMeshBuilder.build(farm, 1, 1, -1, -1, null, null, t));
        int selAndHover = quads(FarmMeshBuilder.build(farm, 1, 1, 1, 1, null, null, t));
        assertEquals(selOnly, selAndHover);

        // Out-of-range hover coordinates are inert.
        assertEquals(base, quads(FarmMeshBuilder.build(farm, -1, -1, 99, 99, null, null, t)));
    }

    // ---- A2.10 moisture pip + sparkles ----

    @Test
    void moisturePipAndSparklesTrackMoistureOnGrowingCrops() {
        FarmState farm = new FarmState(2, 2, 500);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1); // planting consumes a held seed now
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        long t = 1_000L; // well inside GROWING (wheat takes 60 s)

        farm.plot(0, 0).moisture = 0f;
        int dry = quads(FarmMeshBuilder.build(farm, -1, -1, -1, -1, null, null, t));

        // Damp soil (below the sparkle threshold): border + fill pip only.
        farm.plot(0, 0).moisture = FarmMeshBuilder.SPARKLE_MIN_MOISTURE - 1f;
        int damp = quads(FarmMeshBuilder.build(farm, -1, -1, -1, -1, null, null, t));
        assertEquals(dry + 2, damp);

        // Saturated soil: pip + two twinkling glints.
        farm.plot(0, 0).moisture = FarmState.MOISTURE_MAX;
        int wet = quads(FarmMeshBuilder.build(farm, -1, -1, -1, -1, null, null, t));
        assertEquals(damp + 2, wet);

        // Pip color/width helpers: dry tan -> wet blue, width grows with moisture.
        float[] dryC = FarmMeshBuilder.moisturePipColor(0f);
        float[] wetC = FarmMeshBuilder.moisturePipColor(1f);
        assertTrue(dryC[0] > wetC[0], "dry pip should be warmer (more red) than wet");
        assertTrue(wetC[2] > dryC[2], "wet pip should be bluer than dry");
        assertTrue(FarmMeshBuilder.moisturePipWidth(1f) > FarmMeshBuilder.moisturePipWidth(0f));
    }

    // ---- A2.8 pops and ghosts in the mesh ----

    @Test
    void plantPopScalesGeometryWithoutChangingQuadCount() {
        FarmState farm = new FarmState(2, 2, 500);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1); // planting consumes a held seed now
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));

        // Inside the plant-pop window vs. well outside it: same crop, same quad count.
        int popping = quads(FarmMeshBuilder.build(farm, -1, -1, -1, -1, null, null, 150L));
        int settled = quads(FarmMeshBuilder.build(farm, -1, -1, -1, -1, null, null,
                CropAnim.PLANT_POP_MS + 5_000L)); // still GROWING (wheat: 60 s), pop long over
        assertEquals(settled, popping);

        // The pop transform actually moves vertices: compare a crop vertex's height.
        var popMesh = FarmMeshBuilder.build(farm, -1, -1, -1, -1, null, null, 150L);
        var flatMesh = FarmMeshBuilder.build(farm, -1, -1, -1, -1, null, null,
                CropAnim.PLANT_POP_MS + 5_000L);
        assertNotEquals(maxAbsY(popMesh), maxAbsY(flatMesh), 1e-4f,
                "popped crop geometry should differ from settled geometry");
    }

    @Test
    void ghostEchoesAddExactlyTheRipeCropQuads() {
        FarmState farm = new FarmState(2, 2, 500);
        // Baseline: untouched plots (grounds only) — everything else in a build is constant.
        int baseline = quads(FarmMeshBuilder.build(new FarmState(2, 2, 500), -1, -1, -1, -1, null, null, 0L));

        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1); // planting consumes a held seed now
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 0));
        long readyAt = farm.plot(0, 0).readyAtMillis;
        farm.tick(readyAt + 100);

        // Ripe crop geometry size: the ripe build adds this plot's ground (already in baseline)
        // plus the full crop; READY has no furrows/pips.
        int ripeQuads = quads(FarmMeshBuilder.build(farm, -1, -1, -1, -1, null, null, readyAt + 100));
        int cropQuads = ripeQuads - baseline;
        assertTrue(cropQuads > 0);

        farm.harvest(0, 0, readyAt + 200); // READY -> PLOWED (crop cleared by the sim)
        long t = readyAt + 250;
        int noGhost = quads(FarmMeshBuilder.build(farm, -1, -1, -1, -1, null, null, t));

        var ghost = new CropAnim.Ghost(FarmMeshBuilder.centerX(farm, 0),
                FarmMeshBuilder.centerZ(farm, 0), CropType.WHEAT, readyAt + 200);
        int withGhost = quads(FarmMeshBuilder.build(farm, -1, -1, -1, -1, null,
                java.util.List.of(ghost), t));
        assertEquals(noGhost + cropQuads, withGhost, "a live ghost echoes the full ripe geometry");

        // Expired ghost: back to the no-ghost mesh.
        int expired = quads(FarmMeshBuilder.build(farm, -1, -1, -1, -1, null,
                java.util.List.of(ghost), t + CropAnim.GHOST_MS + 1));
        assertEquals(noGhost, expired);
    }

    @Test
    void cropPopScaleDerivesFromPersistedTimestamps() {
        FarmState farm = new FarmState(2, 2, 500);
        farm.plow(0, 0);
        farm.seeds.add(CropType.WHEAT, 1); // planting consumes a held seed now
        assertTrue(farm.plant(0, 0, CropType.WHEAT, 1_000L));

        // GROWING: plant pop window keyed off plantedAtMillis.
        assertNotNull(FarmMeshBuilder.cropPopScale(farm.plot(0, 0), 1_000L + 100L));
        assertNull(FarmMeshBuilder.cropPopScale(farm.plot(0, 0), 1_000L + CropAnim.PLANT_POP_MS + 1L));

        // READY: ripen pop window keyed off readyAtMillis.
        long readyAt = farm.plot(0, 0).readyAtMillis;
        farm.tick(readyAt + 50);
        assertNotNull(FarmMeshBuilder.cropPopScale(farm.plot(0, 0), readyAt + 100L));
        assertNull(FarmMeshBuilder.cropPopScale(farm.plot(0, 0), readyAt + CropAnim.RIPEN_POP_MS + 1L));

        // PLOWED (no crop): never pops.
        FarmState bare = new FarmState(2, 2, 500);
        assertNull(FarmMeshBuilder.cropPopScale(bare.plot(0, 0), 0L));
    }

    private static int quads(FarmMeshBuilder.MeshData m) {
        return m.vertices().length / (4 * FarmMeshBuilder.VERTEX_FLOATS);
    }

    /** Largest absolute Y across all vertices — a sensitive fingerprint of crop scaling. */
    private static float maxAbsY(FarmMeshBuilder.MeshData m) {
        float max = 0;
        for (int i = 1; i < m.vertices().length; i += FarmMeshBuilder.VERTEX_FLOATS) {
            max = Math.max(max, Math.abs(m.vertices()[i]));
        }
        return max;
    }
}
