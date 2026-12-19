package com.adoktl.render.gfx

/**
 * Exact `cbuffer Params : register(b0)` packing layout for one HLSL pipeline.
 * Every offset is expressed in 32-bit floats (`* 4` for byte offset).
 */
class HlslCBufferLayout(
    val sizeBytes: Int,
    private val floatOffsets: Map<String, Int>
) {
    fun offsetOf(name: String): Int = floatOffsets[name] ?: -1
}

object HlslUniformLayouts {

    private fun align16(bytes: Int): Int = (bytes + 15) and 15.inv()

    // TILE cbuffer (register b0):
    // 0..15   : column_major float4x4 uViewProj
    // 16..31  : column_major float4x4 uMaskInv0
    // 32..47  : column_major float4x4 uMaskInv1
    // 48..63  : column_major float4x4 uMaskInv2
    // 64..79  : column_major float4x4 uMaskInv3
    // 80..83  : float4 uMaskTile01 (xy = uMaskTile0, zw = uMaskTile1)
    // 84..87  : float4 uMaskTile23 (xy = uMaskTile2, zw = uMaskTile3)
    // 88..91  : float4 uTileMisc0  (x=uTexScale, y=uTextureEnabled, z=uIconAtlasCols, w=uIconAtlasRows)
    // 92..95  : float4 uTileMisc1  (x=uIconSize, y=uIconOutlineEnabled, z=uEdgeGradient, w=uEdgeTune)
    // 96..99  : float4 uTileMisc2  (x=uEdgeBaseBorder, y=uPerlinEnabled, z=uPerlinScale, w=uPerlinStrength)
    // 100..103: float4 uTileMisc3  (x=uGemEnabled, y=uMaskMode, z=uMaskCount, w=pad)
    val TILE = HlslCBufferLayout(
        sizeBytes = align16(104 * 4),
        floatOffsets = mapOf(
            "uViewProj" to 0,
            "uMaskInv0" to 16,
            "uMaskInv1" to 32,
            "uMaskInv2" to 48,
            "uMaskInv3" to 64,
            "uMaskTile0" to 80,
            "uMaskTile1" to 82,
            "uMaskTile2" to 84,
            "uMaskTile3" to 86,
            "uTexScale" to 88,
            "uTextureEnabled" to 89,
            "uIconAtlasCols" to 90,
            "uIconAtlasRows" to 91,
            "uIconSize" to 92,
            "uIconOutlineEnabled" to 93,
            "uEdgeGradient" to 94,
            "uEdgeTune" to 95,
            "uEdgeBaseBorder" to 96,
            "uPerlinEnabled" to 97,
            "uPerlinScale" to 98,
            "uPerlinStrength" to 99,
            "uGemEnabled" to 100,
            "uMaskMode" to 101,
            "uMaskCount" to 102
        )
    )

    // SPRITE / TEXT cbuffer:
    // 0..15  : column_major float4x4 uViewProj
    // 16..31 : column_major float4x4 uMaskInv0
    // 32..47 : column_major float4x4 uMaskInv1
    // 48..63 : column_major float4x4 uMaskInv2
    // 64..79 : column_major float4x4 uMaskInv3
    // 80..83 : float4 uMaskTile01
    // 84..87 : float4 uMaskTile23
    // 88..91 : float4 uTint
    // 92..95 : float4 uSpriteMisc (x=uUseTexture, y=uFrame, z=uMaskMode, w=uMaskCount)
    val SPRITE = HlslCBufferLayout(
        sizeBytes = align16(96 * 4),
        floatOffsets = mapOf(
            "uViewProj" to 0,
            "uMaskInv0" to 16,
            "uMaskInv1" to 32,
            "uMaskInv2" to 48,
            "uMaskInv3" to 64,
            "uMaskTile0" to 80,
            "uMaskTile1" to 82,
            "uMaskTile2" to 84,
            "uMaskTile3" to 86,
            "uTint" to 88,
            "uUseTexture" to 92,
            "uFrame" to 93,
            "uMaskMode" to 94,
            "uMaskCount" to 95
        )
    )

    // TRAIL cbuffer:
    // 0..15 : column_major float4x4 uViewProj
    val TRAIL = HlslCBufferLayout(
        sizeBytes = align16(16 * 4),
        floatOffsets = mapOf("uViewProj" to 0)
    )

    // FLASH cbuffer:
    // 0..3 : float4 uColor
    val FLASH = HlslCBufferLayout(
        sizeBytes = align16(4 * 4),
        floatOffsets = mapOf("uColor" to 0)
    )

    // HOLD cbuffer:
    // 0..15  : column_major float4x4 uViewProj
    // 16..19 : float4 uOffsetAndMisc (xy=uOffset, z=uCompletion, w=uOpacity)
    // 20..23 : float4 uColor (xyz=uColor, w=pad)
    val HOLD = HlslCBufferLayout(
        sizeBytes = align16(24 * 4),
        floatOffsets = mapOf(
            "uViewProj" to 0,
            "uOffset" to 16,
            "uCompletion" to 18,
            "uOpacity" to 19,
            "uColor" to 20
        )
    )

    // DECO cbuffer:
    // 0..15   : column_major float4x4 uViewProj
    // 16..31  : column_major float4x4 uModel
    // 32..47  : column_major float4x4 uMaskInv0
    // 48..63  : column_major float4x4 uMaskInv1
    // 64..79  : column_major float4x4 uMaskInv2
    // 80..95  : column_major float4x4 uMaskInv3
    // 96..99  : float4 uMaskTile01
    // 100..103: float4 uMaskTile23
    // 104..107: float4 uColor
    // 108..111: float4 uTileAndVp (xy=uTileRepeat, zw=uViewportSize)
    // 112..115: float4 uDecoMisc (x=uBlendMode, y=uMaskMode, z=uMaskCount, w=pad)
    val DECO = HlslCBufferLayout(
        sizeBytes = align16(116 * 4),
        floatOffsets = mapOf(
            "uViewProj" to 0,
            "uModel" to 16,
            "uMaskInv0" to 32,
            "uMaskInv1" to 48,
            "uMaskInv2" to 64,
            "uMaskInv3" to 80,
            "uMaskTile0" to 96,
            "uMaskTile1" to 98,
            "uMaskTile2" to 100,
            "uMaskTile3" to 102,
            "uColor" to 104,
            "uTileRepeat" to 108,
            "uViewportSize" to 110,
            "uBlendMode" to 112,
            "uMaskMode" to 113,
            "uMaskCount" to 114
        )
    )

    // SCREEN_EFFECT cbuffer:
    // 0..3   : float4 uParam0
    // 4..7   : float4 uParam1
    // 8..11  : float4 uScreenMisc0 (xy=uSourceTexel, zw=uTile)
    // 12..15 : float4 uScreenMisc1 (xy=uScroll, z=uParam2, w=uPass)
    val SCREEN_EFFECT = HlslCBufferLayout(
        sizeBytes = align16(16 * 4),
        floatOffsets = mapOf(
            "uParam0" to 0,
            "uParam1" to 4,
            "uSourceTexel" to 8,
            "uTile" to 10,
            "uScroll" to 12,
            "uParam2" to 14,
            "uPass" to 15
        )
    )

    // FILTER cbuffer:
    // 0..3   : float4 uParam0
    // 4..7   : float4 uParam1
    // 8..11  : float4 uColor0
    // 12..15 : float4 uFilterMisc (xy=uScreenResolution, z=uTimeX, w=uIntensity)
    val FILTER = HlslCBufferLayout(
        sizeBytes = align16(16 * 4),
        floatOffsets = mapOf(
            "uParam0" to 0,
            "uParam1" to 4,
            "uColor0" to 8,
            "uScreenResolution" to 12,
            "uTimeX" to 14,
            "uIntensity" to 15
        )
    )

    // HUD cbuffer:
    // 0..3 : float4 uHudMisc (xy=uScreenSize, zw=pad)
    val HUD = HlslCBufferLayout(
        sizeBytes = align16(4 * 4),
        floatOffsets = mapOf("uScreenSize" to 0)
    )

    fun layoutFor(key: GfxPipelineKey): HlslCBufferLayout = when (key) {
        GfxPipelineKey.TILE -> TILE
        GfxPipelineKey.SPRITE, GfxPipelineKey.TEXT -> SPRITE
        GfxPipelineKey.TRAIL -> TRAIL
        GfxPipelineKey.FLASH -> FLASH
        GfxPipelineKey.HOLD -> HOLD
        GfxPipelineKey.DECO -> DECO
        GfxPipelineKey.SCREEN_EFFECT -> SCREEN_EFFECT
        GfxPipelineKey.FILTER -> FILTER
        GfxPipelineKey.HUD -> HUD
    }
}

/**
 * Complete HLSL Shader Model 5.0 (`vs_5_0` / `ps_5_0`) catalog mirroring [GlShaders]
 * for the Windows Direct3D 11 backend.
 *
 * Conventions:
 * - Vertex inputs use `TEXCOORD{location}` matching [GfxVertexAttribute.location].
 * - World-space clip Z is remapped from OpenGL `[-1, 1]` to D3D11 `[0, 1]`.
 * - Offscreen render target samples flip `v` via `sampleRT` so shader coordinates match OpenGL.
 */
object HlslShaders {

    fun shaderSources(key: GfxPipelineKey): Pair<String, String> = when (key) {
        GfxPipelineKey.TILE -> TILE_VS to TILE_PS
        GfxPipelineKey.SPRITE, GfxPipelineKey.TEXT -> SPRITE_VS to SPRITE_PS
        GfxPipelineKey.TRAIL -> TRAIL_VS to TRAIL_PS
        GfxPipelineKey.FLASH -> FLASH_VS to FLASH_PS
        GfxPipelineKey.HOLD -> HOLD_VS to HOLD_PS
        GfxPipelineKey.DECO -> DECO_VS to DECO_PS
        GfxPipelineKey.SCREEN_EFFECT -> FULLSCREEN_VS to SCREEN_EFFECT_PS
        GfxPipelineKey.FILTER -> FULLSCREEN_VS to HlslFilterShaders.fragmentSource("Passthrough")
        GfxPipelineKey.HUD -> HUD_VS to HUD_PS
    }

    fun filterVertexSource(): String = FULLSCREEN_VS

