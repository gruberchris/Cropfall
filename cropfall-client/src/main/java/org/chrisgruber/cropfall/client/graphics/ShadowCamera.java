package org.chrisgruber.cropfall.client.graphics;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Directional-light shadow camera: builds the light view-projection matrix that maps a
 * bounding sphere around the farm into a square zero-to-one depth map, for any sun/moon
 * direction. Pure math — no Vulkan calls, unit-testable headless ({@code ShadowCameraTest}).
 *
 * <p>The same matrix is used twice per frame: to render the scene mesh into the shadow map
 * (depth-only pass) and in the scene fragment shader to project world positions back onto
 * the map for PCF sampling. Both consumers must agree on the convention, so the projection
 * is zero-to-one depth (Vulkan NDC z range), not OpenGL's [-1,1].</p>
 */
public final class ShadowCamera {
    /** Shadow map edge in texels; the fragment shader's PCF texel size must match. */
    public static final int MAP_SIZE = 2048;

    /** World units the light stands outside the bounding sphere (keeps near plane > 0). */
    private static final float LIGHT_STANDOFF = 8.0f;

    private ShadowCamera() {}

    /**
     * Light view-projection for a sphere of {@code radius} world units centered at the origin.
     * Every point inside the sphere projects into the unit square with z in [0,1], from any
     * direction — that is what makes one fixed-size map work across the whole day/night cycle.
     *
     * @param dx,dy,dz direction from the farm center TOWARD the light (normalized or not);
     *                 never exactly vertical in this game (the sun keeps a z component and the
     *                 moon's elevation is capped), but a degenerate input is nudged anyway so
     *                 lookAt can never produce NaNs.
     */
    public static Matrix4f viewProjection(float dx, float dy, float dz, float radius) {
        if (!(radius > 0.05f)) throw new IllegalArgumentException("radius must be > 0.05: " + radius);
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-6f) {
            dx = 0.0f; dy = 1.0f; dz = 0.0f; // no direction given: straight up
            len = 1.0f;
        } else {
            dx /= len; dy /= len; dz /= len;
        }
        // lookAt's up is +Y; a (near-)vertical light direction would make the cross product
        // degenerate. Nudge horizontally — sub-epsilon, invisible in the map, NaN-proof.
        float horiz = (float) Math.sqrt(dx * dx + dz * dz);
        if (horiz < 1e-3f) {
            dx += 1e-3f;
        }

        float dist = radius + LIGHT_STANDOFF;
        float near = Math.max(0.05f, dist - radius);
        float far = dist + radius;
        Matrix4f view = new Matrix4f().lookAt(
                new Vector3f(dx * dist, dy * dist, dz * dist),
                new Vector3f(0, 0, 0),
                new Vector3f(0, 1, 0));
        // depthRange=true -> zero-to-one NDC z, matching Vulkan's [0,1] framebuffer depth.
        Matrix4f proj = new Matrix4f().ortho(-radius, radius, -radius, radius, near, far, true);
        return proj.mul(view);
    }

    /** Bounding-sphere radius covering a farm whose skirt half-span is {@code skirtHalf}. */
    public static float boundingRadius(float skirtHalf) {
        // Square footprint: corners sit at skirtHalf*sqrt(2); +2.5 covers crop/particle height
        // above the ground plane and keeps the sphere centered on the origin.
        return skirtHalf * 1.42f + 2.5f;
    }
}
