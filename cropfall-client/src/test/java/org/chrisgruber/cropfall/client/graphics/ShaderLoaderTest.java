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
}
