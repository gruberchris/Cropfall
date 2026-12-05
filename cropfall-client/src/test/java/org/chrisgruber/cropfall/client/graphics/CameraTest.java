package org.chrisgruber.cropfall.client.graphics;

import static org.junit.jupiter.api.Assertions.*;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

class CameraTest {
    @Test
    void targetProjectsToScreenCenter() {
        Camera cam = new Camera();
        Matrix4f vp = cam.viewProjection(16f / 9);
        Vector4f clip = new Vector4f(0, 0, 0, 1).mul(vp);
        float ndcX = clip.x / clip.w;
        float ndcY = clip.y / clip.w;
        assertEquals(0f, ndcX, 1e-4f);
        assertEquals(0f, ndcY, 1e-4f);
        assertTrue(clip.w > 0, "target must be in front of camera");
    }

    @Test
    void centerPixelRayHitsFarmCenter() {
        Camera cam = new Camera();
        int w = 1280;
        int h = 720;
        float[] ray = cam.pickRay(w / 2.0, h / 2.0, w, h);
        float[] ground = Camera.intersectGround(ray);
        assertNotNull(ground);
        assertEquals(0f, ground[0], 0.05f);
        assertEquals(0f, ground[1], 0.05f);
    }

    @Test
    void orbitAndZoomClamp() {
        Camera cam = new Camera();
        cam.orbit(0, 1000);
        cam.zoom(0.0001f);
        assertDoesNotThrow(() -> cam.viewProjection(1f));
        float[] up = {0, 1, 0, 0, 1, 0};
        assertNull(Camera.intersectGround(up));
    }

    @Test
    void orbitEasesTowardTargetAndConverges() {
        Camera cam = new Camera();
        float yawBefore = cam.yawDeg();
        cam.orbit(30, 0);
        // Input only moves the target; the rendered state must not jump.
        assertEquals(yawBefore, cam.yawDeg(), 1e-6f);
        // One small step: partway there, never past it.
        cam.update(1f / 60f);
        assertTrue(cam.yawDeg() > yawBefore, "must move toward target");
        assertTrue(cam.yawDeg() < yawBefore + 30f, "must not overshoot or snap instantly");
        // Successive updates converge monotonically (no jitter/overshoot) and settle on the target.
        float prev = cam.yawDeg();
        for (int i = 0; i < 240; i++) { // 4 s at 60 Hz
            cam.update(1f / 60f);
            assertTrue(cam.yawDeg() >= prev, "must not move backwards or jitter");
            prev = cam.yawDeg();
        }
        assertEquals(yawBefore + 30f, cam.yawDeg(), 1e-3f);
    }

    @Test
    void zoomEasesTowardTargetAndRespectsLimits() {
        Camera cam = new Camera();
        float distBefore = cam.distance();
        cam.zoom(0.0001f); // target distance clamped to the 8..140 range
        assertEquals(distBefore, cam.distance(), 1e-6f);
        for (int i = 0; i < 240; i++) cam.update(1f / 60f);
        assertEquals(8f, cam.distance(), 1e-3f); // converged to the clamped target

        cam.zoom(1.1f);
        float midGlide = cam.distance();
        for (int i = 0; i < 5; i++) cam.update(1f / 60f);
        assertTrue(cam.distance() > midGlide && cam.distance() <= 140f, "eases up toward clamped target");

        // The far limit must frame a whole MAX_FARM_SIZE farm (~70 world units + skirt):
        // repeated zoom-out converges to exactly the clamp, never past it.
        for (int i = 0; i < 100; i++) cam.zoom(1.5f);
        for (int i = 0; i < 600; i++) cam.update(1f / 60f);
        assertEquals(140f, cam.distance(), 1e-3f);
    }

    @Test
    void pitchClampAppliesToTargetAndCurrentFollows() {
        Camera cam = new Camera();
        cam.orbit(0, 1000); // target pitch clamps to 85
        for (int i = 0; i < 240; i++) cam.update(1f / 60f);
        assertEquals(85f, cam.pitchDeg(), 1e-3f);
    }

    @Test
    void resetSnapsImmediatelyWithNoGlide() {
        Camera cam = new Camera();
        cam.orbit(40, -20);
        cam.zoom(0.5f);
        cam.update(1f / 60f); // mid-glide: current differs from defaults
        assertNotEquals(35f, cam.yawDeg(), 1e-3f);
        cam.reset();
        assertEquals(35f, cam.yawDeg(), 1e-6f);
        assertEquals(52f, cam.pitchDeg(), 1e-6f);
        assertEquals(26f, cam.distance(), 1e-6f);
        // Stays snapped: no residual glide after reset.
        cam.update(1f / 60f);
        assertEquals(35f, cam.yawDeg(), 1e-6f);
        assertEquals(52f, cam.pitchDeg(), 1e-6f);
        assertEquals(26f, cam.distance(), 1e-6f);
    }

    @Test
    void updateIgnoresNonPositiveDt() {
        Camera cam = new Camera();
        cam.orbit(30, 0);
        cam.update(0f);
        cam.update(-1f);
        assertEquals(cam.yawDeg(), 35f, 1e-6f); // untouched until a positive dt arrives
    }
}
