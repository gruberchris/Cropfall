package org.chrisgruber.cropfall.client.graphics;

import org.chrisgruber.cropfall.common.sim.FarmState;

/**
 * A2.7 perimeter set dressing: the static world around the farm so it no longer floats in a void —
 * ground apron + far ground, a post-and-rail fence with a south gate, a dirt path ring, a pond,
 * scattered trees/rocks/bushes, a barn (with emissive window quads) and a scarecrow.
 * <p>
 * Pure Java like {@link FarmMeshBuilder} (unit-testable): same 9-float vertex layout, built ONCE per
 * farm extent into its own buffers by VulkanRenderer (never per-frame). Every position is a
 * deterministic function of the farm extent, so the same extent always yields the identical mesh and
 * an expansion simply rebuilds it. Props sit outside the fence line; nothing intrudes on the plots.
 */
public final class SetDressingBuilder {
    /** Worst-case quads {@link #build} can emit (fence posts dominate at MAX_FARM_SIZE). */
    public static final int MAX_DRESSING_QUADS = 1600;
    /** Window quads in the separate emissive mesh ({@link #buildWindows}). */
    public static final int MAX_EMISSIVE_QUADS = 8;

    // --- layout constants (world units) ---
    private static final float FENCE_OFFSET = 0.9f;   // fence line beyond the outer plot edge
    private static final float POST_SPACING = 1.54f;
    private static final float POST_W = 0.075f;
    private static final float POST_H = 0.55f;
    private static final float GATE_HALF = 1.1f;      // half-width of the south gate opening
    private static final float PATH_OFFSET = 0.45f;   // path ring centerline beyond the plot edge
    private static final float PATH_WIDTH = 0.7f;
    static final float APRON_MARGIN = 7.0f;   // apron ground extends this far past the skirt
    /** Far ground reaches well past the camera far plane so the horizon reads as distant fields. */
    private static final float FAR_GROUND_MARGIN = 260.0f;
    private static final float POND_HALF = 1.9f;      // water surface half-size
    /** Dirt rim ring width around the pond water (shared by the emitter and the click target). */
    private static final float POND_RIM_W = 0.5f;
    private static final int TREE_COUNT = 10;
    private static final int ROCK_COUNT = 6;
    private static final int BUSH_COUNT = 8;

    /** Axis-aligned footprint query result (center + half extents), for layout tests. */
    public record Rect(float cx, float cz, float halfX, float halfZ) {}
    /** Pond water surface: center + half-size (square). */
    public record PondRect(float cx, float cz, float half) {}

    private SetDressingBuilder() {}

    // ---- layout queries (pure; shared by the emitter and the tests) ----

    /** Outer edge of the plot grid on X (plot centers span +/-, plus half a plot). */
    public static float plotHalfX(FarmState farm) {
        return (farm.width - 1) / 2f * FarmMeshBuilder.PITCH + FarmMeshBuilder.PLOT_SIZE / 2f;
    }

    public static float plotHalfZ(FarmState farm) {
        return (farm.depth - 1) / 2f * FarmMeshBuilder.PITCH + FarmMeshBuilder.PLOT_SIZE / 2f;
    }

    /** Mirrors the skirt half-extent FarmMeshBuilder/VulkanRenderer use for ground + shadow box. */
    public static float skirtHalf(FarmState farm) {
        return Math.max(farm.width, farm.depth) * FarmMeshBuilder.PITCH / 2f + 1.5f;
    }

    public static float fenceHalfX(FarmState farm) {
        return plotHalfX(farm) + FENCE_OFFSET;
    }

    public static float fenceHalfZ(FarmState farm) {
        return plotHalfZ(farm) + FENCE_OFFSET;
    }

    /** Pond sits in the southeast apron band, clear of fence, gate path and barn. */
    public static PondRect pondRect(FarmState farm) {
        return new PondRect(plotHalfX(farm) + 5.2f, plotHalfZ(farm) + 4.6f, POND_HALF);
    }

