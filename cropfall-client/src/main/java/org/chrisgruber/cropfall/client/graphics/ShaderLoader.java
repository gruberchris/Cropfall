package org.chrisgruber.cropfall.client.graphics;

import java.nio.ByteBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.shaderc.Shaderc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compiles GLSL to SPIR-V at startup via LWJGL shaderc (no build-time glslc needed).
 *
 * <p>Color workflow (A1): mesh colors and light colors are authored in display (sRGB) space.
 * The scene fragment stage decodes albedo/ambient/sun/fog to linear, computes lighting, shadow
 * occlusion and fog there, and outputs LINEAR values into the offscreen target. The post pass
 * applies the highlight shoulder + vignette in linear space and performs the single sRGB encode
 * on the way to the (UNORM) swapchain — one encode point, no driver-dependent conversions.</p>
 */
public final class ShaderLoader {
    private static final Logger log = LoggerFactory.getLogger(ShaderLoader.class);

    /**
     * Wind sway shared by the scene and shadow vertex stages so crop shadows stay glued to the
     * crops they belong to. heightFactor ramps 0 at the ground (y <= ~0.02, so plot quads/
     * furrows/rings stay put) to full at crop top (~0.55). Two sine harmonics with world-space
     * phase keep it subtle and continuous (no popping); adjacent plots ripple out of phase.
     */
    private static final String SWAY_GLSL = """
            float windSway(vec3 p, float t) {
                float hf = smoothstep(0.02, 0.55, p.y);
                return (sin(t * 1.6 + p.x * 2.1 + p.z * 1.7) * 0.05
                      + sin(t * 2.3 - p.x * 3.7 + p.z * 2.9) * 0.022) * hf;
            }
            """;

    /** sRGB decode/encode helpers shared by the scene and post fragment stages. */
    private static final String COLOR_GLSL = """
            vec3 srgbToLinear(vec3 c) {
                c = clamp(c, 0.0, 1.0);
                return mix(c / 12.92, pow((c + 0.055) / 1.055, vec3(2.4)), step(0.04045, c));
            }
            vec3 linearToSrgb(vec3 c) {
                c = clamp(c, 0.0, 1.0);
                return mix(c * 12.92, pow(c, vec3(1.0 / 2.4)) * 1.055 - 0.055, step(0.0031308, c));
            }
            float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }
            """;

    /**
     * Scene/HUD vertex shader. Push block is exactly 128 bytes (Vulkan's guaranteed
     * minimum maxPushConstantSize): mat4 mvp + sunDir + sunColor + ambient + windTime.
     * Both stages declare the block, so the pipeline layout's push range covers VERTEX|FRAGMENT.
     * Lighting moved to the fragment stage (A1.1): the vertex stage only sways and passes
     * world position / normal / color through. Mesh space == world space (no model matrix).
     * windTime.x = seconds since start, .y = sway scale (1 for the 3D scene, 0 for HUD);
     * ambient.w = unlit flag (1 for HUD pass-through, 0 for the lit scene).
     */
    public static final String VERT_GLSL = """
            #version 450
            layout(push_constant) uniform Push {
                mat4 mvp;
                vec4 sunDir;
                vec4 sunColor;
                vec4 ambient; // rgb ambient (display space); w = unlit flag (HUD=1, scene=0)
                vec4 windTime; // .x seconds since start, .y sway scale (scene=1, HUD=0)
            } pc;
            layout(location = 0) in vec3 inPos;
            layout(location = 1) in vec3 inColor;
            layout(location = 2) in vec3 inNormal;
            layout(location = 3) in float inAlpha; // A3: vertex format's trailing alpha (opaque geometry writes 1.0)
            layout(location = 0) out vec3 vColor;
            layout(location = 1) out vec3 vNormal;
            layout(location = 2) out vec3 vWorldPos;
            layout(location = 3) out float vAlpha;
            """ + SWAY_GLSL + """
            void main() {
                float s = windSway(inPos, pc.windTime.x);
                vec3 pos = inPos + vec3(s, 0.0, s * 0.4) * pc.windTime.y;
                gl_Position = pc.mvp * vec4(pos, 1.0);
                vColor = inColor;
                vNormal = inNormal;
                vWorldPos = pos; // swayed position: shadows follow the sway
                vAlpha = inAlpha;
            }
            """;

