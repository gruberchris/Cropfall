package org.chrisgruber.cropfall.client.graphics;

import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.chrisgruber.cropfall.common.sim.Plot;
import org.chrisgruber.cropfall.common.sim.PlotState;

/**
 * Builds triangle-list vertex data from the sim. Pure Java (no Vulkan) so it is unit-testable.
 * Vertex layout: pos.xyz (3) + color.rgb (3) + normal.xyz (3) = 9 floats per vertex.
 * Emits skirt, ground plots, and procedural low-poly 3D models for crops.
 */
public final class FarmMeshBuilder {
    public static final float PITCH = 1.1f;
    public static final float PLOT_SIZE = 1.0f;
    public static final int VERTEX_FLOATS = 9;

    /**
     * Worst-case quads one plot can emit: ground(1) + furrows(3, tilled only) + heaviest crop
     * geometry (wheat READY = 40) = 44, plus the selection ring's 4 quads on the selected plot
     * (max 45 there). 48 keeps a small safety margin over all of those.
     */
    public static final int QUADS_PER_PLOT = 48;

    /**
     * Hard upper bound on scene quads for ANY farm within {@link FarmState#MAX_FARM_SIZE}:
     * skirt(1) + every plot at {@link #QUADS_PER_PLOT} + the full effect pool budget. VulkanRenderer
     * sizes its fixed vertex/index buffers from this plus {@code HudBuilder.MAX_HUD_QUADS}, so the
     * two can never drift apart — keep emitters within these budgets or the tripwire in
     * uploadCombinedMesh fires.
     */
    public static final int MAX_SCENE_QUADS =
            1 + FarmState.MAX_FARM_SIZE * FarmState.MAX_FARM_SIZE * QUADS_PER_PLOT + EffectManager.EFFECT_QUAD_BUDGET;

    public record MeshData(float[] vertices, int[] indices) {}

    private FarmMeshBuilder() {}

    public static float centerX(FarmState farm, int x) {
        return (x - (farm.width - 1) / 2f) * PITCH;
    }

    public static float centerZ(FarmState farm, int z) {
        return (z - (farm.depth - 1) / 2f) * PITCH;
    }

    /** World (x,z) on y=0 plane -> plot indices, or null if outside the farm. */
    public static int[] worldToPlot(FarmState farm, float wx, float wz) {
        int x = Math.round(wx / PITCH + (farm.width - 1) / 2f);
        int z = Math.round(wz / PITCH + (farm.depth - 1) / 2f);
        if (x < 0 || z < 0 || x >= farm.width || z >= farm.depth) return null;
        return new int[]{x, z};
    }

    public static MeshData build(FarmState farm, int selX, int selZ, long nowMillis) {
        return build(farm, selX, selZ, null, nowMillis);
    }

    public static MeshData build(FarmState farm, int selX, int selZ, EffectManager effects, long nowMillis) {
        int n = farm.width * farm.depth;
        // Per plot worst case: QUADS_PER_PLOT (ground + furrows + heaviest crop + selection ring).
        // Effects reserve the full pool budget only when an emitter is attached — the old flat +400
        // slack was below what 256 particles + 64 badges can actually write (see EFFECT_QUAD_BUDGET).
        int maxQuads = 1 + n * QUADS_PER_PLOT + (effects != null ? EffectManager.EFFECT_QUAD_BUDGET : 0);
        float[] v = new float[maxQuads * 4 * VERTEX_FLOATS];
        int[] idx = new int[maxQuads * 6];
        int[] cursor = {0, 0}; // [vertex-float cursor, index cursor]

        float skirtHalf = Math.max(farm.width, farm.depth) * PITCH / 2f + 1.5f;
        emitFlatQuad(v, idx, cursor, -skirtHalf, -0.03f, -skirtHalf,
                skirtHalf * 2, skirtHalf * 2, 0.10f, 0.23f, 0.10f, 0f, 1f, 0f);

        for (int x = 0; x < farm.width; x++) {
            for (int z = 0; z < farm.depth; z++) {
                Plot p = farm.plots[x][z];
                float cx = centerX(farm, x);
                float cz = centerZ(farm, z);
                float[] rgb = groundColor(p, nowMillis, x == selX && z == selZ);
                emitFlatQuad(v, idx, cursor, cx - PLOT_SIZE / 2, 0f, cz - PLOT_SIZE / 2,
                        PLOT_SIZE, PLOT_SIZE, rgb[0], rgb[1], rgb[2], 0f, 1f, 0f);

                if (p.state == PlotState.PLOWED || p.state == PlotState.GROWING) {
                    emitFurrows(v, idx, cursor, cx, cz, rgb);
                }

                if (x == selX && z == selZ) {
                    emitSelectionRing(v, idx, cursor, cx, cz, nowMillis);
                }

                if (p.crop != null && (p.state == PlotState.GROWING || p.state == PlotState.READY || p.state == PlotState.WITHERED)) {
                    emitCrop3D(v, idx, cursor, p, cx, cz, nowMillis);
                }
            }
        }

        if (effects != null) {
            effects.emit(v, idx, cursor, nowMillis);
        }

        // Trim unused tail
        float[] vv = new float[cursor[0]];
        System.arraycopy(v, 0, vv, 0, cursor[0]);
        int[] ii = new int[cursor[1]];
        System.arraycopy(idx, 0, ii, 0, cursor[1]);
        return new MeshData(vv, ii);
    }

