package com.adoktl.render.gfx

/**
 * Complete Vulkan GLSL 450 shader catalog mirroring [GlShaders] and [HlslShaders].
 *
 * Conventions:
 * - `layout(set = 0, binding = 0, std140) uniform Params` matches [HlslUniformLayouts] byte-for-byte.
 * - Samplers bind at `set = 0, binding = 1 + unit` matching `SceneRenderer`'s exact texture units.
 * - Clip Y is negated (`clip.y = -clip.y`) and clip Z is remapped from OpenGL `[-1, 1]` to Vulkan `[0, 1]`.
 * - Offscreen render target shaders (`SCREEN_EFFECT`, `FILTER`) flip V via `_vkTex` so shader UVs match OpenGL.
 */
object VulkanShaders {

    fun shaderSources(key: GfxPipelineKey): Pair<String, String> = when (key) {
        GfxPipelineKey.TILE -> TILE_VS to TILE_FS
        GfxPipelineKey.SPRITE, GfxPipelineKey.TEXT -> SPRITE_VS to SPRITE_FS
        GfxPipelineKey.TRAIL -> TRAIL_VS to TRAIL_FS
        GfxPipelineKey.FLASH -> FLASH_VS to FLASH_FS
        GfxPipelineKey.HOLD -> HOLD_VS to HOLD_FS
        GfxPipelineKey.DECO -> DECO_VS to DECO_FS
        GfxPipelineKey.SCREEN_EFFECT -> FULLSCREEN_VS to SCREEN_EFFECT_FS
        GfxPipelineKey.FILTER -> FULLSCREEN_VS to VulkanFilterShaders.fragmentSource("Passthrough")
        GfxPipelineKey.HUD -> HUD_VS to HUD_FS
    }

    fun filterVertexSource(): String = FULLSCREEN_VS

    private const val TILE_VS = """#version 450
layout(set = 0, binding = 0, std140) uniform Params {
    mat4 uViewProj;
    mat4 uMaskInv0;
    mat4 uMaskInv1;
    mat4 uMaskInv2;
    mat4 uMaskInv3;
    vec4 uMaskTile01;
    vec4 uMaskTile23;
    vec4 uTileMisc0;
    vec4 uTileMisc1;
    vec4 uTileMisc2;
    vec4 uTileMisc3;
};
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aColor;
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec4 iModel0;
layout(location = 4) in vec4 iModel1;
layout(location = 5) in vec4 iModel2;
layout(location = 6) in vec4 iModel3;
layout(location = 7) in vec3 iColor;
layout(location = 8) in vec3 iBgColor;
layout(location = 9) in float iOpacity;
layout(location = 10) in float iTexSeed;
layout(location = 11) in float iFloorIconType;
layout(location = 12) in float iFloorIconAngle;
layout(location = 13) in float iIconScale;

layout(location = 0) out vec3 vColor;
layout(location = 1) out vec3 vInstanceColor;
layout(location = 2) out vec3 vInstanceBgColor;
layout(location = 3) out float vOpacity;
layout(location = 4) out float vTexSeed;
layout(location = 5) out vec2 vWorldPosition;
layout(location = 6) out vec2 vUv;
layout(location = 7) out vec2 vIconLocalPos;
layout(location = 8) out float vFloorIconType;
layout(location = 9) out float vFloorIconAngle;
layout(location = 10) out float vIconScale;

void main() {
    mat4 model = mat4(iModel0, iModel1, iModel2, iModel3);
    vec4 world = model * vec4(aPos, 1.0);
    vColor = aColor;
    vInstanceColor = iColor;
    vInstanceBgColor = iBgColor;
    vOpacity = iOpacity;
    vTexSeed = iTexSeed;
    vWorldPosition = world.xy;
    vUv = aUv;
    vIconLocalPos = aPos.xy;
    vFloorIconType = iFloorIconType;
    vFloorIconAngle = iFloorIconAngle;
    vIconScale = iIconScale;
    vec4 clip = uViewProj * world;
    clip.y = -clip.y;
    clip.z = clip.z * 0.5 + 0.5 * clip.w;
    gl_Position = clip;
}
"""

