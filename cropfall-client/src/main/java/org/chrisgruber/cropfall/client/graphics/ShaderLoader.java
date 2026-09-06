package org.chrisgruber.cropfall.client.graphics;

import java.nio.ByteBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.shaderc.Shaderc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Compiles GLSL to SPIR-V at startup via LWJGL shaderc (no build-time glslc needed). */
public final class ShaderLoader {
    private static final Logger log = LoggerFactory.getLogger(ShaderLoader.class);

    public static final String VERT_GLSL = """
            #version 450
            layout(push_constant) uniform Push {
                mat4 mvp;
                vec4 sunDir;
                vec4 sunColor;
                vec4 ambient;
            } pc;
            layout(location = 0) in vec3 inPos;
            layout(location = 1) in vec3 inColor;
            layout(location = 2) in vec3 inNormal;
            layout(location = 0) out vec3 fragColor;
            void main() {
                gl_Position = pc.mvp * vec4(inPos, 1.0);
                vec3 N = normalize(inNormal);
                vec3 L = normalize(pc.sunDir.xyz);
                float diff = max(dot(N, L), 0.0);
                float backDiff = max(dot(-N, L), 0.0) * 0.65;
                float totalDiff = max(diff, backDiff);
                vec3 light = pc.ambient.rgb + pc.sunColor.rgb * (totalDiff * pc.sunColor.a);
                fragColor = clamp(inColor * light, 0.0, 1.0);
            }
            """;

    public static final String FRAG_GLSL = """
            #version 450
            layout(location = 0) in vec3 fragColor;
            layout(location = 0) out vec4 outColor;
            void main() {
                outColor = vec4(fragColor, 1.0);
            }
            """;

    private ShaderLoader() {}

    public static ByteBuffer compileVertex() {
        return compile(VERT_GLSL, Shaderc.shaderc_glsl_vertex_shader, "farm.vert");
    }

    public static ByteBuffer compileFragment() {
        return compile(FRAG_GLSL, Shaderc.shaderc_glsl_fragment_shader, "farm.frag");
    }

    private static ByteBuffer compile(String glsl, int kind, String name) {
        long compiler = Shaderc.shaderc_compiler_initialize();
        long options = Shaderc.shaderc_compile_options_initialize();
        try {
            Shaderc.shaderc_compile_options_set_target_env(
                    options, Shaderc.shaderc_target_env_vulkan, Shaderc.shaderc_env_version_vulkan_1_3);
            // CharSequence overload: LWJGL handles UTF-8 + size (avoids manual buffer pitfalls).
            long result = Shaderc.shaderc_compile_into_spv(compiler, glsl, kind, name, "main", options);
            try {
                int status = Shaderc.shaderc_result_get_compilation_status(result);
                if (status != Shaderc.shaderc_compilation_status_success) {
                    String msg = Shaderc.shaderc_result_get_error_message(result);
                    throw new IllegalStateException(name + " compile failed: " + msg);
                }
                ByteBuffer bytes = Shaderc.shaderc_result_get_bytes(result);
                ByteBuffer copy = MemoryUtil.memAlloc(bytes.remaining());
                copy.put(bytes).flip();
                log.info("{} compiled: {} SPIR-V bytes", name, copy.remaining());
                return copy;
            } finally {
                Shaderc.shaderc_result_release(result);
            }
        } finally {
            Shaderc.shaderc_compile_options_release(options);
            Shaderc.shaderc_compiler_release(compiler);
        }
    }
}