    /** Emits rich procedural 3D low-poly geometry for a crop. */
    static void emitCrop3D(float[] v, int[] idx, int[] cursor, Plot p, float cx, float cz, long nowMillis) {
        switch (p.crop) {
            case WHEAT -> emitWheat(v, idx, cursor, p, cx, cz, nowMillis);
            case CARROT -> emitCarrot(v, idx, cursor, p, cx, cz, nowMillis);
            case PUMPKIN -> emitPumpkin(v, idx, cursor, p, cx, cz, nowMillis);
        }
    }

    private static void emitWheat(float[] v, int[] idx, int[] cursor, Plot p, float cx, float cz, long nowMillis) {
        switch (p.state) {
            case GROWING -> {
                float t = p.growthProgress(nowMillis);
                if (t < 0.4f) {
                    // Early sprout: young green shoots
                    float h = 0.08f + 0.20f * (t / 0.4f);
                    emitCrossQuads(v, idx, cursor, cx, 0.005f, cz, 0.16f, h, 0.35f, 0.76f, 0.20f);
                } else {
                    // Stalking: taller golden-green stalks with developing heads
                    float prog = (t - 0.4f) / 0.6f;
                    float h = 0.22f + 0.32f * prog;
                    float r = 0.60f + 0.30f * prog;
                    float g = 0.78f + 0.05f * prog;
                    float b = 0.22f;
                    emitBox(v, idx, cursor, cx - 0.07f, 0.005f, cz - 0.04f, 0.035f, h, 0.035f, r, g, b, false);
                    emitBox(v, idx, cursor, cx + 0.06f, 0.005f, cz - 0.03f, 0.035f, h * 0.95f, 0.035f, r, g, b, false);
                    emitBox(v, idx, cursor, cx + 0.01f, 0.005f, cz + 0.06f, 0.035f, h * 0.90f, 0.035f, r, g, b, false);
                    if (prog > 0.4f) {
                        float earProg = (prog - 0.4f) / 0.6f;
                        float earH = 0.08f + 0.10f * earProg;
                        emitBox(v, idx, cursor, cx - 0.07f, h - earH * 0.5f, cz - 0.04f, 0.06f, earH, 0.06f,
                                0.92f, 0.82f, 0.26f, true);
                    }
                }
            }
            case READY -> {
                // Full golden wheat field: 4 golden stalks with heavy ripe grain heads
                float rStalk = 0.90f;
                float gStalk = 0.76f;
                float bStalk = 0.22f;
                float rHead = 0.98f;
                float gHead = 0.86f;
                float bHead = 0.28f;

                // Stalk 1
                emitBox(v, idx, cursor, cx - 0.09f, 0.005f, cz - 0.06f, 0.038f, 0.52f, 0.038f, rStalk, gStalk, bStalk, false);
                emitTaperedBox(v, idx, cursor, cx - 0.09f, 0.40f, cz - 0.06f, 0.04f, 0.04f, 0.075f, 0.075f, 0.20f, rHead, gHead, bHead);

                // Stalk 2
                emitBox(v, idx, cursor, cx + 0.08f, 0.005f, cz - 0.05f, 0.038f, 0.49f, 0.038f, rStalk, gStalk, bStalk, false);
                emitTaperedBox(v, idx, cursor, cx + 0.08f, 0.38f, cz - 0.05f, 0.04f, 0.04f, 0.075f, 0.075f, 0.19f, rHead, gHead, bHead);

                // Stalk 3
                emitBox(v, idx, cursor, cx - 0.03f, 0.005f, cz + 0.08f, 0.038f, 0.54f, 0.038f, rStalk, gStalk, bStalk, false);
                emitTaperedBox(v, idx, cursor, cx - 0.03f, 0.42f, cz + 0.08f, 0.04f, 0.04f, 0.075f, 0.075f, 0.21f, rHead, gHead, bHead);

                // Stalk 4
                emitBox(v, idx, cursor, cx + 0.05f, 0.005f, cz + 0.06f, 0.038f, 0.47f, 0.038f, rStalk, gStalk, bStalk, false);
                emitTaperedBox(v, idx, cursor, cx + 0.05f, 0.36f, cz + 0.06f, 0.04f, 0.04f, 0.070f, 0.070f, 0.18f, rHead, gHead, bHead);
            }
            case WITHERED -> {
                // Collapsed dried straw stalks
                float r = 0.45f;
                float g = 0.38f;
                float b = 0.24f;
                emitBox(v, idx, cursor, cx - 0.08f, 0.01f, cz - 0.04f, 0.24f, 0.04f, 0.06f, r, g, b, false);
                emitBox(v, idx, cursor, cx + 0.05f, 0.01f, cz + 0.02f, 0.06f, 0.04f, 0.22f, r * 0.9f, g * 0.9f, b * 0.9f, false);
            }
            default -> {}
        }
    }