    private const val TILE_FS = """#version 450
layout(set = 0, binding = 0, std140) uniform Params {
    mat4 uViewProj;
    mat4 uMaskInv0;
    mat4 uMaskInv1;
    mat4 uMaskInv2;
    mat4 uMaskInv3;
    vec4 uMaskTile01;
    vec4 uMaskTile23;
    vec4 uTileMisc0; // x=uTexScale, y=uTextureEnabled, z=uIconAtlasCols, w=uIconAtlasRows
    vec4 uTileMisc1; // x=uIconSize, y=uIconOutlineEnabled, z=uEdgeGradient, w=uEdgeTune
    vec4 uTileMisc2; // x=uEdgeBaseBorder, y=uPerlinEnabled, z=uPerlinScale, w=uPerlinStrength
    vec4 uTileMisc3; // x=uGemEnabled, y=uMaskMode, z=uMaskCount, w=pad
};
layout(set = 0, binding = 1) uniform sampler2D uTileTexture;
layout(set = 0, binding = 2) uniform sampler2D uIconAtlas;
layout(set = 0, binding = 3) uniform sampler2D uTrackEdge;
layout(set = 0, binding = 4) uniform sampler2D uPerlinTexture;
layout(set = 0, binding = 5) uniform sampler2D uIconOutlineAtlas;
layout(set = 0, binding = 6) uniform sampler2D uGemTexture;
layout(set = 0, binding = 7) uniform sampler2D uMaskTex0;
layout(set = 0, binding = 8) uniform sampler2D uMaskTex1;
layout(set = 0, binding = 9) uniform sampler2D uMaskTex2;
layout(set = 0, binding = 10) uniform sampler2D uMaskTex3;

layout(location = 0) in vec3 vColor;
layout(location = 1) in vec3 vInstanceColor;
layout(location = 2) in vec3 vInstanceBgColor;
layout(location = 3) in float vOpacity;
layout(location = 4) in float vTexSeed;
layout(location = 5) in vec2 vWorldPosition;
layout(location = 6) in vec2 vUv;
layout(location = 7) in vec2 vIconLocalPos;
layout(location = 8) in float vFloorIconType;
layout(location = 9) in float vFloorIconAngle;
layout(location = 10) in float vIconScale;
layout(location = 0) out vec4 fragColor;

bool hitMaskTile(sampler2D tex, mat4 invMat, vec2 tileRep) {
    vec2 lp = (invMat * vec4(vWorldPosition, 0.0, 1.0)).xy + 0.5;
    if (lp.x < 0.0 || lp.x > 1.0 || lp.y < 0.0 || lp.y > 1.0) return false;
    return texture(tex, fract(lp * tileRep)).a > 0.2;
}
vec3 safePow(vec3 c, float exponent) {
    return mix(vec3(0.0), pow(max(c, vec3(0.00001)), vec3(exponent)), greaterThan(c, vec3(0.0)));
}
vec3 srgbToLinear(vec3 c) {
    return safePow(c, 2.2);
}
vec3 linearToSrgb(vec3 c) {
    return safePow(c, 1.0 / 2.2);
}
void main() {
    float uTexScale = uTileMisc0.x;
    float uTextureEnabled = uTileMisc0.y;
    float uIconAtlasCols = uTileMisc0.z;
    float uIconAtlasRows = uTileMisc0.w;
    float uIconSize = uTileMisc1.x;
    float uIconOutlineEnabled = uTileMisc1.y;
    float uEdgeGradient = uTileMisc1.z;
    float uEdgeTune = uTileMisc1.w;
    float uEdgeBaseBorder = uTileMisc2.x;
    float uPerlinEnabled = uTileMisc2.y;
    float uPerlinScale = uTileMisc2.z;
    float uPerlinStrength = uTileMisc2.w;
    float uGemEnabled = uTileMisc3.x;
    float uMaskMode = uTileMisc3.y;
    float uMaskCount = uTileMisc3.z;

    if (vOpacity < 0.005) discard;
    if (uMaskMode > 0.5 && uMaskCount > 0.5) {
        bool masked = false;
        if (uMaskCount > 0.5) masked = masked || hitMaskTile(uMaskTex0, uMaskInv0, uMaskTile01.xy);
        if (uMaskCount > 1.5) masked = masked || hitMaskTile(uMaskTex1, uMaskInv1, uMaskTile01.zw);
        if (uMaskCount > 2.5) masked = masked || hitMaskTile(uMaskTex2, uMaskInv2, uMaskTile23.xy);
        if (uMaskCount > 3.5) masked = masked || hitMaskTile(uMaskTex3, uMaskInv3, uMaskTile23.zw);
        if (uMaskMode < 1.5 && !masked) discard;
        if (uMaskMode > 1.5 && masked) discard;
    }
    vec3 instColor = srgbToLinear(vInstanceColor);
    vec3 instBgColor = srgbToLinear(vInstanceBgColor);
    vec3 color;
    float outAlpha = vOpacity;
    if (uGemEnabled > 0.5) {
        vec4 gemTex = texture(uGemTexture, clamp(vUv, 0.0, 1.0));
        if (gemTex.a < 0.02) discard;
        color = instColor * srgbToLinear(gemTex.rgb);
        outAlpha *= gemTex.a;
    } else if (uEdgeGradient > 0.5) {
        vec3 base = mix(instColor, instBgColor, uEdgeBaseBorder);
        vec3 edge = srgbToLinear(texture(uTrackEdge, vec2(0.5, clamp(vUv.y, 0.0, 1.0))).rgb);
        vec3 border = edge * uEdgeTune;
        if (uPerlinEnabled > 0.5) {
            vec2 pUv = vec2(fract(vTexSeed * 0.37), fract(vTexSeed * 0.73)) + vIconLocalPos * uPerlinScale;
            float perlin = srgbToLinear(texture(uPerlinTexture, pUv).rgb).r * uPerlinStrength;
            border = border + vec3(perlin * perlin * perlin);
        }
        color = base * min(border, vec3(1.0));
    } else {
        color = mix(instBgColor, instColor, vColor.r);
    }
    if (uGemEnabled < 0.5 && vTexSeed > 0.5 && uTextureEnabled > 0.5) {
        vec2 uv = vIconLocalPos * uTexScale;
        float angle = vTexSeed * 6.2831853;
        float c = cos(angle);
        float s = sin(angle);
        uv = vec2(uv.x * c - uv.y * s, uv.x * s + uv.y * c);
        uv += vec2(fract(vTexSeed * 0.37), fract(vTexSeed * 0.13));
        vec4 texColor = texture(uTileTexture, uv);
        if (texColor.a < 0.05) discard;
        color *= srgbToLinear(texColor.rgb);
    }
    float rawIcon = floor(vFloorIconType + 0.5);
    bool drawOutline = rawIcon >= 100.0;
    float iconId = drawOutline ? (rawIcon - 100.0) : rawIcon;
    if (iconId > 0.5 && uIconSize > 0.0) {
        float iconAngle = -vFloorIconAngle;
        float c = cos(iconAngle);
        float s = sin(iconAngle);
        vec2 rotatedPos = vec2(
            vIconLocalPos.x * c - vIconLocalPos.y * s,
            vIconLocalPos.x * s + vIconLocalPos.y * c
        );
        if (vIconScale < 0.0) rotatedPos.x = -rotatedPos.x;
        vec2 localUv = rotatedPos / (uIconSize * max(abs(vIconScale), 0.0001)) + 0.5;
        if (localUv.x >= 0.0 && localUv.x <= 1.0 && localUv.y >= 0.0 && localUv.y <= 1.0) {
            float cols = max(uIconAtlasCols, 1.0);
            float rows = max(uIconAtlasRows, 1.0);
            float idx = iconId - 1.0;
            float col = mod(idx, cols);
            float row = floor(idx / cols);
            vec2 cellUv = clamp(localUv, 0.004, 0.996);
            vec2 atlasUv = vec2((col + cellUv.x) / cols, ((rows - 1.0 - row) + cellUv.y) / rows);
            if (drawOutline && uIconOutlineEnabled > 0.5) {
                vec4 outlineTex = texture(uIconOutlineAtlas, atlasUv);
                if (outlineTex.a > 0.005) {
                    color = mix(color, srgbToLinear(outlineTex.rgb), outlineTex.a);
                }
            }
            vec4 iconColor = texture(uIconAtlas, atlasUv);
            if (iconColor.a > 0.005) {
                color = mix(color, srgbToLinear(iconColor.rgb), iconColor.a);
            }
        }
    }
    fragColor = vec4(linearToSrgb(color), outAlpha);
}
"""