    private const val TILE_VS = """
cbuffer Params : register(b0) {
    column_major float4x4 uViewProj;
    column_major float4x4 uMaskInv0;
    column_major float4x4 uMaskInv1;
    column_major float4x4 uMaskInv2;
    column_major float4x4 uMaskInv3;
    float4 uMaskTile01;
    float4 uMaskTile23;
    float4 uTileMisc0;
    float4 uTileMisc1;
    float4 uTileMisc2;
    float4 uTileMisc3;
};
struct VSIn {
    float3 aPos : TEXCOORD0;
    float3 aColor : TEXCOORD1;
    float2 aUv : TEXCOORD2;
    float4 iModel0 : TEXCOORD3;
    float4 iModel1 : TEXCOORD4;
    float4 iModel2 : TEXCOORD5;
    float4 iModel3 : TEXCOORD6;
    float3 iColor : TEXCOORD7;
    float3 iBgColor : TEXCOORD8;
    float iOpacity : TEXCOORD9;
    float iTexSeed : TEXCOORD10;
    float iFloorIconType : TEXCOORD11;
    float iFloorIconAngle : TEXCOORD12;
    float iIconScale : TEXCOORD13;
};
struct VSOut {
    float4 pos : SV_Position;
    float3 vColor : TEXCOORD0;
    float3 vInstanceColor : TEXCOORD1;
    float3 vInstanceBgColor : TEXCOORD2;
    float vOpacity : TEXCOORD3;
    float vTexSeed : TEXCOORD4;
    float2 vWorldPosition : TEXCOORD5;
    float2 vUv : TEXCOORD6;
    float2 vIconLocalPos : TEXCOORD7;
    float vFloorIconType : TEXCOORD8;
    float vFloorIconAngle : TEXCOORD9;
    float vIconScale : TEXCOORD10;
};
VSOut VSMain(VSIn input) {
    VSOut o;
    float4 world = input.iModel0 * input.aPos.x + input.iModel1 * input.aPos.y + input.iModel2 * input.aPos.z + input.iModel3;
    float4 clip = mul(uViewProj, world);
    clip.z = clip.z * 0.5 + 0.5 * clip.w;
    o.pos = clip;
    o.vColor = input.aColor;
    o.vInstanceColor = input.iColor;
    o.vInstanceBgColor = input.iBgColor;
    o.vOpacity = input.iOpacity;
    o.vTexSeed = input.iTexSeed;
    o.vWorldPosition = world.xy;
    o.vUv = input.aUv;
    o.vIconLocalPos = input.aPos.xy;
    o.vFloorIconType = input.iFloorIconType;
    o.vFloorIconAngle = input.iFloorIconAngle;
    o.vIconScale = input.iIconScale;
    return o;
}
"""

    private const val TILE_PS = """
cbuffer Params : register(b0) {
    column_major float4x4 uViewProj;
    column_major float4x4 uMaskInv0;
    column_major float4x4 uMaskInv1;
    column_major float4x4 uMaskInv2;
    column_major float4x4 uMaskInv3;
    float4 uMaskTile01;
    float4 uMaskTile23;
    float4 uTileMisc0;
    float4 uTileMisc1;
    float4 uTileMisc2;
    float4 uTileMisc3;
};
Texture2D uTileTexture : register(t0);
SamplerState uTileTextureSamp : register(s0);
Texture2D uIconAtlas : register(t1);
SamplerState uIconAtlasSamp : register(s1);
Texture2D uTrackEdge : register(t2);
SamplerState uTrackEdgeSamp : register(s2);
Texture2D uPerlinTexture : register(t3);
SamplerState uPerlinTextureSamp : register(s3);
Texture2D uIconOutlineAtlas : register(t4);
SamplerState uIconOutlineAtlasSamp : register(s4);
Texture2D uGemTexture : register(t5);
SamplerState uGemTextureSamp : register(s5);
Texture2D uMaskTex0 : register(t6);
SamplerState uMaskTex0Samp : register(s6);
Texture2D uMaskTex1 : register(t7);
SamplerState uMaskTex1Samp : register(s7);
Texture2D uMaskTex2 : register(t8);
SamplerState uMaskTex2Samp : register(s8);
Texture2D uMaskTex3 : register(t9);
SamplerState uMaskTex3Samp : register(s9);

struct PSIn {
    float4 pos : SV_Position;
    float3 vColor : TEXCOORD0;
    float3 vInstanceColor : TEXCOORD1;
    float3 vInstanceBgColor : TEXCOORD2;
    float vOpacity : TEXCOORD3;
    float vTexSeed : TEXCOORD4;
    float2 vWorldPosition : TEXCOORD5;
    float2 vUv : TEXCOORD6;
    float2 vIconLocalPos : TEXCOORD7;
    float vFloorIconType : TEXCOORD8;
    float vFloorIconAngle : TEXCOORD9;
    float vIconScale : TEXCOORD10;
};

bool hitMaskTile(Texture2D tex, SamplerState samp, column_major float4x4 invMat, float2 tileRep, float2 worldPos) {
    float2 lp = mul(invMat, float4(worldPos, 0.0, 1.0)).xy + 0.5;
    if (lp.x < 0.0 || lp.x > 1.0 || lp.y < 0.0 || lp.y > 1.0) return false;
    return tex.Sample(samp, frac(lp * tileRep)).a > 0.2;
}
float3 safePow(float3 c, float exponent) {
    float3 p = pow(max(c, float3(0.00001, 0.00001, 0.00001)), float3(exponent, exponent, exponent));
    return float3(c.r > 0.0 ? p.r : 0.0, c.g > 0.0 ? p.g : 0.0, c.b > 0.0 ? p.b : 0.0);
}
float3 srgbToLinear(float3 c) { return safePow(c, 2.2); }
float3 linearToSrgb(float3 c) { return safePow(c, 1.0 / 2.2); }

float4 PSMain(PSIn input) : SV_Target {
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

    if (input.vOpacity < 0.005) discard;
    if (uMaskMode > 0.5 && uMaskCount > 0.5) {
        bool masked = false;
        if (uMaskCount > 0.5) masked = masked || hitMaskTile(uMaskTex0, uMaskTex0Samp, uMaskInv0, uMaskTile01.xy, input.vWorldPosition);
        if (uMaskCount > 1.5) masked = masked || hitMaskTile(uMaskTex1, uMaskTex1Samp, uMaskInv1, uMaskTile01.zw, input.vWorldPosition);
        if (uMaskCount > 2.5) masked = masked || hitMaskTile(uMaskTex2, uMaskTex2Samp, uMaskInv2, uMaskTile23.xy, input.vWorldPosition);
        if (uMaskCount > 3.5) masked = masked || hitMaskTile(uMaskTex3, uMaskTex3Samp, uMaskInv3, uMaskTile23.zw, input.vWorldPosition);
        if (uMaskMode < 1.5 && !masked) discard;
        if (uMaskMode > 1.5 && masked) discard;
    }
    float3 instColor = srgbToLinear(input.vInstanceColor);
    float3 instBgColor = srgbToLinear(input.vInstanceBgColor);
    float3 color;
    float outAlpha = input.vOpacity;
    if (uGemEnabled > 0.5) {
        float4 gemTex = uGemTexture.Sample(uGemTextureSamp, clamp(input.vUv, 0.0, 1.0));
        if (gemTex.a < 0.02) discard;
        color = instColor * srgbToLinear(gemTex.rgb);
        outAlpha *= gemTex.a;
    } else if (uEdgeGradient > 0.5) {
        float3 baseCol = lerp(instColor, instBgColor, uEdgeBaseBorder);
        float3 edge = srgbToLinear(uTrackEdge.Sample(uTrackEdgeSamp, float2(0.5, clamp(input.vUv.y, 0.0, 1.0))).rgb);
        float3 border = edge * uEdgeTune;
        if (uPerlinEnabled > 0.5) {
            float2 pUv = float2(frac(input.vTexSeed * 0.37), frac(input.vTexSeed * 0.73)) + input.vIconLocalPos * uPerlinScale;
            float perlin = srgbToLinear(uPerlinTexture.Sample(uPerlinTextureSamp, pUv).rgb).r * uPerlinStrength;
            float p3 = perlin * perlin * perlin;
            border = border + float3(p3, p3, p3);
        }
        color = baseCol * min(border, float3(1.0, 1.0, 1.0));
    } else {
        color = lerp(instBgColor, instColor, input.vColor.r);
    }
    if (uGemEnabled < 0.5 && input.vTexSeed > 0.5 && uTextureEnabled > 0.5) {
        float2 uv = input.vIconLocalPos * uTexScale;
        float angle = input.vTexSeed * 6.2831853;
        float c = cos(angle);
        float s = sin(angle);
        uv = float2(uv.x * c - uv.y * s, uv.x * s + uv.y * c);
        uv += float2(frac(input.vTexSeed * 0.37), frac(input.vTexSeed * 0.13));
        float4 texColor = uTileTexture.Sample(uTileTextureSamp, uv);
        if (texColor.a < 0.05) discard;
        color *= srgbToLinear(texColor.rgb);
    }
    float rawIcon = floor(input.vFloorIconType + 0.5);
    bool drawOutline = rawIcon >= 100.0;
    float iconId = drawOutline ? (rawIcon - 100.0) : rawIcon;
    if (iconId > 0.5 && uIconSize > 0.0) {
        float iconAngle = -input.vFloorIconAngle;
        float c = cos(iconAngle);
        float s = sin(iconAngle);
        float2 rotatedPos = float2(
            input.vIconLocalPos.x * c - input.vIconLocalPos.y * s,
            input.vIconLocalPos.x * s + input.vIconLocalPos.y * c
        );
        if (input.vIconScale < 0.0) rotatedPos.x = -rotatedPos.x;
        float2 localUv = rotatedPos / (uIconSize * max(abs(input.vIconScale), 0.0001)) + 0.5;
        if (localUv.x >= 0.0 && localUv.x <= 1.0 && localUv.y >= 0.0 && localUv.y <= 1.0) {
            float cols = max(uIconAtlasCols, 1.0);
            float rows = max(uIconAtlasRows, 1.0);
            float idx = iconId - 1.0;
            float col = idx - cols * floor(idx / cols);
            float row = floor(idx / cols);
            float2 cellUv = clamp(localUv, 0.004, 0.996);
            float2 atlasUv = float2((col + cellUv.x) / cols, ((rows - 1.0 - row) + cellUv.y) / rows);
            if (drawOutline && uIconOutlineEnabled > 0.5) {
                float4 outlineTex = uIconOutlineAtlas.Sample(uIconOutlineAtlasSamp, atlasUv);
                if (outlineTex.a > 0.005) {
                    color = lerp(color, srgbToLinear(outlineTex.rgb), outlineTex.a);
                }
            }
            float4 iconColor = uIconAtlas.Sample(uIconAtlasSamp, atlasUv);
            if (iconColor.a > 0.005) {
                color = lerp(color, srgbToLinear(iconColor.rgb), iconColor.a);
            }
        }
    }
    return float4(linearToSrgb(color), outAlpha);
}
"""