    private static void emitCarrot(float[] v, int[] idx, int[] cursor, Plot p, float cx, float cz, long nowMillis) {
        switch (p.state) {
            case GROWING -> {
                float t = p.growthProgress(nowMillis);
                if (t < 0.4f) {
                    // Small green leaf tuft
                    float h = 0.08f + 0.14f * (t / 0.4f);
                    emitCrossQuads(v, idx, cursor, cx, 0.005f, cz, 0.18f, h, 0.18f, 0.72f, 0.20f);
                } else {
                    float prog = (t - 0.4f) / 0.6f;
                    // Orange root crest emerging
                    float rootW = 0.09f + 0.08f * prog;
                    float rootH = 0.05f + 0.10f * prog;
                    emitTaperedBox(v, idx, cursor, cx, 0.005f, cz, rootW * 0.6f, rootW * 0.6f, rootW, rootW, rootH,
                            1.0f, 0.52f, 0.10f);
                    // Leaf crown on top of root
                    float leafH = 0.16f + 0.16f * prog;
                    emitCrossQuads(v, idx, cursor, cx, rootH, cz, 0.24f + 0.10f * prog, leafH, 0.14f, 0.70f, 0.18f);
                }
            }
            case READY -> {
                // Ripe carrot: prominent tapered orange root + lush multi-layer leaf crown
                float rootW = 0.22f;
                float rootH = 0.22f;
                emitTaperedBox(v, idx, cursor, cx, 0.005f, cz, rootW * 0.5f, rootW * 0.5f, rootW, rootW, rootH,
                        1.0f, 0.54f, 0.08f);

                // Leaf crown
                float leafBaseY = rootH;
                emitCrossQuads(v, idx, cursor, cx, leafBaseY, cz, 0.38f, 0.36f, 0.12f, 0.76f, 0.18f);
                emitCrossQuads(v, idx, cursor, cx + 0.03f, leafBaseY, cz - 0.02f, 0.26f, 0.28f, 0.16f, 0.82f, 0.22f);
            }
            case WITHERED -> {
                // Dried root nub + collapsed shriveled brown foliage
                emitBox(v, idx, cursor, cx, 0.005f, cz, 0.12f, 0.06f, 0.12f, 0.42f, 0.28f, 0.16f, false);
                emitFlatQuad(v, idx, cursor, cx - 0.15f, 0.02f, cz - 0.15f, 0.30f, 0.30f,
                        0.32f, 0.28f, 0.18f, 0f, 1f, 0f);
            }
            default -> {}
        }
    }