    private const val SPRITE_VS = """#version 450
layout(set = 0, binding = 0, std140) uniform Params {
    mat4 uViewProj;
    mat4 uMaskInv0;
    mat4 uMaskInv1;
    mat4 uMaskInv2;
    mat4 uMaskInv3;
    vec4 uMaskTile01;
    vec4 uMaskTile23;
    vec4 uTint;
    vec4 uSpriteMisc;
};
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
layout(location = 2) in vec4 iModel0;
layout(location = 3) in vec4 iModel1;
layout(location = 4) in vec4 iModel2;
layout(location = 5) in vec4 iModel3;
layout(location = 6) in vec4 iColor;

layout(location = 0) out vec2 vUv;
layout(location = 1) out vec4 vColor;
layout(location = 2) out vec2 vWorldPos;

void main() {
    mat4 model = mat4(iModel0, iModel1, iModel2, iModel3);
    vec4 wp = model * vec4(aPos, 1.0);
    vUv = aUv;
    vColor = iColor;
    vWorldPos = wp.xy;
    vec4 clip = uViewProj * wp;
    clip.y = -clip.y;
    clip.z = clip.z * 0.5 + 0.5 * clip.w;
    gl_Position = clip;
}
"""

    private const val SPRITE_FS = """#version 450
layout(set = 0, binding = 0, std140) uniform Params {
    mat4 uViewProj;
    mat4 uMaskInv0;
    mat4 uMaskInv1;
    mat4 uMaskInv2;
    mat4 uMaskInv3;
    vec4 uMaskTile01;
    vec4 uMaskTile23;
    vec4 uTint;
    vec4 uSpriteMisc; // x=uUseTexture, y=uFrame, z=uMaskMode, w=uMaskCount
};
layout(set = 0, binding = 1) uniform sampler2D uPlanetTexture;
layout(set = 0, binding = 3) uniform sampler2D uMaskTex0;
layout(set = 0, binding = 4) uniform sampler2D uMaskTex1;
layout(set = 0, binding = 5) uniform sampler2D uMaskTex2;
layout(set = 0, binding = 6) uniform sampler2D uMaskTex3;

layout(location = 0) in vec2 vUv;
layout(location = 1) in vec4 vColor;
layout(location = 2) in vec2 vWorldPos;
layout(location = 0) out vec4 fragColor;

bool hitMaskSprite(sampler2D tex, mat4 invMat, vec2 tileRep) {
    vec2 lp = (invMat * vec4(vWorldPos, 0.0, 1.0)).xy + 0.5;
    if (lp.x < 0.0 || lp.x > 1.0 || lp.y < 0.0 || lp.y > 1.0) return false;
    return texture(tex, fract(lp * tileRep)).a > 0.2;
}
void main() {
    float uUseTexture = uSpriteMisc.x;
    float uFrame = uSpriteMisc.y;
    float uMaskMode = uSpriteMisc.z;
    float uMaskCount = uSpriteMisc.w;
    if (uMaskMode > 0.5 && uMaskCount > 0.5) {
        bool masked = false;
        if (uMaskCount > 0.5) masked = masked || hitMaskSprite(uMaskTex0, uMaskInv0, uMaskTile01.xy);
        if (uMaskCount > 1.5) masked = masked || hitMaskSprite(uMaskTex1, uMaskInv1, uMaskTile01.zw);
        if (uMaskCount > 2.5) masked = masked || hitMaskSprite(uMaskTex2, uMaskInv2, uMaskTile23.xy);
        if (uMaskCount > 3.5) masked = masked || hitMaskSprite(uMaskTex3, uMaskInv3, uMaskTile23.zw);
        if (uMaskMode < 1.5 && !masked) discard;
        if (uMaskMode > 1.5 && masked) discard;
    }
    if (uUseTexture > 0.5) {
        vec2 uv = vec2(vUv.x / 11.0 + uFrame / 11.0, vUv.y);
        vec4 tex = texture(uPlanetTexture, uv);
        if (tex.a < 0.01) discard;
        fragColor = vec4(tex.rgb * uTint.rgb * vColor.rgb, tex.a * vColor.a);
        return;
    }
    vec2 centered = vUv * 2.0 - 1.0;
    float d = length(centered);
    float body = 1.0 - smoothstep(0.86, 1.0, d);
    float glow = exp(-d * d * 3.0) * 0.35;
    float alpha = clamp(body + glow * (1.0 - body), 0.0, 1.0);
    if (alpha <= 0.004) discard;
    vec3 color = vColor.rgb * (0.85 + 0.15 * body);
    fragColor = vec4(color, alpha * vColor.a);
}
"""