    /**
     * True when a world-space ground point lands on the pond — water surface OR its dirt rim —
     * so any visibly-pond click counts as the watering-can refill target (Tier-1 #1). Pure and
     * extent-derived like {@link #pondRect}: an expansion moves the pond and this follows.
     */
    public static boolean pointInPond(FarmState farm, float wx, float wz) {
        PondRect pond = pondRect(farm);
        float outer = pond.half() + POND_RIM_W;
        return Math.abs(wx - pond.cx()) <= outer && Math.abs(wz - pond.cz()) <= outer;
    }

    /** Barn stands north of the fence, centered on X (the gate faces it across the field). */
    public static Rect barnRect(FarmState farm) {
        return new Rect(0f, -(fenceHalfZ(farm) + 4.6f), 2.7f, 1.9f);
    }

    /** Scarecrow just outside the fence on the east side, clear of the gate and pond. */
    public static float[] scarecrowPos(FarmState farm) {
        return new float[]{fenceHalfX(farm) + 0.75f, -2.0f};
    }

    // ---- deterministic prop scatter (package-private for layout tests) ----

    /**
     * Scatter slots along the four sides beyond the fence line, rejecting anything that would land
     * in the gate corridor, the pond, the barn or on the scarecrow. Deterministic: slot i always
     * proposes the same relative position for a given extent, so the same farm yields the same mesh.
     * Returns {x, z, size} triples; rejected slots are skipped (fewer props, never overlapping ones).
     */
    static float[][] scatter(FarmState farm, int count, int salt, float minOut, float maxOut) {
        float fx = fenceHalfX(farm);
        float fz = fenceHalfZ(farm);
        PondRect pond = pondRect(farm);
        Rect barn = barnRect(farm);
        float[] scare = scarecrowPos(farm);
        java.util.List<float[]> out = new java.util.ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int side = i % 4; // 0=N(-Z) 1=S(+Z) 2=E(+X) 3=W(-X)
            float u = (hash(i, salt, 1) * 2f - 1f) * 0.72f;   // position along the side
            float d = minOut + hash(i, salt, 2) * (maxOut - minOut); // distance beyond the fence
            float x;
            float z;
            switch (side) {
                case 0 -> { x = u * fx; z = -(fz + d); }
                case 1 -> { x = u * fx; z = fz + d; }
                case 2 -> { x = fx + d; z = u * fz; }
                default -> { x = -(fx + d); z = u * fz; }
            }
            // Gate corridor: south of the farm near X=0 (the path leads out through the gate).
            if (side == 1 && Math.abs(x) < GATE_HALF + 1.2f) continue;
            // Pond clearance.
            if (Math.abs(x - pond.cx()) < pond.half() + 1.3f && Math.abs(z - pond.cz()) < pond.half() + 1.3f) continue;
            // Barn clearance.
            if (Math.abs(x - barn.cx()) < barn.halfX() + 1.2f && Math.abs(z - barn.cz()) < barn.halfZ() + 1.2f) continue;
            // Scarecrow clearance.
            if (Math.abs(x - scare[0]) < 1.1f && Math.abs(z - scare[1]) < 1.1f) continue;
            out.add(new float[]{x, z, hash(i, salt, 3)});
        }
        return out.toArray(new float[0][]);
    }

    static float[][] treeSpots(FarmState farm) {
        return scatter(farm, TREE_COUNT, 101, 1.8f, 5.6f);
    }

    static float[][] rockSpots(FarmState farm) {
        return scatter(farm, ROCK_COUNT, 202, 1.4f, 5.0f);
    }

    static float[][] bushSpots(FarmState farm) {
        return scatter(farm, BUSH_COUNT, 303, 1.2f, 3.6f);
    }

    /** Deterministic hash -> [0,1), same style as FarmMeshBuilder.plotJitter. */
    static float hash(int a, int salt, int mix) {
        int h = a * 0x27d4eb2d + salt * 0x9e3779b9 + mix * 0x165667b1;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return (h & 0x7fffffff) / (float) 0x7fffffff;
    }

    // ---- mesh emission ----

    /** Ground levels: skirt sits at -0.03; everything dressing adds layers just below/above it. */
    private static final float Y_FAR_GROUND = -0.06f;
    private static final float Y_APRON = -0.045f;
    private static final float Y_PATH = -0.018f;   // on top of the skirt
    private static final float Y_POND_WATER = -0.036f;
    private static final float Y_POND_RIM = -0.030f;
    private static final float Y_PROP_BASE = -0.04f; // props stand on the apron

    /** Builds the full static dressing mesh for this farm extent. */
    public static FarmMeshBuilder.MeshData build(FarmState farm) {
        int maxQuads = MAX_DRESSING_QUADS;
        float[] v = new float[maxQuads * 4 * FarmMeshBuilder.VERTEX_FLOATS];
        int[] idx = new int[maxQuads * 6];
        int[] cursor = {0, 0};

        emitGround(farm, v, idx, cursor);
        emitFence(farm, v, idx, cursor);
        emitPathRing(farm, v, idx, cursor);
        emitPond(farm, v, idx, cursor);
        emitTrees(farm, v, idx, cursor);
        emitRocksAndBushes(farm, v, idx, cursor);
        emitBarn(farm, v, idx, cursor);
        emitScarecrow(farm, v, idx, cursor);

        float[] vv = new float[cursor[0]];
        System.arraycopy(v, 0, vv, 0, cursor[0]);
        int[] ii = new int[cursor[1]];
        System.arraycopy(idx, 0, ii, 0, cursor[1]);
        return new FarmMeshBuilder.MeshData(vv, ii);
    }

    /**
     * Barn window quads for the separate UNLIT draw (VulkanRenderer pushes ambient.w=1 so the
     * fragment stage passes the color through): dark glass by day, warm glow as {@code night} rises.
     * Geometry is static per extent; only the colors move with the day/night cycle.
     */
    public static FarmMeshBuilder.MeshData buildWindows(FarmState farm, float night) {
        int maxQuads = MAX_EMISSIVE_QUADS;
        float[] v = new float[maxQuads * 4 * FarmMeshBuilder.VERTEX_FLOATS];
        int[] idx = new int[maxQuads * 6];
        int[] cursor = {0, 0};

        Rect barn = barnRect(farm);
        // Day glass vs night glow, lerped by the same night factor that fades in stars/moon.
        float r = 0.20f + (1.00f - 0.20f) * night;
        float g = 0.23f + (0.80f - 0.23f) * night;
        float b = 0.30f + (0.40f - 0.30f) * night;
        float wallZ = barn.cz() + barn.halfZ(); // south face, toward the farm
        float winY = Y_PROP_BASE + 0.95f;
        float winH = 0.42f;
        float winW = 0.46f;
        float off = 0.012f; // proud of the wall: no z-fight, same trick as the barn door
        // Two windows flanking the door on the south face (+Z normal).
        emitFlatQuadAt(v, idx, cursor, -1.55f - winW / 2f, winY, wallZ + off, winW, winH, r, g, b, 0f, 0f, 1f);
        emitFlatQuadAt(v, idx, cursor, 1.55f - winW / 2f, winY, wallZ + off, winW, winH, r, g, b, 0f, 0f, 1f);
        // One window on the east face (+X normal): width runs along Z there.
        emitFlatQuadAt(v, idx, cursor, barn.cx() + barn.halfX() + off, winY, barn.cz() - winW / 2f,
                winW, winH, r * 0.9f, g * 0.9f, b * 0.9f, 1f, 0f, 0f);

        float[] vv = new float[cursor[0]];
        System.arraycopy(v, 0, vv, 0, cursor[0]);
        int[] ii = new int[cursor[1]];
        System.arraycopy(idx, 0, ii, 0, cursor[1]);
        return new FarmMeshBuilder.MeshData(vv, ii);
    }

    private static void emitGround(FarmState farm, float[] v, int[] idx, int[] cursor) {
        // Far ground: sunlit distant fields reaching past the far plane (fog does the rest).
        // Albedo stays bright enough that noon reads as open country, not a dark void — this
        // quad replaces the old sky clear color behind the farm.
        float farHalf = skirtHalf(farm) + FAR_GROUND_MARGIN;
        emitFlatQuad(v, idx, cursor, -farHalf, Y_FAR_GROUND, -farHalf, farHalf * 2f, farHalf * 2f,
                0.33f, 0.45f, 0.29f, 0f, 1f, 0f);
        // Apron: grass band the props stand on, just under the skirt so they never z-fight it.
        float apronHalf = skirtHalf(farm) + APRON_MARGIN;
        emitFlatQuad(v, idx, cursor, -apronHalf, Y_APRON, -apronHalf, apronHalf * 2f, apronHalf * 2f,
                0.26f, 0.38f, 0.21f, 0f, 1f, 0f);
        // A few darker grass patches on the apron for variation (deterministic).
        for (int i = 0; i < 6; i++) {
            float px = (hash(i, 7, 1) * 2f - 1f) * (apronHalf - 3f);
            float pz = (hash(i, 7, 2) * 2f - 1f) * (apronHalf - 3f);
            if (Math.abs(px) < skirtHalf(farm) && Math.abs(pz) < skirtHalf(farm)) continue; // under the skirt: invisible anyway
            float s = 1.6f + hash(i, 7, 3) * 2.4f;
            emitFlatQuad(v, idx, cursor, px - s / 2f, Y_APRON + 0.002f, pz - s / 2f, s, s,
                    0.21f, 0.33f, 0.185f, 0f, 1f, 0f);
        }
    }

    private static void emitFence(FarmState farm, float[] v, int[] idx, int[] cursor) {
        float fx = fenceHalfX(farm);
        float fz = fenceHalfZ(farm);
        float woodR = 0.42f, woodG = 0.30f, woodB = 0.18f;

        // Posts on all four sides; the south side (+Z) leaves the gate opening clear and gets a
        // taller framing post on each side of it.
        for (float x = -fx; x <= fx + 1e-4f; x += POST_SPACING) {
            emitPost(v, idx, cursor, x, -fz, woodR, woodG, woodB, POST_H); // north
            boolean inGate = Math.abs(x) < GATE_HALF;
            if (!inGate) {
                emitPost(v, idx, cursor, x, fz, woodR, woodG, woodB, POST_H); // south
            }
        }
        emitPost(v, idx, cursor, -GATE_HALF, fz, woodR * 1.05f, woodG, woodB, POST_H + 0.22f);
        emitPost(v, idx, cursor, GATE_HALF, fz, woodR * 1.05f, woodG, woodB, POST_H + 0.22f);
        for (float z = -fz + POST_SPACING; z <= fz - POST_SPACING + 1e-4f; z += POST_SPACING) {
            emitPost(v, idx, cursor, -fx, z, woodR, woodG, woodB, POST_H); // west
            emitPost(v, idx, cursor, fx, z, woodR, woodG, woodB, POST_H);  // east
        }

        // Two rails per side; the south side splits around the gate.
        float railY1 = Y_PROP_BASE + 0.20f;
        float railY2 = Y_PROP_BASE + 0.40f;
        emitRail(v, idx, cursor, 0f, -fz, fx * 2f, true, railY1, woodR, woodG, woodB);
        emitRail(v, idx, cursor, 0f, -fz, fx * 2f, true, railY2, woodR, woodG, woodB);
        float segLen = fx - GATE_HALF; // each south segment runs gate-post -> corner
        if (segLen > 0.2f) {
            emitRail(v, idx, cursor, -(GATE_HALF + segLen / 2f), fz, segLen, true, railY1, woodR, woodG, woodB);
            emitRail(v, idx, cursor, (GATE_HALF + segLen / 2f), fz, segLen, true, railY1, woodR, woodG, woodB);
            emitRail(v, idx, cursor, -(GATE_HALF + segLen / 2f), fz, segLen, true, railY2, woodR, woodG, woodB);
            emitRail(v, idx, cursor, (GATE_HALF + segLen / 2f), fz, segLen, true, railY2, woodR, woodG, woodB);
        }
        emitRail(v, idx, cursor, -fx, 0f, fz * 2f, false, railY1, woodR, woodG, woodB);
        emitRail(v, idx, cursor, -fx, 0f, fz * 2f, false, railY2, woodR, woodG, woodB);
        emitRail(v, idx, cursor, fx, 0f, fz * 2f, false, railY1, woodR, woodG, woodB);
        emitRail(v, idx, cursor, fx, 0f, fz * 2f, false, railY2, woodR, woodG, woodB);
    }

    private static void emitPost(float[] v, int[] idx, int[] cursor, float x, float z,
                                 float r, float g, float b, float h) {
        emitBox(v, idx, cursor, x, Y_PROP_BASE, z, POST_W, h, POST_W, r, g, b, false);
    }

    /** One horizontal rail: along X when axisX, along Z otherwise; centered at (cx, cz). */
    private static void emitRail(float[] v, int[] idx, int[] cursor, float cx, float cz, float len,
                                 boolean axisX, float y, float r, float g, float b) {
        float sx = axisX ? len : 0.05f;
        float sz = axisX ? 0.05f : len;
        emitBox(v, idx, cursor, cx, y, cz, sx, 0.06f, sz, r * 0.92f, g * 0.92f, b * 0.92f, false);
    }

    private static void emitPathRing(FarmState farm, float[] v, int[] idx, int[] cursor) {
        float px = plotHalfX(farm) + PATH_OFFSET;
        float pz = plotHalfZ(farm) + PATH_OFFSET;
        float hw = PATH_WIDTH / 2f;
        float dr = 0.46f, dg = 0.335f, db = 0.20f; // packed dirt, a touch darker than tilled soil
        // North/south strips span the full X range; east/west fit between them (no coplanar overlap).
        emitFlatQuad(v, idx, cursor, -(px + hw), Y_PATH, -pz - hw, (px + hw) * 2f, PATH_WIDTH, dr, dg, db, 0f, 1f, 0f);
        emitFlatQuad(v, idx, cursor, -(px + hw), Y_PATH, pz - hw, (px + hw) * 2f, PATH_WIDTH, dr, dg, db, 0f, 1f, 0f);
        emitFlatQuad(v, idx, cursor, -px - hw, Y_PATH, -(pz - hw), PATH_WIDTH, (pz - hw) * 2f, dr * 0.96f, dg * 0.96f, db * 0.96f, 0f, 1f, 0f);
        emitFlatQuad(v, idx, cursor, px - hw, Y_PATH, -(pz - hw), PATH_WIDTH, (pz - hw) * 2f, dr * 0.96f, dg * 0.96f, db * 0.96f, 0f, 1f, 0f);
        // Gate path: leads from the gate opening out across the apron (the way off the farm).
        float fz = fenceHalfZ(farm);
        float apronEdge = skirtHalf(farm) + APRON_MARGIN;
        float len = Math.max(1.5f, apronEdge - fz);
        emitFlatQuad(v, idx, cursor, -0.8f, Y_PATH, fz + 0.2f, 1.6f, len, dr * 1.04f, dg * 1.04f, db * 1.04f, 0f, 1f, 0f);
    }

    private static void emitPond(FarmState farm, float[] v, int[] idx, int[] cursor) {
        PondRect pond = pondRect(farm);
        float cx = pond.cx();
        float cz = pond.cz();
        float h = pond.half();
        // Water base (the animated ripple stripes on top are emitted per-frame by FarmMeshBuilder).
        emitFlatQuad(v, idx, cursor, cx - h, Y_POND_WATER, cz - h, h * 2f, h * 2f,
                0.13f, 0.30f, 0.52f, 0f, 1f, 0f);
        // Dirt rim ring framing the water, a hair above it so the edge reads.
        float rimW = POND_RIM_W;
        float outer = h + rimW;
        float rr = 0.36f, rg = 0.25f, rb = 0.145f;
        emitFlatQuad(v, idx, cursor, cx - outer, Y_POND_RIM, cz - outer, outer * 2f, rimW, rr, rg, rb, 0f, 1f, 0f);
        emitFlatQuad(v, idx, cursor, cx - outer, Y_POND_RIM, cz + h, outer * 2f, rimW, rr, rg, rb, 0f, 1f, 0f);
        emitFlatQuad(v, idx, cursor, cx - outer, Y_POND_RIM, cz - h, rimW, h * 2f, rr * 0.95f, rg * 0.95f, rb * 0.95f, 0f, 1f, 0f);
        emitFlatQuad(v, idx, cursor, cx + h, Y_POND_RIM, cz - h, rimW, h * 2f, rr * 0.95f, rg * 0.95f, rb * 0.95f, 0f, 1f, 0f);
        // Two lily pads for life (deterministic offsets inside the water).
        emitFlatQuad(v, idx, cursor, cx - h * 0.55f, Y_POND_WATER + 0.004f, cz + h * 0.25f, 0.30f, 0.30f,
                0.20f, 0.48f, 0.18f, 0f, 1f, 0f);
        emitFlatQuad(v, idx, cursor, cx + h * 0.35f, Y_POND_WATER + 0.004f, cz - h * 0.5f, 0.22f, 0.22f,
                0.17f, 0.42f, 0.16f, 0f, 1f, 0f);
    }

    private static void emitTrees(FarmState farm, float[] v, int[] idx, int[] cursor) {
        for (float[] t : treeSpots(farm)) {
            float x = t[0];
            float z = t[1];
            float vary = t[2]; // 0..1 per-slot variation
            float trunkH = 0.55f + vary * 0.45f;
            float trunkW = 0.15f + vary * 0.05f;
            emitBox(v, idx, cursor, x, Y_PROP_BASE, z, trunkW, trunkH, trunkW,
                    0.36f, 0.24f, 0.13f, false);
            // Two-tier canopy: wider skirt box + smaller crown, greens jittered per slot.
            float gr = 0.16f + vary * 0.10f;
            float gg = 0.38f + vary * 0.14f;
            float gb = 0.13f + vary * 0.05f;
            float skirt = 0.85f + vary * 0.35f;
            emitBox(v, idx, cursor, x, Y_PROP_BASE + trunkH * 0.72f, z, skirt, 0.62f + vary * 0.2f, skirt,
                    gr, gg, gb, false);
            float crown = skirt * 0.62f;
            emitBox(v, idx, cursor, x, Y_PROP_BASE + trunkH * 0.72f + 0.55f + vary * 0.18f, z,
                    crown, 0.5f + vary * 0.15f, crown, gr * 1.12f, gg * 1.1f, gb * 1.1f, false);
        }
    }

    private static void emitRocksAndBushes(FarmState farm, float[] v, int[] idx, int[] cursor) {
        for (float[] r : rockSpots(farm)) {
            float vary = r[2];
            float s = 0.24f + vary * 0.34f;
            float shade = 0.42f + vary * 0.16f;
            emitBox(v, idx, cursor, r[0], Y_PROP_BASE, r[1], s * 1.3f, s * 0.75f, s,
                    shade, shade * 1.01f, shade * 1.04f, false);
        }
        for (float[] b : bushSpots(farm)) {
            float vary = b[2];
            float s = 0.30f + vary * 0.26f;
            emitBox(v, idx, cursor, b[0], Y_PROP_BASE, b[1], s, s * 0.7f, s,
                    0.14f + vary * 0.08f, 0.34f + vary * 0.12f, 0.12f, false);
        }
    }

    private static void emitBarn(FarmState farm, float[] v, int[] idx, int[] cursor) {
        Rect barn = barnRect(farm);
        float cx = barn.cx();
        float cz = barn.cz();
        float w = barn.halfX() * 2f;
        float d = barn.halfZ() * 2f;
        float wallR = 0.52f, wallG = 0.21f, wallB = 0.15f; // weathered red
        float wallH = 1.7f;

        // Body (no bottom face: it stands on the apron).
        emitBox(v, idx, cursor, cx, Y_PROP_BASE, cz, w, wallH, d, wallR, wallG, wallB, false);

        // Stepped-tier roof silhouette (axis-aligned boxes read as a low-poly gable from any angle).
        float roofR = 0.30f, roofG = 0.24f, roofB = 0.20f;
        emitBox(v, idx, cursor, cx, Y_PROP_BASE + wallH, cz, w + 0.5f, 0.32f, d + 0.5f,
                roofR, roofG, roofB, false); // eave overhang tier
        emitBox(v, idx, cursor, cx, Y_PROP_BASE + wallH + 0.32f, cz, w * 0.66f, 0.32f, d * 0.72f,
                roofR * 1.1f, roofG * 1.1f, roofB * 1.1f, false);
        emitBox(v, idx, cursor, cx, Y_PROP_BASE + wallH + 0.64f, cz, w * 0.32f, 0.28f, d * 0.42f,
                roofR * 1.2f, roofG * 1.2f, roofB * 1.2f, false);

        // Door on the south face (toward the farm/gate), proud of the wall like the windows.
        float doorW = 1.0f;
        float doorH = 1.25f;
        emitFlatQuadAt(v, idx, cursor, cx - doorW / 2f, Y_PROP_BASE, cz + d / 2f + 0.012f,
                doorW, doorH, 0.24f, 0.15f, 0.09f, 0f, 0f, 1f);
        // White trim band under the eaves on the south face (classic barn read, one quad).
        emitFlatQuadAt(v, idx, cursor, cx - w / 2f, Y_PROP_BASE + wallH - 0.16f, cz + d / 2f + 0.010f,
                w, 0.10f, 0.82f, 0.78f, 0.70f, 0f, 0f, 1f);
    }

    private static void emitScarecrow(FarmState farm, float[] v, int[] idx, int[] cursor) {
        float[] pos = scarecrowPos(farm);
        float x = pos[0];
        float z = pos[1];
        // Post + crossbar (weathered wood), straw head, dark hat.
        emitBox(v, idx, cursor, x, Y_PROP_BASE, z, 0.09f, 1.15f, 0.09f, 0.40f, 0.28f, 0.16f, false);
        emitBox(v, idx, cursor, x, Y_PROP_BASE + 0.78f, z, 0.85f, 0.08f, 0.08f, 0.40f, 0.28f, 0.16f, false);
        emitBox(v, idx, cursor, x, Y_PROP_BASE + 1.15f, z, 0.20f, 0.22f, 0.20f, 0.85f, 0.72f, 0.36f, false);
        emitBox(v, idx, cursor, x, Y_PROP_BASE + 1.37f, z, 0.34f, 0.05f, 0.34f, 0.25f, 0.22f, 0.20f, false);
        emitBox(v, idx, cursor, x, Y_PROP_BASE + 1.42f, z, 0.20f, 0.16f, 0.20f, 0.28f, 0.25f, 0.22f, false);
    }

    // ---- emitters (same vertex layout as FarmMeshBuilder; bounds-guarded against the budget) ----

    /** Emits a flat horizontal quad on the X-Z plane at height y (x0/z0 = min corner). */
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

    /**
     * Emits a vertical quad facing (nx,ny,nz). Z-facing quads lie on the X-Y plane at world z with
     * their width running along X; X-facing quads lie on the Y-Z plane at world x with their width
     * running along Z. (x, yBottom, z) is the quad's anchor corner in both cases.
     */
    private static void emitFlatQuadAt(float[] v, int[] idx, int[] cursor,
                                       float x, float yBottom, float z, float w, float h,
                                       float r, float g, float b,
                                       float nx, float ny, float nz) {
        if (Math.abs(nx) > 0.5f) {
            emitQuad3D(v, idx, cursor,
                    x, yBottom, z,
                    x, yBottom, z + w,
                    x, yBottom + h, z,
                    x, yBottom + h, z + w,
                    nx, ny, nz,
                    r, g, b);
        } else {
            // Corners wind v0,v1,v2,v3 like FarmMeshBuilder.emitQuad3D callers: (x0,y0),(x1,y0),(x0,y1),(x1,y1).
            emitQuad3D(v, idx, cursor,
                    x, yBottom, z,
                    x + w, yBottom, z,
                    x, yBottom + h, z,
                    x + w, yBottom + h, z,
                    nx, ny, nz,
                    r, g, b);
        }
    }

    /** Axis-aligned box with face facet shading (same look as FarmMeshBuilder.emitBox). */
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

        emitQuad3D(v, idx, cursor, x0, y1, z0, x1, y1, z0, x0, y1, z1, x1, y1, z1,
                0f, 1f, 0f, Math.min(1f, r * 1.05f), Math.min(1f, g * 1.05f), Math.min(1f, b * 1.05f));
        emitQuad3D(v, idx, cursor, x0, y0, z1, x1, y0, z1, x0, y1, z1, x1, y1, z1,
                0f, 0f, 1f, r * 0.90f, g * 0.90f, b * 0.90f);
        emitQuad3D(v, idx, cursor, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0,
                0f, 0f, -1f, r * 0.75f, g * 0.75f, b * 0.75f);
        emitQuad3D(v, idx, cursor, x1, y0, z1, x1, y0, z0, x1, y1, z1, x1, y1, z0,
                1f, 0f, 0f, r * 0.85f, g * 0.85f, b * 0.85f);
        emitQuad3D(v, idx, cursor, x0, y0, z0, x0, y0, z1, x0, y1, z0, x0, y1, z1,
                -1f, 0f, 0f, r * 0.70f, g * 0.70f, b * 0.70f);
        if (includeBottom) {
            emitQuad3D(v, idx, cursor, x0, y0, z1, x1, y0, z1, x0, y0, z0, x1, y0, z0,
                    0f, -1f, 0f, r * 0.50f, g * 0.50f, b * 0.50f);
        }
    }

    /** 4 vertices + 6 indices for any quad; throws with exact numbers if the budget is breached. */
    private static void emitQuad3D(float[] v, int[] idx, int[] cursor,
                                   float x0, float y0, float z0,
                                   float x1, float y1, float z1,
                                   float x2, float y2, float z2,
                                   float x3, float y3, float z3,
                                   float nx, float ny, float nz,
                                   float r, float g, float b) {
        if (cursor[0] + 4 * FarmMeshBuilder.VERTEX_FLOATS > v.length
                || cursor[1] + 6 > idx.length) {
            throw new IllegalStateException("dressing exceeds MAX_DRESSING_QUADS=" + MAX_DRESSING_QUADS
                    + " (verts=" + cursor[0] + "/" + v.length + ", indices=" + cursor[1] + "/" + idx.length + ")");
        }
        int base = cursor[0] / FarmMeshBuilder.VERTEX_FLOATS;
        int vc = cursor[0];
        putVert(v, vc, x0, y0, z0, r, g, b, nx, ny, nz);
        putVert(v, vc + FarmMeshBuilder.VERTEX_FLOATS, x1, y1, z1, r, g, b, nx, ny, nz);
        putVert(v, vc + 2 * FarmMeshBuilder.VERTEX_FLOATS, x2, y2, z2, r, g, b, nx, ny, nz);
        putVert(v, vc + 3 * FarmMeshBuilder.VERTEX_FLOATS, x3, y3, z3, r, g, b, nx, ny, nz);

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

    /** Single vertex write point for dressing + emissive windows: alpha is always 1.0 (opaque). */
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
        v[o + 9] = 1.0f;
    }
}
