package org.chrisgruber.cropfall.client.graphics;

import java.util.ArrayList;
import java.util.List;
import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.chrisgruber.cropfall.common.sim.PlotState;

/**
 * A2.8 client-side crop animation state: harvest "ghosts" (a squashing copy of the crop that was
 * just collected) plus the pure scale curves for plant/ripen pops and the ghost squash.
 * <p>
 * The tracker diffs plot states between frames (keyed by grid position, packed with the crop type)
 * and spawns a ghost whenever a READY plot is harvested back to PLOWED. Ghosts are purely visual:
 * they expire on their own and never touch the sim. Plant/ripen pops need no tracking at all —
 * they derive from the persisted {@code plantedAtMillis}/{@code readyAtMillis} timestamps, so they
 * survive save/load and stay deterministic. All curves are pure functions (unit-testable).
 */
public final class CropAnim {
    /** Maximum concurrent ghosts; oldest slots are evicted round-robin beyond this. */
    public static final int MAX_GHOSTS = 24;
    /** Ghost lifetime in millis: squash phase then shrink-away. */
    public static final long GHOST_MS = 260;
    /** Plant pop window (sprout bounce right after planting). */
    public static final long PLANT_POP_MS = 380;
    /** Ripen pop window (bounce when a crop flips GROWING -> READY). */
    public static final long RIPEN_POP_MS = 450;

    /** A harvested crop's visual echo: world position + crop type + spawn time. */
    public record Ghost(float cx, float cz, CropType crop, long startMillis) {}

    private final Ghost[] ghosts = new Ghost[MAX_GHOSTS];
    private int ghostCursor = 0;
    /** plotKey -> packed (state << 3 | cropOrdinal + 1); 0 means "no previous entry". */
    private final java.util.HashMap<Integer, Integer> prevStates = new java.util.HashMap<>();

    /**
     * Diffs the farm against the previous frame and spawns/evicts ghosts. Call once per rendered
     * frame with the same nowMillis the mesh is built with. Expansion re-indexes plots (+1 per
     * axis) but world positions are preserved, so a shifted key can only ever read as a fresh
     * GRASS plot — never a false READY->PLOWED transition (ghosts require PLOWED specifically).
     * <p>
     * The ghost's crop comes from the PREVIOUS frame's packed state: harvest() nulls the plot's
     * crop in the same call that flips it to PLOWED, so the current frame no longer knows what
     * was collected.
     */
    public void update(FarmState farm, long nowMillis) {
        for (int x = 0; x < farm.width; x++) {
            for (int z = 0; z < farm.depth; z++) {
                int key = x * FarmState.MAX_FARM_SIZE + z;
                var p = farm.plots[x][z];
                int cropOrd = p.crop == null ? 0 : p.crop.ordinal() + 1;
                int packed = (p.state.ordinal() << 3) | cropOrd;
                Integer prev = prevStates.put(key, packed);
                if (prev != null && (prev >>> 3) == PlotState.READY.ordinal()
                        && p.state == PlotState.PLOWED) {
                    int prevCrop = (prev & 7) - 1; // crop ordinal from the previous frame
                    if (prevCrop >= 0) {
                        spawnGhost(FarmMeshBuilder.centerX(farm, x), FarmMeshBuilder.centerZ(farm, z),
                                CropType.values()[prevCrop], nowMillis);
                    }
                }
            }
        }
        // Evict expired ghosts so the ring stays small.
        for (int i = 0; i < ghosts.length; i++) {
            Ghost g = ghosts[i];
            if (g != null && nowMillis - g.startMillis() > GHOST_MS) ghosts[i] = null;
        }
    }

    private void spawnGhost(float cx, float cz, CropType crop, long nowMillis) {
        ghosts[ghostCursor] = new Ghost(cx, cz, crop, nowMillis);
        ghostCursor = (ghostCursor + 1) % MAX_GHOSTS;
    }

    /** Live (unexpired) ghosts at nowMillis, oldest first. */
    public List<Ghost> activeGhosts(long nowMillis) {
        List<Ghost> out = new ArrayList<>();
        for (int i = 0; i < ghosts.length; i++) {
            Ghost g = ghosts[i];
            if (g != null && nowMillis - g.startMillis() <= GHOST_MS) out.add(g);
        }
        return out;
    }

    /** Test/diagnostic hook: current ghost count including expired-but-not-yet-evicted slots. */
    public int ghostCount() {
        int n = 0;
        for (Ghost g : ghosts) if (g != null) n++;
        return n;
    }

    // ---- pure scale curves (package-private for tests) ----

    /**
     * Plant pop: the sprout stretches in with an overshoot bounce. Returns {sXZ, sY} or null when
     * the age is outside the window (negative ages — e.g. a --timeOfDay clock shift — never pop).
     */
    static float[] plantPop(long ageMillis) {
        return popCurve(ageMillis, PLANT_POP_MS, 0.72f, 1.18f);
    }

    /** Ripen pop: a bigger bounce on the READY geometry at the moment of ripening. */
    static float[] ripenPop(long ageMillis) {
        return popCurve(ageMillis, RIPEN_POP_MS, 0.85f, 1.22f);
    }

    /** Knee of the bounce: rise to the overshoot peak by here, then settle back to 1. */
    private static final float POP_KNEE = 0.62f;

    /**
     * Shared bounce: sY rises from {@code start} to an overshoot above 1 (peak at the knee), then
     * settles to exactly 1 by the window end — a visible pop, seamless handoff to static geometry.
     * The horizontal axis counter-squashes volume-ish (sXZ = 1/sqrt(sY), clamped). Returns null
     * outside [0, windowMs) so negative ages (clock shifts) and expired pops never animate.
     */
    private static float[] popCurve(long ageMillis, long windowMs, float start, float overshoot) {
        if (ageMillis < 0 || ageMillis >= windowMs) return null;
        float t = ageMillis / (float) windowMs;
        float sY;
        if (t < POP_KNEE) {
            float k = t / POP_KNEE;
            sY = start + (overshoot - start) * (1.0f - (1.0f - k) * (1.0f - k)); // easeOutQuad rise
        } else {
            float k = (t - POP_KNEE) / (1.0f - POP_KNEE);
            sY = overshoot + (1.0f - overshoot) * (k * k * (3.0f - 2.0f * k)); // smoothstep settle
        }
        float sXZ = (float) (1.0 / Math.sqrt(Math.max(0.2, sY)));
        sXZ = Math.max(0.7f, Math.min(1.3f, sXZ));
        return new float[]{sXZ, sY};
    }

    /**
     * Ghost squash-and-stretch over its lifetime: t in [0,1]. First 60% squashes down and outward
     * (the "collected" pop), the rest shrinks away to nothing. Returns {sXZ, sY}; null when done.
     */
    static float[] ghostScale(float t) {
        if (!(t >= 0.0f) || t >= 1.0f) return null;
        float sXZ;
        float sY;
        if (t < 0.6f) {
            float k = t / 0.6f;
            sY = 1.0f - 0.72f * k;          // squash toward the soil
            sXZ = 1.0f + 0.38f * k;         // spread outward (volume-ish)
        } else {
            float k = (t - 0.6f) / 0.4f;    // shrink away
            float fade = 1.0f - k * k * (3.0f - 2.0f * k); // smoothstep to zero
            sY = (1.0f - 0.72f) * fade;
            sXZ = (1.0f + 0.38f) * fade;
        }
        return new float[]{sXZ, Math.max(0.02f, sY)};
    }
}
