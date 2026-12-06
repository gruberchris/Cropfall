package org.chrisgruber.cropfall.client.graphics;

import static org.junit.jupiter.api.Assertions.*;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

/**
 * Pins the shadow-camera contract the renderer and shaders rely on: every point of the farm's
 * bounding sphere lands inside the unit square with zero-to-one depth, for every light direction
 * the day/night cycle produces. A violation means crops or skirt edges lose their shadows (or
 * sample garbage) at some hour of the in-game day.
 */
class ShadowCameraTest {
    private static final float R = 20.25f; // typical 20x20 farm: skirtHalf 12.5 -> boundingRadius

    /** Sun direction exactly as VulkanRenderer.calculateDayLighting produces it, per timeOfDay. */
    private static float[] sunDir(float t) {
        double ang = 2.0 * Math.PI * (t - 0.25);
        float x = (float) Math.cos(ang) * 0.75f;
        float y = (float) Math.sin(ang);
        float z = 0.45f;
        if (y <= -0.10f) { // night branch flips to the moon and caps its elevation
            x = -x;
            y = Math.max(0.35f, -y * 0.6f);
            z = -z;
        }
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[]{x / l, y / l, z / l};
    }

    /** Fibonacci-lattice points on the unit sphere — dense, deterministic coverage. */
    private static void forEachSpherePoint(int n, java.util.function.Consumer<Vector4f> consumer) {
        float golden = (float) (Math.PI * (3.0 - Math.sqrt(5.0)));
        for (int i = 0; i < n; i++) {
            float y = 1.0f - (2.0f * i + 1.0f) / n;
            float r = (float) Math.sqrt(Math.max(0, 1.0f - y * y));
            float theta = golden * i;
            consumer.accept(new Vector4f((float) Math.cos(theta) * r, y, (float) Math.sin(theta) * r, 1.0f));
        }
    }

    /** Project a point through the matrix and perspective-divide (JOML: mulProject needs w!=0 handling). */
    private static Vector4f project(Matrix4f vp, Vector4f p) {
        Vector4f clip = new Vector4f();
        vp.transform(p, clip);
        if (clip.w != 0) { clip.x /= clip.w; clip.y /= clip.w; clip.z /= clip.w; }
        return clip;
    }

    @Test
    void wholeSphereFitsInMapForEveryDayNightDirection() {
        // Sweep the full 120 s cycle plus the exact branch boundaries of calculateDayLighting.
        float[] times = {0.0f, 0.1f, 0.2f, 0.24f, 0.25f, 0.3f, 0.4f, 0.5f, 0.6f,
                0.65f, 0.7f, 0.74f, 0.75f, 0.8f, 0.9f, 0.95f};
        for (float t : times) {
            float[] d = sunDir(t);
            Matrix4f vp = ShadowCamera.viewProjection(d[0], d[1], d[2], R);
            Vector4f p = new Vector4f();
            forEachSpherePoint(360, pt -> {
                p.set(pt).mul(R); // sphere surface around the origin
                Vector4f clip = project(vp, p);
                assertTrue(Float.isFinite(clip.x) && Float.isFinite(clip.y) && Float.isFinite(clip.z),
                        "non-finite projection at t=" + t);
                assertTrue(Math.abs(clip.x) <= 1.0f + 1e-4, "x outside map at t=" + t + ": " + clip.x);
                assertTrue(Math.abs(clip.y) <= 1.0f + 1e-4, "y outside map at t=" + t + ": " + clip.y);
                assertTrue(clip.z >= -1e-4 && clip.z <= 1.0f + 1e-4,
                        "z outside [0,1] at t=" + t + ": " + clip.z);
            });
        }
    }

    @Test
    void centerProjectsToMidDepth() {
        // Ortho zero-to-one: the sphere center sits halfway between near and far planes.
        Matrix4f vp = ShadowCamera.viewProjection(0.5f, 0.8f, 0.3f, R);
        Vector4f c = project(vp, new Vector4f(0, 0, 0, 1));
        assertEquals(0.0f, c.x, 1e-4);
        assertEquals(0.0f, c.y, 1e-4);
        assertEquals(0.5f, c.z, 0.02, "center depth must be ~0.5 (near/far symmetric around it)");
    }

    @Test
    void nearerPointsHaveSmallerDepth() {
        // Depth ordering is what the PCF comparison depends on: a point closer to the light
        // must store/project a smaller z than one farther away along the same axis. Both points
        // sit on the light axis at +/-R/2 from the farm center (inside the bounding sphere).
        float[] d = sunDir(0.35f);
        Matrix4f vp = ShadowCamera.viewProjection(d[0], d[1], d[2], R);
        Vector4f nearPt = new Vector4f(d[0] * R * 0.5f, d[1] * R * 0.5f, d[2] * R * 0.5f, 1);
        Vector4f farPt = new Vector4f(-d[0] * R * 0.5f, -d[1] * R * 0.5f, -d[2] * R * 0.5f, 1);
        float znear = project(vp, nearPt).z;
        float zfar = project(vp, farPt).z;
        assertTrue(znear < zfar, "nearer point must have smaller depth: " + znear + " >= " + zfar);
        assertTrue(znear > 0 && zfar < 1, "both depths inside [0,1]: " + znear + ", " + zfar);
        // Symmetric stand-off puts them at the quarter/three-quarter depth marks.
        assertEquals(0.25f, znear, 0.02);
        assertEquals(0.75f, zfar, 0.02);
    }

    @Test
    void degenerateDirectionsStayFinite() {
        // Straight-down/straight-up and zero vectors must not NaN the matrix (lookAt guard).
        float[][] bad = {{0, 1, 0}, {0, -1, 0}, {0, 0, 0}, {1e-9f, 1.0f, 1e-9f}};
        for (float[] d : bad) {
            Matrix4f vp = ShadowCamera.viewProjection(d[0], d[1], d[2], R);
            float[] elems = new float[16];
            vp.get(elems);
            for (int i = 0; i < 16; i++) {
                assertTrue(Float.isFinite(elems[i]), "non-finite element at degenerate dir " + java.util.Arrays.toString(d));
            }
        }
    }

    @Test
    void invalidRadiusIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> ShadowCamera.viewProjection(0, 1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> ShadowCamera.viewProjection(0, 1, 0, -5));
    }

    @Test
    void boundingRadiusCoversMaxFarmSkirt() {
        // 64x64 farm: skirtHalf = 64*1.1/2 + 1.5 = 36.7; the sphere must reach its corners.
        float skirtHalf = 64 * 1.1f / 2 + 1.5f;
        float r = ShadowCamera.boundingRadius(skirtHalf);
        float corner = (float) Math.sqrt(2) * skirtHalf; // XZ corner distance from origin
        assertTrue(r >= corner, "sphere must cover footprint corners: " + r + " < " + corner);
        assertTrue(r > 2.5f, "sphere must also clear crop/particle height above ground");
    }
}