    /**
     * Scene/HUD fragment shader (A1.1 + A1.3): linear-space Lambert with back-light, 3x3 PCF
     * shadow lookup against the directional light map, and exponential distance fog tinted by
     * the horizon sky color. Outputs LINEAR color; the post pass encodes. HUD draws take the
     * unlit branch (ambient.w == 1) so pixel-space geometry never sees light/shadow/fog.
     */
    public static final String FRAG_GLSL = """
            #version 450
            layout(push_constant) uniform Push {
                mat4 mvp;
                vec4 sunDir;    // xyz direction toward the (active) light, w unused here
                vec4 sunColor;  // rgb display-space tint, a = intensity multiplier
                vec4 ambient;   // rgb display-space ambient; w = unlit flag
                vec4 windTime;
            } pc;
            layout(set = 0, binding = 0) uniform SceneUBO {
                mat4 lightVP;    // world -> shadow map space (zero-to-one depth)
                vec4 fogColor;   // rgb horizon sky color (display space), a = density per unit
                vec4 eyePos;     // xyz camera world position
            } ubo;
            layout(set = 0, binding = 1) uniform sampler2D shadowMap;
            layout(location = 0) in vec3 vColor;
            layout(location = 1) in vec3 vNormal;
            layout(location = 2) in vec3 vWorldPos;
            layout(location = 3) in float vAlpha;
            layout(location = 0) out vec4 outColor;

            """ + COLOR_GLSL + """
            // 3x3 percentage-closer filter. Normal-offsetting the sample point along the
            // surface normal kills acne on flat ground without peter-panning contact shadows;
            // a small constant bias covers the thin cross-quads of the crop models.
            float shadowFactor(vec3 worldPos, vec3 N, vec3 L) {
                vec3 sp = worldPos + N * 0.05;
                vec4 lc = ubo.lightVP * vec4(sp, 1.0);
                vec3 p = lc.xyz / lc.w; // ortho: w == 1; NDC in [-1,1]
                if (p.x < -1.0 || p.x > 1.0 || p.y < -1.0 || p.y > 1.0 || p.z <= 0.0 || p.z > 1.0) {
                    return 1.0; // outside the light map: lit (sky-lit fallback)
                }
                // NDC -> texture coordinates. Sampling with raw NDC would read the wrong texels
                // (the [0,1] quadrant of UV space maps to a different world region), which showed
                // up as a huge bogus shadow rectangle sweeping the ground with the sun. Pinned by
                // ShaderLoaderTest's ndcToUvConversion test.
                vec2 uv = p.xy * 0.5 + 0.5;
                // 2048 must match ShadowCamera.MAP_SIZE (pinned by ShaderLoaderTest).
                const float TEXEL = 1.0 / 2048.0;
                const float BIAS = 0.0012;
                float sum = 0.0;
                for (int y = -1; y <= 1; y++) {
                    for (int x = -1; x <= 1; x++) {
                        float d = texture(shadowMap, uv + vec2(float(x), float(y)) * TEXEL).r;
                        sum += (p.z - BIAS <= d) ? 1.0 : 0.0;
                    }
                }
                return sum / 9.0;
            }

            void main() {
                // HUD pass-through: no light, shadow or fog — decode to linear so the post
                // pass's single encode round-trips the authored color unchanged. Alpha carries
                // A3 motion fades (toasts/labels/intro); opaque quads write 1.0 and are unchanged.
                if (pc.ambient.w > 0.5) {
                    outColor = vec4(srgbToLinear(vColor), vAlpha);
                    return;
                }

                vec3 albedo = srgbToLinear(vColor);
                vec3 N = normalize(vNormal);
                vec3 L = normalize(pc.sunDir.xyz);
                float diff = max(dot(N, L), 0.0);
                float backDiff = max(dot(-N, L), 0.0) * 0.65; // stylized fill from behind
                float totalDiff = max(diff, backDiff);
                float shadow = shadowFactor(vWorldPos, N, L);

                vec3 sunLin = srgbToLinear(pc.sunColor.rgb);
                vec3 ambLin = srgbToLinear(pc.ambient.rgb);
                // Direct light is fully occluded in shadow; ambient/fill remains, so shadows
                // read clearly without going black.
                vec3 light = ambLin + sunLin * (totalDiff * pc.sunColor.a * shadow);
                vec3 col = albedo * light;

                // Exponential distance fog tinted by the horizon sky color (A1.3): cheap depth
                // cue that also hides the skirt edge. Capped so the farm never washes out.
                float dist = length(vWorldPos - ubo.eyePos.xyz);
                float fog = clamp(1.0 - exp(-ubo.fogColor.a * dist), 0.0, 0.55);
                col = mix(col, srgbToLinear(ubo.fogColor.rgb), fog);

                outColor = vec4(col, vAlpha); // LINEAR; post pass tonemaps + encodes. Scene geometry
                // writes alpha 1.0, so blending is a no-op there; ripple rings/particles may fade.
            }
            """;