    private static void emitPumpkin(float[] v, int[] idx, int[] cursor, Plot p, float cx, float cz, long nowMillis) {
        switch (p.state) {
            case GROWING -> {
                float t = p.growthProgress(nowMillis);
                if (t < 0.4f) {
                    // Seedling vine and leaves
                    emitBox(v, idx, cursor, cx, 0.005f, cz, 0.22f, 0.03f, 0.05f, 0.24f, 0.65f, 0.18f, false);
                    emitCrossQuads(v, idx, cursor, cx + 0.06f, 0.02f, cz, 0.14f, 0.10f, 0.28f, 0.72f, 0.20f);
                } else {
                    float prog = (t - 0.4f) / 0.6f;
                    // Growing vine
                    emitBox(v, idx, cursor, cx, 0.005f, cz - 0.04f, 0.36f, 0.035f, 0.06f, 0.22f, 0.60f, 0.16f, false);
                    // Fruit developing from pale green to amber
                    float sz = 0.18f + 0.22f * prog;
                    float sy = 0.12f + 0.16f * prog;
                    float r = 0.45f + 0.45f * prog;
                    float g = 0.68f - 0.16f * prog;
                    float b = 0.18f - 0.08f * prog;
                    emitBox(v, idx, cursor, cx, 0.01f, cz + 0.05f, sz, sy, sz, r, g, b, false);
                }
            }
            case READY -> {
                // Full prize pumpkin: multi-lobed rounded 3D box + dark ridges + green vine + sturdy stem!
                float r = 0.96f;
                float g = 0.48f;
                float b = 0.06f;

                // Central main pumpkin volume
                emitBox(v, idx, cursor, cx, 0.005f, cz, 0.48f, 0.32f, 0.48f, r, g, b, false);
                // Side lobe extensions for segmented pumpkin contour
                emitBox(v, idx, cursor, cx, 0.010f, cz, 0.54f, 0.28f, 0.36f, r * 0.96f, g * 0.96f, b, false);
                emitBox(v, idx, cursor, cx, 0.010f, cz, 0.36f, 0.28f, 0.54f, r * 0.94f, g * 0.94f, b, false);

                // Stem on top of pumpkin
                emitBox(v, idx, cursor, cx, 0.32f, cz, 0.07f, 0.11f, 0.07f, 0.30f, 0.45f, 0.16f, true);

                // Trailing vine along ground
                emitBox(v, idx, cursor, cx - 0.25f, 0.005f, cz - 0.15f, 0.24f, 0.03f, 0.05f, 0.22f, 0.55f, 0.16f, false);
            }
            case WITHERED -> {
                // Collapsed, deflated rotting pumpkin
                emitBox(v, idx, cursor, cx, 0.005f, cz, 0.42f, 0.10f, 0.42f, 0.34f, 0.24f, 0.14f, false);
            }
            default -> {}
        }
    }

    /** Deterministic per-plot brightness jitter in [0.95, 1.05] derived from (x,z). Stable across frames/saves. */
    static float plotJitter(int x, int z) {
        int h = x * 0x27d4eb2d;
        h ^= z * 0x165667b1;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        float unit = (h & 0x7fffffff) / (float) 0x7fffffff; // 0..1
        return 0.95f + 0.10f * unit;
    }

    /** Gentle 0..1 sine pulse for the selection highlight (~1.6s period, no strobing). */
    static float selectionPulse(long nowMillis) {
        return 0.5f + 0.5f * (float) Math.sin(nowMillis * (Math.PI / 800.0));
    }

    /**
     * How much darker fully saturated soil renders versus bone dry, as a fraction of the base
     * tint (0.35 = saturated soil is 65% brightness of dry). Chosen so the saturated endpoint
     * matches the legacy binary wet-sheen look exactly; intermediate moisture levels lerp
     * linearly between the two tones.
     */
    static final float MOISTURE_WET_DARKEN = 0.35f;

