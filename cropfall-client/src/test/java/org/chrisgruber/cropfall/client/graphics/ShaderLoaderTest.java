package org.chrisgruber.cropfall.client.graphics;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class ShaderLoaderTest {
    @Test
    void dumpAndCompile() {
        String[] lines = ShaderLoader.VERT_GLSL.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            System.out.println("VERT[" + (i + 1) + "] len=" + lines[i].length() + " <" + lines[i] + ">");
        }
        assertDoesNotThrow(ShaderLoader::compileVertex);
        assertDoesNotThrow(ShaderLoader::compileFragment);
    }

    /** Every pipeline's stages must compile to SPIR-V; a typo here is a black screen at boot. */
    @Test
    void allPipelinesCompile() {
        assertDoesNotThrow(ShaderLoader::compileVertex);
        assertDoesNotThrow(ShaderLoader::compileFragment);
        assertDoesNotThrow(ShaderLoader::compileShadowVertex);
        assertDoesNotThrow(ShaderLoader::compileShadowFragment);
        assertDoesNotThrow(ShaderLoader::compilePostVertex);
        assertDoesNotThrow(ShaderLoader::compilePostFragment);
        assertDoesNotThrow(ShaderLoader::compileSkyVertex);
        assertDoesNotThrow(ShaderLoader::compileSkyFragment);
    }

    /**
     * The scene fragment shader's PCF texel size is a literal; it must stay in lockstep with
     * ShadowCamera.MAP_SIZE, which sizes the map the shader samples. Drift = blurry or broken
     * shadow filtering that no compile check would catch.
     */
    @Test
    void shadowTexelSizeMatchesMapSize() {
        assertTrue(ShaderLoader.FRAG_GLSL.contains("1.0 / " + ShadowCamera.MAP_SIZE + ".0"),
                "fragment shader PCF texel size must match ShadowCamera.MAP_SIZE");
    }

    /**
     * Regression pin for the bogus-shadow-rectangle bug: the light-space projection yields NDC in
     * [-1,1], but texture() samples UVs in [0,1]. Sampling with raw NDC read a different world
     * region's texels — a huge false shadow rectangle swept the ground with the sun. The shader
     * must (a) bounds-check against [-1,1] and (b) convert NDC -> UV before every tap.
     */
    @Test
    void ndcToUvConversionIsPinned() {
        String frag = ShaderLoader.FRAG_GLSL;
        assertTrue(frag.contains("vec2 uv = p.xy * 0.5 + 0.5;"),
                "shadowFactor must convert NDC to texture coordinates");
        assertTrue(frag.contains("texture(shadowMap, uv"),
                "PCF taps must sample through the converted UVs");
        assertFalse(frag.contains("texture(shadowMap, p.xy"),
                "raw-NDC shadow sampling regressed (bogus shadow rectangle)");
        assertTrue(frag.contains("p.x < -1.0 || p.x > 1.0 || p.y < -1.0 || p.y > 1.0"),
                "bounds check must test the NDC range [-1,1], not [0,1]");
    }

    /** The scene and shadow vertex stages must sway identically or shadows detach from crops. */
    @Test
    void sceneAndShadowShareSwayFormula() {
        assertTrue(ShaderLoader.VERT_GLSL.contains("windSway(inPos, pc.windTime.x)"));
        assertTrue(ShaderLoader.SHADOW_VERT_GLSL.contains("windSway(inPos, pc.windTime.x)"));
    }

    /**
     * A3 alpha-channel pin: the vertex format carries a trailing per-vertex alpha (lane 9, so
     * VERTEX_FLOATS == 10 and VulkanRenderer binds it at location 3 / offset 36 B). Both scene
     * stages must declare and forward it, and the fragment stage must output it as outColor.w in
     * BOTH branches — dropping it silently disables every A3 fade (toasts/labels/rings/intro).
     */
    @Test
    void alphaChannelIsPinnedAcrossStagesAndFormat() {
        assertEquals(10, FarmMeshBuilder.VERTEX_FLOATS,
                "vertex format must stay pos(3)+rgb(3)+normal(3)+alpha(1)");
        assertTrue(ShaderLoader.VERT_GLSL.contains("layout(location = 3) in float inAlpha;"),
                "scene vertex stage must read the alpha attribute at location 3");
        assertTrue(ShaderLoader.VERT_GLSL.contains("vAlpha = inAlpha;"),
                "scene vertex stage must forward alpha to the fragment stage");
        assertTrue(ShaderLoader.FRAG_GLSL.contains("layout(location = 3) in float vAlpha;"),
                "scene fragment stage must consume the forwarded alpha");
        // HUD pass-through branch and lit branch both output vec4(..., vAlpha).
        assertTrue(ShaderLoader.FRAG_GLSL.contains("outColor = vec4(srgbToLinear(vColor), vAlpha);"),
                "HUD branch must output vertex alpha");
        assertTrue(ShaderLoader.FRAG_GLSL.contains("outColor = vec4(col, vAlpha);"),
                "lit branch must output vertex alpha (ripple rings/particles fade through it)");
    }

    /**
     * Both sky stages must declare the SAME push block (Vulkan UB otherwise): the A2 cloudParams
     * vec4 is trailing in both, and VulkanRenderer.SKY_PUSH_BYTES must match the 128 B total.
     */
    @Test
    void skyStagesSharePushBlockWithCloudParams() {
        assertTrue(ShaderLoader.SKY_VERT_GLSL.contains("vec4 cloudParams;"),
                "sky vertex stage must declare cloudParams");
        assertTrue(ShaderLoader.SKY_FRAG_GLSL.contains("vec4 cloudParams;"),
                "sky fragment stage must declare cloudParams");
        // mat4 + 4 vec4 = 128 B: pin the renderer's allocation to the shader layout.
        assertEquals(128, VulkanRenderer.SKY_PUSH_BYTES);
    }
}
