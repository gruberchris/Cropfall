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

    /**
     * Scene/HUD vertex shader. Push block is exactly 128 bytes (Vulkan's guaranteed
     * minimum maxPushConstantSize): mat4 mvp + sunDir + sunColor + ambient + windTime.
     * windTime.x = seconds since start, .y = sway scale (1 for the 3D scene, 0 for HUD).
     */
    public static final String VERT_GLSL = """
            #version 450
            layout(push_constant) uniform Push {
                mat4 mvp;
                vec4 sunDir;
                vec4 sunColor;
                vec4 ambient;
                vec4 windTime; // .x seconds since start, .y sway scale (scene=1, HUD=0)
            } pc;
            layout(location = 0) in vec3 inPos;
            layout(location = 1) in vec3 inColor;
            layout(location = 2) in vec3 inNormal;
            layout(location = 0) out vec3 fragColor;
            void main() {
                // Wind sway: bend crops/foliage horizontally. heightFactor ramps 0 at the
                // ground (y <= ~0.02, so plot quads/furrows/rings stay put) to full at crop
                // top (~0.55). Two sine harmonics with world-space phase keep it subtle and
                // continuous (no popping); adjacent plots ripple out of phase.
                float hf = smoothstep(0.02, 0.55, inPos.y);
                float t = pc.windTime.x;
                float sway = sin(t * 1.6 + inPos.x * 2.1 + inPos.z * 1.7) * 0.05
                           + sin(t * 2.3 - inPos.x * 3.7 + inPos.z * 2.9) * 0.022;
                vec3 pos = inPos + vec3(sway, 0.0, sway * 0.4) * hf * pc.windTime.y;
                gl_Position = pc.mvp * vec4(pos, 1.0);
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

    /**
     * Sky background pass: fullscreen triangle (no vertex input), reconstructs the world
     * view ray from inverse(view*proj) of a horizon-locked virtual camera whose yaw tracks
     * the active celestial body (the game's orbit camera always looks down and its default
     * azimuth never faces the sun's +/-59 deg sweep, so a purely world-locked dome would
     * never show sun/moon/stars).
     * Push block is 128 bytes and declared identically in
     * both stages (the pipeline layout's push range covers VERTEX|FRAGMENT):
     * mat4 invViewProj + sunDir(xyz, w=sun visibility) + horizonColor(rgb, w=night factor)
     * + zenithColor(rgb). The moon disc is drawn opposite the sun in the fragment stage
     * (no separate uniform needed). Colors/directions are derived from
     * VulkanRenderer.DayLighting so sky and scene lighting always agree.
     */
    public static final String SKY_VERT_GLSL = """
            #version 450
            layout(push_constant) uniform SkyPush {
                mat4 invViewProj;
                vec4 sunDir;       // xyz normalized direction to sun, w = sun visibility 0..1
                vec4 horizonColor; // rgb horizon sky color, w = night factor (stars/moon) 0..1
                vec4 zenithColor;  // rgb zenith sky color
            } pc;
            layout(location = 0) out vec3 vRay;
            void main() {
                // Fullscreen triangle: vertices at NDC (-1,-1), (3,-1), (-1,3).
                vec2 ndc = vec2(float((gl_VertexIndex << 1) & 2), float(gl_VertexIndex & 2)) * 2.0 - 1.0;
                // View ray from inverse(view*proj); no camera position needed. Works with the
                // Vulkan Y-flipped projection because both endpoints go through the same matrix.
                vec4 nearP = pc.invViewProj * vec4(ndc, -1.0, 1.0);
                vec4 farP = pc.invViewProj * vec4(ndc, 1.0, 1.0);
                vRay = farP.xyz / farP.w - nearP.xyz / nearP.w;
                gl_Position = vec4(ndc, 0.0, 1.0);
            }
            """;

    public static final String SKY_FRAG_GLSL = """
            #version 450
            layout(push_constant) uniform SkyPush {
                mat4 invViewProj;
                vec4 sunDir;
                vec4 horizonColor;
                vec4 zenithColor;
            } pc;
            layout(location = 0) in vec3 vRay;
            layout(location = 0) out vec4 outColor;

            float hash13(vec3 p) {
                p = fract(p * 0.1031);
                p += dot(p, p.zyx + 31.32);
                return fract((p.x + p.y) * p.z);
            }

            void main() {
                vec3 d = normalize(vRay);
                float up = clamp(d.y, -1.0, 1.0);

                // Vertical gradient horizon -> zenith; below the horizon fade to darker haze.
                vec3 col = mix(pc.horizonColor.rgb, pc.zenithColor.rgb, pow(clamp(up, 0.0, 1.0), 0.55));
                col = mix(col, pc.horizonColor.rgb * 0.45, clamp(-up * 3.0, 0.0, 1.0));

                // Sun disc + glow, faded by sun visibility (sets with the lighting model).
                vec3 sunDir = normalize(pc.sunDir.xyz);
                float sunDot = dot(d, sunDir);
                float sunVis = pc.sunDir.w;
                float sunDisc = smoothstep(0.99991, 0.99996, sunDot);
                float sunGlow = pow(max(sunDot, 0.0), 60.0) * 0.5 + pow(max(sunDot, 0.0), 8.0) * 0.15;
                col += (vec3(1.0, 0.93, 0.75) * sunDisc * 1.4 + vec3(1.0, 0.78, 0.5) * sunGlow) * sunVis;

                // Moon disc opposite the sun + faint glow, only at night.
                float night = pc.horizonColor.w;
                float moonDot = dot(d, -sunDir);
                float moonDisc = smoothstep(0.99993, 0.999965, moonDot);
                float moonGlow = pow(max(moonDot, 0.0), 180.0) * 0.3;
                col += vec3(0.85, 0.88, 0.98) * (moonDisc * 1.2 + moonGlow) * night;

                // Procedural stars: hash-based points on a direction grid, fade in at night.
                if (night > 0.003 && up > 0.0) {
                    vec3 sp = d * 90.0;
                    vec3 cell = floor(sp);
                    vec3 f = fract(sp) - 0.5;
                    float h = hash13(cell);
                    if (h > 0.93) {
                        vec3 jitter = vec3(hash13(cell + 11.13), hash13(cell + 27.71), hash13(cell + 41.37)) - 0.5;
                        float star = smoothstep(0.25, 0.04, length(f - jitter * 0.6));
                        col += vec3(0.9, 0.93, 1.0) * star * ((h - 0.93) / 0.07) * night * smoothstep(0.0, 0.15, up);
                    }
                }

                outColor = vec4(col, 1.0);
            }
            """;

    private ShaderLoader() {}

    public static ByteBuffer compileVertex() {
        return compile(VERT_GLSL, Shaderc.shaderc_glsl_vertex_shader, "farm.vert");
    }

    public static ByteBuffer compileFragment() {
        return compile(FRAG_GLSL, Shaderc.shaderc_glsl_fragment_shader, "farm.frag");
    }

    public static ByteBuffer compileSkyVertex() {
        return compile(SKY_VERT_GLSL, Shaderc.shaderc_glsl_vertex_shader, "sky.vert");
    }

    public static ByteBuffer compileSkyFragment() {
        return compile(SKY_FRAG_GLSL, Shaderc.shaderc_glsl_fragment_shader, "sky.frag");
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