    private const val TRAIL_VS = """#version 450
layout(set = 0, binding = 0, std140) uniform Params {
    mat4 uViewProj;
};
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec4 aColor;
layout(location = 2) in vec2 aUv;
layout(location = 0) out vec4 vColor;
layout(location = 1) out vec2 vUv;
void main() {
    vColor = aColor;
    vUv = aUv;
    vec4 clip = uViewProj * vec4(aPos, 1.0);
    clip.y = -clip.y;
    clip.z = clip.z * 0.5 + 0.5 * clip.w;
    gl_Position = clip;
}
"""

    private const val TRAIL_FS = """#version 450
layout(location = 0) in vec4 vColor;
layout(location = 1) in vec2 vUv;
layout(location = 0) out vec4 fragColor;
void main() {
    vec2 centered = vUv * 2.0 - 1.0;
    float dist = length(centered);
    float gaussian = exp(-dist * dist * 2.05);
    float feather = 1.0 - smoothstep(0.68, 1.16, dist);
    float cloudNoise = 0.88 + 0.07 * sin(vUv.x * 17.0 + vUv.y * 31.0)
                          + 0.05 * sin(vUv.x * 43.0 - vUv.y * 19.0);
    float softAlpha = gaussian * feather * cloudNoise;
    float alpha = vColor.a * softAlpha;
    if (alpha <= 0.0005) discard;
    fragColor = vec4(vColor.rgb * alpha, alpha);
}
"""