    /**
     * Soil darkens CONTINUOUSLY with moisture on tilled/growing plots instead of flipping on
     * the legacy watered mirror: shade lerps from 1.0 (dry) to {@code 1 - MOISTURE_WET_DARKEN}
     * (saturated), so a player can tell nearly-dry soil apart from saturated at a glance.
     * Gated to PLOWED/GROWING because moisture only has gameplay meaning while a crop grows:
     * READY/WITHERED plots may carry frozen residual moisture that should not read as "wet",
     * and PLOWED soil is always dry today (the gate just keeps the rule structural).
     */
    static float moistureShade(Plot p) {
        if ((p.state != PlotState.PLOWED && p.state != PlotState.GROWING) || p.moisture <= 0f) {
            return 1f;
        }
        float wet = Math.min(1f, Math.max(0f, p.moisture / FarmState.MOISTURE_MAX));
        return 1f - MOISTURE_WET_DARKEN * wet;
    }

    static float[] groundColor(Plot p, long nowMillis, boolean selected) {
        float[] rgb;
        switch (p.state) {
            case GRASS -> rgb = new float[]{0.15f, 0.42f, 0.15f};
            case PLOWED -> rgb = new float[]{0.42f, 0.28f, 0.15f};
            case GROWING -> {
                float t = p.growthProgress(nowMillis);
                rgb = new float[]{0.42f - 0.15f * t, 0.28f + 0.08f * t, 0.15f};
            }
            case READY -> rgb = new float[]{0.44f, 0.36f, 0.14f};
            case WITHERED -> rgb = new float[]{0.32f, 0.28f, 0.22f};
            default -> rgb = new float[]{0.2f, 0.2f, 0.2f};
        }

        // Subtle deterministic per-plot color variation so the field is not a uniform slab
        float jitter = plotJitter(p.x, p.z);
        rgb[0] *= jitter;
        rgb[1] *= jitter;
        rgb[2] *= jitter;

        // Wet soil darkens continuously with moisture (see moistureShade): dry -> base tone,
        // saturated -> MOISTURE_WET_DARKEN darker. Reads from p.moisture, not the legacy mirror.
        float shade = moistureShade(p);
        if (shade < 1f) {
            rgb[0] *= shade;
            rgb[1] *= shade;
            rgb[2] *= shade;
        }

        if (selected) {
            // Time-based pulsing brightness instead of a flat brighten
            float boost = 0.14f + 0.20f * selectionPulse(nowMillis);
            rgb[0] = Math.min(1f, rgb[0] + boost);
            rgb[1] = Math.min(1f, rgb[1] + boost);
            rgb[2] = Math.min(1f, rgb[2] + boost);
        }
        return rgb;
    }

    /** Emits 3 thin dark ridge stripes across a tilled plot so soil reads as furrows. */
    private static void emitFurrows(float[] v, int[] idx, int[] cursor, float cx, float cz, float[] soil) {
        // Darker than the (possibly moisture-tinted/jittered) soil color; subtle and within plot bounds
        float fr = soil[0] * 0.62f;
        float fg = soil[1] * 0.62f;
        float fb = soil[2] * 0.62f;
        for (float dz : new float[]{-0.30f, 0f, 0.30f}) {
            emitFlatQuad(v, idx, cursor, cx - 0.43f, 0.01f, cz + dz - 0.0375f,
                    0.86f, 0.075f, fr, fg, fb, 0f, 1f, 0f);
        }
    }

    /** Emits a glowing square outline around the selected plot, brightness pulsing with time. */
    private static void emitSelectionRing(float[] v, int[] idx, int[] cursor, float cx, float cz, long nowMillis) {
        float glow = 0.75f + 0.25f * selectionPulse(nowMillis);
        float r = glow;
        float g = 0.93f * glow;
        float b = 0.45f * glow;
        float y = 0.012f;
        float half = PLOT_SIZE / 2f + 0.015f; // hugs the plot edge, just outside it
        float t = 0.055f; // ring thickness

        // North and south strips (along X)
        emitFlatQuad(v, idx, cursor, cx - half, y, cz - half, half * 2f, t, r, g, b, 0f, 1f, 0f);
        emitFlatQuad(v, idx, cursor, cx - half, y, cz + half - t, half * 2f, t, r, g, b, 0f, 1f, 0f);
        // West and east strips (along Z)
        emitFlatQuad(v, idx, cursor, cx - half, y, cz - half + t, t, half * 2f - 2f * t, r, g, b, 0f, 1f, 0f);
        emitFlatQuad(v, idx, cursor, cx + half - t, y, cz - half + t, t, half * 2f - 2f * t, r, g, b, 0f, 1f, 0f);
    }

