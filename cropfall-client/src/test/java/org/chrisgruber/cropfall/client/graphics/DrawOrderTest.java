package org.chrisgruber.cropfall.client.graphics;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * Source-order regression pins for {@code VulkanRenderer.recordCommandBuffer}'s draw sequence.
 * These guard against silent GPU-state regressions that compile checks and unit tests cannot see:
 * the command buffer's bound VBO/IBO are shared mutable state across passes, so a pass that
 * rebinds its own buffers can leave the NEXT pass reading the wrong geometry.
 */
class DrawOrderTest {

    /** Reads VulkanRenderer.java (surefire runs with the module base dir as CWD). */
    private static String rendererSource() throws IOException {
        Path src = Path.of("src/main/java/org/chrisgruber/cropfall/client/graphics/VulkanRenderer.java");
        assertTrue(Files.exists(src), "renderer source not found at " + src.toAbsolutePath());
        return Files.readString(src);
    }

    /**
     * Regression pin for the invisible-HUD bug (PR #5 / Batch-1): the dressing and emissive passes
     * rebind their own VBO/IBO pairs between the scene draw and the HUD draw. The HUD's indices
     * live in the COMBINED buffer at firstIndex=indexCount3D, so without a rebind the HUD draw
     * read past the end of the last-bound (emissive) index buffer and rendered nothing — the whole
     * player-interaction UI vanished with zero errors. The scene pair must be rebound after the
     * last dressing/emissive draw and before the HUD draw.
     */
    @Test
    void hudRebindsSceneBuffersAfterDressingAndEmissivePasses() throws IOException {
        String src = rendererSource();

        int emissiveDraw = src.indexOf("vkCmdDrawIndexed(cmd, emissiveIndexCount");
        int hudDraw = src.indexOf("vkCmdDrawIndexed(cmd, indexCountHud");
        assertTrue(emissiveDraw >= 0, "emissive draw site not found — did the pass structure change?");
        assertTrue(hudDraw >= 0, "HUD draw site not found — did the pass structure change?");
        assertTrue(emissiveDraw < hudDraw, "emissive pass must precede the HUD draw");

        // The last scene-buffer binds before the HUD draw must come AFTER the emissive draw:
        // that is exactly the rebind Batch-1 dropped.
        int lastVertexRebind = src.lastIndexOf("vkCmdBindVertexBuffers(cmd, 0, vb, offsets)", hudDraw);
        int lastIndexRebind = src.lastIndexOf("vkCmdBindIndexBuffer(cmd, indexBuffer", hudDraw);
        assertTrue(lastVertexRebind > emissiveDraw,
                "HUD draw must rebind the combined vertex buffer after the dressing/emissive passes");
        assertTrue(lastIndexRebind > emissiveDraw,
                "HUD draw must rebind the combined index buffer after the dressing/emissive passes");
        assertTrue(lastVertexRebind < hudDraw && lastIndexRebind < hudDraw,
                "rebinds must precede the HUD draw");
    }
}