    /**
     * Shadow-map vertex stage: same sway as the scene (shadows must track swayed crops) but
     * projects through the light view-projection instead of the camera matrix. Push block is
     * 80 bytes: mat4 lightVP + vec4 windTime (.x seconds; sway scale fixed at 1 — the shadow
     * pass only draws the 3D scene portion, which always sways at scale 1).
     */
    public static final String SHADOW_VERT_GLSL = """
            #version 450
            layout(push_constant) uniform ShadowPush {
                mat4 lightVP;
                vec4 windTime; // .x seconds since start
            } pc;
            layout(location = 0) in vec3 inPos;
            """ + SWAY_GLSL + """
            void main() {
                float s = windSway(inPos, pc.windTime.x);
                vec3 pos = inPos + vec3(s, 0.0, s * 0.4);
                gl_Position = pc.lightVP * vec4(pos, 1.0);
            }
            """;

    /** Shadow-map fragment stage: no color output — the pass exists purely for depth writes. */
    public static final String SHADOW_FRAG_GLSL = """
            #version 450
            void main() {}
            """;

    /**
     * Post-process vertex stage: fullscreen triangle from gl_VertexIndex (same trick as the sky
     * pass) with a matching UV. No push constants and no inputs beyond the builtin.
     */
    public static final String POST_VERT_GLSL = """
            #version 450
            layout(location = 0) out vec2 vUv;
            void main() {
                vec2 ndc = vec2(float((gl_VertexIndex << 1) & 2), float(gl_VertexIndex & 2)) * 2.0 - 1.0;
                vUv = ndc * 0.5 + 0.5;
                gl_Position = vec4(ndc, 0.0, 1.0);
            }
            """;

    /**
     * Post-process fragment stage (A1.4): optional lightweight FXAA fallback for when the
     * swapchain/offscreen path runs without MSAA, a highlight-only filmic shoulder so sun discs
     * and glows roll off instead of hard-clipping, a subtle vignette — all in linear space —
     * then the single sRGB encode to the UNORM swapchain. Push block is 32 bytes:
     * vec4 params (x = FXAA on/off, y = vignette strength) + vec4 texel (xy = 1/resolution).
     */
    public static final String POST_FRAG_GLSL = """
            #version 450
            layout(push_constant) uniform PostPush {
                vec4 params; // x = FXAA enabled, y = vignette strength, zw reserved
                vec4 texel;  // xy = 1/resolution
            } pc;
            layout(set = 0, binding = 0) uniform sampler2D sceneColor; // LINEAR values
            layout(location = 0) in vec2 vUv;
            layout(location = 0) out vec4 outColor;

            """ + COLOR_GLSL + """
            // Lightweight edge-directed blur fallback (MSAA is the primary AA path). Operates on
            // linear samples with a correspondingly scaled threshold; blends at most 70% toward
            // the neighbor pair across a detected edge, so texture detail survives.
            vec3 applyFxaa(vec2 uv) {
                vec2 tx = pc.texel.xy;
                vec3 m = texture(sceneColor, uv).rgb;
                float lm = luma(m);
                vec3 n = texture(sceneColor, uv + vec2(0.0, -tx.y)).rgb;
                vec3 s = texture(sceneColor, uv + vec2(0.0,  tx.y)).rgb;
                vec3 w = texture(sceneColor, uv + vec2(-tx.x, 0.0)).rgb;
                vec3 e = texture(sceneColor, uv + vec2( tx.x, 0.0)).rgb;
                float lmin = min(lm, min(min(luma(n), luma(s)), min(luma(w), luma(e))));
                float lmax = max(lm, max(max(luma(n), luma(s)), max(luma(w), luma(e))));
                if (lmax - lmin < 0.04) return m; // no visible edge in linear space
                float dv = abs(luma(n) - luma(s));
                float dh = abs(luma(w) - luma(e));
                vec3 blend = (dh < dv) ? mix(w, e, 0.5) : mix(n, s, 0.5);
                float edge = clamp((lmax - lmin) * 8.0, 0.0, 1.0);
                return mix(m, blend, edge * 0.7);
            }

            // Highlight-only filmic shoulder: identity below the knee, exponential roll-off
            // above it (C1-continuous at the knee), asymptotic to 1.0 — bright sun-lit faces and
            // sky discs compress instead of clipping, midtones keep their authored color.
            vec3 tonemap(vec3 c) {
                const float KNEE = 0.75;
                float lum = luma(c);
                if (lum <= KNEE) return c;
                float headroom = 1.0 - KNEE;
                float mapped = KNEE + headroom * (1.0 - exp(-(lum - KNEE) / headroom));
                return c * (mapped / lum);
            }

            void main() {
                vec3 col = (pc.params.x > 0.5) ? applyFxaa(vUv) : texture(sceneColor, vUv).rgb;

                // Subtle corner vignette in linear space before the shoulder.
                float r = length(vUv - 0.5) * 1.41421356;
                col *= 1.0 - pc.params.y * smoothstep(0.45, 1.05, r);

                outColor = vec4(linearToSrgb(tonemap(col)), 1.0);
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
     * + zenithColor(rgb) + cloudParams(x=time seconds, y=coverage, z=sun warmth). The moon disc
     * is drawn opposite the sun in the fragment stage (no separate uniform needed). Colors/
     * directions are derived from VulkanRenderer.DayLighting so sky and scene lighting always agree.
     */
    public static final String SKY_VERT_GLSL = """
            #version 450
            layout(push_constant) uniform SkyPush {
                mat4 invViewProj;
                vec4 sunDir;       // xyz normalized direction to sun, w = sun visibility 0..1
                vec4 horizonColor; // rgb horizon sky color, w = night factor (stars/moon) 0..1
                vec4 zenithColor;  // rgb zenith sky color
                vec4 cloudParams;  // x time seconds, y coverage 0..1, z sun warmth 0..1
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
                vec4 cloudParams; // x time seconds, y coverage 0..1, z sun warmth 0..1
            } pc;
            layout(location = 0) in vec3 vRay;
            layout(location = 0) out vec4 outColor;