    private const val FLASH_VS = """#version 450
layout(location = 0) in vec3 aPos;
void main() {
    gl_Position = vec4(aPos.x, -aPos.y, aPos.z * 0.5 + 0.5, 1.0);
}
"""

    private const val FLASH_FS = """#version 450
layout(set = 0, binding = 0, std140) uniform Params {
    vec4 uColor;
};
layout(location = 0) out vec4 fragColor;
void main() {
    fragColor = uColor;
}
"""

    private const val HOLD_VS = """#version 450
layout(set = 0, binding = 0, std140) uniform Params {
    mat4 uViewProj;
    vec4 uOffsetAndMisc; // xy=uOffset, z=uCompletion, w=uOpacity
    vec4 uColor;
};
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
layout(location = 0) out vec2 vUv;
void main() {
    vUv = aUv;
    vec4 clip = uViewProj * vec4(aPos.xy + uOffsetAndMisc.xy, aPos.z, 1.0);
    clip.y = -clip.y;
    clip.z = clip.z * 0.5 + 0.5 * clip.w;
    gl_Position = clip;
}
"""

    private const val HOLD_FS = """#version 450
layout(set = 0, binding = 0, std140) uniform Params {
    mat4 uViewProj;
    vec4 uOffsetAndMisc; // xy=uOffset, z=uCompletion, w=uOpacity
    vec4 uColor;
};
layout(set = 0, binding = 1) uniform sampler2D uMap;
layout(location = 0) in vec2 vUv;
layout(location = 0) out vec4 fragColor;
void main() {
    float uCompletion = uOffsetAndMisc.z;
    float uOpacity = uOffsetAndMisc.w;
    vec4 tex = texture(uMap, vUv);
    float filled = vUv.y <= uCompletion ? 1.0 : 0.0;
    vec3 base = tex.rgb;
    vec3 col = base * mix(0.55, 1.15, filled);
    col = mix(col, col * uColor.rgb, 0.35 * filled);
    float core = smoothstep(0.4, 0.0, abs(vUv.x - 0.5));
    col = mix(col, vec3(1.0), core * mix(0.25, 0.5, filled));
    float a = tex.a * uOpacity;
    if (a <= 0.003) discard;
    fragColor = vec4(col, a);
}
"""

