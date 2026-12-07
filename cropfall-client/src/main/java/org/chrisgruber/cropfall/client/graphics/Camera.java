package org.chrisgruber.cropfall.client.graphics;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Orbit camera around the farm center. Pure math, no Vulkan calls (unit-testable). */
public final class Camera {
    /** Exponential smoothing rate for orbit/zoom; higher is snappier. ~12 is responsive but smooth. */
    private static final float SMOOTHING = 12f;
    /** Snap to the target once within this epsilon so the glide settles exactly (no sub-pixel drift). */
    private static final float SNAP_EPSILON = 1e-3f;

    /** A3.11 idle drift: seconds without any orbit/zoom input before the camera slowly pans itself. */
    static final float IDLE_DRIFT_DELAY_S = 6f;
    /** Idle drift speed in degrees per second — gentle enough to read as "the farm is breathing". */
    static final float DRIFT_DEG_PER_SEC = 1.5f;
    /** A3.11 shake: total duration of one trigger; amplitude eases quadratically to exactly zero. */
    static final float SHAKE_DURATION_S = 0.45f;
    /** Shake magnitude clamp so stacked triggers can never throw the camera around. */
    static final float MAX_SHAKE_MAGNITUDE = 0.5f;

    // Current (rendered) state, exponentially smoothed toward the targets by update(dt).
    private float yawDeg = 35f;
    private float pitchDeg = 52f;
    private float distance = 26f;
    // Target state, mutated directly by input; current eases toward it each frame.
    private float targetYawDeg = 35f;
    private float targetPitchDeg = 52f;
    private float targetDistance = 26f;
    private final Vector3f target = new Vector3f(0, 0, 0);

    // A3.11 feel state, all driven by accumulated dt (no wall clock — deterministic in tests).
    /** Seconds since the last orbit/zoom input; drives the idle drift gate. */
    private float timeSinceInputS = 0f;
    /** Shake timer in seconds; negative means no shake active. */
    private float shakeElapsedS = -1f;
    private float shakeMagnitude = 0f;

    public void orbit(float dyawDeg, float dpitchDeg) {
        timeSinceInputS = 0f; // any input pauses the idle drift immediately
        targetYawDeg += dyawDeg;
        targetPitchDeg = Math.max(15f, Math.min(85f, targetPitchDeg + dpitchDeg));
    }

    public void zoom(float factor) {
        timeSinceInputS = 0f;
        // Max 140 (not the old 60): a MAX_FARM_SIZE farm spans ~70 world units plus skirt, and
        // only a full zoom-out frames it whole. Far plane is 200, so eye+corner stays in range.
        targetDistance = Math.max(8f, Math.min(140f, targetDistance * factor));
    }

    /**
     * Triggers a decaying positional shake (A3.11: harvest-all, level-up). Re-triggering restarts
     * the envelope; magnitude is clamped to {@link #MAX_SHAKE_MAGNITUDE} world units. The offset
     * translates eye AND look-at target together, so the view's rotation — and therefore picking —
     * stays consistent with what is drawn.
     */
    public void triggerShake(float magnitude) {
        shakeMagnitude = Math.min(Math.abs(magnitude), MAX_SHAKE_MAGNITUDE);
        shakeElapsedS = 0f;
    }

    /** Eases the current state toward the targets; call once per frame with a clamped dt. */
    public void update(float dt) {
        if (!(dt > 0f)) return; // ignore zero/negative/NaN steps
        timeSinceInputS += dt;
        if (timeSinceInputS > IDLE_DRIFT_DELAY_S) {
            // Drift moves the TARGET, so the smoothed current state glides into and out of it.
            targetYawDeg += DRIFT_DEG_PER_SEC * dt;
        }
        float k = 1f - (float) Math.exp(-dt * SMOOTHING);
        yawDeg += (targetYawDeg - yawDeg) * k;
        pitchDeg += (targetPitchDeg - pitchDeg) * k;
        distance += (targetDistance - distance) * k;
        if (Math.abs(targetYawDeg - yawDeg) < SNAP_EPSILON) yawDeg = targetYawDeg;
        if (Math.abs(targetPitchDeg - pitchDeg) < SNAP_EPSILON) pitchDeg = targetPitchDeg;
        if (Math.abs(targetDistance - distance) < SNAP_EPSILON) distance = targetDistance;
        if (shakeElapsedS >= 0) {
            shakeElapsedS += dt;
            if (shakeElapsedS >= SHAKE_DURATION_S) {
                shakeElapsedS = -1f; // settle on exactly zero offset, no residual jitter
                shakeMagnitude = 0f;
            }
        }
    }

    public void reset() {
        yawDeg = 35f;
        pitchDeg = 52f;
        distance = 26f;
        targetYawDeg = 35f;
        targetPitchDeg = 52f;
        targetDistance = 26f;
        target.set(0, 0, 0);
        timeSinceInputS = 0f;
        shakeElapsedS = -1f;
        shakeMagnitude = 0f;
    }

    /**
     * Current shake translation in world units (all zeros when no shake is active). Amplitude
     * eases quadratically to exactly zero over {@link #SHAKE_DURATION_S}; the three sine terms
     * run at incommensurate frequencies so the motion reads as a rattle, not a wobble.
     */
    public float[] shakeOffset() {
        if (shakeElapsedS < 0f) return new float[]{0f, 0f, 0f};
        float t = Math.min(1f, shakeElapsedS / SHAKE_DURATION_S);
        float amp = shakeMagnitude * (1f - t) * (1f - t);
        return new float[]{
                amp * (float) Math.sin(shakeElapsedS * 57.0),
                amp * 0.6f * (float) Math.sin(shakeElapsedS * 83.0 + 1.7),
                amp * (float) Math.cos(shakeElapsedS * 71.0),
        };
    }