    /** Emits a flat horizontal quad on the X-Z plane at height y. */
    private static void emitFlatQuad(float[] v, int[] idx, int[] cursor,
                                     float x0, float y, float z0, float sx, float sz,
                                     float r, float g, float b,
                                     float nx, float ny, float nz) {
        emitQuad3D(v, idx, cursor,
                x0, y, z0,
                x0 + sx, y, z0,
                x0, y, z0 + sz,
                x0 + sx, y, z0 + sz,
                nx, ny, nz,
                r, g, b);
    }

    /** Emits an axis-aligned box with face facet shading and appropriate normals. */
    private static void emitBox(float[] v, int[] idx, int[] cursor,
                                float cx, float yBottom, float cz,
                                float sx, float sy, float sz,
                                float r, float g, float b, boolean includeBottom) {
        float x0 = cx - sx / 2f;
        float x1 = cx + sx / 2f;
        float y0 = yBottom;
        float y1 = yBottom + sy;
        float z0 = cz - sz / 2f;
        float z1 = cz + sz / 2f;

        // Top face (+Y)
        emitQuad3D(v, idx, cursor,
                x0, y1, z0,
                x1, y1, z0,
                x0, y1, z1,
                x1, y1, z1,
                0f, 1f, 0f,
                Math.min(1f, r * 1.05f), Math.min(1f, g * 1.05f), Math.min(1f, b * 1.05f));

        // Front face (+Z)
        emitQuad3D(v, idx, cursor,
                x0, y0, z1,
                x1, y0, z1,
                x0, y1, z1,
                x1, y1, z1,
                0f, 0f, 1f,
                r * 0.90f, g * 0.90f, b * 0.90f);

        // Back face (-Z)
        emitQuad3D(v, idx, cursor,
                x1, y0, z0,
                x0, y0, z0,
                x1, y1, z0,
                x0, y1, z0,
                0f, 0f, -1f,
                r * 0.75f, g * 0.75f, b * 0.75f);

        // Right face (+X)
        emitQuad3D(v, idx, cursor,
                x1, y0, z1,
                x1, y0, z0,
                x1, y1, z1,
                x1, y1, z0,
                1f, 0f, 0f,
                r * 0.85f, g * 0.85f, b * 0.85f);

        // Left face (-X)
        emitQuad3D(v, idx, cursor,
                x0, y0, z0,
                x0, y0, z1,
                x0, y1, z0,
                x0, y1, z1,
                -1f, 0f, 0f,
                r * 0.70f, g * 0.70f, b * 0.70f);

        if (includeBottom) {
            emitQuad3D(v, idx, cursor,
                    x0, y0, z1,
                    x1, y0, z1,
                    x0, y0, z0,
                    x1, y0, z0,
                    0f, -1f, 0f,
                    r * 0.50f, g * 0.50f, b * 0.50f);
        }
    }

    /** Emits a tapered box (useful for roots and grain heads). */
    private static void emitTaperedBox(float[] v, int[] idx, int[] cursor,
                                       float cx, float yBottom, float cz,
                                       float sxBot, float szBot, float sxTop, float szTop, float sy,
                                       float r, float g, float b) {
        float bx0 = cx - sxBot / 2f;
        float bx1 = cx + sxBot / 2f;
        float bz0 = cz - szBot / 2f;
        float bz1 = cz + szBot / 2f;

        float tx0 = cx - sxTop / 2f;
        float tx1 = cx + sxTop / 2f;
        float tz0 = cz - szTop / 2f;
        float tz1 = cz + szTop / 2f;

        float y0 = yBottom;
        float y1 = yBottom + sy;

        // Top face
        emitQuad3D(v, idx, cursor,
                tx0, y1, tz0,
                tx1, y1, tz0,
                tx0, y1, tz1,
                tx1, y1, tz1,
                0f, 1f, 0f,
                Math.min(1f, r * 1.05f), Math.min(1f, g * 1.05f), Math.min(1f, b * 1.05f));

        // Front (+Z)
        emitQuad3D(v, idx, cursor,
                bx0, y0, bz1,
                bx1, y0, bz1,
                tx0, y1, tz1,
                tx1, y1, tz1,
                0f, 0.3f, 0.95f,
                r * 0.90f, g * 0.90f, b * 0.90f);

        // Back (-Z)
        emitQuad3D(v, idx, cursor,
                bx1, y0, bz0,
                bx0, y0, bz0,
                tx1, y1, tz0,
                tx0, y1, tz0,
                0f, 0.3f, -0.95f,
                r * 0.75f, g * 0.75f, b * 0.75f);

        // Right (+X)
        emitQuad3D(v, idx, cursor,
                bx1, y0, bz1,
                bx1, y0, bz0,
                tx1, y1, tz1,
                tx1, y1, tz0,
                0.95f, 0.3f, 0f,
                r * 0.85f, g * 0.85f, b * 0.85f);

        // Left (-X)
        emitQuad3D(v, idx, cursor,
                bx0, y0, bz0,
                bx0, y0, bz1,
                tx0, y1, tz0,
                tx0, y1, tz1,
                -0.95f, 0.3f, 0f,
                r * 0.70f, g * 0.70f, b * 0.70f);
    }