            float hash13(vec3 p) {
                p = fract(p * 0.1031);
                p += dot(p, p.zyx + 31.32);
                return fract((p.x + p.y) * p.z);
            }

            // Value noise + fbm for the drifting cloud layer (A2).
            float vnoise(vec3 p) {
                vec3 cell = floor(p);
                vec3 f = fract(p);
                f = f * f * (3.0 - 2.0 * f);
                float n000 = hash13(cell);
                float n100 = hash13(cell + vec3(1, 0, 0));
                float n010 = hash13(cell + vec3(0, 1, 0));
                float n110 = hash13(cell + vec3(1, 1, 0));
                float n001 = hash13(cell + vec3(0, 0, 1));
                float n101 = hash13(cell + vec3(1, 0, 1));
                float n011 = hash13(cell + vec3(0, 1, 1));
                float n111 = hash13(cell + vec3(1, 1, 1));
                return mix(mix(mix(n000, n100, f.x), mix(n010, n110, f.x), f.y),
                           mix(mix(n001, n101, f.x), mix(n011, n111, f.x), f.y), f.z);
            }

            float fbm(vec3 p) {
                float a = 0.5;
                float s = 0.0;
                for (int i = 0; i < 4; i++) {
                    s += a * vnoise(p);
                    p *= 2.13;
                    a *= 0.5;
                }
                return s;
            }

            void main() {
                vec3 d = normalize(vRay);
                float up = clamp(d.y, -1.0, 1.0);

                // Vertical gradient horizon -> zenith; below the horizon fade to darker haze.
                vec3 col = mix(pc.horizonColor.rgb, pc.zenithColor.rgb, pow(clamp(up, 0.0, 1.0), 0.55));
                col = mix(col, pc.horizonColor.rgb * 0.45, clamp(-up * 3.0, 0.0, 1.0));

                // Drifting fbm clouds on a virtual plane above the eye: project the ray onto it,
                // scroll with time, threshold by coverage. Fades near/below the horizon so it
                // never smears the ground line; warm-tinted toward the sun while it is up.
                if (up > 0.02) {
                    vec2 cuv = d.xz / (d.y + 0.12);
                    vec3 np = vec3(cuv * 0.55 + vec2(pc.cloudParams.x * 0.014, pc.cloudParams.x * 0.005), pc.cloudParams.x * 0.01);
                    float n = fbm(np);
                    float cover = smoothstep(1.0 - pc.cloudParams.y * 0.85 - 0.12,
                                             1.0 - pc.cloudParams.y * 0.85 + 0.22, n);
                    float fade = smoothstep(0.02, 0.22, up); // thin out toward the horizon
                    vec3 cloudCol = mix(vec3(0.92, 0.94, 0.97), vec3(1.0, 0.86, 0.70), pc.cloudParams.z * 0.55);
                    col = mix(col, cloudCol, cover * fade * 0.75);
                }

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

    public static ByteBuffer compileShadowVertex() {
        return compile(SHADOW_VERT_GLSL, Shaderc.shaderc_glsl_vertex_shader, "shadow.vert");
    }

    public static ByteBuffer compileShadowFragment() {
        return compile(SHADOW_FRAG_GLSL, Shaderc.shaderc_glsl_fragment_shader, "shadow.frag");
    }

    public static ByteBuffer compilePostVertex() {
        return compile(POST_VERT_GLSL, Shaderc.shaderc_glsl_vertex_shader, "post.vert");
    }

    public static ByteBuffer compilePostFragment() {
        return compile(POST_FRAG_GLSL, Shaderc.shaderc_glsl_fragment_shader, "post.frag");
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