    private const val DECO_VS = """#version 450
layout(set = 0, binding = 0, std140) uniform Params {
    mat4 uViewProj;
    mat4 uModel;
    mat4 uMaskInv0;
    mat4 uMaskInv1;
    mat4 uMaskInv2;
    mat4 uMaskInv3;
    vec4 uMaskTile01;
    vec4 uMaskTile23;
    vec4 uColor;
    vec4 uTileAndVp;
    vec4 uDecoMisc;
};
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
layout(location = 0) out vec2 vUv;
layout(location = 1) out vec2 vWorldPos;
void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vUv = aUv;
    vWorldPos = wp.xy;
    vec4 clip = uViewProj * wp;
    clip.y = -clip.y;
    clip.z = clip.z * 0.5 + 0.5 * clip.w;
    gl_Position = clip;
}
"""

    private const val DECO_FS = """#version 450
layout(set = 0, binding = 0, std140) uniform Params {
    mat4 uViewProj;
    mat4 uModel;
    mat4 uMaskInv0;
    mat4 uMaskInv1;
    mat4 uMaskInv2;
    mat4 uMaskInv3;
    vec4 uMaskTile01;
    vec4 uMaskTile23;
    vec4 uColor;
    vec4 uTileAndVp; // xy=uTileRepeat, zw=uViewportSize
    vec4 uDecoMisc;  // x=uBlendMode, y=uMaskMode, z=uMaskCount, w=pad
};
layout(set = 0, binding = 1) uniform sampler2D uMap;
layout(set = 0, binding = 2) uniform sampler2D uBgTex;
layout(set = 0, binding = 3) uniform sampler2D uMaskTex0;
layout(set = 0, binding = 4) uniform sampler2D uMaskTex1;
layout(set = 0, binding = 5) uniform sampler2D uMaskTex2;
layout(set = 0, binding = 6) uniform sampler2D uMaskTex3;

layout(location = 0) in vec2 vUv;
layout(location = 1) in vec2 vWorldPos;
layout(location = 0) out vec4 fragColor;

bool hitMask(sampler2D tex, mat4 invMat, vec2 tileRep) {
    vec2 lp = (invMat * vec4(vWorldPos, 0.0, 1.0)).xy + 0.5;
    if (lp.x < 0.0 || lp.x > 1.0 || lp.y < 0.0 || lp.y > 1.0) return false;
    return texture(tex, fract(lp * tileRep)).a > 0.2;
}

void main() {
    vec2 uTileRepeat = uTileAndVp.xy;
    vec2 uViewportSize = uTileAndVp.zw;
    float uBlendMode = uDecoMisc.x;
    float uMaskMode = uDecoMisc.y;
    float uMaskCount = uDecoMisc.z;

    vec2 scaledUv = vUv * max(uTileRepeat, vec2(0.001));
    vec2 uv = vec2(
        uTileRepeat.x <= 1.0001 ? clamp(scaledUv.x, 0.0, 1.0) : fract(scaledUv.x),
        uTileRepeat.y <= 1.0001 ? clamp(scaledUv.y, 0.0, 1.0) : fract(scaledUv.y)
    );
    vec4 tex = texture(uMap, uv) * uColor;
    if (uMaskMode > 0.5 && uMaskCount > 0.5) {
        bool masked = false;
        if (uMaskCount > 0.5) masked = masked || hitMask(uMaskTex0, uMaskInv0, uMaskTile01.xy);
        if (uMaskCount > 1.5) masked = masked || hitMask(uMaskTex1, uMaskInv1, uMaskTile01.zw);
        if (uMaskCount > 2.5) masked = masked || hitMask(uMaskTex2, uMaskInv2, uMaskTile23.xy);
        if (uMaskCount > 3.5) masked = masked || hitMask(uMaskTex3, uMaskInv3, uMaskTile23.zw);
        if (uMaskMode < 1.5 && !masked) discard;
        if (uMaskMode > 1.5 && masked) discard;
    }
    if (tex.a <= 0.002) discard;

    int bm = int(uBlendMode + 0.5);
    if (bm == 1 || bm == 2) {
        fragColor = vec4(tex.rgb * tex.a, 0.0);
    } else if (bm == 6) {
        fragColor = vec4(mix(vec3(1.0), tex.rgb, tex.a), 1.0);
    } else if (bm == 3 || bm == 4 || bm == 5) {
        vec2 suv = clamp(gl_FragCoord.xy / max(uViewportSize, vec2(1.0)), 0.0, 1.0);
        vec3 dst = texture(uBgTex, suv).rgb;
        vec3 b = tex.rgb;
        vec3 res;
        if (bm == 3) {
            res = vec3(
                dst.r > 0.5 ? 1.0 - 2.0 * (1.0 - dst.r) * (1.0 - b.r) : 2.0 * dst.r * b.r,
                dst.g > 0.5 ? 1.0 - 2.0 * (1.0 - dst.g) * (1.0 - b.g) : 2.0 * dst.g * b.g,
                dst.b > 0.5 ? 1.0 - 2.0 * (1.0 - dst.b) * (1.0 - b.b) : 2.0 * dst.b * b.b
            );
        } else if (bm == 4) {
            res = (1.0 - dst) * dst * b + dst * (1.0 - (1.0 - dst) * (1.0 - b));
        } else {
            res = abs(dst - b);
        }
        fragColor = vec4(mix(dst, res, tex.a), 1.0);
    } else {
        fragColor = vec4(tex.rgb * tex.a, tex.a);
    }
}
"""