    /** Emits 2 crossed vertical double-sided planes for low-poly vegetation and foliage. */
    private static void emitCrossQuads(float[] v, int[] idx, int[] cursor,
                                       float cx, float yBottom, float cz,
                                       float width, float height,
                                       float r, float g, float b) {
        float hHalf = width / 2f;
        float y0 = yBottom;
        float y1 = yBottom + height;

        // Diagonal 1: (cx - hHalf, cz - hHalf) to (cx + hHalf, cz + hHalf)
        emitQuad3D(v, idx, cursor,
                cx - hHalf, y0, cz - hHalf,
                cx + hHalf, y0, cz + hHalf,
                cx - hHalf, y1, cz - hHalf,
                cx + hHalf, y1, cz + hHalf,
                -0.707f, 0.35f, 0.707f,
                r, g, b);

        // Diagonal 2: (cx - hHalf, cz + hHalf) to (cx + hHalf, cz - hHalf)
        emitQuad3D(v, idx, cursor,
                cx - hHalf, y0, cz + hHalf,
                cx + hHalf, y0, cz - hHalf,
                cx - hHalf, y1, cz + hHalf,
                cx + hHalf, y1, cz - hHalf,
                0.707f, 0.35f, 0.707f,
                r * 0.92f, g * 0.92f, b * 0.92f);
    }

    /** Emits 4 vertices and 6 indices for any 3D quad. */
    private static void emitQuad3D(float[] v, int[] idx, int[] cursor,
                                   float x0, float y0, float z0,
                                   float x1, float y1, float z1,
                                   float x2, float y2, float z2,
                                   float x3, float y3, float z3,
                                   float nx, float ny, float nz,
                                   float r, float g, float b) {
        int base = cursor[0] / VERTEX_FLOATS;
        int vc = cursor[0];
        putVert(v, vc, x0, y0, z0, r, g, b, nx, ny, nz);
        putVert(v, vc + VERTEX_FLOATS, x1, y1, z1, r, g, b, nx, ny, nz);
        putVert(v, vc + 2 * VERTEX_FLOATS, x2, y2, z2, r, g, b, nx, ny, nz);
        putVert(v, vc + 3 * VERTEX_FLOATS, x3, y3, z3, r, g, b, nx, ny, nz);

        int ic = cursor[1];
        idx[ic] = base;
        idx[ic + 1] = base + 1;
        idx[ic + 2] = base + 2;
        idx[ic + 3] = base + 2;
        idx[ic + 4] = base + 1;
        idx[ic + 5] = base + 3;

        cursor[0] += 4 * VERTEX_FLOATS;
        cursor[1] += 6;
    }

    private static void putVert(float[] v, int o,
                                float x, float y, float z,
                                float r, float g, float b,
                                float nx, float ny, float nz) {
        v[o] = x;
        v[o + 1] = y;
        v[o + 2] = z;
        v[o + 3] = r;
        v[o + 4] = g;
        v[o + 5] = b;
        v[o + 6] = nx;
        v[o + 7] = ny;
        v[o + 8] = nz;
    }
}