    // Current-state accessors (package-private for tests).
    float yawDeg() {
        return yawDeg;
    }

    float targetYawDeg() {
        return targetYawDeg;
    }

    float pitchDeg() {
        return pitchDeg;
    }

    float distance() {
        return distance;
    }

    public Vector3f eye() {
        double yaw = Math.toRadians(yawDeg);
        double pitch = Math.toRadians(pitchDeg);
        float[] sh = shakeOffset();
        float x = target.x + sh[0] + distance * (float) (Math.cos(pitch) * Math.sin(yaw));
        float y = target.y + sh[1] + distance * (float) Math.sin(pitch);
        float z = target.z + sh[2] + distance * (float) (Math.cos(pitch) * Math.cos(yaw));
        return new Vector3f(x, y, z);
    }

    public Matrix4f view() {
        // Shake translates the look-at target by the SAME offset as eye(): a pure translation of
        // the whole view, so its rotation (and every pick ray derived from it) is shake-invariant.
        float[] sh = shakeOffset();
        Vector3f shakenTarget = new Vector3f(target.x + sh[0], target.y + sh[1], target.z + sh[2]);
        return new Matrix4f().lookAt(eye(), shakenTarget, new Vector3f(0, 1, 0));
    }

    /** Vulkan-style projection: zero-to-one depth + Y flip. Cull mode is NONE so winding is irrelevant. */
    public Matrix4f projection(float aspect) {
        Matrix4f proj = new Matrix4f().perspective((float) Math.toRadians(50f), aspect, 0.1f, 200f, true);
        proj.m11(-proj.m11());
        return proj;
    }

    public Matrix4f viewProjection(float aspect) {
        return projection(aspect).mul(view());
    }

    /**
     * Ray from mouse position. Returns {origin.xyz, dir.xyz}.
     * mouseX/mouseY are framebuffer pixels with a top-left origin — the space HudBuilder lays out in
     * and VulkanRenderer's viewport covers; on HiDPI displays convert GLFW's window-point cursor
     * position first via {@link #cursorToPixels}. Self-consistent with {@link #viewProjection(float)}
     * under this pipeline's Y-flipped NDC convention: the HUD ortho maps screen y=0 to NDC -1 and it
     * renders at the top row, so NDC -1 is the image top and +1 the bottom — ndcY grows with mouseY.
     */
    public float[] pickRay(double mouseX, double mouseY, int fbW, int fbH) {
        float aspect = (float) fbW / Math.max(1, fbH);
        Matrix4f inv = viewProjection(aspect).invert();
        float ndcX = (float) (mouseX / fbW * 2.0 - 1.0);
        float ndcY = (float) (mouseY / fbH * 2.0 - 1.0);
        Vector3f near = new Vector3f(ndcX, ndcY, 0.0f).mulProject(inv);
        Vector3f far = new Vector3f(ndcX, ndcY, 1.0f).mulProject(inv);
        Vector3f dir = far.sub(near).normalize();
        return new float[]{near.x, near.y, near.z, dir.x, dir.y, dir.z};
    }

    /** Intersect ray with y=0 plane; returns {x, z} or null if parallel/pointing up. */
    public static float[] intersectGround(float[] ray) {
        float dy = ray[4];
        if (Math.abs(dy) < 1e-6f || dy > 0) return null;
        float t = -ray[1] / dy;
        return new float[]{ray[0] + ray[3] * t, ray[2] + ray[5] * t};
    }

    /**
     * Projects a world point to screen pixels using the SAME view-projection {@link #pickRay}
     * inverts — the exact inverse of its NDC mapping under this pipeline's Y-flipped convention:
     * pixel x = (ndcX + 1) / 2 * width, and NDC -1 is the image TOP row (so screen y grows with
     * ndcY, matching HudBuilder's top-left-origin layout). Returns {px, py}, or null when the
     * point is behind the camera (clip w &lt;= 0) — callers must skip those labels rather than
     * draw a mirrored position. Pinned by CameraTest's project-then-pick round trip.
     */
    public static float[] projectToScreen(float wx, float wy, float wz, Matrix4f vp,
                                          int screenW, int screenH) {
        Vector4f clip = new Vector4f(wx, wy, wz, 1f).mul(vp);
        if (clip.w() <= 0f) return null; // behind the camera / on the w=0 plane
        float ndcX = clip.x() / clip.w();
        float ndcY = clip.y() / clip.w();
        float px = (ndcX + 1f) * 0.5f * screenW;
        float py = (ndcY + 1f) * 0.5f * screenH; // NDC -1 = top row, matching pickRay's mapping
        return new float[]{px, py};
    }

    /**
     * Converts a cursor position from GLFW screen coordinates (window points, top-left origin — what
     * glfwGetCursorPos reports) into framebuffer pixels: the space HudBuilder lays out in and
     * {@link #pickRay} expects. The two differ by the display content scale — on a Retina panel the
     * framebuffer is 2x the window size — so feeding raw point coordinates against pixel dimensions
     * halves every coordinate and picks land far from the cursor, with an offset that grows toward
     * the edges (the "clicks feel random" bug). Identity when the window size is unavailable or
     * non-positive (minimized window), where no click can occur anyway.
     */
    public static double[] cursorToPixels(double mx, double my, int winW, int winH, int fbW, int fbH) {
        if (winW <= 0 || winH <= 0) return new double[]{mx, my};
        return new double[]{mx * ((double) fbW / winW), my * ((double) fbH / winH)};
    }
}
