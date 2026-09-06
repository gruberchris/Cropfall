package org.chrisgruber.cropfall.client.graphics;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Orbit camera around the farm center. Pure math, no Vulkan calls (unit-testable). */
public final class Camera {
    private float yawDeg = 35f;
    private float pitchDeg = 52f;
    private float distance = 26f;
    private final Vector3f target = new Vector3f(0, 0, 0);

    public void orbit(float dyawDeg, float dpitchDeg) {
        yawDeg += dyawDeg;
        pitchDeg = Math.max(15f, Math.min(85f, pitchDeg + dpitchDeg));
    }

    public void zoom(float factor) {
        distance = Math.max(8f, Math.min(60f, distance * factor));
    }

    public void reset() {
        yawDeg = 35f;
        pitchDeg = 52f;
        distance = 26f;
        target.set(0, 0, 0);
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
