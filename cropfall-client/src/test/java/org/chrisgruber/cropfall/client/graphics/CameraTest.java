package org.chrisgruber.cropfall.client.graphics;

import static org.junit.jupiter.api.Assertions.*;
import org.chrisgruber.cropfall.common.sim.FarmState;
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
    void pickRayHitsThePlotRenderedUnderEachPixel() {
        // Ground truth for "which pixel is this world point drawn at": the HUD ortho in
        // VulkanRenderer maps screen y=0 to NDC -1 and it renders at the top row, so a point's
        // pixel is ((ndcX+1)/2*w, (ndcY+1)/2*h). pickRay must invert exactly that mapping —
        // the old formula (1 - 2*my/h) mirrored Y, so every off-center click picked the
        // vertically-flipped plot even on a 1x display.
        Camera cam = new Camera();
        // Zoom out so every sample — including the farm corners, which fall below the bottom edge
        // at the default distance of 26 — renders inside the viewport. The pickRay <-> pixel
        // contract is zoom-independent; the samples just have to be realistic click positions.
        for (int i = 0; i < 9; i++) cam.zoom(1.1f); // target ~61, inside the 8..140 clamp
        for (int i = 0; i < 240; i++) cam.update(1f / 60f); // converge current state to target
        int w = 1280;
        int h = 720;
        Matrix4f vp = cam.viewProjection((float) w / h);
        FarmState farm = new FarmState(20, 20, 200);

        // Corners first (most mirror-sensitive), then edges and interior samples.
        int[][] samples = {{0, 0}, {19, 19}, {0, 19}, {19, 0}, {3, 16}, {16, 3}, {7, 12}, {12, 7}};
        for (int[] s : samples) {
            float wx = FarmMeshBuilder.centerX(farm, s[0]);
            float wz = FarmMeshBuilder.centerZ(farm, s[1]);
            Vector4f clip = new Vector4f(wx, 0f, wz, 1f).mul(vp);
            assertTrue(clip.w > 0, "sample plot must be in front of the camera");
            double px = (clip.x / clip.w + 1.0) / 2.0 * w;
            double py = (clip.y / clip.w + 1.0) / 2.0 * h;
            assertTrue(px >= 0 && px <= w && py >= 0 && py <= h,
                    "sample plot (" + s[0] + "," + s[1] + ") must render inside the viewport");

            float[] ray = cam.pickRay(px, py, w, h);
            float[] ground = Camera.intersectGround(ray);
            assertNotNull(ground, "pixel of plot (" + s[0] + "," + s[1] + ") must hit the ground plane");
            int[] plot = FarmMeshBuilder.worldToPlot(farm, ground[0], ground[1]);
            assertNotNull(plot, "ground hit under plot (" + s[0] + "," + s[1] + ")'s pixel must stay on the farm");
            assertEquals(s[0], plot[0], "plot x picked at the pixel where plot (" + s[0] + "," + s[1] + ") renders");
            assertEquals(s[1], plot[1], "plot z picked at the pixel where plot (" + s[0] + "," + s[1] + ") renders");
        }
    }

    @Test
    void retinaCursorPointsConvertBackToFramebufferPixels() {
        // Full HiDPI chain: a 1280x720 window on a Retina panel has a 2560x1440 framebuffer, and
        // glfwGetCursorPos reports window points. Feeding those raw against pixel dimensions (the
        // old behavior) halves every coordinate, so clicks landed far from the cursor — the
        // "plots get put randomly on the ground" bug. cursorToPixels must undo exactly that.
        Camera cam = new Camera();
        int fbW = 2560;
        int fbH = 1440;
        int winW = 1280;
        int winH = 720;
        FarmState farm = new FarmState(20, 20, 200);
        Matrix4f vp = cam.viewProjection((float) fbW / fbH);

        int[] s = {3, 16}; // off-center sample plot (center pixels are fixed points of the bug)
        Vector4f clip = new Vector4f(FarmMeshBuilder.centerX(farm, s[0]), 0f,
                FarmMeshBuilder.centerZ(farm, s[1]), 1f).mul(vp);
        double px = (clip.x / clip.w + 1.0) / 2.0 * fbW; // framebuffer pixel where it renders
        double py = (clip.y / clip.w + 1.0) / 2.0 * fbH;
        double cursorX = px * ((double) winW / fbW);     // what glfwGetCursorPos would report
        double cursorY = py * ((double) winH / fbH);

        double[] pix = Camera.cursorToPixels(cursorX, cursorY, winW, winH, fbW, fbH);
        assertEquals(px, pix[0], 1e-6);
        assertEquals(py, pix[1], 1e-6);
        float[] ground = Camera.intersectGround(cam.pickRay(pix[0], pix[1], fbW, fbH));
        assertNotNull(ground);
        int[] plot = FarmMeshBuilder.worldToPlot(farm, ground[0], ground[1]);
        assertNotNull(plot);
        assertEquals(s[0], plot[0]);
        assertEquals(s[1], plot[1]);

        // The old broken chain (raw points against pixel dimensions) must NOT pick the right
        // plot — guards against this test passing vacuously.
        float[] badGround = Camera.intersectGround(cam.pickRay(cursorX, cursorY, fbW, fbH));
        assertNotNull(badGround);
        int[] badPlot = FarmMeshBuilder.worldToPlot(farm, badGround[0], badGround[1]);
        assertTrue(badPlot == null || badPlot[0] != s[0] || badPlot[1] != s[1],
                "raw point coords must not accidentally pick the right plot on HiDPI");
    }

    @Test
    void cursorToPixelsScalesByFramebufferRatioAndFallsBackWhenWindowUnknown() {
        // 2x content scale: points -> pixels.
        double[] p = Camera.cursorToPixels(640, 360, 1280, 720, 2560, 1440);
        assertEquals(1280, p[0], 1e-9);
        assertEquals(720, p[1], 1e-9);
        // 1x display: points == pixels, conversion is the identity.
        double[] q = Camera.cursorToPixels(640, 360, 1280, 720, 1280, 720);
        assertEquals(640, q[0], 1e-9);
        assertEquals(360, q[1], 1e-9);
        // Minimized/unknown window size: identity fallback (no click can occur anyway).
        double[] r = Camera.cursorToPixels(123, 456, 0, 0, 2560, 1440);
        assertEquals(123, r[0], 1e-9);
        assertEquals(456, r[1], 1e-9);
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