    private const val SPRITE_VS = """
cbuffer Params : register(b0) {
    column_major float4x4 uViewProj;
    column_major float4x4 uMaskInv0;
    column_major float4x4 uMaskInv1;
    column_major float4x4 uMaskInv2;
    column_major float4x4 uMaskInv3;
    float4 uMaskTile01;
    float4 uMaskTile23;
    float4 uTint;
    float4 uSpriteMisc;
};
struct VSIn {
    float3 aPos : TEXCOORD0;
    float2 aUv : TEXCOORD1;
    float4 iModel0 : TEXCOORD2;
    float4 iModel1 : TEXCOORD3;
    float4 iModel2 : TEXCOORD4;
    float4 iModel3 : TEXCOORD5;
    float4 iColor : TEXCOORD6;
};
struct VSOut {
    float4 pos : SV_Position;
    float2 vUv : TEXCOORD0;
    float4 vColor : TEXCOORD1;
    float2 vWorldPos : TEXCOORD2;
};
VSOut VSMain(VSIn input) {
    VSOut o;
    float4 wp = input.iModel0 * input.aPos.x + input.iModel1 * input.aPos.y + input.iModel2 * input.aPos.z + input.iModel3;
    float4 clip = mul(uViewProj, wp);
    clip.z = clip.z * 0.5 + 0.5 * clip.w;
    o.pos = clip;
    o.vUv = input.aUv;
    o.vColor = input.iColor;
    o.vWorldPos = wp.xy;
    return o;
}
"""

    private const val SPRITE_PS = """
cbuffer Params : register(b0) {
    column_major float4x4 uViewProj;
    column_major float4x4 uMaskInv0;
    column_major float4x4 uMaskInv1;
    column_major float4x4 uMaskInv2;
    column_major float4x4 uMaskInv3;
    float4 uMaskTile01;
    float4 uMaskTile23;
    float4 uTint;
    float4 uSpriteMisc;
};
Texture2D uPlanetTexture : register(t0);
SamplerState uPlanetTextureSamp : register(s0);
Texture2D uMaskTex0 : register(t2);
SamplerState uMaskTex0Samp : register(s2);
Texture2D uMaskTex1 : register(t3);
SamplerState uMaskTex1Samp : register(s3);
Texture2D uMaskTex2 : register(t4);
SamplerState uMaskTex2Samp : register(s4);
Texture2D uMaskTex3 : register(t5);
SamplerState uMaskTex3Samp : register(s5);

struct PSIn {
    float4 pos : SV_Position;
    float2 vUv : TEXCOORD0;
    float4 vColor : TEXCOORD1;
    float2 vWorldPos : TEXCOORD2;
};

bool hitMaskSprite(Texture2D tex, SamplerState samp, column_major float4x4 invMat, float2 tileRep, float2 worldPos) {
    float2 lp = mul(invMat, float4(worldPos, 0.0, 1.0)).xy + 0.5;
    if (lp.x < 0.0 || lp.x > 1.0 || lp.y < 0.0 || lp.y > 1.0) return false;
    return tex.Sample(samp, frac(lp * tileRep)).a > 0.2;
}

float4 PSMain(PSIn input) : SV_Target {
    float uUseTexture = uSpriteMisc.x;
    float uFrame = uSpriteMisc.y;
    float uMaskMode = uSpriteMisc.z;
    float uMaskCount = uSpriteMisc.w;
    if (uMaskMode > 0.5 && uMaskCount > 0.5) {
        bool masked = false;
        if (uMaskCount > 0.5) masked = masked || hitMaskSprite(uMaskTex0, uMaskTex0Samp, uMaskInv0, uMaskTile01.xy, input.vWorldPos);
        if (uMaskCount > 1.5) masked = masked || hitMaskSprite(uMaskTex1, uMaskTex1Samp, uMaskInv1, uMaskTile01.zw, input.vWorldPos);
        if (uMaskCount > 2.5) masked = masked || hitMaskSprite(uMaskTex2, uMaskTex2Samp, uMaskInv2, uMaskTile23.xy, input.vWorldPos);
        if (uMaskCount > 3.5) masked = masked || hitMaskSprite(uMaskTex3, uMaskTex3Samp, uMaskInv3, uMaskTile23.zw, input.vWorldPos);
        if (uMaskMode < 1.5 && !masked) discard;
        if (uMaskMode > 1.5 && masked) discard;
    }
    if (uUseTexture > 0.5) {
        float2 uv = float2(input.vUv.x / 11.0 + uFrame / 11.0, input.vUv.y);
        float4 tex = uPlanetTexture.Sample(uPlanetTextureSamp, uv);
        if (tex.a < 0.01) discard;
        return float4(tex.rgb * uTint.rgb * input.vColor.rgb, tex.a * input.vColor.a);
    }
    float2 centered = input.vUv * 2.0 - 1.0;
    float d = length(centered);
    float body = 1.0 - smoothstep(0.86, 1.0, d);
    float glow = exp(-d * d * 3.0) * 0.35;
    float alpha = clamp(body + glow * (1.0 - body), 0.0, 1.0);
    if (alpha <= 0.004) discard;
    float3 color = input.vColor.rgb * (0.85 + 0.15 * body);
    return float4(color, alpha * input.vColor.a);
}
"""

    private const val TRAIL_VS = """
cbuffer Params : register(b0) {
    column_major float4x4 uViewProj;
};
struct VSIn {
    float3 aPos : TEXCOORD0;
    float4 aColor : TEXCOORD1;
    float2 aUv : TEXCOORD2;
};
struct VSOut {
    float4 pos : SV_Position;
    float4 vColor : TEXCOORD0;
    float2 vUv : TEXCOORD1;
};
VSOut VSMain(VSIn input) {
    VSOut o;
    float4 clip = mul(uViewProj, float4(input.aPos, 1.0));
    clip.z = clip.z * 0.5 + 0.5 * clip.w;
    o.pos = clip;
    o.vColor = input.aColor;
    o.vUv = input.aUv;
    return o;
}
"""

    private const val TRAIL_PS = """
struct PSIn {
    float4 pos : SV_Position;
    float4 vColor : TEXCOORD0;
    float2 vUv : TEXCOORD1;
};
float4 PSMain(PSIn input) : SV_Target {
    float2 centered = input.vUv * 2.0 - 1.0;
    float dist = length(centered);
    float gaussian = exp(-dist * dist * 2.05);
    float feather = 1.0 - smoothstep(0.68, 1.16, dist);
    float cloudNoise = 0.88 + 0.07 * sin(input.vUv.x * 17.0 + input.vUv.y * 31.0)
                            + 0.05 * sin(input.vUv.x * 43.0 - input.vUv.y * 19.0);
    float softAlpha = gaussian * feather * cloudNoise;
    float alpha = input.vColor.a * softAlpha;
    if (alpha <= 0.0005) discard;
    return float4(input.vColor.rgb * alpha, alpha);
}
"""

    private const val FLASH_VS = """
struct VSIn {
    float3 aPos : TEXCOORD0;
};
float4 VSMain(VSIn input) : SV_Position {
    return float4(input.aPos.xy, 0.5, 1.0);
}
"""

    private const val FLASH_PS = """
cbuffer Params : register(b0) {
    float4 uColor;
};
float4 PSMain(float4 pos : SV_Position) : SV_Target {
    return uColor;
}
"""

    private const val HOLD_VS = """
cbuffer Params : register(b0) {
    column_major float4x4 uViewProj;
    float4 uOffsetAndMisc;
    float4 uColor;
};
struct VSIn {
    float3 aPos : TEXCOORD0;
    float2 aUv : TEXCOORD1;
};
struct VSOut {
    float4 pos : SV_Position;
    float2 vUv : TEXCOORD0;
};
VSOut VSMain(VSIn input) {
    VSOut o;
    float4 clip = mul(uViewProj, float4(input.aPos.xy + uOffsetAndMisc.xy, input.aPos.z, 1.0));
    clip.z = clip.z * 0.5 + 0.5 * clip.w;
    o.pos = clip;
    o.vUv = input.aUv;
    return o;
}
"""

    private const val HOLD_PS = """
cbuffer Params : register(b0) {
    column_major float4x4 uViewProj;
    float4 uOffsetAndMisc;
    float4 uColor;
};
Texture2D uMap : register(t0);
SamplerState uMapSamp : register(s0);
struct PSIn {
    float4 pos : SV_Position;
    float2 vUv : TEXCOORD0;
};
float4 PSMain(PSIn input) : SV_Target {
    float uCompletion = uOffsetAndMisc.z;
    float uOpacity = uOffsetAndMisc.w;
    float4 tex = uMap.Sample(uMapSamp, input.vUv);
    float filled = input.vUv.y <= uCompletion ? 1.0 : 0.0;
    float3 baseCol = tex.rgb;
    float3 col = baseCol * lerp(0.55, 1.15, filled);
    col = lerp(col, col * uColor.rgb, 0.35 * filled);
    float core = 1.0 - smoothstep(0.0, 0.4, abs(input.vUv.x - 0.5));
    col = lerp(col, float3(1.0, 1.0, 1.0), core * lerp(0.25, 0.5, filled));
    float a = tex.a * uOpacity;
    if (a <= 0.003) discard;
    return float4(col, a);
}
"""

    private const val DECO_VS = """
cbuffer Params : register(b0) {
    column_major float4x4 uViewProj;
    column_major float4x4 uModel;
    column_major float4x4 uMaskInv0;
    column_major float4x4 uMaskInv1;
    column_major float4x4 uMaskInv2;
    column_major float4x4 uMaskInv3;
    float4 uMaskTile01;
    float4 uMaskTile23;
    float4 uColor;
    float4 uTileAndVp;
    float4 uDecoMisc;
};
struct VSIn {
    float3 aPos : TEXCOORD0;
    float2 aUv : TEXCOORD1;
};
struct VSOut {
    float4 pos : SV_Position;
    float2 vUv : TEXCOORD0;
    float2 vWorldPos : TEXCOORD1;
};
VSOut VSMain(VSIn input) {
    VSOut o;
    float4 wp = mul(uModel, float4(input.aPos, 1.0));
    float4 clip = mul(uViewProj, wp);
    clip.z = clip.z * 0.5 + 0.5 * clip.w;
    o.pos = clip;
    o.vUv = input.aUv;
    o.vWorldPos = wp.xy;
    return o;
}
"""

