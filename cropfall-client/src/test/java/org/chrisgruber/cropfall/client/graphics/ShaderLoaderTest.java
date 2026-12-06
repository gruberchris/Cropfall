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

    /** The scene and shadow vertex stages must sway identically or shadows detach from crops. */
    @Test
    void sceneAndShadowShareSwayFormula() {
        assertTrue(ShaderLoader.VERT_GLSL.contains("windSway(inPos, pc.windTime.x)"));
        assertTrue(ShaderLoader.SHADOW_VERT_GLSL.contains("windSway(inPos, pc.windTime.x)"));
    }
}