    internal const val FULLSCREEN_VS = """#version 450
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
layout(location = 0) out vec2 vUv;
void main() {
    vUv = aUv;
    gl_Position = vec4(aPos.x, -aPos.y, 0.0, 1.0);
}
"""

    private const val SCREEN_EFFECT_FS = """#version 450
layout(set = 0, binding = 0, std140) uniform Params {
    vec4 uParam0;
    vec4 uParam1;
    vec4 uScreenMisc0; // xy=uSourceTexel, zw=uTile
    vec4 uScreenMisc1; // xy=uScroll, z=uParam2, w=uPass
};
layout(set = 0, binding = 1) uniform sampler2D uSourceTex;
layout(set = 0, binding = 2) uniform sampler2D uBloomTex;
layout(location = 0) in vec2 vUv;
layout(location = 0) out vec4 fragColor;

vec4 _vkTex(sampler2D s, vec2 uv) {
    return texture(s, vec2(uv.x, 1.0 - uv.y));
}

vec4 blur5(vec2 uv) {
    vec2 uSourceTexel = uScreenMisc0.xy;
    vec2 a = uSourceTexel * uParam0.xy;
    vec2 b = uSourceTexel * uParam0.zw;
    vec4 center = _vkTex(uSourceTex, clamp(uv, 0.0, 1.0));
    vec4 sum = _vkTex(uSourceTex, clamp(uv + a, 0.0, 1.0))
             + _vkTex(uSourceTex, clamp(uv - a, 0.0, 1.0))
             + _vkTex(uSourceTex, clamp(uv + b, 0.0, 1.0))
             + _vkTex(uSourceTex, clamp(uv - b, 0.0, 1.0));
    return 0.182 * center + 0.2045 * sum;
}

void main() {
    vec2 uTile = uScreenMisc0.zw;
    vec2 uScroll = uScreenMisc1.xy;
    float uParam2 = uScreenMisc1.z;
    int pass = int(uScreenMisc1.w + 0.5);
    if (pass == 0) {
        fragColor = _vkTex(uSourceTex, fract(vUv * max(uTile, vec2(0.001))));
    } else if (pass == 1) {
        fragColor = _vkTex(uSourceTex, fract(vUv + uScroll));
    } else if (pass == 2) {
        vec4 col = clamp(_vkTex(uSourceTex, clamp(vUv, 0.0, 1.0)), 0.0, 1.0);
        float lum = dot(col.rgb, vec3(0.3, 0.59, 0.11));
        fragColor = lum < uParam2 ? vec4(0.0) : col;
    } else if (pass == 3) {
        fragColor = blur5(vUv);
    } else if (pass == 4) {
        vec4 center = _vkTex(uSourceTex, clamp(vUv, 0.0, 1.0));
        vec4 blurred = blur5(vUv);
        fragColor = mix(center, blurred, uParam2);
    } else if (pass == 5) {
        vec4 col = clamp(_vkTex(uSourceTex, clamp(vUv, 0.0, 1.0)), 0.0, 1.0);
        vec4 bloom = _vkTex(uBloomTex, clamp(vUv, 0.0, 1.0)) * uParam1 * uParam0.x;
        fragColor = col + bloom;
    } else {
        fragColor = _vkTex(uSourceTex, clamp(vUv, 0.0, 1.0));
    }
}
"""

