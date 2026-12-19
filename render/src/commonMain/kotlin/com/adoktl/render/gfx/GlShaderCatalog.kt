package com.adoktl.render.gfx

/**
 * Target GLSL dialect used to prefix shared vertex/fragment shaders.
 */
enum class GlShaderProfile {
    /** Desktop OpenGL 3.3 Core (`#version 330 core`). */
    GL_330_CORE,

    /** Mobile OpenGL ES 3.00 (`#version 300 es` with explicit `highp` precision). */
    GLES_300;

    fun vertexHeader(): String = when (this) {
        GL_330_CORE -> "#version 330 core"
        GLES_300 -> "#version 300 es\nprecision highp float;"
    }

    fun fragmentHeader(): String = when (this) {
        GL_330_CORE -> "#version 330 core"
        GLES_300 -> "#version 300 es\nprecision highp float;\nprecision highp sampler2D;"
    }
}

/**
 * Shared OpenGL 3.3 / OpenGL ES 3.00 shader catalog for all [GfxPipelineKey]s.
 */
object GlShaders {

    fun shaderSources(
        key: GfxPipelineKey,
        profile: GlShaderProfile = GlShaderProfile.GL_330_CORE
    ): Pair<String, String> = when (key) {
        GfxPipelineKey.TILE ->
            "${profile.vertexHeader()}\n$TILE_VERT_BODY" to
                "${profile.fragmentHeader()}\n$TILE_FRAG_BODY"

        GfxPipelineKey.SPRITE, GfxPipelineKey.TEXT ->
            "${profile.vertexHeader()}\n$SPRITE_VERT_BODY" to
                "${profile.fragmentHeader()}\n$SPRITE_FRAG_BODY"

        GfxPipelineKey.TRAIL ->
            "${profile.vertexHeader()}\n$TRAIL_VERT_BODY" to
                "${profile.fragmentHeader()}\n$TRAIL_FRAG_BODY"

        GfxPipelineKey.FLASH ->
            "${profile.vertexHeader()}\n$FLASH_VERT_BODY" to
                "${profile.fragmentHeader()}\n$FLASH_FRAG_BODY"

        GfxPipelineKey.HOLD ->
            "${profile.vertexHeader()}\n$HOLD_VERT_BODY" to
                "${profile.fragmentHeader()}\n$HOLD_FRAG_BODY"

        GfxPipelineKey.DECO ->
            "${profile.vertexHeader()}\n$DECO_VERT_BODY" to
                "${profile.fragmentHeader()}\n$DECO_FRAG_BODY"

        GfxPipelineKey.SCREEN_EFFECT ->
            "${profile.vertexHeader()}\n$FULLSCREEN_VERT_BODY" to
                "${profile.fragmentHeader()}\n$SCREEN_EFFECT_FRAG_BODY"

        GfxPipelineKey.FILTER ->
            filterVertexSource(profile) to
                GlFilterShaders.fragmentSource("Passthrough", profile)

        GfxPipelineKey.HUD ->
            "${profile.vertexHeader()}\n$HUD_VERT_BODY" to
                "${profile.fragmentHeader()}\n$HUD_FRAG_BODY"
    }

    fun filterVertexSource(profile: GlShaderProfile = GlShaderProfile.GL_330_CORE): String =
        "${profile.vertexHeader()}\n$FULLSCREEN_VERT_BODY"

    private const val TILE_VERT_BODY = """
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
uniform mat4 uViewProj;
out vec3 vColor;
out vec3 vInstanceColor;
out vec3 vInstanceBgColor;
out float vOpacity;
out float vTexSeed;
out vec2 vWorldPosition;
out vec2 vUv;
out vec2 vIconLocalPos;
out float vFloorIconType;
out float vFloorIconAngle;
out float vIconScale;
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
    gl_Position = uViewProj * world;
}
"""

