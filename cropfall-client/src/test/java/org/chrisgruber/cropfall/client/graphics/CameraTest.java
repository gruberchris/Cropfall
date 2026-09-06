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
}