    private const val DECO_PS = """
cbuffer Params : register(b0) {
    column_major float4x4 uViewProj;
    column_major float4x4 uModel;
    column_major float4x4 uMaskInv0;
    column_major float4x4 uMaskInv1;
    column_major float4x4 uMaskInv2;
    column_major float4x4 uMaskInv3;
    float4 uMaskTile01;
    float4 uMaskTile23;
    float4 uColor;
    float4 uTileAndVp;
    float4 uDecoMisc;
};
Texture2D uMap : register(t0);
SamplerState uMapSamp : register(s0);
Texture2D uBgTex : register(t1);
SamplerState uBgTexSamp : register(s1);
Texture2D uMaskTex0 : register(t2);
SamplerState uMaskTex0Samp : register(s2);
Texture2D uMaskTex1 : register(t3);
SamplerState uMaskTex1Samp : register(s3);
Texture2D uMaskTex2 : register(t4);
SamplerState uMaskTex2Samp : register(s4);
Texture2D uMaskTex3 : register(t5);
SamplerState uMaskTex3Samp : register(s5);

struct PSIn {
    float4 pos : SV_Position;
    float2 vUv : TEXCOORD0;
    float2 vWorldPos : TEXCOORD1;
};

bool hitMask(Texture2D tex, SamplerState samp, column_major float4x4 invMat, float2 tileRep, float2 worldPos) {
    float2 lp = mul(invMat, float4(worldPos, 0.0, 1.0)).xy + 0.5;
    if (lp.x < 0.0 || lp.x > 1.0 || lp.y < 0.0 || lp.y > 1.0) return false;
    return tex.Sample(samp, frac(lp * tileRep)).a > 0.2;
}

float4 PSMain(PSIn input) : SV_Target {
    float2 uTileRepeat = uTileAndVp.xy;
    float2 uViewportSize = uTileAndVp.zw;
    float uBlendMode = uDecoMisc.x;
    float uMaskMode = uDecoMisc.y;
    float uMaskCount = uDecoMisc.z;

    float2 scaledUv = input.vUv * max(uTileRepeat, float2(0.001, 0.001));
    float2 uv = float2(
        uTileRepeat.x <= 1.0001 ? clamp(scaledUv.x, 0.0, 1.0) : frac(scaledUv.x),
        uTileRepeat.y <= 1.0001 ? clamp(scaledUv.y, 0.0, 1.0) : frac(scaledUv.y)
    );
    float4 tex = uMap.Sample(uMapSamp, uv) * uColor;
    if (uMaskMode > 0.5 && uMaskCount > 0.5) {
        bool masked = false;
        if (uMaskCount > 0.5) masked = masked || hitMask(uMaskTex0, uMaskTex0Samp, uMaskInv0, uMaskTile01.xy, input.vWorldPos);
        if (uMaskCount > 1.5) masked = masked || hitMask(uMaskTex1, uMaskTex1Samp, uMaskInv1, uMaskTile01.zw, input.vWorldPos);
        if (uMaskCount > 2.5) masked = masked || hitMask(uMaskTex2, uMaskTex2Samp, uMaskInv2, uMaskTile23.xy, input.vWorldPos);
        if (uMaskCount > 3.5) masked = masked || hitMask(uMaskTex3, uMaskTex3Samp, uMaskInv3, uMaskTile23.zw, input.vWorldPos);
        if (uMaskMode < 1.5 && !masked) discard;
        if (uMaskMode > 1.5 && masked) discard;
    }
    if (tex.a <= 0.002) discard;

    int bm = (int)(uBlendMode + 0.5);
    if (bm == 1 || bm == 2) {
        return float4(tex.rgb * tex.a, 0.0);
    } else if (bm == 6) {
        return float4(lerp(float3(1.0, 1.0, 1.0), tex.rgb, tex.a), 1.0);
    } else if (bm == 3 || bm == 4 || bm == 5) {
        float2 suv = clamp(input.pos.xy / max(uViewportSize, float2(1.0, 1.0)), 0.0, 1.0);
        float3 dst = uBgTex.Sample(uBgTexSamp, suv).rgb;
        float3 b = tex.rgb;
        float3 res;
        if (bm == 3) {
            res = float3(
                dst.r > 0.5 ? 1.0 - 2.0 * (1.0 - dst.r) * (1.0 - b.r) : 2.0 * dst.r * b.r,
                dst.g > 0.5 ? 1.0 - 2.0 * (1.0 - dst.g) * (1.0 - b.g) : 2.0 * dst.g * b.g,
                dst.b > 0.5 ? 1.0 - 2.0 * (1.0 - dst.b) * (1.0 - b.b) : 2.0 * dst.b * b.b
            );
        } else if (bm == 4) {
            res = (1.0 - dst) * dst * b + dst * (1.0 - (1.0 - dst) * (1.0 - b));
        } else {
            res = abs(dst - b);
        }
        return float4(lerp(dst, res, tex.a), 1.0);
    }
    return float4(tex.rgb * tex.a, tex.a);
}
"""

    internal const val FULLSCREEN_VS = """
struct VSIn {
    float3 aPos : TEXCOORD0;
    float2 aUv : TEXCOORD1;
};
struct VSOut {
    float4 pos : SV_Position;
    float2 vUv : TEXCOORD0;
};
VSOut VSMain(VSIn input) {
    VSOut o;
    o.pos = float4(input.aPos.xy, 0.5, 1.0);
    o.vUv = input.aUv;
    return o;
}
"""

    private const val SCREEN_EFFECT_PS = """
cbuffer Params : register(b0) {
    float4 uParam0;
    float4 uParam1;
    float4 uScreenMisc0;
    float4 uScreenMisc1;
};
Texture2D uSourceTex : register(t0);
SamplerState uSourceTexSamp : register(s0);
Texture2D uBloomTex : register(t1);
SamplerState uBloomTexSamp : register(s1);

struct PSIn {
    float4 pos : SV_Position;
    float2 vUv : TEXCOORD0;
};

float4 sampleRT(Texture2D tex, SamplerState samp, float2 uv) {
    return tex.Sample(samp, float2(uv.x, 1.0 - uv.y));
}

float4 blur5(float2 uv, float2 sourceTexel) {
    float2 a = sourceTexel * uParam0.xy;
    float2 b = sourceTexel * uParam0.zw;
    float4 center = sampleRT(uSourceTex, uSourceTexSamp, clamp(uv, 0.0, 1.0));
    float4 sum = sampleRT(uSourceTex, uSourceTexSamp, clamp(uv + a, 0.0, 1.0))
               + sampleRT(uSourceTex, uSourceTexSamp, clamp(uv - a, 0.0, 1.0))
               + sampleRT(uSourceTex, uSourceTexSamp, clamp(uv + b, 0.0, 1.0))
               + sampleRT(uSourceTex, uSourceTexSamp, clamp(uv - b, 0.0, 1.0));
    return 0.182 * center + 0.2045 * sum;
}

float4 PSMain(PSIn input) : SV_Target {
    float2 uSourceTexel = uScreenMisc0.xy;
    float2 uTile = uScreenMisc0.zw;
    float2 uScroll = uScreenMisc1.xy;
    float uParam2 = uScreenMisc1.z;
    int passIdx = (int)(uScreenMisc1.w + 0.5);
    float2 vUv = input.vUv;
    if (passIdx == 0) {
        return sampleRT(uSourceTex, uSourceTexSamp, frac(vUv * max(uTile, float2(0.001, 0.001))));
    } else if (passIdx == 1) {
        return sampleRT(uSourceTex, uSourceTexSamp, frac(vUv + uScroll));
    } else if (passIdx == 2) {
        float4 col = clamp(sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv, 0.0, 1.0)), 0.0, 1.0);
        float lum = dot(col.rgb, float3(0.3, 0.59, 0.11));
        return lum < uParam2 ? float4(0.0, 0.0, 0.0, 0.0) : col;
    } else if (passIdx == 3) {
        return blur5(vUv, uSourceTexel);
    } else if (passIdx == 4) {
        float4 center = sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv, 0.0, 1.0));
        float4 blurred = blur5(vUv, uSourceTexel);
        return lerp(center, blurred, uParam2);
    } else if (passIdx == 5) {
        float4 col = clamp(sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv, 0.0, 1.0)), 0.0, 1.0);
        float4 bloom = sampleRT(uBloomTex, uBloomTexSamp, clamp(vUv, 0.0, 1.0)) * uParam1 * uParam0.x;
        return col + bloom;
    }
    return sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv, 0.0, 1.0));
}
"""

    private const val HUD_VS = """
cbuffer Params : register(b0) {
    float4 uHudMisc;
};
struct VSIn {
    float2 aPos : TEXCOORD0;
    float2 aUv : TEXCOORD1;
    float4 aColor : TEXCOORD2;
};
struct VSOut {
    float4 pos : SV_Position;
    float2 vUv : TEXCOORD0;
    float4 vColor : TEXCOORD1;
};
VSOut VSMain(VSIn input) {
    VSOut o;
    float2 ndc = (input.aPos / max(uHudMisc.xy, float2(1.0, 1.0))) * 2.0 - 1.0;
    ndc.y = -ndc.y;
    o.pos = float4(ndc, 0.5, 1.0);
    o.vUv = input.aUv;
    o.vColor = input.aColor;
    return o;
}
"""

    private const val HUD_PS = """
Texture2D uFontTex : register(t0);
SamplerState uFontTexSamp : register(s0);
struct PSIn {
    float4 pos : SV_Position;
    float2 vUv : TEXCOORD0;
    float4 vColor : TEXCOORD1;
};
float4 PSMain(PSIn input) : SV_Target {
    float alpha = uFontTex.Sample(uFontTexSamp, input.vUv).a;
    if (alpha < 0.01) discard;
    return float4(input.vColor.rgb, input.vColor.a * alpha);
}
"""
}

/**
 * HLSL Shader Model 5.0 post-processing fragment shaders covering all keys in
 * [GlFilterShaders.ALL_FILTER_KEYS].
 */
object HlslFilterShaders {