    private const val TILE_FRAG_BODY = """
in vec3 vColor;
in vec3 vInstanceColor;
in vec3 vInstanceBgColor;
in float vOpacity;
in float vTexSeed;
in vec2 vWorldPosition;
in vec2 vUv;
in vec2 vIconLocalPos;
in float vFloorIconType;
in float vFloorIconAngle;
in float vIconScale;
uniform sampler2D uTileTexture;
uniform float uTexScale;
uniform float uTextureEnabled;
uniform sampler2D uIconAtlas;
uniform float uIconAtlasCols;
uniform float uIconAtlasRows;
uniform float uIconSize;
uniform sampler2D uIconOutlineAtlas;
uniform float uIconOutlineEnabled;
uniform sampler2D uTrackEdge;
uniform float uEdgeGradient;
uniform float uEdgeTune;
uniform float uEdgeBaseBorder;
uniform sampler2D uPerlinTexture;
uniform float uPerlinEnabled;
uniform float uPerlinScale;
uniform float uPerlinStrength;
uniform sampler2D uGemTexture;
uniform float uGemEnabled;
uniform float uMaskMode;
uniform float uMaskCount;
uniform sampler2D uMaskTex0;
uniform sampler2D uMaskTex1;
uniform sampler2D uMaskTex2;
uniform sampler2D uMaskTex3;
uniform mat4 uMaskInv0;
uniform mat4 uMaskInv1;
uniform mat4 uMaskInv2;
uniform mat4 uMaskInv3;
uniform vec2 uMaskTile0;
uniform vec2 uMaskTile1;
uniform vec2 uMaskTile2;
uniform vec2 uMaskTile3;
out vec4 fragColor;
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
    if (vOpacity < 0.005) discard;
    if (uMaskMode > 0.5 && uMaskCount > 0.5) {
        bool masked = false;
        if (uMaskCount > 0.5) masked = masked || hitMaskTile(uMaskTex0, uMaskInv0, uMaskTile0);
        if (uMaskCount > 1.5) masked = masked || hitMaskTile(uMaskTex1, uMaskInv1, uMaskTile1);
        if (uMaskCount > 2.5) masked = masked || hitMaskTile(uMaskTex2, uMaskInv2, uMaskTile2);
        if (uMaskCount > 3.5) masked = masked || hitMaskTile(uMaskTex3, uMaskInv3, uMaskTile3);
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

    private const val SPRITE_VERT_BODY = """
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
layout(location = 2) in vec4 iModel0;
layout(location = 3) in vec4 iModel1;
layout(location = 4) in vec4 iModel2;
layout(location = 5) in vec4 iModel3;
layout(location = 6) in vec4 iColor;
uniform mat4 uViewProj;
out vec2 vUv;
out vec4 vColor;
out vec2 vWorldPos;
void main() {
    mat4 model = mat4(iModel0, iModel1, iModel2, iModel3);
    vec4 wp = model * vec4(aPos, 1.0);
    vUv = aUv;
    vColor = iColor;
    vWorldPos = wp.xy;
    gl_Position = uViewProj * wp;
}
"""

    private const val SPRITE_FRAG_BODY = """
in vec2 vUv;
in vec4 vColor;
in vec2 vWorldPos;
uniform sampler2D uPlanetTexture;
uniform float uUseTexture;
uniform float uFrame;
uniform vec4 uTint;
uniform float uMaskMode;
uniform float uMaskCount;
uniform sampler2D uMaskTex0;
uniform sampler2D uMaskTex1;
uniform sampler2D uMaskTex2;
uniform sampler2D uMaskTex3;
uniform mat4 uMaskInv0;
uniform mat4 uMaskInv1;
uniform mat4 uMaskInv2;
uniform mat4 uMaskInv3;
uniform vec2 uMaskTile0;
uniform vec2 uMaskTile1;
uniform vec2 uMaskTile2;
uniform vec2 uMaskTile3;
out vec4 fragColor;
bool hitMaskSprite(sampler2D tex, mat4 invMat, vec2 tileRep) {
    vec2 lp = (invMat * vec4(vWorldPos, 0.0, 1.0)).xy + 0.5;
    if (lp.x < 0.0 || lp.x > 1.0 || lp.y < 0.0 || lp.y > 1.0) return false;
    return texture(tex, fract(lp * tileRep)).a > 0.2;
}
void main() {
    if (uMaskMode > 0.5 && uMaskCount > 0.5) {
        bool masked = false;
        if (uMaskCount > 0.5) masked = masked || hitMaskSprite(uMaskTex0, uMaskInv0, uMaskTile0);
        if (uMaskCount > 1.5) masked = masked || hitMaskSprite(uMaskTex1, uMaskInv1, uMaskTile1);
        if (uMaskCount > 2.5) masked = masked || hitMaskSprite(uMaskTex2, uMaskInv2, uMaskTile2);
        if (uMaskCount > 3.5) masked = masked || hitMaskSprite(uMaskTex3, uMaskInv3, uMaskTile3);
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

    private const val TRAIL_VERT_BODY = """
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec4 aColor;
layout(location = 2) in vec2 aUv;
uniform mat4 uViewProj;
out vec4 vColor;
out vec2 vUv;
void main() {
    vColor = aColor;
    vUv = aUv;
    gl_Position = uViewProj * vec4(aPos, 1.0);
}
"""

    private const val TRAIL_FRAG_BODY = """
in vec4 vColor;
in vec2 vUv;
out vec4 fragColor;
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

    private const val FLASH_VERT_BODY = """
layout(location = 0) in vec3 aPos;
void main() {
    gl_Position = vec4(aPos, 1.0);
}
"""

    private const val FLASH_FRAG_BODY = """
uniform vec4 uColor;
out vec4 fragColor;
void main() {
    fragColor = uColor;
}
"""

    private const val HOLD_VERT_BODY = """
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
uniform mat4 uViewProj;
uniform vec2 uOffset;
out vec2 vUv;
void main() {
    vUv = aUv;
    gl_Position = uViewProj * vec4(aPos.xy + uOffset, aPos.z, 1.0);
}
"""

    private const val HOLD_FRAG_BODY = """
uniform sampler2D uMap;
uniform float uCompletion;
uniform vec3 uColor;
uniform float uOpacity;
in vec2 vUv;
out vec4 fragColor;
void main() {
    vec4 tex = texture(uMap, vUv);
    float filled = vUv.y <= uCompletion ? 1.0 : 0.0;
    vec3 base = tex.rgb;
    vec3 col = base * mix(0.55, 1.15, filled);
    col = mix(col, col * uColor, 0.35 * filled);
    float core = smoothstep(0.4, 0.0, abs(vUv.x - 0.5));
    col = mix(col, vec3(1.0), core * mix(0.25, 0.5, filled));
    float a = tex.a * uOpacity;
    if (a <= 0.003) discard;
    fragColor = vec4(col, a);
}
"""

    private const val DECO_VERT_BODY = """
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
uniform mat4 uViewProj;
uniform mat4 uModel;
out vec2 vUv;
out vec2 vWorldPos;
void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vUv = aUv;
    vWorldPos = wp.xy;
    gl_Position = uViewProj * wp;
}
"""

    private const val DECO_FRAG_BODY = """
in vec2 vUv;
in vec2 vWorldPos;
uniform sampler2D uMap;
uniform sampler2D uBgTex;
uniform vec4 uColor;
uniform vec2 uTileRepeat;
uniform float uBlendMode;
uniform vec2 uViewportSize;
uniform float uMaskMode;
uniform float uMaskCount;
uniform sampler2D uMaskTex0;
uniform sampler2D uMaskTex1;
uniform sampler2D uMaskTex2;
uniform sampler2D uMaskTex3;
uniform mat4 uMaskInv0;
uniform mat4 uMaskInv1;
uniform mat4 uMaskInv2;
uniform mat4 uMaskInv3;
uniform vec2 uMaskTile0;
uniform vec2 uMaskTile1;
uniform vec2 uMaskTile2;
uniform vec2 uMaskTile3;
out vec4 fragColor;

bool hitMask(sampler2D tex, mat4 invMat, vec2 tileRep) {
    vec2 lp = (invMat * vec4(vWorldPos, 0.0, 1.0)).xy + 0.5;
    if (lp.x < 0.0 || lp.x > 1.0 || lp.y < 0.0 || lp.y > 1.0) return false;
    return texture(tex, fract(lp * tileRep)).a > 0.2;
}

void main() {
    vec2 scaledUv = vUv * max(uTileRepeat, vec2(0.001));
    vec2 uv = vec2(
        uTileRepeat.x <= 1.0001 ? clamp(scaledUv.x, 0.0, 1.0) : fract(scaledUv.x),
        uTileRepeat.y <= 1.0001 ? clamp(scaledUv.y, 0.0, 1.0) : fract(scaledUv.y)
    );
    vec4 tex = texture(uMap, uv) * uColor;
    if (uMaskMode > 0.5 && uMaskCount > 0.5) {
        bool masked = false;
        if (uMaskCount > 0.5) masked = masked || hitMask(uMaskTex0, uMaskInv0, uMaskTile0);
        if (uMaskCount > 1.5) masked = masked || hitMask(uMaskTex1, uMaskInv1, uMaskTile1);
        if (uMaskCount > 2.5) masked = masked || hitMask(uMaskTex2, uMaskInv2, uMaskTile2);
        if (uMaskCount > 3.5) masked = masked || hitMask(uMaskTex3, uMaskInv3, uMaskTile3);
        if (uMaskMode < 1.5 && !masked) discard;
        if (uMaskMode > 1.5 && masked) discard;
    }
    if (tex.a <= 0.002) discard;

    int bm = int(uBlendMode + 0.5);
    if (bm == 1) {
        fragColor = vec4(tex.rgb * tex.a, 0.0);
    } else if (bm == 2) {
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

    internal const val FULLSCREEN_VERT_BODY = """
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
out vec2 vUv;
void main() {
    vUv = aUv;
    gl_Position = vec4(aPos, 1.0);
}
"""

    private const val SCREEN_EFFECT_FRAG_BODY = """
in vec2 vUv;
uniform sampler2D uSourceTex;
uniform sampler2D uBloomTex;
uniform vec2 uSourceTexel;
uniform vec2 uTile;
uniform vec2 uScroll;
uniform vec4 uParam0;
uniform vec4 uParam1;
uniform float uParam2;
uniform float uPass;
out vec4 fragColor;

vec4 blur5(vec2 uv) {
    vec2 a = uSourceTexel * uParam0.xy;
    vec2 b = uSourceTexel * uParam0.zw;
    vec4 center = texture(uSourceTex, clamp(uv, 0.0, 1.0));
    vec4 sum = texture(uSourceTex, clamp(uv + a, 0.0, 1.0))
             + texture(uSourceTex, clamp(uv - a, 0.0, 1.0))
             + texture(uSourceTex, clamp(uv + b, 0.0, 1.0))
             + texture(uSourceTex, clamp(uv - b, 0.0, 1.0));
    return 0.182 * center + 0.2045 * sum;
}

void main() {
    int pass = int(uPass + 0.5);
    if (pass == 0) {
        fragColor = texture(uSourceTex, fract(vUv * max(uTile, vec2(0.001))));
    } else if (pass == 1) {
        fragColor = texture(uSourceTex, fract(vUv + uScroll));
    } else if (pass == 2) {
        vec4 col = clamp(texture(uSourceTex, clamp(vUv, 0.0, 1.0)), 0.0, 1.0);
        float lum = dot(col.rgb, vec3(0.3, 0.59, 0.11));
        fragColor = lum < uParam2 ? vec4(0.0) : col;
    } else if (pass == 3) {
        fragColor = blur5(vUv);
    } else if (pass == 4) {
        vec4 center = texture(uSourceTex, clamp(vUv, 0.0, 1.0));
        vec4 blurred = blur5(vUv);
        fragColor = mix(center, blurred, uParam2);
    } else if (pass == 5) {
        vec4 col = clamp(texture(uSourceTex, clamp(vUv, 0.0, 1.0)), 0.0, 1.0);
        vec4 bloom = texture(uBloomTex, clamp(vUv, 0.0, 1.0)) * uParam1 * uParam0.x;
        fragColor = col + bloom;
    } else {
        fragColor = texture(uSourceTex, clamp(vUv, 0.0, 1.0));
    }
}
"""

    private const val HUD_VERT_BODY = """
layout(location = 0) in vec2 aPos;
layout(location = 1) in vec2 aUv;
layout(location = 2) in vec4 aColor;
uniform vec2 uScreenSize;
out vec2 vUv;
out vec4 vColor;
void main() {
    vec2 ndc = (aPos / max(uScreenSize, vec2(1.0))) * 2.0 - 1.0;
    ndc.y = -ndc.y;
    vUv = aUv;
    vColor = aColor;
    gl_Position = vec4(ndc, 0.0, 1.0);
}
"""

    private const val HUD_FRAG_BODY = """
in vec2 vUv;
in vec4 vColor;
uniform sampler2D uFontTex;
out vec4 fragColor;
void main() {
    float alpha = texture(uFontTex, vUv).a;
    if (alpha < 0.01) discard;
    fragColor = vec4(vColor.rgb, vColor.a * alpha);
}
"""
}

/**
 * Shared GLSL 330 core & GLSL ES 3.00 post-processing shaders for ADOFAI `SetFilter` &
 * common `SetFilterAdvanced` effects.
 */
object GlFilterShaders {

    val ALL_FILTER_KEYS: List<String> = listOf(
        "Grayscale", "Sepia", "Invert", "Contrast", "BrightContrastSat", "ColorRGB", "AdjustColorRGB",
        "Posterize", "Aberration", "Pixelate", "Handheld", "Arcade", "LED", "EightiesTV", "FiftiesTV", "VHS",
        "Static", "Grain", "Compression", "Glitch", "Blur", "BlurFocus", "GaussianBlur",
        "RadialBlur", "Sharpen", "Fisheye", "Waves", "Rain", "Blizzard", "PixelSnow",
        "HexagonBlack", "Neon", "EdgeBlackLine", "NightVision", "Funk", "Drawing", "OilPaint",
        "SuperDot", "WaterDrop", "LightWater", "Tunnel", "MotionBlur", "Weird3D",
        "Vignetting", "ColorsHSV", "BlurArea", "Glow", "DistortionDream", "DistortionShockWave",
        "VcrDistortion", "TVOldMovie", "ThermaVision", "EdgeSigmoid", "AtmosphereFog",
        "ColorThreshold", "VisionTunnel", "Scanline", "Passthrough"
    )

    fun resolveKey(filterName: String): String {
        val raw = filterName.trim()
        val stripped = raw
            .removePrefix("CameraFilterPackLegacy_")
            .removePrefix("CameraFilterPack_")
        return when {
            stripped.equals("Grayscale", true) || stripped.equals("Color_GrayScale", true) -> "Grayscale"
            stripped.equals("Sepia", true) || stripped.equals("Color_Sepia", true) -> "Sepia"
            stripped.equals("Invert", true) || stripped.equals("Color_Invert", true) -> "Invert"
            stripped.equals("Contrast", true) || stripped.equals("Color_Contrast", true) -> "Contrast"
            stripped.equals("Color_BrightContrastSaturation", true) || stripped.equals("Colors_Brightness", true) -> "BrightContrastSat"
            stripped.equals("Color_RGB", true) -> "ColorRGB"
            stripped.equals("Color_Adjust_ColorRGB", true) || stripped.equals("Colors_Adjust_ColorRGB", true) -> "AdjustColorRGB"
            stripped.equals("Colors_HSV", true) || stripped.equals("Colors_HUE_Rotate", true) -> "ColorsHSV"
            stripped.equals("Colors_Threshold", true) || stripped.equals("Colors_DarkColor", true) ||
                stripped.equals("Colors_NewPosterize", true) || stripped.equals("Color_Switching", true) ||
                stripped.equals("Color_YUV", true) -> "ColorThreshold"
            stripped.equals("Posterize", true) || stripped.equals("TV_Posterize", true) -> "Posterize"
            stripped.equals("Aberration", true) || stripped.equals("Color_Chromatic_Aberration", true) -> "Aberration"
            stripped.equals("Pixelate", true) || stripped.equals("Pixel_Pixelisation", true) -> "Pixelate"
            stripped.equals("Handheld", true) || stripped.equals("FX_8bits_gb", true) || stripped.equals("FX_8bits", true) -> "Handheld"
            stripped.equals("Arcade", true) || stripped.equals("TV_ARCADE", true) -> "Arcade"
            stripped.equals("LED", true) || stripped.equals("TV_LED", true) -> "LED"
            stripped.equals("EightiesTV", true) || stripped.equals("TV_80", true) -> "EightiesTV"
            stripped.equals("FiftiesTV", true) || stripped.equals("TV_50", true) -> "FiftiesTV"
            stripped.equals("VHS", true) || stripped.equals("Real_VHS", true) || stripped.equals("TV_VHS", true) -> "VHS"
            stripped.equals("TV_Vignetting", true) || stripped.equals("Vignetting", true) -> "Vignetting"
            stripped.equals("TV_VcrDistortion", true) || stripped.equals("TV_VHS_Tracking", true) ||
                stripped.equals("TV_Distorted", true) || stripped.equals("TV_BrokenGlass", true) -> "VcrDistortion"
            stripped.equals("TV_Old", true) || stripped.equals("TV_Old_Movie", true) ||
                stripped.equals("TV_Old_Movie_2", true) || stripped.equals("TV_ARCADE_2", true) ||
                stripped.equals("TV_ARCADE_Fast", true) ||
                stripped.equals("TV_Chromatical", true) || stripped.equals("TV_Chromatical2", true) -> "TVOldMovie"
            stripped.equals("TV_Scanline", true) || stripped.equals("Scanline", true) -> "Scanline"
            stripped.equals("Static", true) || stripped.equals("Noise_TV", true) -> "Static"
            stripped.equals("Grain", true) || stripped.equals("Film_Grain", true) -> "Grain"
            stripped.equals("Compression", true) || stripped.equals("TV_CompressionFX", true) -> "Compression"
            stripped.equals("Glitch", true) || stripped.equals("FX_Glitch1", true) -> "Glitch"
            stripped.equals("Blur", true) || stripped.equals("Blur_Blurry", true) -> "Blur"
            stripped.equals("BlurFocus", true) || stripped.equals("Blur_Focus", true) -> "BlurFocus"
            stripped.equals("Blur_BlurArea", true) || stripped.equals("Blur_BlurArea2", true) -> "BlurArea"
            stripped.equals("GaussianBlur", true) || stripped.equals("Blur_GaussianBlur", true) -> "GaussianBlur"
            stripped.equals("Blur_Radial", true) || stripped.equals("Blur_Radial_Fast", true) -> "RadialBlur"
            stripped.equals("Glow_Glow", true) || stripped.equals("Glow_Glow_Color", true) ||
                stripped.equals("Blur_Bloom", true) -> "Glow"
            stripped.equals("Sharpen", true) || stripped.equals("Sharpen_Sharpen", true) -> "Sharpen"
            stripped.equals("Fisheye", true) || stripped.equals("Distortion_FishEye", true) -> "Fisheye"
            stripped.equals("Waves", true) || stripped.equals("Distortion_Wave_Horizontal", true) -> "Waves"
            stripped.equals("Distortion_Dream", true) || stripped.equals("Distortion_Dream2", true) ||
                stripped.equals("Distortion_HeatWave", true) || stripped.equals("FX_Drunk", true) ||
                stripped.equals("FX_Drunk2", true) -> "DistortionDream"
            stripped.equals("Distortion_ShockWave", true) || stripped.equals("Distortion_Twist", true) ||
                stripped.equals("Distortion_Lens", true) || stripped.equals("Distortion_Flush", true) ||
                stripped.equals("FX_EarthQuake", true) -> "DistortionShockWave"
            stripped.equals("Rain", true) || stripped.equals("Atmosphere_Rain", true) || stripped.equals("Atmosphere_Rain_Pro", true) -> "Rain"
            stripped.equals("Atmosphere_Fog", true) -> "AtmosphereFog"
            stripped.equals("Blizzard", true) -> "Blizzard"
            stripped.equals("PixelSnow", true) || stripped.equals("Atmosphere_Snow_8bits", true) -> "PixelSnow"
            stripped.equals("HexagonBlack", true) || stripped.equals("FX_Hexagon_Black", true) -> "HexagonBlack"
            stripped.equals("Neon", true) || stripped.equals("Edge_Neon", true) -> "Neon"
            stripped.equals("Edge_Sigmoid", true) -> "EdgeSigmoid"
            stripped.equals("EdgeBlackLine", true) || stripped.equals("Edge_BlackLine", true) -> "EdgeBlackLine"
            stripped.equals("NightVision", true) || stripped.equals("Oculus_NightVision1", true) -> "NightVision"
            stripped.equals("Oculus_ThermaVision", true) -> "ThermaVision"
            stripped.equals("Vision_Tunnel", true) || stripped.equals("Vision_Aura", true) ||
                stripped.equals("Vision_Blood", true) || stripped.equals("FX_Spot", true) -> "VisionTunnel"
            stripped.equals("Funk", true) || stripped.equals("FX_Funk", true) -> "Funk"
            stripped.equals("Drawing", true) || stripped.equals("Drawing_Paper", true) -> "Drawing"
            stripped.equals("OilPaint", true) || stripped.equals("Pixelisation_OilPaint", true) -> "OilPaint"
            stripped.equals("SuperDot", true) || stripped.equals("FX_superDot", true) -> "SuperDot"
            stripped.equals("WaterDrop", true) || stripped.equals("AAA_WaterDrop", true) -> "WaterDrop"
            stripped.equals("LightWater", true) || stripped.equals("Light_Water2", true) -> "LightWater"
            stripped.equals("Tunnel", true) || stripped.equals("PolarScreen", true) -> "Tunnel"
            stripped.equals("MotionBlur", true) || stripped.equals("CameraMotionBlur", true) -> "MotionBlur"
            stripped.equals("Weird3D", true) || stripped.equals("TV_Video3D", true) -> "Weird3D"
            else -> "Passthrough"
        }
    }

    fun fragmentSource(
        key: String,
        profile: GlShaderProfile = GlShaderProfile.GL_330_CORE
    ): String = when (key) {
        "Grayscale" -> frag(profile, """
            float lum = dot(c.rgb, vec3(0.299, 0.587, 0.114));
            float k = clamp(uParam0.x, 0.0, 1.0);
            fragColor = vec4(mix(c.rgb, vec3(lum), k), c.a);
        """)
        "Sepia" -> frag(profile, """
            vec3 sep = vec3(
                dot(c.rgb, vec3(0.393, 0.769, 0.189)),
                dot(c.rgb, vec3(0.349, 0.686, 0.168)),
                dot(c.rgb, vec3(0.272, 0.534, 0.131))
            );
            float k = clamp(uParam0.x, 0.0, 1.0);
            fragColor = vec4(mix(c.rgb, clamp(sep, 0.0, 1.0), k), c.a);
        """)
        "Invert" -> frag(profile, """
            float k = clamp(uParam0.x, 0.0, 1.0);
            fragColor = vec4(mix(c.rgb, 1.0 - c.rgb, k), c.a);
        """)
        "Contrast" -> frag(profile, """
            float ct = clamp(uParam0.x, -10.0, 10.0);
            fragColor = vec4(clamp((c.rgb - 0.5) * ct + 0.5, 0.0, 1.0), c.a);
        """)
        "BrightContrastSat" -> frag(profile, """
            float br = clamp(uParam0.x, 0.0, 10.0);
            float sat = clamp(uParam0.y, -10.0, 10.0);
            float ct = clamp(uParam0.z, -10.0, 10.0);
            vec3 rgb = c.rgb * br;
            float lum = dot(rgb, vec3(0.299, 0.587, 0.114));
            rgb = mix(vec3(lum), rgb, sat);
            rgb = (rgb - 0.5) * ct + 0.5;
            fragColor = vec4(clamp(rgb, 0.0, 1.0), c.a);
        """)
        "ColorRGB" -> frag(profile, """
            vec3 fx = clamp(c.rgb * uColor0.rgb + uParam0.xyz, 0.0, 1.0);
            fragColor = vec4(mix(c.rgb, fx, clamp(uColor0.a, 0.0, 1.0)), c.a);
        """)
        "AdjustColorRGB" -> frag(profile, """
            fragColor = vec4(clamp(c.rgb + uParam0.xyz, 0.0, 1.0), c.a);
        """)
        "Posterize" -> frag(profile, """
            float levels = max(2.0, uParam0.x);
            vec3 p = floor(c.rgb * levels) / levels;
            fragColor = vec4(mix(c.rgb, clamp(p, 0.0, 1.0), clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "Aberration" -> frag(profile, """
            float off = clamp(uParam0.x, -0.15, 0.15);
            float r = texture(uSourceTex, clamp(vUv + vec2(off, 0.0), 0.0, 1.0)).r;
            float g = c.g;
            float b = texture(uSourceTex, clamp(vUv - vec2(off, 0.0), 0.0, 1.0)).b;
            fragColor = vec4(r, g, b, c.a);
        """)
        "Pixelate" -> frag(profile, """
            float px = max(0.0, uParam0.x);
            if (px <= 0.05) {
                fragColor = c;
            } else {
                vec2 res = max(vec2(1.0), uScreenResolution);
                float aspect = max(0.2, res.x / res.y);
                float sx = max(0.5, px * max(0.25, uParam0.y));
                float sy = max(0.5, px * max(0.25, uParam0.z));
                vec2 grid = max(vec2(4.0), vec2(512.0 / sx, (512.0 / aspect) / sy));
                vec2 uv2 = (floor(vUv * grid) + 0.5) / grid;
                fragColor = vec4(texture(uSourceTex, clamp(uv2, 0.0, 1.0)).rgb, c.a);
            }
        """)
        "Handheld" -> frag(profile, """
            vec2 grid = vec2(240.0, 180.0);
            vec2 uv = (floor(vUv * grid) + 0.5) / grid;
            vec3 col = texture(uSourceTex, uv).rgb;
            float lum = clamp(dot(col, vec3(0.299, 0.587, 0.114)) + uParam0.x * 0.2, 0.0, 1.0);
            float q = floor(lum * 3.999) / 3.0;
            vec3 pal = mix(vec3(0.06, 0.22, 0.06), vec3(0.61, 0.74, 0.06), q);
            fragColor = vec4(mix(c.rgb, pal, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "Arcade" -> frag(profile, """
            vec2 uv = vUv * 2.0 - 1.0;
            uv *= 1.0 + 0.04 * dot(uv, uv);
            vec2 suv = uv * 0.5 + 0.5;
            vec3 fx;
            if (suv.x < 0.0 || suv.x > 1.0 || suv.y < 0.0 || suv.y > 1.0) {
                fx = vec3(0.0);
            } else {
                float scan = 0.94 + 0.06 * sin(gl_FragCoord.y * 1.5707963);
                float r = texture(uSourceTex, clamp(suv + vec2(0.0012, 0.0), 0.0, 1.0)).r;
                float g = texture(uSourceTex, suv).g;
                float b = texture(uSourceTex, clamp(suv - vec2(0.0012, 0.0), 0.0, 1.0)).b;
                float vig = clamp(1.0 - dot(uv, uv) * 0.16, 0.60, 1.0);
                fx = vec3(r, g, b) * scan * vig;
            }
            fragColor = vec4(mix(c.rgb, fx, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "LED" -> frag(profile, """
            float rawSize = uParam0.x;
            float inten = clamp(uIntensity, 0.0, 1.0);
            if (rawSize <= 0.05 || inten <= 0.001) {
                fragColor = c;
            } else {
                float resScale = max(1.0, uScreenResolution.y / 720.0);
                float size = clamp(rawSize, 2.0, 24.0) * resScale;
                vec2 res = max(vec2(1.0), uScreenResolution);
                vec2 cellCoord = floor(gl_FragCoord.xy / size);
                vec2 gv = fract(gl_FragCoord.xy / size) - 0.5;
                vec2 suv = (cellCoord + 0.5) * size / res;
                vec3 col = texture(uSourceTex, clamp(suv, 0.0, 1.0)).rgb;
                float mask = 1.0 - smoothstep(0.30, 0.52, length(gv));
                vec3 fx = col * mix(0.82, 1.04, mask);
                fragColor = vec4(mix(c.rgb, fx, inten), c.a);
            }
        """)
        "EightiesTV" -> frag(profile, """
            float line = sin(gl_FragCoord.y * 1.0471976 + uTimeX * 6.0);
            float wob = sin(vUv.y * 14.0 + uTimeX * 5.0) * 0.0010;
            vec2 uv = clamp(vec2(vUv.x + wob, vUv.y), 0.0, 1.0);
            float r = texture(uSourceTex, clamp(uv + vec2(0.0012, 0.0), 0.0, 1.0)).r;
            float g = texture(uSourceTex, uv).g;
            float b = texture(uSourceTex, clamp(uv - vec2(0.0012, 0.0), 0.0, 1.0)).b;
            vec3 col = vec3(r, g, b) * (0.96 + 0.04 * line);
            fragColor = vec4(mix(c.rgb, col, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "Scanline" -> frag(profile, """
            float period = max(2.0, floor(max(1.0, uScreenResolution.y / 360.0) * 2.0));
            float phase = mod(gl_FragCoord.y, period) / period;
            float line = 0.88 + 0.12 * cos(phase * 6.2831853);
            vec3 fx = c.rgb * line;
            fragColor = vec4(mix(c.rgb, fx, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "FiftiesTV" -> frag(profile, """
            float jit = (hash12(vec2(floor(uTimeX * 24.0), 1.0)) - 0.5) * 0.0022;
            vec2 uv = clamp(vUv + vec2(jit * 0.5, jit), 0.0, 1.0);
            vec3 col = texture(uSourceTex, uv).rgb;
            float lum = dot(col, vec3(0.299, 0.587, 0.114));
            float n = (hash12(vUv * 400.0 + uTimeX * 37.0) - 0.5) * 0.045;
            float vig = clamp(1.0 - length(vUv - 0.5) * 0.45, 0.65, 1.0);
            vec3 fx = clamp(vec3(lum * 1.03, lum * 0.98, lum * 0.90) * vig + n, 0.0, 1.0);
            fragColor = vec4(mix(c.rgb, fx, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "VHS" -> frag(profile, """
            float track = clamp(uParam0.x, 0.0, 1.5);
            float band = smoothstep(0.0, 0.15, abs(sin(vUv.y * 5.0 - uTimeX * 1.8)));
            float jitter = (hash12(vec2(floor(vUv.y * 180.0), floor(uTimeX * 30.0))) - 0.5) * track * 0.009 * (1.0 - band * 0.7);
            vec2 uv = clamp(vec2(vUv.x + jitter, vUv.y), 0.0, 1.0);
            float r = texture(uSourceTex, clamp(uv + vec2(track * 0.0025, 0.0), 0.0, 1.0)).r;
            float g = texture(uSourceTex, uv).g;
            float b = texture(uSourceTex, clamp(uv - vec2(track * 0.0025, 0.0), 0.0, 1.0)).b;
            float snow = (hash12(uv * 512.0 + uTimeX * 60.0) - 0.5) * 0.04 * track;
            fragColor = vec4(clamp(vec3(r, g, b) + snow, 0.0, 1.0), c.a);
        """)
        "Static" -> frag(profile, """
            float fade = clamp(uParam0.x, 0.0, 1.0);
            float n = hash12(vUv * max(vec2(64.0), uScreenResolution) * 0.5 + uTimeX * 53.0);
            fragColor = vec4(mix(c.rgb, vec3(n), fade * 0.25), c.a);
        """)
        "Grain" -> frag(profile, """
            float strength = clamp(uParam0.x / 32.0, 0.0, 2.0);
            float n = (hash12(vUv * max(vec2(64.0), uScreenResolution) + uTimeX * 41.0) - 0.5) * 0.055 * strength;
            fragColor = vec4(clamp(c.rgb + n, 0.0, 1.0), c.a);
        """)
        "Compression" -> frag(profile, """
            float p = clamp(uParam0.x, 0.0, 9.0);
            float t = floor(uTimeX * 12.0);
            vec2 blkA = floor(vUv * vec2(24.0, 19.0)) * 4.0 * t;
            vec2 blkB = floor(vUv * vec2(38.0, 14.0)) * 4.0 * t;
            float hA = hash12(blkA);
            float hB = hash12(blkB);
            float hT = hash12(vec2(t * 2.0, t));
            float offX = clamp(hT * (hA * hA * hA) * (hB * hB * hB) * p * 0.008, 0.0, 0.045);
            fragColor = vec4(texture(uSourceTex, clamp(vec2(vUv.x + offX, vUv.y), 0.0, 1.0)).rgb, c.a);
        """)
        "Glitch" -> frag(profile, """
            float t4 = floor(uTimeX * 4.0) * 37.5;
            float band = floor(vUv.y * 16.0) * 0.0625 + t4;
            float rSeed = hash12(vec2(band, band)) * 16.0;
            float rMod = floor(rSeed * uTimeX) / max(1.0, rSeed);
            float rowPhase = rMod * 5.0 + vUv.y;
            float n1 = hash12(vec2(floor(rowPhase * 11.0) * 0.090909));
            float n2 = hash12(vec2(floor(rowPhase * 7.0) * 0.142857));
            float wave = (n1 * 0.5 + n2 * 0.5) * 2.0 - 1.0;
            float trig = max(abs(wave) - 0.6, 0.0) * 2.5;
            float sgn = sign(wave);
            float k = clamp(uIntensity, 0.0, 1.0);
            float shift = trig * sgn * 0.032 * k;
            vec3 src = texture(uSourceTex, clamp(vec2(vUv.x + shift, vUv.y), 0.0, 1.0)).rgb;
            float split = trig * sgn * 0.0045 * k;
            float rC = texture(uSourceTex, clamp(vec2(vUv.x + shift + split, vUv.y), 0.0, 1.0)).r;
            float bC = texture(uSourceTex, clamp(vec2(vUv.x + shift - split, vUv.y), 0.0, 1.0)).b;
            fragColor = vec4(mix(c.rgb, vec3(rC, src.g, bC), k), c.a);
        """)
        "Blur" -> frag(profile, """
            vec2 res = max(vec2(1.0), uScreenResolution);
            float aspect = max(0.2, res.x / res.y);
            float amt = clamp(uParam0.x, 0.0, 16.0) * 0.0018;
            if (amt <= 0.00001) {
                fragColor = c;
            } else {
                vec2 stepUv = vec2(amt / aspect, amt);
                vec3 sum = c.rgb * 0.16;
                sum += (texture(uSourceTex, clamp(vUv + vec2(stepUv.x, 0.0), 0.0, 1.0)).rgb
                      + texture(uSourceTex, clamp(vUv - vec2(stepUv.x, 0.0), 0.0, 1.0)).rgb
                      + texture(uSourceTex, clamp(vUv + vec2(0.0, stepUv.y), 0.0, 1.0)).rgb
                      + texture(uSourceTex, clamp(vUv - vec2(0.0, stepUv.y), 0.0, 1.0)).rgb) * 0.11;
                sum += (texture(uSourceTex, clamp(vUv + vec2(stepUv.x, stepUv.y), 0.0, 1.0)).rgb
                      + texture(uSourceTex, clamp(vUv + vec2(-stepUv.x, stepUv.y), 0.0, 1.0)).rgb
                      + texture(uSourceTex, clamp(vUv + vec2(stepUv.x, -stepUv.y), 0.0, 1.0)).rgb
                      + texture(uSourceTex, clamp(vUv + vec2(-stepUv.x, -stepUv.y), 0.0, 1.0)).rgb) * 0.065;
                sum += (texture(uSourceTex, clamp(vUv + vec2(stepUv.x * 2.0, 0.0), 0.0, 1.0)).rgb
                      + texture(uSourceTex, clamp(vUv - vec2(stepUv.x * 2.0, 0.0), 0.0, 1.0)).rgb
                      + texture(uSourceTex, clamp(vUv + vec2(0.0, stepUv.y * 2.0), 0.0, 1.0)).rgb
                      + texture(uSourceTex, clamp(vUv - vec2(0.0, stepUv.y * 2.0), 0.0, 1.0)).rgb) * 0.035;
                fragColor = vec4(sum, c.a);
            }
        """)
        "BlurFocus" -> frag(profile, """
            float sz = clamp(uParam0.x, 0.0, 20.0);
            vec2 center = vec2(uParam0.y, uParam0.z) * 0.5 + 0.5;
            vec2 d = vUv - center;
            float r2 = dot(d, d);
            vec2 dir = d * r2;
            vec3 acc = c.rgb;
            for (int k = 1; k <= 9; k++) {
                float w = (float(k) / 9.0) * sz * 0.14;
                acc += texture(uSourceTex, clamp(vUv + dir * w, 0.0, 1.0)).rgb;
            }
            fragColor = vec4(acc * 0.1, c.a);
        """)
        "GaussianBlur" -> frag(profile, """
            float sz = clamp(uParam0.x, 0.0, 16.0) * max(1.0, uScreenResolution.y / 720.0);
            vec2 texel = (1.0 / max(vec2(1.0), uScreenResolution)) * uParam1.xy * sz;
            vec3 sum = c.rgb * 0.196482;
            sum += (texture(uSourceTex, clamp(vUv + texel * 1.41, 0.0, 1.0)).rgb
                  + texture(uSourceTex, clamp(vUv - texel * 1.41, 0.0, 1.0)).rgb) * 0.296907;
            sum += (texture(uSourceTex, clamp(vUv + texel * 3.29, 0.0, 1.0)).rgb
                  + texture(uSourceTex, clamp(vUv - texel * 3.29, 0.0, 1.0)).rgb) * 0.094470;
            sum += (texture(uSourceTex, clamp(vUv + texel * 5.18, 0.0, 1.0)).rgb
                  + texture(uSourceTex, clamp(vUv - texel * 5.18, 0.0, 1.0)).rgb) * 0.010381;
            fragColor = vec4(sum, c.a);
        """)
        "RadialBlur" -> frag(profile, """
            float inten = clamp(uParam0.x, -1.5, 1.5) * 0.008;
            vec2 dir = vUv - 0.5;
            vec3 sum = vec3(0.0);
            for (int i = 0; i < 8; i++) {
                float s = float(i) / 7.0;
                sum += texture(uSourceTex, clamp(vUv - dir * inten * s, 0.0, 1.0)).rgb;
            }
            fragColor = vec4(sum / 8.0, c.a);
        """)
        "Sharpen" -> frag(profile, """
            float stepX = min(abs(uParam0.x), 4.0) / max(1.0, uScreenResolution.x);
            float val = clamp(uParam0.y > 0.0 ? uParam0.y : 4.0, 0.0, 6.0);
            vec3 n0 = texture(uSourceTex, clamp(vUv + vec2(stepX, 0.0), 0.0, 1.0)).rgb;
            vec3 n1 = texture(uSourceTex, clamp(vUv + vec2(0.0, stepX), 0.0, 1.0)).rgb;
            vec3 n2 = texture(uSourceTex, clamp(vUv - vec2(stepX, 0.0), 0.0, 1.0)).rgb;
            vec3 n3 = texture(uSourceTex, clamp(vUv - vec2(0.0, stepX), 0.0, 1.0)).rgb;
            vec3 sharp = c.rgb * (val * 9.0 + 1.0) - (c.rgb + n0 + n1 + n2 + n3) * (val * 9.0 * 0.2);
            vec3 lo = min(c.rgb, min(min(n0, n1), min(n2, n3)));
            vec3 hi = max(c.rgb, max(max(n0, n1), max(n2, n3)));
            fragColor = vec4(clamp(sharp, lo, hi), c.a);
        """)
        "Fisheye" -> frag(profile, """
            float d = clamp(uParam0.x, -1.5, 2.0) - 0.5;
            vec2 p = vUv - 0.5;
            float r = length(p);
            vec2 uv = vUv;
            if (d > 0.0001 && r > 0.0001) {
                float power = d * 1.85;
                float bind = 0.5;
                float denom = max(0.0001, tan(min(1.25, bind * power)));
                uv = 0.5 + normalize(p) * tan(min(1.25, r * power)) * (bind / denom);
            } else if (d < -0.0001 && r > 0.0001) {
                float power = -d * 1.85;
                float denom = max(0.0001, atan(0.5 * power * 5.0));
                uv = 0.5 + normalize(p) * atan(r * power * 5.0) * (0.5 / denom);
            }
            fragColor = vec4(texture(uSourceTex, clamp(uv, 0.0, 1.0)).rgb, c.a);
        """)
        "Waves" -> frag(profile, """
            float waveInt = uParam0.x;
            float amp = clamp(waveInt * 0.00025, -0.035, 0.035);
            float off = sin((uTimeX * 0.8 + vUv.y * 12.0)) * amp * 0.45
                      + sin((uTimeX * 1.4 + vUv.y * 22.0)) * amp * 0.55;
            fragColor = vec4(texture(uSourceTex, clamp(vec2(vUv.x + off, vUv.y), 0.0, 1.0)).rgb, c.a);
        """)
        "Rain" -> frag(profile, """
            float inten = clamp(uParam0.x * 1.1, 0.0, 1.2);
            vec2 uv = vUv;
            uv.x += uv.y * 0.14;
            float cellX = floor(uv.x * 90.0);
            float speed = 1.6 + hash12(vec2(cellX, 3.0)) * 1.4;
            float yMod = fract(uv.y * 3.5 + uTimeX * speed + hash12(vec2(cellX, 9.0)));
            float streak = smoothstep(0.16, 0.0, yMod) * smoothstep(0.50, 0.94, hash12(vec2(cellX, floor(uv.y * 3.5 + uTimeX * speed))));
            float drop = streak * 0.12 * inten;
            vec3 col = texture(uSourceTex, clamp(vUv + vec2(0.0, drop * 0.008), 0.0, 1.0)).rgb + vec3(0.55, 0.75, 0.95) * drop;
            fragColor = vec4(clamp(col, 0.0, 1.0), c.a);
        """)
        "Blizzard" -> frag(profile, """
            float spd = clamp(uParam0.x, 0.1, 4.0);
            vec2 uv = vUv;
            float flakes = 0.0;
            for (int layer = 1; layer <= 3; layer++) {
                float fl = float(layer);
                vec2 grid = vec2(26.0 * fl, 16.0 * fl);
                vec2 p = uv * grid + vec2(uTimeX * spd * (2.5 + fl), uTimeX * spd * (1.8 + fl));
                vec2 id = floor(p);
                vec2 f = fract(p) - 0.5;
                float rnd = hash12(id + fl * 13.7);
                if (rnd > 0.85) {
                    float r = length(f);
                    flakes += smoothstep(0.28, 0.06, r) * (0.18 / fl);
                }
            }
            fragColor = vec4(clamp(c.rgb + vec3(flakes * clamp(uIntensity, 0.0, 1.2)), 0.0, 1.0), c.a);
        """)
        "PixelSnow" -> frag(profile, """
            float thresh = clamp(uParam0.x, 0.5, 1.0);
            vec2 grid = vec2(64.0, 36.0);
            vec2 p = vUv * grid + vec2(sin(uTimeX) * 1.5, uTimeX * 8.0);
            vec2 id = floor(p);
            float h = hash12(id);
            float snow = step(1.0 - (1.01 - thresh) * 2.2, h);
            fragColor = vec4(mix(c.rgb, vec3(1.0), snow * 0.50), c.a);
        """)
        "HexagonBlack" -> frag(profile, """
            float sz = clamp(uParam0.x, 0.2, 6.0);
            vec2 res = max(vec2(1.0), uScreenResolution);
            float cellPx = 22.0 * sz * max(1.0, res.y / 720.0);
            vec2 st = gl_FragCoord.xy / cellPx;
            vec2 r = vec2(1.0, 1.7320508);
            vec2 h = r * 0.5;
            vec2 a = mod(st, r) - h;
            vec2 b = mod(st - h, r) - h;
            vec2 gv = dot(a, a) < dot(b, b) ? a : b;
            vec2 id = st - gv;
            vec2 suv = clamp((id * cellPx) / res, 0.0, 1.0);
            float edge = smoothstep(0.50, 0.42, max(abs(gv.x), dot(abs(gv), normalize(r))));
            vec3 fx = texture(uSourceTex, suv).rgb * edge;
            fragColor = vec4(mix(c.rgb, fx, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "Neon" -> frag(profile, """
            float weight = clamp(uParam0.x, 0.5, 16.0);
            vec2 tx = (1.0 / max(vec2(1.0), uScreenResolution)) * weight * 0.14;
            vec3 g1 = texture(uSourceTex, vUv + tx).rgb - texture(uSourceTex, vUv - tx).rgb;
            vec3 g2 = texture(uSourceTex, vUv + vec2(-tx.x, tx.y)).rgb - texture(uSourceTex, vUv + vec2(tx.x, -tx.y)).rgb;
            vec3 edge = clamp((abs(g1) + abs(g2)) * 1.1, 0.0, 1.0);
            fragColor = vec4(mix(c.rgb, edge, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "EdgeBlackLine" -> frag(profile, """
            vec2 tx = 1.0 / max(vec2(1.0), uScreenResolution);
            vec3 g1 = texture(uSourceTex, vUv + tx).rgb - texture(uSourceTex, vUv - tx).rgb;
            vec3 g2 = texture(uSourceTex, vUv + vec2(-tx.x, tx.y)).rgb - texture(uSourceTex, vUv + vec2(tx.x, -tx.y)).rgb;
            float e = length(abs(g1) + abs(g2));
            vec3 fx = mix(c.rgb, vec3(0.0), smoothstep(0.28, 0.72, e) * 0.65);
            fragColor = vec4(mix(c.rgb, fx, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "NightVision" -> frag(profile, """
            float lum = dot(c.rgb, vec3(0.299, 0.587, 0.114));
            float scan = 0.94 + 0.06 * sin(gl_FragCoord.y * 1.0471976);
            float n = (hash12(gl_FragCoord.xy * 0.5 + uTimeX * 30.0) - 0.5) * 0.04;
            float vig = smoothstep(1.05, 0.30, length(vUv - 0.5));
            vec3 nv = vec3(0.18, 0.92, 0.28) * clamp(lum * 1.05 + n, 0.0, 1.0) * scan * vig;
            fragColor = vec4(mix(c.rgb, nv, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "Funk" -> frag(profile, """
            float ang = uTimeX * 2.4;
            vec3 k = vec3(0.57735);
            float ca = cos(ang);
            vec3 rot = c.rgb * ca + cross(k, c.rgb) * sin(ang) + k * dot(k, c.rgb) * (1.0 - ca);
            fragColor = vec4(mix(c.rgb, clamp(rot * 1.02, 0.0, 1.0), clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "Drawing" -> frag(profile, """
            float fade = clamp(uParam0.x, 0.0, 1.0);
            vec2 tx = 1.2 / max(vec2(1.0), uScreenResolution);
            float l0 = dot(c.rgb, vec3(0.299, 0.587, 0.114));
            float l1 = dot(texture(uSourceTex, vUv + vec2(tx.x, 0.0)).rgb, vec3(0.299, 0.587, 0.114));
            float l2 = dot(texture(uSourceTex, vUv + vec2(0.0, tx.y)).rgb, vec3(0.299, 0.587, 0.114));
            float edge = clamp((abs(l0 - l1) + abs(l0 - l2)) * 3.0, 0.0, 1.0);
            float hatch = sin((vUv.x + vUv.y) * 260.0) * 0.04 + 0.96;
            vec3 sketch = mix(vec3(0.95, 0.94, 0.90) * hatch, vec3(0.1), edge);
            fragColor = vec4(mix(sketch, c.rgb, 1.0 - fade), c.a);
        """)
        "OilPaint" -> frag(profile, """
            float r = clamp(uParam0.x, 0.4, 2.4);
            vec2 tx = r / max(vec2(1.0), uScreenResolution);
            vec3 m0 = (texture(uSourceTex, vUv).rgb + texture(uSourceTex, vUv + vec2(-tx.x, 0.0)).rgb + texture(uSourceTex, vUv + vec2(0.0, -tx.y)).rgb) / 3.0;
            vec3 m1 = (texture(uSourceTex, vUv).rgb + texture(uSourceTex, vUv + vec2(tx.x, 0.0)).rgb + texture(uSourceTex, vUv + vec2(0.0, tx.y)).rgb) / 3.0;
            vec3 col = floor(mix(m0, m1, 0.5) * 16.0 + 0.5) / 16.0;
            fragColor = vec4(col, c.a);
        """)
        "SuperDot" -> frag(profile, """
            vec2 res = max(vec2(1.0), uScreenResolution);
            vec2 cell = res / (5.0 * max(1.0, res.y / 720.0));
            vec2 gv = fract(vUv * cell) - 0.5;
            vec2 suv = (floor(vUv * cell) + 0.5) / cell;
            vec3 col = texture(uSourceTex, clamp(suv, 0.0, 1.0)).rgb;
            float lum = dot(col, vec3(0.299, 0.587, 0.114));
            float dotMask = smoothstep(lum * 0.55 + 0.05, lum * 0.55 - 0.02, length(gv));
            vec3 fx = col * (0.55 + 0.50 * dotMask);
            fragColor = vec4(mix(c.rgb, fx, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "WaterDrop" -> frag(profile, """
            float d = uParam0.x;
            float scale = mix(0.0, 2.5, clamp((64.0 - d) / 56.0, 0.0, 1.0));
            vec2 p = vUv * vec2(14.0, 9.0);
            vec2 id = floor(p);
            vec2 gv = fract(p) - 0.5;
            float r = length(gv);
            float has = step(0.62, hash12(id));
            float lens = smoothstep(0.40, 0.0, r) * has;
            vec2 uv = clamp(vUv - gv * lens * 0.0035 * scale, 0.0, 1.0);
            fragColor = texture(uSourceTex, uv);
        """)
        "LightWater" -> frag(profile, """
            float inten = clamp(uParam0.x, -2.5, 2.5);
            float w1 = sin(vUv.x * 24.0 + uTimeX * 3.0) * cos(vUv.y * 19.0 - uTimeX * 2.5);
            vec2 uv = clamp(vUv + vec2(w1, -w1) * 0.002 * inten, 0.0, 1.0);
            fragColor = texture(uSourceTex, uv);
        """)
        "Tunnel" -> frag(profile, """
            vec2 p = vUv - 0.5;
            float r = length(p) * 2.0;
            float ang = (length(p) > 0.00001) ? (atan(p.y, p.x) / 6.2831853 + 0.5) : 0.0;
            vec2 puv = vec2(fract(ang), clamp(r, 0.0, 1.0));
            fragColor = texture(uSourceTex, puv);
        """)
        "MotionBlur" -> frag(profile, """
            float scale = clamp(uParam0.x, 0.0, 1.5);
            vec2 dir = (vUv - 0.5) * 0.010 * scale;
            vec3 acc = vec3(0.0);
            for (int i = 0; i < 6; i++) {
                float t = float(i) / 5.0 - 0.5;
                acc += texture(uSourceTex, clamp(vUv + dir * t, 0.0, 1.0)).rgb;
            }
            fragColor = vec4(acc / 6.0, c.a);
        """)
        "Weird3D" -> frag(profile, """
            float off = 0.0028 * clamp(uIntensity, 0.0, 1.5);
            float r = texture(uSourceTex, clamp(vUv + vec2(off, 0.0), 0.0, 1.0)).r;
            float g = c.g;
            float b = texture(uSourceTex, clamp(vUv - vec2(off, 0.0), 0.0, 1.0)).b;
            fragColor = vec4(r, g, b, c.a);
        """)
        "Vignetting" -> frag(profile, """
            vec2 d = (vUv - 0.5) * vec2(1.4142, 1.4142);
            float dist = length(d);
            float vigAmt = clamp(uParam0.x, 0.0, 1.0);
            float fullAmt = clamp(uParam0.y, 0.0, 1.0);
            float dirtAmt = clamp(uParam0.z, 0.0, 1.0);
            float radial = smoothstep(1.0 - vigAmt * 0.72, 1.05, dist);
            float dirt = (hash12(floor(vUv * 120.0)) * 0.12 + 0.05) * dirtAmt * radial;
            float mask = clamp(max(radial * vigAmt, fullAmt) + dirt, 0.0, 1.0);
            fragColor = vec4(mix(c.rgb, uColor0.rgb, mask * clamp(uColor0.a, 0.0, 1.0)), c.a);
        """)
        "ColorsHSV" -> frag(profile, """
            vec3 k = vec3(0.0, -0.3333333, 0.6666667);
            vec4 p = mix(vec4(c.bg, k.wz), vec4(c.gb, k.xy), step(c.b, c.g));
            vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
            float dd = q.x - min(q.w, q.y);
            float e = 1.0e-6;
            vec3 hsv = vec3(abs(q.z + (q.w - q.y) / (6.0 * dd + e)), dd / (q.x + e), q.x);
            float hueOff = (uParam0.x / 360.0) + uTimeX * uParam0.w * 0.1;
            hsv.x = fract(hsv.x + hueOff);
            hsv.y = clamp(hsv.y * max(0.0, uParam0.y), 0.0, 1.0);
            hsv.z = clamp(hsv.z * max(0.0, uParam0.z), 0.0, 4.0);
            vec4 K2 = vec4(1.0, 0.6666667, 0.3333333, 3.0);
            vec3 p2 = abs(fract(hsv.xxx + K2.xyz) * 6.0 - K2.www);
            vec3 outRgb = hsv.z * mix(K2.xxx, clamp(p2 - K2.xxx, 0.0, 1.0), hsv.y);
            fragColor = vec4(clamp(outRgb, 0.0, 1.0), c.a);
        """)
        "BlurArea" -> frag(profile, """
            float amt = clamp(uParam0.x, 0.0, 16.0) * 0.002;
            vec2 center = clamp(vec2(uParam0.y, uParam0.z) * 0.5 + 0.5, vec2(0.0), vec2(1.0));
            float rad = max(0.05, abs(uParam0.w));
            vec2 px = vec2(amt * (uScreenResolution.y / max(1.0, uScreenResolution.x)), amt);
            vec3 acc = c.rgb;
            for (int kx = -1; kx <= 1; kx++) {
                for (int ky = -1; ky <= 1; ky++) {
                    if (kx != 0 || ky != 0) {
                        acc += texture(uSourceTex, clamp(vUv + vec2(float(kx), float(ky)) * px, 0.0, 1.0)).rgb;
                    }
                }
            }
            vec3 blurred = acc / 9.0;
            float factor = smoothstep(rad * 0.35, rad, length(vUv - center));
            fragColor = vec4(mix(c.rgb, blurred, factor), c.a);
        """)
        "Glow" -> frag(profile, """
            float amt = clamp(uParam0.x, 0.0, 20.0) * 0.0016;
            float thresh = clamp(uParam0.y, 0.0, 0.99);
            float inten = clamp(uParam0.z, 0.0, 4.0);
            vec2 res = max(vec2(1.0), uScreenResolution);
            vec2 stepUv = vec2(amt * (res.y / res.x), amt);
            vec3 glowAcc = vec3(0.0);
            for (int kx = -1; kx <= 1; kx++) {
                for (int ky = -1; ky <= 1; ky++) {
                    vec3 s = texture(uSourceTex, clamp(vUv + vec2(float(kx), float(ky)) * stepUv * 2.0, 0.0, 1.0)).rgb;
                    float lum = dot(s, vec3(0.299, 0.587, 0.114));
                    glowAcc += max(s - vec3(thresh), vec3(0.0)) * smoothstep(thresh, thresh + 0.25, lum);
                }
            }
            glowAcc /= 9.0;
            fragColor = vec4(clamp(c.rgb + glowAcc * inten * uColor0.rgb * 0.65, 0.0, 1.0), c.a);
        """)
        "DistortionDream" -> frag(profile, """
            float d = clamp(uParam0.x, 0.0, 16.0) * 0.004;
            float spd = clamp(uParam0.y > 0.0 ? uParam0.y : 1.2, 0.0, 20.0);
            vec2 uv = vUv;
            uv.x += sin(vUv.y * 12.0 + uTimeX * spd * 3.0) * d * 0.55;
            uv.y += cos(vUv.x * 10.0 + uTimeX * spd * 2.4) * d * 0.55;
            fragColor = vec4(texture(uSourceTex, clamp(uv, 0.0, 1.0)).rgb, c.a);
        """)
        "DistortionShockWave" -> frag(profile, """
            float str = clamp(uParam0.x, -4.0, 4.0) * 0.035;
            float rad = max(0.05, abs(uParam0.y));
            vec2 center = vec2(uParam0.z, uParam0.w) * 0.5 + 0.5;
            vec2 d = vUv - center;
            float dist = length(d);
            float ring = sin((dist - fract(uTimeX * 0.7) * rad) * 28.0) * exp(-dist * 3.5);
            vec2 uv = vUv + (dist > 0.0001 ? normalize(d) * ring * str : vec2(0.0));
            fragColor = vec4(texture(uSourceTex, clamp(uv, 0.0, 1.0)).rgb, c.a);
        """)
        "VcrDistortion" -> frag(profile, """
            float d = clamp(uParam0.x, 0.0, 6.0);
            float tBand = sin(vUv.y * 9.0 + uTimeX * 11.0);
            float jit = (hash12(vec2(floor(gl_FragCoord.y * 0.5), floor(uTimeX * 28.0))) - 0.5) * 0.008 * d;
            vec2 uv = clamp(vec2(vUv.x + jit + tBand * 0.0018 * d, vUv.y), 0.0, 1.0);
            float split = 0.0020 * d;
            float r = texture(uSourceTex, clamp(uv + vec2(split, 0.0), 0.0, 1.0)).r;
            float g = texture(uSourceTex, uv).g;
            float b = texture(uSourceTex, clamp(uv - vec2(split, 0.0), 0.0, 1.0)).b;
            float scan = 0.95 + 0.05 * sin(gl_FragCoord.y * 1.0471976 + uTimeX * 8.0);
            fragColor = vec4(clamp(vec3(r, g, b) * scan, 0.0, 1.0), c.a);
        """)
        "TVOldMovie" -> frag(profile, """
            float str = clamp(uParam0.x > 0.0 ? uParam0.x : 1.0, 0.0, 2.0);
            float jitter = (hash12(vec2(floor(uTimeX * 24.0), 4.0)) - 0.5) * 0.002 * str;
            vec2 uv = clamp(vUv + vec2(jitter, jitter * 0.5), 0.0, 1.0);
            float r = texture(uSourceTex, clamp(uv + vec2(0.0012 * str, 0.0), 0.0, 1.0)).r;
            float g = texture(uSourceTex, uv).g;
            float b = texture(uSourceTex, clamp(uv - vec2(0.0012 * str, 0.0), 0.0, 1.0)).b;
            float scan = 0.94 + 0.06 * sin(gl_FragCoord.y * 1.0471976 + uTimeX * 6.0);
            float n = (hash12(gl_FragCoord.xy * 0.5 + uTimeX * 43.0) - 0.5) * 0.04 * str;
            fragColor = vec4(clamp(vec3(r, g, b) * scan + n, 0.0, 1.0), c.a);
        """)
        "ThermaVision" -> frag(profile, """
            float val = uParam0.x;
            if (abs(val) < 0.0001) {
                fragColor = c;
                return;
            }
            float lum = clamp(dot(c.rgb, vec3(0.299, 0.587, 0.114)) * max(0.25, abs(val)), 0.0, 1.0);
            vec3 cold = vec3(0.05, 0.10, 0.55);
            vec3 mid = vec3(0.95, 0.25, 0.15);
            vec3 hot = vec3(1.0, 0.95, 0.25);
            vec3 therm = lum < 0.5 ? mix(cold, mid, lum * 2.0) : mix(mid, hot, (lum - 0.5) * 2.0);
            fragColor = vec4(mix(c.rgb, therm, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "EdgeSigmoid" -> frag(profile, """
            float gain = clamp(uParam0.x > 0.0 ? uParam0.x : 3.0, 0.5, 16.0);
            vec2 tx = 1.0 / max(vec2(1.0), uScreenResolution);
            vec3 tl = texture(uSourceTex, vUv + vec2(-tx.x, tx.y)).rgb;
            vec3 tr = texture(uSourceTex, vUv + vec2(tx.x, tx.y)).rgb;
            vec3 bl = texture(uSourceTex, vUv + vec2(-tx.x, -tx.y)).rgb;
            vec3 br = texture(uSourceTex, vUv + vec2(tx.x, -tx.y)).rgb;
            vec3 gx = (tr + br) - (tl + bl);
            vec3 gy = (tl + tr) - (bl + br);
            vec3 mag = sqrt(gx * gx + gy * gy) * gain;
            vec3 sig = 1.0 / (1.0 + exp(-clamp(mag * 4.0 - 2.0, -10.0, 10.0)));
            fragColor = vec4(clamp(sig, 0.0, 1.0), c.a);
        """)
        "AtmosphereFog" -> frag(profile, """
            float density = clamp(uParam0.x, 0.0, 1.0);
            float h = smoothstep(0.0, 1.0, 1.0 - vUv.y * 0.55);
            fragColor = vec4(mix(c.rgb, uColor0.rgb, density * h * clamp(uColor0.a, 0.0, 1.0)), c.a);
        """)
        "ColorThreshold" -> frag(profile, """
            float thr = clamp(uParam0.x, 0.01, 0.99);
            float soft = clamp(abs(uParam0.y) + 0.05, 0.01, 0.5);
            float lum = dot(c.rgb, vec3(0.299, 0.587, 0.114));
            float k = smoothstep(thr - soft, thr + soft, lum);
            fragColor = vec4(mix(c.rgb * (1.0 - k * 0.5), clamp(c.rgb * (0.6 + k * 0.8), 0.0, 1.0), clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "VisionTunnel" -> frag(profile, """
            float rad = clamp(uParam0.x > 0.0 ? uParam0.x : 0.6, 0.05, 1.5);
            float soft = clamp(uParam0.y > 0.0 ? uParam0.y : 0.15, 0.02, 1.0);
            vec2 d = vUv - 0.5;
            d.x *= uScreenResolution.x / max(1.0, uScreenResolution.y);
            float k = smoothstep(rad, max(0.001, rad - soft), length(d));
            fragColor = vec4(mix(uColor0.rgb, c.rgb, k), c.a);
        """)
        else -> frag(profile, """
            fragColor = c;
        """)
    }

    private fun frag(profile: GlShaderProfile, body: String): String = """
${profile.fragmentHeader()}
in vec2 vUv;
uniform sampler2D uSourceTex;
uniform sampler2D uExtraTex;
uniform vec2 uScreenResolution;
uniform float uTimeX;
uniform float uIntensity;
uniform vec4 uParam0;
uniform vec4 uParam1;
uniform vec4 uColor0;
out vec4 fragColor;

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

void main() {
    vec4 c = texture(uSourceTex, clamp(vUv, 0.0, 1.0));
$body
}
""".trimIndent()
}