    private const val HUD_VS = """#version 450
layout(set = 0, binding = 0, std140) uniform Params {
    vec4 uHudMisc; // xy=uScreenSize
};
layout(location = 0) in vec2 aPos;
layout(location = 1) in vec2 aUv;
layout(location = 2) in vec4 aColor;
layout(location = 0) out vec2 vUv;
layout(location = 1) out vec4 vColor;
void main() {
    vec2 ndc = (aPos / max(uHudMisc.xy, vec2(1.0))) * 2.0 - 1.0;
    vUv = aUv;
    vColor = aColor;
    gl_Position = vec4(ndc.x, ndc.y, 0.0, 1.0);
}
"""

    private const val HUD_FS = """#version 450
layout(set = 0, binding = 1) uniform sampler2D uFontTex;
layout(location = 0) in vec2 vUv;
layout(location = 1) in vec4 vColor;
layout(location = 0) out vec4 fragColor;
void main() {
    float alpha = texture(uFontTex, vUv).a;
    if (alpha < 0.01) discard;
    fragColor = vec4(vColor.rgb, vColor.a * alpha);
}
"""
}

/**
 * Vulkan GLSL 450 post-processing filter shaders reusing every body from [GlFilterShaders].
 */
object VulkanFilterShaders {
    fun fragmentSource(key: String): String {
        val body = GlFilterShaders.fragmentBody(key)
        return """#version 450
layout(set = 0, binding = 0, std140) uniform Params {
    vec4 uParam0;
    vec4 uParam1;
    vec4 uColor0;
    vec4 uFilterMisc; // xy=uScreenResolution, z=uTimeX, w=uIntensity
};
layout(set = 0, binding = 1) uniform sampler2D uSourceTex;
layout(set = 0, binding = 2) uniform sampler2D uExtraTex;
layout(location = 0) in vec2 vUv;
layout(location = 0) out vec4 fragColor;

vec4 _vkTex(sampler2D s, vec2 uv) {
    return texture(s, vec2(uv.x, 1.0 - uv.y));
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

#define texture(s, p) _vkTex(s, p)

void main() {
    vec2 uScreenResolution = uFilterMisc.xy;
    float uTimeX = uFilterMisc.z;
    float uIntensity = uFilterMisc.w;
    vec4 c = texture(uSourceTex, clamp(vUv, 0.0, 1.0));
$body
}
"""
    }
}
