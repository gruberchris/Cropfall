package org.chrisgruber.cropfall.client.graphics;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Orbit camera around the farm center. Pure math, no Vulkan calls (unit-testable). */
public final class Camera {
    /** Exponential smoothing rate for orbit/zoom; higher is snappier. ~12 is responsive but smooth. */
    private static final float SMOOTHING = 12f;
    /** Snap to the target once within this epsilon so the glide settles exactly (no sub-pixel drift). */
    private static final float SNAP_EPSILON = 1e-3f;

    // Current (rendered) state, exponentially smoothed toward the targets by update(dt).
    private float yawDeg = 35f;
    private float pitchDeg = 52f;
    private float distance = 26f;
    // Target state, mutated directly by input; current eases toward it each frame.
    private float targetYawDeg = 35f;
    private float targetPitchDeg = 52f;
    private float targetDistance = 26f;
    private final Vector3f target = new Vector3f(0, 0, 0);

    public void orbit(float dyawDeg, float dpitchDeg) {
        targetYawDeg += dyawDeg;
        targetPitchDeg = Math.max(15f, Math.min(85f, targetPitchDeg + dpitchDeg));
    }

    public void zoom(float factor) {
        // Max 140 (not the old 60): a MAX_FARM_SIZE farm spans ~70 world units plus skirt, and
        // only a full zoom-out frames it whole. Far plane is 200, so eye+corner stays in range.
        targetDistance = Math.max(8f, Math.min(140f, targetDistance * factor));
    }

    /** Eases the current state toward the targets; call once per frame with a clamped dt. */
    public void update(float dt) {
        if (!(dt > 0f)) return; // ignore zero/negative/NaN steps
        float k = 1f - (float) Math.exp(-dt * SMOOTHING);
        yawDeg += (targetYawDeg - yawDeg) * k;
        pitchDeg += (targetPitchDeg - pitchDeg) * k;
        distance += (targetDistance - distance) * k;
        if (Math.abs(targetYawDeg - yawDeg) < SNAP_EPSILON) yawDeg = targetYawDeg;
        if (Math.abs(targetPitchDeg - pitchDeg) < SNAP_EPSILON) pitchDeg = targetPitchDeg;
        if (Math.abs(targetDistance - distance) < SNAP_EPSILON) distance = targetDistance;
    }

    public void reset() {
        yawDeg = 35f;
        pitchDeg = 52f;
        distance = 26f;
        targetYawDeg = 35f;
        targetPitchDeg = 52f;
        targetDistance = 26f;
        target.set(0, 0, 0);
    }

    // Current-state accessors (package-private for tests).
    float yawDeg() {
        return yawDeg;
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
        float x = target.x + distance * (float) (Math.cos(pitch) * Math.sin(yaw));
        float y = target.y + distance * (float) Math.sin(pitch);
        float z = target.z + distance * (float) (Math.cos(pitch) * Math.cos(yaw));
        return new Vector3f(x, y, z);
    }

    public Matrix4f view() {
        return new Matrix4f().lookAt(eye(), target, new Vector3f(0, 1, 0));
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
     * Self-consistent with {@link #viewProjection(float)} (inverts the exact matrices used to render).
     */
    public float[] pickRay(double mouseX, double mouseY, int fbW, int fbH) {
        float aspect = (float) fbW / Math.max(1, fbH);
        Matrix4f inv = viewProjection(aspect).invert();
        float ndcX = (float) (mouseX / fbW * 2.0 - 1.0);
        float ndcY = (float) (1.0 - mouseY / fbH * 2.0);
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
}