    fun fragmentSource(key: String): String = when (key) {
        "Grayscale" -> frag("""
            float lum = dot(c.rgb, float3(0.299, 0.587, 0.114));
            float k = clamp(uParam0.x, 0.0, 1.0);
            return float4(lerp(c.rgb, float3(lum, lum, lum), k), c.a);
        """)
        "Sepia" -> frag("""
            float3 sep = float3(
                dot(c.rgb, float3(0.393, 0.769, 0.189)),
                dot(c.rgb, float3(0.349, 0.686, 0.168)),
                dot(c.rgb, float3(0.272, 0.534, 0.131))
            );
            float k = clamp(uParam0.x, 0.0, 1.0);
            return float4(lerp(c.rgb, clamp(sep, 0.0, 1.0), k), c.a);
        """)
        "Invert" -> frag("""
            float k = clamp(uParam0.x, 0.0, 1.0);
            return float4(lerp(c.rgb, 1.0 - c.rgb, k), c.a);
        """)
        "Contrast" -> frag("""
            float ct = clamp(uParam0.x, -10.0, 10.0);
            return float4(clamp((c.rgb - 0.5) * ct + 0.5, 0.0, 1.0), c.a);
        """)
        "BrightContrastSat" -> frag("""
            float br = clamp(uParam0.x, 0.0, 10.0);
            float sat = clamp(uParam0.y, -10.0, 10.0);
            float ct = clamp(uParam0.z, -10.0, 10.0);
            float3 rgb = c.rgb * br;
            float lum = dot(rgb, float3(0.299, 0.587, 0.114));
            rgb = lerp(float3(lum, lum, lum), rgb, sat);
            rgb = (rgb - 0.5) * ct + 0.5;
            return float4(clamp(rgb, 0.0, 1.0), c.a);
        """)
        "ColorRGB" -> frag("""
            float3 fx = clamp(c.rgb * uColor0.rgb + uParam0.xyz, 0.0, 1.0);
            return float4(lerp(c.rgb, fx, clamp(uColor0.a, 0.0, 1.0)), c.a);
        """)
        "AdjustColorRGB" -> frag("""
            return float4(clamp(c.rgb + uParam0.xyz, 0.0, 1.0), c.a);
        """)
        "Posterize" -> frag("""
            float levels = max(2.0, uParam0.x);
            float3 p = floor(c.rgb * levels) / levels;
            return float4(lerp(c.rgb, clamp(p, 0.0, 1.0), clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "Aberration" -> frag("""
            float off = clamp(uParam0.x, -0.15, 0.15);
            float r = sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + float2(off, 0.0), 0.0, 1.0)).r;
            float g = c.g;
            float b = sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv - float2(off, 0.0), 0.0, 1.0)).b;
            return float4(r, g, b, c.a);
        """)
        "Pixelate" -> frag("""
            float px = max(0.0, uParam0.x);
            if (px <= 0.05) {
                return c;
            }
            float2 res = max(float2(1.0, 1.0), uScreenResolution);
            float aspect = max(0.2, res.x / res.y);
            float sx = max(0.5, px * max(0.25, uParam0.y));
            float sy = max(0.5, px * max(0.25, uParam0.z));
            float2 grid = max(float2(4.0, 4.0), float2(512.0 / sx, (512.0 / aspect) / sy));
            float2 uv2 = (floor(vUv * grid) + 0.5) / grid;
            return float4(sampleRT(uSourceTex, uSourceTexSamp, clamp(uv2, 0.0, 1.0)).rgb, c.a);
        """)
        "Handheld" -> frag("""
            float2 grid = float2(240.0, 180.0);
            float2 uv = (floor(vUv * grid) + 0.5) / grid;
            float3 col = sampleRT(uSourceTex, uSourceTexSamp, uv).rgb;
            float lum = clamp(dot(col, float3(0.299, 0.587, 0.114)) + uParam0.x * 0.2, 0.0, 1.0);
            float q = floor(lum * 3.999) / 3.0;
            float3 pal = lerp(float3(0.06, 0.22, 0.06), float3(0.61, 0.74, 0.06), q);
            return float4(lerp(c.rgb, pal, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "Arcade" -> frag("""
            float2 uv = vUv * 2.0 - 1.0;
            uv *= 1.0 + 0.04 * dot(uv, uv);
            float2 suv = uv * 0.5 + 0.5;
            float3 fx;
            if (suv.x < 0.0 || suv.x > 1.0 || suv.y < 0.0 || suv.y > 1.0) {
                fx = float3(0.0, 0.0, 0.0);
            } else {
                float scan = 0.94 + 0.06 * sin(fragCoord.y * 1.5707963);
                float r = sampleRT(uSourceTex, uSourceTexSamp, clamp(suv + float2(0.0012, 0.0), 0.0, 1.0)).r;
                float g = sampleRT(uSourceTex, uSourceTexSamp, suv).g;
                float b = sampleRT(uSourceTex, uSourceTexSamp, clamp(suv - float2(0.0012, 0.0), 0.0, 1.0)).b;
                float vig = clamp(1.0 - dot(uv, uv) * 0.16, 0.60, 1.0);
                fx = float3(r, g, b) * scan * vig;
            }
            return float4(lerp(c.rgb, fx, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "LED" -> frag("""
            float rawSize = uParam0.x;
            float inten = clamp(uIntensity, 0.0, 1.0);
            if (rawSize <= 0.05 || inten <= 0.001) {
                return c;
            }
            float resScale = max(1.0, uScreenResolution.y / 720.0);
            float size = clamp(rawSize, 2.0, 24.0) * resScale;
            float2 res = max(float2(1.0, 1.0), uScreenResolution);
            float2 cellCoord = floor(fragCoord / size);
            float2 gv = frac(fragCoord / size) - 0.5;
            float2 suv = (cellCoord + 0.5) * size / res;
            float3 col = sampleRT(uSourceTex, uSourceTexSamp, clamp(suv, 0.0, 1.0)).rgb;
            float mask = 1.0 - glslSmoothstep(0.30, 0.52, length(gv));
            float3 fx = col * lerp(0.82, 1.04, mask);
            return float4(lerp(c.rgb, fx, inten), c.a);
        """)
        "EightiesTV" -> frag("""
            float lineVal = sin(fragCoord.y * 1.0471976 + uTimeX * 6.0);
            float wob = sin(vUv.y * 14.0 + uTimeX * 5.0) * 0.0010;
            float2 uv = clamp(float2(vUv.x + wob, vUv.y), 0.0, 1.0);
            float r = sampleRT(uSourceTex, uSourceTexSamp, clamp(uv + float2(0.0012, 0.0), 0.0, 1.0)).r;
            float g = sampleRT(uSourceTex, uSourceTexSamp, uv).g;
            float b = sampleRT(uSourceTex, uSourceTexSamp, clamp(uv - float2(0.0012, 0.0), 0.0, 1.0)).b;
            float3 col = float3(r, g, b) * (0.96 + 0.04 * lineVal);
            return float4(lerp(c.rgb, col, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "Scanline" -> frag("""
            float period = max(2.0, floor(max(1.0, uScreenResolution.y / 360.0) * 2.0));
            float phase = glslMod(fragCoord.y, period) / period;
            float lineVal = 0.88 + 0.12 * cos(phase * 6.2831853);
            float3 fx = c.rgb * lineVal;
            return float4(lerp(c.rgb, fx, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "FiftiesTV" -> frag("""
            float jit = (hash12(float2(floor(uTimeX * 24.0), 1.0)) - 0.5) * 0.0022;
            float2 uv = clamp(vUv + float2(jit * 0.5, jit), 0.0, 1.0);
            float3 col = sampleRT(uSourceTex, uSourceTexSamp, uv).rgb;
            float lum = dot(col, float3(0.299, 0.587, 0.114));
            float n = (hash12(vUv * 400.0 + uTimeX * 37.0) - 0.5) * 0.045;
            float vig = clamp(1.0 - length(vUv - 0.5) * 0.45, 0.65, 1.0);
            float3 fx = clamp(float3(lum * 1.03, lum * 0.98, lum * 0.90) * vig + n, 0.0, 1.0);
            return float4(lerp(c.rgb, fx, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "VHS" -> frag("""
            float track = clamp(uParam0.x, 0.0, 1.5);
            float band = glslSmoothstep(0.0, 0.15, abs(sin(vUv.y * 5.0 - uTimeX * 1.8)));
            float jitter = (hash12(float2(floor(vUv.y * 180.0), floor(uTimeX * 30.0))) - 0.5) * track * 0.009 * (1.0 - band * 0.7);
            float2 uv = clamp(float2(vUv.x + jitter, vUv.y), 0.0, 1.0);
            float r = sampleRT(uSourceTex, uSourceTexSamp, clamp(uv + float2(track * 0.0025, 0.0), 0.0, 1.0)).r;
            float g = sampleRT(uSourceTex, uSourceTexSamp, uv).g;
            float b = sampleRT(uSourceTex, uSourceTexSamp, clamp(uv - float2(track * 0.0025, 0.0), 0.0, 1.0)).b;
            float snow = (hash12(uv * 512.0 + uTimeX * 60.0) - 0.5) * 0.04 * track;
            return float4(clamp(float3(r, g, b) + snow, 0.0, 1.0), c.a);
        """)
        "Static" -> frag("""
            float fade = clamp(uParam0.x, 0.0, 1.0);
            float n = hash12(vUv * max(float2(64.0, 64.0), uScreenResolution) * 0.5 + uTimeX * 53.0);
            return float4(lerp(c.rgb, float3(n, n, n), fade * 0.25), c.a);
        """)
        "Grain" -> frag("""
            float strength = clamp(uParam0.x / 32.0, 0.0, 2.0);
            float n = (hash12(vUv * max(float2(64.0, 64.0), uScreenResolution) + uTimeX * 41.0) - 0.5) * 0.055 * strength;
            return float4(clamp(c.rgb + n, 0.0, 1.0), c.a);
        """)
        "Compression" -> frag("""
            float p = clamp(uParam0.x, 0.0, 9.0);
            float t = floor(uTimeX * 12.0);
            float2 blkA = floor(vUv * float2(24.0, 19.0)) * 4.0 * t;
            float2 blkB = floor(vUv * float2(38.0, 14.0)) * 4.0 * t;
            float hA = hash12(blkA);
            float hB = hash12(blkB);
            float hT = hash12(float2(t * 2.0, t));
            float offX = clamp(hT * (hA * hA * hA) * (hB * hB * hB) * p * 0.008, 0.0, 0.045);
            return float4(sampleRT(uSourceTex, uSourceTexSamp, clamp(float2(vUv.x + offX, vUv.y), 0.0, 1.0)).rgb, c.a);
        """)
        "Glitch" -> frag("""
            float t4 = floor(uTimeX * 4.0) * 37.5;
            float band = floor(vUv.y * 16.0) * 0.0625 + t4;
            float rSeed = hash12(float2(band, band)) * 16.0;
            float rMod = floor(rSeed * uTimeX) / max(1.0, rSeed);
            float rowPhase = rMod * 5.0 + vUv.y;
            float q1 = floor(rowPhase * 11.0) * 0.090909;
            float q2 = floor(rowPhase * 7.0) * 0.142857;
            float n1 = hash12(float2(q1, q1));
            float n2 = hash12(float2(q2, q2));
            float wave = (n1 * 0.5 + n2 * 0.5) * 2.0 - 1.0;
            float trig = max(abs(wave) - 0.6, 0.0) * 2.5;
            float sgn = sign(wave);
            float k = clamp(uIntensity, 0.0, 1.0);
            float shift = trig * sgn * 0.032 * k;
            float3 src = sampleRT(uSourceTex, uSourceTexSamp, clamp(float2(vUv.x + shift, vUv.y), 0.0, 1.0)).rgb;
            float split = trig * sgn * 0.0045 * k;
            float rC = sampleRT(uSourceTex, uSourceTexSamp, clamp(float2(vUv.x + shift + split, vUv.y), 0.0, 1.0)).r;
            float bC = sampleRT(uSourceTex, uSourceTexSamp, clamp(float2(vUv.x + shift - split, vUv.y), 0.0, 1.0)).b;
            return float4(lerp(c.rgb, float3(rC, src.g, bC), k), c.a);
        """)
        "Blur" -> frag("""
            float2 res = max(float2(1.0, 1.0), uScreenResolution);
            float aspect = max(0.2, res.x / res.y);
            float amt = clamp(uParam0.x, 0.0, 16.0) * 0.0018;
            if (amt <= 0.00001) {
                return c;
            }
            float2 stepUv = float2(amt / aspect, amt);
            float3 sum = c.rgb * 0.16;
            sum += (sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + float2(stepUv.x, 0.0), 0.0, 1.0)).rgb
                  + sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv - float2(stepUv.x, 0.0), 0.0, 1.0)).rgb
                  + sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + float2(0.0, stepUv.y), 0.0, 1.0)).rgb
                  + sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv - float2(0.0, stepUv.y), 0.0, 1.0)).rgb) * 0.11;
            sum += (sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + float2(stepUv.x, stepUv.y), 0.0, 1.0)).rgb
                  + sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + float2(-stepUv.x, stepUv.y), 0.0, 1.0)).rgb
                  + sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + float2(stepUv.x, -stepUv.y), 0.0, 1.0)).rgb
                  + sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + float2(-stepUv.x, -stepUv.y), 0.0, 1.0)).rgb) * 0.065;
            sum += (sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + float2(stepUv.x * 2.0, 0.0), 0.0, 1.0)).rgb
                  + sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv - float2(stepUv.x * 2.0, 0.0), 0.0, 1.0)).rgb
                  + sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + float2(0.0, stepUv.y * 2.0), 0.0, 1.0)).rgb
                  + sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv - float2(0.0, stepUv.y * 2.0), 0.0, 1.0)).rgb) * 0.035;
            return float4(sum, c.a);
        """)
        "BlurFocus" -> frag("""
            float sz = clamp(uParam0.x, 0.0, 20.0);
            float2 center = float2(uParam0.y, uParam0.z) * 0.5 + 0.5;
            float2 d = vUv - center;
            float r2 = dot(d, d);
            float2 dir = d * r2;
            float3 acc = c.rgb;
            [unroll]
            for (int k = 1; k <= 9; k++) {
                float w = ((float)k / 9.0) * sz * 0.14;
                acc += sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + dir * w, 0.0, 1.0)).rgb;
            }
            return float4(acc * 0.1, c.a);
        """)
        "GaussianBlur" -> frag("""
            float sz = clamp(uParam0.x, 0.0, 16.0) * max(1.0, uScreenResolution.y / 720.0);
            float2 texel = (1.0 / max(float2(1.0, 1.0), uScreenResolution)) * uParam1.xy * sz;
            float3 sum = c.rgb * 0.196482;
            sum += (sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + texel * 1.41, 0.0, 1.0)).rgb
                  + sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv - texel * 1.41, 0.0, 1.0)).rgb) * 0.296907;
            sum += (sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + texel * 3.29, 0.0, 1.0)).rgb
                  + sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv - texel * 3.29, 0.0, 1.0)).rgb) * 0.094470;
            sum += (sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + texel * 5.18, 0.0, 1.0)).rgb
                  + sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv - texel * 5.18, 0.0, 1.0)).rgb) * 0.010381;
            return float4(sum, c.a);
        """)
        "RadialBlur" -> frag("""
            float inten = clamp(uParam0.x, -1.5, 1.5) * 0.008;
            float2 dir = vUv - 0.5;
            float3 sum = float3(0.0, 0.0, 0.0);
            [unroll]
            for (int i = 0; i < 8; i++) {
                float s = (float)i / 7.0;
                sum += sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv - dir * inten * s, 0.0, 1.0)).rgb;
            }
            return float4(sum / 8.0, c.a);
        """)
        "Sharpen" -> frag("""
            float stepX = min(abs(uParam0.x), 4.0) / max(1.0, uScreenResolution.x);
            float val = clamp(uParam0.y > 0.0 ? uParam0.y : 4.0, 0.0, 6.0);
            float3 n0 = sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + float2(stepX, 0.0), 0.0, 1.0)).rgb;
            float3 n1 = sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + float2(0.0, stepX), 0.0, 1.0)).rgb;
            float3 n2 = sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv - float2(stepX, 0.0), 0.0, 1.0)).rgb;
            float3 n3 = sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv - float2(0.0, stepX), 0.0, 1.0)).rgb;
            float3 sharp = c.rgb * (val * 9.0 + 1.0) - (c.rgb + n0 + n1 + n2 + n3) * (val * 9.0 * 0.2);
            float3 lo = min(c.rgb, min(min(n0, n1), min(n2, n3)));
            float3 hi = max(c.rgb, max(max(n0, n1), max(n2, n3)));
            return float4(clamp(sharp, lo, hi), c.a);
        """)
        "Fisheye" -> frag("""
            float d = clamp(uParam0.x, -1.5, 2.0) - 0.5;
            float2 p = vUv - 0.5;
            float r = length(p);
            float2 uv = vUv;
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
            return float4(sampleRT(uSourceTex, uSourceTexSamp, clamp(uv, 0.0, 1.0)).rgb, c.a);
        """)
        "Waves" -> frag("""
            float waveInt = uParam0.x;
            float amp = clamp(waveInt * 0.00025, -0.035, 0.035);
            float off = sin(uTimeX * 0.8 + vUv.y * 12.0) * amp * 0.45
                      + sin(uTimeX * 1.4 + vUv.y * 22.0) * amp * 0.55;
            return float4(sampleRT(uSourceTex, uSourceTexSamp, clamp(float2(vUv.x + off, vUv.y), 0.0, 1.0)).rgb, c.a);
        """)
        "Rain" -> frag("""
            float inten = clamp(uParam0.x * 1.1, 0.0, 1.2);
            float2 uv = vUv;
            uv.x += uv.y * 0.14;
            float cellX = floor(uv.x * 90.0);
            float speed = 1.6 + hash12(float2(cellX, 3.0)) * 1.4;
            float yMod = frac(uv.y * 3.5 + uTimeX * speed + hash12(float2(cellX, 9.0)));
            float streak = glslSmoothstep(0.16, 0.0, yMod) * glslSmoothstep(0.50, 0.94, hash12(float2(cellX, floor(uv.y * 3.5 + uTimeX * speed))));
            float drop = streak * 0.12 * inten;
            float3 col = sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + float2(0.0, drop * 0.008), 0.0, 1.0)).rgb + float3(0.55, 0.75, 0.95) * drop;
            return float4(clamp(col, 0.0, 1.0), c.a);
        """)
        "Blizzard" -> frag("""
            float spd = clamp(uParam0.x, 0.1, 4.0);
            float2 uv = vUv;
            float flakes = 0.0;
            [unroll]
            for (int layer = 1; layer <= 3; layer++) {
                float fl = (float)layer;
                float2 grid = float2(26.0 * fl, 16.0 * fl);
                float2 p = uv * grid + float2(uTimeX * spd * (2.5 + fl), uTimeX * spd * (1.8 + fl));
                float2 id = floor(p);
                float2 f = frac(p) - 0.5;
                float rnd = hash12(id + fl * 13.7);
                if (rnd > 0.85) {
                    float r = length(f);
                    flakes += glslSmoothstep(0.28, 0.06, r) * (0.18 / fl);
                }
            }
            float flVal = flakes * clamp(uIntensity, 0.0, 1.2);
            return float4(clamp(c.rgb + float3(flVal, flVal, flVal), 0.0, 1.0), c.a);
        """)
        "PixelSnow" -> frag("""
            float thresh = clamp(uParam0.x, 0.5, 1.0);
            float2 grid = float2(64.0, 36.0);
            float2 p = vUv * grid + float2(sin(uTimeX) * 1.5, uTimeX * 8.0);
            float2 id = floor(p);
            float h = hash12(id);
            float snow = step(1.0 - (1.01 - thresh) * 2.2, h);
            return float4(lerp(c.rgb, float3(1.0, 1.0, 1.0), snow * 0.50), c.a);
        """)
        "HexagonBlack" -> frag("""
            float sz = clamp(uParam0.x, 0.2, 6.0);
            float2 res = max(float2(1.0, 1.0), uScreenResolution);
            float cellPx = 22.0 * sz * max(1.0, res.y / 720.0);
            float2 st = fragCoord / cellPx;
            float2 r = float2(1.0, 1.7320508);
            float2 h = r * 0.5;
            float2 a = glslMod2(st, r) - h;
            float2 b = glslMod2(st - h, r) - h;
            float2 gv = dot(a, a) < dot(b, b) ? a : b;
            float2 id = st - gv;
            float2 suv = clamp((id * cellPx) / res, 0.0, 1.0);
            float edge = glslSmoothstep(0.50, 0.42, max(abs(gv.x), dot(abs(gv), normalize(r))));
            float3 fx = sampleRT(uSourceTex, uSourceTexSamp, suv).rgb * edge;
            return float4(lerp(c.rgb, fx, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "Neon" -> frag("""
            float weight = clamp(uParam0.x, 0.5, 16.0);
            float2 tx = (1.0 / max(float2(1.0, 1.0), uScreenResolution)) * weight * 0.14;
            float3 g1 = sampleRT(uSourceTex, uSourceTexSamp, vUv + tx).rgb - sampleRT(uSourceTex, uSourceTexSamp, vUv - tx).rgb;
            float3 g2 = sampleRT(uSourceTex, uSourceTexSamp, vUv + float2(-tx.x, tx.y)).rgb - sampleRT(uSourceTex, uSourceTexSamp, vUv + float2(tx.x, -tx.y)).rgb;
            float3 edge = clamp((abs(g1) + abs(g2)) * 1.1, 0.0, 1.0);
            return float4(lerp(c.rgb, edge, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "EdgeBlackLine" -> frag("""
            float2 tx = 1.0 / max(float2(1.0, 1.0), uScreenResolution);
            float3 g1 = sampleRT(uSourceTex, uSourceTexSamp, vUv + tx).rgb - sampleRT(uSourceTex, uSourceTexSamp, vUv - tx).rgb;
            float3 g2 = sampleRT(uSourceTex, uSourceTexSamp, vUv + float2(-tx.x, tx.y)).rgb - sampleRT(uSourceTex, uSourceTexSamp, vUv + float2(tx.x, -tx.y)).rgb;
            float e = length(abs(g1) + abs(g2));
            float3 fx = lerp(c.rgb, float3(0.0, 0.0, 0.0), glslSmoothstep(0.28, 0.72, e) * 0.65);
            return float4(lerp(c.rgb, fx, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "NightVision" -> frag("""
            float lum = dot(c.rgb, float3(0.299, 0.587, 0.114));
            float scan = 0.94 + 0.06 * sin(fragCoord.y * 1.0471976);
            float n = (hash12(fragCoord * 0.5 + uTimeX * 30.0) - 0.5) * 0.04;
            float vig = glslSmoothstep(1.05, 0.30, length(vUv - 0.5));
            float3 nv = float3(0.18, 0.92, 0.28) * clamp(lum * 1.05 + n, 0.0, 1.0) * scan * vig;
            return float4(lerp(c.rgb, nv, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "Funk" -> frag("""
            float ang = uTimeX * 2.4;
            float3 k = float3(0.57735, 0.57735, 0.57735);
            float ca = cos(ang);
            float3 rot = c.rgb * ca + cross(k, c.rgb) * sin(ang) + k * dot(k, c.rgb) * (1.0 - ca);
            return float4(lerp(c.rgb, clamp(rot * 1.02, 0.0, 1.0), clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "Drawing" -> frag("""
            float fade = clamp(uParam0.x, 0.0, 1.0);
            float2 tx = 1.2 / max(float2(1.0, 1.0), uScreenResolution);
            float l0 = dot(c.rgb, float3(0.299, 0.587, 0.114));
            float l1 = dot(sampleRT(uSourceTex, uSourceTexSamp, vUv + float2(tx.x, 0.0)).rgb, float3(0.299, 0.587, 0.114));
            float l2 = dot(sampleRT(uSourceTex, uSourceTexSamp, vUv + float2(0.0, tx.y)).rgb, float3(0.299, 0.587, 0.114));
            float edge = clamp((abs(l0 - l1) + abs(l0 - l2)) * 3.0, 0.0, 1.0);
            float hatch = sin((vUv.x + vUv.y) * 260.0) * 0.04 + 0.96;
            float3 sketch = lerp(float3(0.95, 0.94, 0.90) * hatch, float3(0.1, 0.1, 0.1), edge);
            return float4(lerp(sketch, c.rgb, 1.0 - fade), c.a);
        """)
        "OilPaint" -> frag("""
            float r = clamp(uParam0.x, 0.4, 2.4);
            float2 tx = r / max(float2(1.0, 1.0), uScreenResolution);
            float3 m0 = (sampleRT(uSourceTex, uSourceTexSamp, vUv).rgb + sampleRT(uSourceTex, uSourceTexSamp, vUv + float2(-tx.x, 0.0)).rgb + sampleRT(uSourceTex, uSourceTexSamp, vUv + float2(0.0, -tx.y)).rgb) / 3.0;
            float3 m1 = (sampleRT(uSourceTex, uSourceTexSamp, vUv).rgb + sampleRT(uSourceTex, uSourceTexSamp, vUv + float2(tx.x, 0.0)).rgb + sampleRT(uSourceTex, uSourceTexSamp, vUv + float2(0.0, tx.y)).rgb) / 3.0;
            float3 col = floor(lerp(m0, m1, 0.5) * 16.0 + 0.5) / 16.0;
            return float4(col, c.a);
        """)
        "SuperDot" -> frag("""
            float2 res = max(float2(1.0, 1.0), uScreenResolution);
            float2 cell = res / (5.0 * max(1.0, res.y / 720.0));
            float2 gv = frac(vUv * cell) - 0.5;
            float2 suv = (floor(vUv * cell) + 0.5) / cell;
            float3 col = sampleRT(uSourceTex, uSourceTexSamp, clamp(suv, 0.0, 1.0)).rgb;
            float lum = dot(col, float3(0.299, 0.587, 0.114));
            float dotMask = glslSmoothstep(lum * 0.55 + 0.05, lum * 0.55 - 0.02, length(gv));
            float3 fx = col * (0.55 + 0.50 * dotMask);
            return float4(lerp(c.rgb, fx, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "WaterDrop" -> frag("""
            float d = uParam0.x;
            float scale = lerp(0.0, 2.5, clamp((64.0 - d) / 56.0, 0.0, 1.0));
            float2 p = vUv * float2(14.0, 9.0);
            float2 id = floor(p);
            float2 gv = frac(p) - 0.5;
            float r = length(gv);
            float has = step(0.62, hash12(id));
            float lens = glslSmoothstep(0.40, 0.0, r) * has;
            float2 uv = clamp(vUv - gv * lens * 0.0035 * scale, 0.0, 1.0);
            return sampleRT(uSourceTex, uSourceTexSamp, uv);
        """)
        "LightWater" -> frag("""
            float inten = clamp(uParam0.x, -2.5, 2.5);
            float w1 = sin(vUv.x * 24.0 + uTimeX * 3.0) * cos(vUv.y * 19.0 - uTimeX * 2.5);
            float2 uv = clamp(vUv + float2(w1, -w1) * 0.002 * inten, 0.0, 1.0);
            return sampleRT(uSourceTex, uSourceTexSamp, uv);
        """)
        "Tunnel" -> frag("""
            float2 p = vUv - 0.5;
            float r = length(p) * 2.0;
            float ang = (length(p) > 0.00001) ? (atan2(p.y, p.x) / 6.2831853 + 0.5) : 0.0;
            float2 puv = float2(frac(ang), clamp(r, 0.0, 1.0));
            return sampleRT(uSourceTex, uSourceTexSamp, puv);
        """)
        "MotionBlur" -> frag("""
            float scale = clamp(uParam0.x, 0.0, 1.5);
            float2 dir = (vUv - 0.5) * 0.010 * scale;
            float3 acc = float3(0.0, 0.0, 0.0);
            [unroll]
            for (int i = 0; i < 6; i++) {
                float t = (float)i / 5.0 - 0.5;
                acc += sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + dir * t, 0.0, 1.0)).rgb;
            }
            return float4(acc / 6.0, c.a);
        """)
        "Weird3D" -> frag("""
            float off = 0.0028 * clamp(uIntensity, 0.0, 1.5);
            float r = sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + float2(off, 0.0), 0.0, 1.0)).r;
            float g = c.g;
            float b = sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv - float2(off, 0.0), 0.0, 1.0)).b;
            return float4(r, g, b, c.a);
        """)
        "Vignetting" -> frag("""
            float2 d = (vUv - 0.5) * float2(1.4142, 1.4142);
            float dist = length(d);
            float vigAmt = clamp(uParam0.x, 0.0, 1.0);
            float fullAmt = clamp(uParam0.y, 0.0, 1.0);
            float dirtAmt = clamp(uParam0.z, 0.0, 1.0);
            float radial = glslSmoothstep(1.0 - vigAmt * 0.72, 1.05, dist);
            float dirt = (hash12(floor(vUv * 120.0)) * 0.12 + 0.05) * dirtAmt * radial;
            float mask = clamp(max(radial * vigAmt, fullAmt) + dirt, 0.0, 1.0);
            return float4(lerp(c.rgb, uColor0.rgb, mask * clamp(uColor0.a, 0.0, 1.0)), c.a);
        """)
        "ColorsHSV" -> frag("""
            float4 K = float4(0.0, -0.3333333, 0.6666667, -1.0);
            float4 p = lerp(float4(c.bg, K.wz), float4(c.gb, K.xy), step(c.b, c.g));
            float4 q = lerp(float4(p.xyw, c.r), float4(c.r, p.yzx), step(p.x, c.r));
            float dd = q.x - min(q.w, q.y);
            float e = 1.0e-6;
            float3 hsv = float3(abs(q.z + (q.w - q.y) / (6.0 * dd + e)), dd / (q.x + e), q.x);
            float hueOff = (uParam0.x / 360.0) + uTimeX * uParam0.w * 0.1;
            hsv.x = frac(hsv.x + hueOff);
            hsv.y = clamp(hsv.y * max(0.0, uParam0.y), 0.0, 1.0);
            hsv.z = clamp(hsv.z * max(0.0, uParam0.z), 0.0, 4.0);
            float4 K2 = float4(1.0, 0.6666667, 0.3333333, 3.0);
            float3 p2 = abs(frac(hsv.xxx + K2.xyz) * 6.0 - K2.www);
            float3 outRgb = hsv.z * lerp(K2.xxx, clamp(p2 - K2.xxx, 0.0, 1.0), hsv.y);
            return float4(clamp(outRgb, 0.0, 1.0), c.a);
        """)
        "BlurArea" -> frag("""
            float amt = clamp(uParam0.x, 0.0, 16.0) * 0.002;
            float2 center = clamp(float2(uParam0.y, uParam0.z) * 0.5 + 0.5, float2(0.0, 0.0), float2(1.0, 1.0));
            float rad = max(0.05, abs(uParam0.w));
            float2 px = float2(amt * (uScreenResolution.y / max(1.0, uScreenResolution.x)), amt);
            float3 acc = c.rgb;
            [unroll]
            for (int kx = -1; kx <= 1; kx++) {
                [unroll]
                for (int ky = -1; ky <= 1; ky++) {
                    if (kx != 0 || ky != 0) {
                        acc += sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + float2((float)kx, (float)ky) * px, 0.0, 1.0)).rgb;
                    }
                }
            }
            float3 blurred = acc / 9.0;
            float factor = glslSmoothstep(rad * 0.35, rad, length(vUv - center));
            return float4(lerp(c.rgb, blurred, factor), c.a);
        """)
        "Glow" -> frag("""
            float amt = clamp(uParam0.x, 0.0, 20.0) * 0.0016;
            float thresh = clamp(uParam0.y, 0.0, 0.99);
            float inten = clamp(uParam0.z, 0.0, 4.0);
            float2 res = max(float2(1.0, 1.0), uScreenResolution);
            float2 stepUv = float2(amt * (res.y / res.x), amt);
            float3 glowAcc = float3(0.0, 0.0, 0.0);
            [unroll]
            for (int kx = -1; kx <= 1; kx++) {
                [unroll]
                for (int ky = -1; ky <= 1; ky++) {
                    float3 s = sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv + float2((float)kx, (float)ky) * stepUv * 2.0, 0.0, 1.0)).rgb;
                    float lum = dot(s, float3(0.299, 0.587, 0.114));
                    glowAcc += max(s - float3(thresh, thresh, thresh), float3(0.0, 0.0, 0.0)) * glslSmoothstep(thresh, thresh + 0.25, lum);
                }
            }
            glowAcc /= 9.0;
            return float4(clamp(c.rgb + glowAcc * inten * uColor0.rgb * 0.65, 0.0, 1.0), c.a);
        """)
        "DistortionDream" -> frag("""
            float d = clamp(uParam0.x, 0.0, 16.0) * 0.004;
            float spd = clamp(uParam0.y > 0.0 ? uParam0.y : 1.2, 0.0, 20.0);
            float2 uv = vUv;
            uv.x += sin(vUv.y * 12.0 + uTimeX * spd * 3.0) * d * 0.55;
            uv.y += cos(vUv.x * 10.0 + uTimeX * spd * 2.4) * d * 0.55;
            return float4(sampleRT(uSourceTex, uSourceTexSamp, clamp(uv, 0.0, 1.0)).rgb, c.a);
        """)
        "DistortionShockWave" -> frag("""
            float str = clamp(uParam0.x, -4.0, 4.0) * 0.035;
            float rad = max(0.05, abs(uParam0.y));
            float2 center = float2(uParam0.z, uParam0.w) * 0.5 + 0.5;
            float2 d = vUv - center;
            float dist = length(d);
            float ring = sin((dist - frac(uTimeX * 0.7) * rad) * 28.0) * exp(-dist * 3.5);
            float2 uv = vUv + (dist > 0.0001 ? normalize(d) * ring * str : float2(0.0, 0.0));
            return float4(sampleRT(uSourceTex, uSourceTexSamp, clamp(uv, 0.0, 1.0)).rgb, c.a);
        """)
        "VcrDistortion" -> frag("""
            float d = clamp(uParam0.x, 0.0, 6.0);
            float tBand = sin(vUv.y * 9.0 + uTimeX * 11.0);
            float jit = (hash12(float2(floor(fragCoord.y * 0.5), floor(uTimeX * 28.0))) - 0.5) * 0.008 * d;
            float2 uv = clamp(float2(vUv.x + jit + tBand * 0.0018 * d, vUv.y), 0.0, 1.0);
            float split = 0.0020 * d;
            float r = sampleRT(uSourceTex, uSourceTexSamp, clamp(uv + float2(split, 0.0), 0.0, 1.0)).r;
            float g = sampleRT(uSourceTex, uSourceTexSamp, uv).g;
            float b = sampleRT(uSourceTex, uSourceTexSamp, clamp(uv - float2(split, 0.0), 0.0, 1.0)).b;
            float scan = 0.95 + 0.05 * sin(fragCoord.y * 1.0471976 + uTimeX * 8.0);
            return float4(clamp(float3(r, g, b) * scan, 0.0, 1.0), c.a);
        """)
        "TVOldMovie" -> frag("""
            float str = clamp(uParam0.x > 0.0 ? uParam0.x : 1.0, 0.0, 2.0);
            float jitter = (hash12(float2(floor(uTimeX * 24.0), 4.0)) - 0.5) * 0.002 * str;
            float2 uv = clamp(vUv + float2(jitter, jitter * 0.5), 0.0, 1.0);
            float r = sampleRT(uSourceTex, uSourceTexSamp, clamp(uv + float2(0.0012 * str, 0.0), 0.0, 1.0)).r;
            float g = sampleRT(uSourceTex, uSourceTexSamp, uv).g;
            float b = sampleRT(uSourceTex, uSourceTexSamp, clamp(uv - float2(0.0012 * str, 0.0), 0.0, 1.0)).b;
            float scan = 0.94 + 0.06 * sin(fragCoord.y * 1.0471976 + uTimeX * 6.0);
            float n = (hash12(fragCoord * 0.5 + uTimeX * 43.0) - 0.5) * 0.04 * str;
            return float4(clamp(float3(r, g, b) * scan + n, 0.0, 1.0), c.a);
        """)
        "ThermaVision" -> frag("""
            float val = uParam0.x;
            if (abs(val) < 0.0001) {
                return c;
            }
            float lum = clamp(dot(c.rgb, float3(0.299, 0.587, 0.114)) * max(0.25, abs(val)), 0.0, 1.0);
            float3 cold = float3(0.05, 0.10, 0.55);
            float3 mid = float3(0.95, 0.25, 0.15);
            float3 hot = float3(1.0, 0.95, 0.25);
            float3 therm = lum < 0.5 ? lerp(cold, mid, lum * 2.0) : lerp(mid, hot, (lum - 0.5) * 2.0);
            return float4(lerp(c.rgb, therm, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "EdgeSigmoid" -> frag("""
            float gain = clamp(uParam0.x > 0.0 ? uParam0.x : 3.0, 0.5, 16.0);
            float2 tx = 1.0 / max(float2(1.0, 1.0), uScreenResolution);
            float3 tl = sampleRT(uSourceTex, uSourceTexSamp, vUv + float2(-tx.x, tx.y)).rgb;
            float3 tr = sampleRT(uSourceTex, uSourceTexSamp, vUv + float2(tx.x, tx.y)).rgb;
            float3 bl = sampleRT(uSourceTex, uSourceTexSamp, vUv + float2(-tx.x, -tx.y)).rgb;
            float3 br = sampleRT(uSourceTex, uSourceTexSamp, vUv + float2(tx.x, -tx.y)).rgb;
            float3 gx = (tr + br) - (tl + bl);
            float3 gy = (tl + tr) - (bl + br);
            float3 mag = sqrt(gx * gx + gy * gy) * gain;
            float3 sig = 1.0 / (1.0 + exp(-clamp(mag * 4.0 - 2.0, -10.0, 10.0)));
            return float4(clamp(sig, 0.0, 1.0), c.a);
        """)
        "AtmosphereFog" -> frag("""
            float density = clamp(uParam0.x, 0.0, 1.0);
            float h = glslSmoothstep(0.0, 1.0, 1.0 - vUv.y * 0.55);
            return float4(lerp(c.rgb, uColor0.rgb, density * h * clamp(uColor0.a, 0.0, 1.0)), c.a);
        """)
        "ColorThreshold" -> frag("""
            float thr = clamp(uParam0.x, 0.01, 0.99);
            float soft = clamp(abs(uParam0.y) + 0.05, 0.01, 0.5);
            float lum = dot(c.rgb, float3(0.299, 0.587, 0.114));
            float k = glslSmoothstep(thr - soft, thr + soft, lum);
            return float4(lerp(c.rgb * (1.0 - k * 0.5), clamp(c.rgb * (0.6 + k * 0.8), 0.0, 1.0), clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "VisionTunnel" -> frag("""
            float rad = clamp(uParam0.x > 0.0 ? uParam0.x : 0.6, 0.05, 1.5);
            float soft = clamp(uParam0.y > 0.0 ? uParam0.y : 0.15, 0.02, 1.0);
            float2 d = vUv - 0.5;
            d.x *= uScreenResolution.x / max(1.0, uScreenResolution.y);
            float k = glslSmoothstep(rad, max(0.001, rad - soft), length(d));
            return float4(lerp(uColor0.rgb, c.rgb, k), c.a);
        """)
        else -> frag("""
            return c;
        """)
    }

    private fun frag(body: String): String = """
cbuffer Params : register(b0) {
    float4 uParam0;
    float4 uParam1;
    float4 uColor0;
    float4 uFilterMisc;
};
Texture2D uSourceTex : register(t0);
SamplerState uSourceTexSamp : register(s0);
Texture2D uExtraTex : register(t1);
SamplerState uExtraTexSamp : register(s1);

struct PSIn {
    float4 pos : SV_Position;
    float2 vUv : TEXCOORD0;
};

float4 sampleRT(Texture2D tex, SamplerState samp, float2 uv) {
    return tex.Sample(samp, float2(uv.x, 1.0 - uv.y));
}

float hash12(float2 p) {
    float3 p3 = frac(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return frac((p3.x + p3.y) * p3.z);
}

float glslMod(float x, float y) {
    return x - y * floor(x / y);
}

float2 glslMod2(float2 x, float2 y) {
    return x - y * floor(x / y);
}

float glslSmoothstep(float e0, float e1, float x) {
    float d = e1 - e0;
    if (abs(d) < 1e-6) return x < e0 ? 0.0 : 1.0;
    float t = saturate((x - e0) / d);
    return t * t * (3.0 - 2.0 * t);
}

float4 PSMain(PSIn input) : SV_Target {
    float2 vUv = input.vUv;
    float2 fragCoord = input.pos.xy;
    float2 uScreenResolution = uFilterMisc.xy;
    float uTimeX = uFilterMisc.z;
    float uIntensity = uFilterMisc.w;
    float4 c = sampleRT(uSourceTex, uSourceTexSamp, clamp(vUv, 0.0, 1.0));
$body
}
""".trimIndent()
}
