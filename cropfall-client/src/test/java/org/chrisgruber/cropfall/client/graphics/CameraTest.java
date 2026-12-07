package org.chrisgruber.cropfall.client.graphics;

import static org.junit.jupiter.api.Assertions.*;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.joml.Matrix4f;
import org.joml.Vector3f;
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

    // ---- A3.11 idle drift ----

    @Test
    void idleDriftStartsOnlyAfterDelayAndStopsOnInput() {
        Camera cam = new Camera();
        float yaw0 = cam.targetYawDeg();
        // Just under the delay: no drift yet.
        for (int i = 0; i < (int) ((Camera.IDLE_DRIFT_DELAY_S - 0.5) * 60); i++) {
            cam.update(1f / 60f);
        }
        assertEquals(yaw0, cam.targetYawDeg(), 1e-4f, "must not drift before the idle delay");

        // Past the delay: the target advances at the drift rate (current eases toward it).
        for (int i = 0; i < 60; i++) {
            cam.update(1f / 60f);
        }
        float drifted = cam.targetYawDeg() - yaw0;
        assertTrue(drifted > 0.5f * Camera.DRIFT_DEG_PER_SEC && drifted < 2.0f * Camera.DRIFT_DEG_PER_SEC,
                "drift rate off: gained " + drifted + " deg in ~1s past the delay");
        assertTrue(cam.yawDeg() > yaw0, "rendered yaw must follow the drifting target");

        // Any input pauses drift immediately: the target holds still for another sub-delay window.
        cam.orbit(10f, 0f);
        float afterOrbit = cam.targetYawDeg();
        for (int i = 0; i < (int) ((Camera.IDLE_DRIFT_DELAY_S - 1.0) * 60); i++) {
            cam.update(1f / 60f);
        }
        assertEquals(afterOrbit, cam.targetYawDeg(), 1e-4f, "input must pause the idle drift");

        // Zoom counts as input too.
        for (int i = 0; i < (int) ((Camera.IDLE_DRIFT_DELAY_S + 1.0) * 60); i++) {
            cam.update(1f / 60f);
        }
        assertTrue(cam.targetYawDeg() > afterOrbit, "drift must resume after a long idle window");
        cam.zoom(1.1f);
        float afterZoom = cam.targetYawDeg();
        for (int i = 0; i < 30; i++) {
            cam.update(1f / 60f);
        }
        assertEquals(afterZoom, cam.targetYawDeg(), 1e-4f, "zoom must pause the idle drift");

        // Reset clears the shake and restarts the idle gate.
        cam.triggerShake(0.3f);
        cam.reset();
        assertArrayEquals(new float[]{0f, 0f, 0f}, cam.shakeOffset(), 0f);
    }

    // ---- A3.11 shake ----

    @Test
    void shakeIsBoundedDecaysToExactlyZeroAndKeepsViewRotation() {
        Camera cam = new Camera();
        Matrix4f calmView = new Matrix4f(cam.view());
        cam.triggerShake(0.3f);

        // Mid-shake: offset exists, every component is bounded by the magnitude (y by 0.6x),
        // and the view's ROTATION is unchanged — shake translates eye+target together so pick
        // rays stay consistent with what is drawn.
        for (int i = 0; i < 6; i++) {
            cam.update(1f / 60f);
        }
        float[] sh = cam.shakeOffset();
        assertTrue(Math.abs(sh[0]) <= 0.3f + 1e-6f && Math.abs(sh[2]) <= 0.3f + 1e-6f,
                "shake components must stay within the trigger magnitude");
        assertTrue(Math.abs(sh[1]) <= 0.3f * 0.6f + 1e-6f);
        Matrix4f shakenView = new Matrix4f(cam.view());
        float[] calmArr = new float[16];
        float[] shakenArr = new float[16];
        calmView.get(calmArr);
        shakenView.get(shakenArr);
        for (int col = 0; col < 3; col++) { // rotation part: columns 0..2, rows 0..2
            for (int row = 0; row < 3; row++) {
                assertEquals(calmArr[col * 4 + row], shakenArr[col * 4 + row], 1e-5f,
                        "shake must not rotate the view (picking consistency)");
            }
        }

        // After the duration: exactly zero offset and no residual jitter over many frames.
        for (int i = 0; i < (int) (Camera.SHAKE_DURATION_S * 60) + 30; i++) {
            cam.update(1f / 60f);
        }
        assertArrayEquals(new float[]{0f, 0f, 0f}, cam.shakeOffset(), 0f);
        for (int i = 0; i < 120; i++) {
            cam.update(1f / 60f);
            assertArrayEquals(new float[]{0f, 0f, 0f}, cam.shakeOffset(), 0f);
        }
    }

    @Test
    void shakeMagnitudeIsClampedAndReTriggerRestarts() {
        Camera cam = new Camera();
        cam.triggerShake(99f); // absurd magnitude clamps
        cam.update(1f / 60f);
        float[] sh = cam.shakeOffset();
        double len = Math.sqrt(sh[0] * (double) sh[0] + sh[1] * (double) sh[1] + sh[2] * (double) sh[2]);
        assertTrue(len <= Camera.MAX_SHAKE_MAGNITUDE * 1.6f + 1e-4,
                "clamped shake vector length off: " + len);

        // Re-triggering mid-shake restarts the envelope at full amplitude.
        for (int i = 0; i < 20; i++) {
            cam.update(1f / 60f);
        }
        float[] decayed = cam.shakeOffset();
        cam.triggerShake(0.5f);
        cam.update(1f / 60f);
        float[] restarted = cam.shakeOffset();
        double rLen = Math.sqrt(restarted[0] * (double) restarted[0]
                + restarted[1] * (double) restarted[1] + restarted[2] * (double) restarted[2]);
        double dLen = Math.sqrt(decayed[0] * (double) decayed[0]
                + decayed[1] * (double) decayed[1] + decayed[2] * (double) decayed[2]);
        assertTrue(rLen > dLen, "re-trigger must restore amplitude");
    }

    // ---- A3.12 world-to-screen projection (floating labels) ----

    @Test
    void projectToScreenRoundTripsThroughPickRay() {
        Camera cam = new Camera();
        cam.orbit(20, 8); // non-default angles: the pin must hold for any view
        int w = 1280;
        int h = 720;
        Matrix4f vp = cam.viewProjection((float) w / h);

        // A ground point near the farm center projects on-screen, and feeding those pixels back
        // through pickRay + intersectGround lands on the SAME world point — the exact inverse of
        // projectToScreen under this pipeline's Y-flipped NDC convention. This is what keeps a
        // floating "+1 WHEAT" label glued to its plot at any camera angle/zoom/shake.
        float wx = 3.5f;
        float wz = -2.25f;
        float[] px = Camera.projectToScreen(wx, 0f, wz, vp, w, h);
        assertNotNull(px, "a point near the look-at target must be in front of the camera");
        assertTrue(px[0] > 0 && px[0] < w && px[1] > 0 && px[1] < h,
                "projection landed off-screen: (" + px[0] + "," + px[1] + ")");
        float[] ray = cam.pickRay(px[0], px[1], w, h);
        float[] ground = Camera.intersectGround(ray);
        assertNotNull(ground);
        assertEquals(wx, ground[0], 1e-2f, "round-trip X drifted — projection/pick conventions diverged");
        assertEquals(wz, ground[1], 1e-2f, "round-trip Z drifted — projection/pick conventions diverged");

        // Higher world Y must read higher on screen (smaller pixel y): NDC -1 is the top row.
        float[] low = Camera.projectToScreen(0f, 0f, 0f, vp, w, h);
        float[] high = Camera.projectToScreen(0f, 3f, 0f, vp, w, h);
        assertNotNull(low);
        assertNotNull(high);
        assertTrue(high[1] < low[1], "a point above the ground must project ABOVE it on screen");
    }

    @Test
    void projectToScreenRejectsPointsBehindTheCamera() {
        Camera cam = new Camera();
        Matrix4f vp = cam.viewProjection(16f / 9f);
        Vector3f eye = cam.eye();
        // The look-at target is the origin, so doubling the eye position puts the point directly
        // BEHIND the camera: clip w <= 0 and callers must skip it rather than draw a mirror image.
        assertNull(Camera.projectToScreen(eye.x() * 2f, eye.y(), eye.z() * 2f, vp, 800, 600));
    }
}
