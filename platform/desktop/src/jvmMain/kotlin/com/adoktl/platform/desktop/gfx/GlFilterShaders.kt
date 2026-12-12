package com.adoktl.platform.desktop.gfx

/**
 * GLSL 330 core post-processing shaders for ADOFAI `SetFilter` & common `SetFilterAdvanced`
 * effects, modeled after ADOUAC `FilterPrograms` + `ScreenEffects.shader`.
 *
 * Uniform contract shared across all filter programs:
 *  - `uniform sampler2D uSourceTex;`
 *  - `uniform sampler2D uExtraTex;` (optional, e.g. MotionBlur / Blur pass)
 *  - `uniform vec2 uScreenResolution;`
 *  - `uniform float uTimeX;`
 *  - `uniform float uIntensity;` (0..1+)
 *  - `uniform vec4 uParam0;` (filter-specific scalar/vec4 fields)
 *  - `uniform vec4 uParam1;`
 *  - `uniform vec4 uColor0;`
 */
internal object GlFilterShaders {

    const val FULLSCREEN_VERT = """
#version 330 core
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
out vec2 vUv;
void main() {
    vUv = aUv;
    gl_Position = vec4(aPos, 1.0);
}
"""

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
            stripped.equals("Color_Adjust_ColorRGB", true) -> "ColorRGB"
            stripped.equals("Posterize", true) || stripped.equals("TV_Posterize", true) -> "Posterize"
            stripped.equals("Aberration", true) || stripped.equals("Color_Chromatic_Aberration", true) -> "Aberration"
            stripped.equals("Pixelate", true) || stripped.equals("Pixel_Pixelisation", true) -> "Pixelate"
            stripped.equals("Handheld", true) || stripped.equals("FX_8bits_gb", true) || stripped.equals("FX_8bits", true) -> "Handheld"
            stripped.equals("Arcade", true) || stripped.equals("TV_ARCADE", true) -> "Arcade"
            stripped.equals("LED", true) || stripped.equals("TV_LED", true) -> "LED"
            stripped.equals("EightiesTV", true) || stripped.equals("TV_80", true) -> "EightiesTV"
            stripped.equals("FiftiesTV", true) || stripped.equals("TV_50", true) -> "FiftiesTV"
            stripped.equals("VHS", true) || stripped.equals("Real_VHS", true) || stripped.equals("TV_VHS", true) -> "VHS"
            stripped.equals("Static", true) || stripped.equals("Noise_TV", true) -> "Static"
            stripped.equals("Grain", true) || stripped.equals("Film_Grain", true) -> "Grain"
            stripped.equals("Compression", true) || stripped.equals("TV_CompressionFX", true) -> "Compression"
            stripped.equals("Glitch", true) || stripped.equals("FX_Glitch1", true) -> "Glitch"
            stripped.equals("Blur", true) || stripped.equals("Blur_Blurry", true) -> "Blur"
            stripped.equals("BlurFocus", true) || stripped.equals("Blur_Focus", true) -> "BlurFocus"
            stripped.equals("GaussianBlur", true) || stripped.equals("Blur_GaussianBlur", true) -> "GaussianBlur"
            stripped.equals("Blur_Radial", true) || stripped.equals("Blur_Radial_Fast", true) -> "RadialBlur"
            stripped.equals("Sharpen", true) || stripped.equals("Sharpen_Sharpen", true) -> "Sharpen"
            stripped.equals("Fisheye", true) || stripped.equals("Distortion_FishEye", true) -> "Fisheye"
            stripped.equals("Waves", true) || stripped.equals("Distortion_Wave_Horizontal", true) -> "Waves"
            stripped.equals("Rain", true) || stripped.equals("Atmosphere_Rain", true) || stripped.equals("Atmosphere_Rain_Pro", true) -> "Rain"
            stripped.equals("Blizzard", true) -> "Blizzard"
            stripped.equals("PixelSnow", true) || stripped.equals("Atmosphere_Snow_8bits", true) -> "PixelSnow"
            stripped.equals("HexagonBlack", true) || stripped.equals("FX_Hexagon_Black", true) -> "HexagonBlack"
            stripped.equals("Neon", true) || stripped.equals("Edge_Neon", true) -> "Neon"
            stripped.equals("EdgeBlackLine", true) || stripped.equals("Edge_BlackLine", true) -> "EdgeBlackLine"
            stripped.equals("NightVision", true) || stripped.equals("Oculus_NightVision1", true) -> "NightVision"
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

    fun fragmentSource(key: String): String = when (key) {
        "Grayscale" -> frag("""
            float lum = dot(c.rgb, vec3(0.299, 0.587, 0.114));
            float k = clamp(uParam0.x, 0.0, 1.0);
            fragColor = vec4(mix(c.rgb, vec3(lum), k), c.a);
        """)
        "Sepia" -> frag("""
            vec3 sep = vec3(
                dot(c.rgb, vec3(0.393, 0.769, 0.189)),
                dot(c.rgb, vec3(0.349, 0.686, 0.168)),
                dot(c.rgb, vec3(0.272, 0.534, 0.131))
            );
            float k = clamp(uParam0.x, 0.0, 1.0);
            fragColor = vec4(mix(c.rgb, clamp(sep, 0.0, 1.0), k), c.a);
        """)
        "Invert" -> frag("""
            float k = clamp(uParam0.x, 0.0, 1.0);
            fragColor = vec4(mix(c.rgb, 1.0 - c.rgb, k), c.a);
        """)
        "Contrast" -> frag("""
            float ct = clamp(uParam0.x, 0.0, 4.0);
            fragColor = vec4(clamp((c.rgb - 0.5) * ct + 0.5, 0.0, 1.0), c.a);
        """)
        "BrightContrastSat" -> frag("""
            float br = clamp(uParam0.x, 0.0, 4.0);
            float sat = clamp(uParam0.y, 0.0, 4.0);
            float ct = clamp(uParam0.z, 0.0, 4.0);
            vec3 rgb = c.rgb * br;
            float lum = dot(rgb, vec3(0.299, 0.587, 0.114));
            rgb = mix(vec3(lum), rgb, sat);
            rgb = (rgb - 0.5) * ct + 0.5;
            fragColor = vec4(clamp(rgb, 0.0, 1.0), c.a);
        """)
        "ColorRGB" -> frag("""
            fragColor = vec4(clamp(c.rgb + uParam0.xyz, 0.0, 1.0), c.a);
        """)
        "Posterize" -> frag("""
            float levels = max(2.0, uParam0.x);
            vec3 p = floor(c.rgb * levels) / levels;
            fragColor = vec4(mix(c.rgb, clamp(p, 0.0, 1.0), clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "Aberration" -> frag("""
            float off = clamp(uParam0.x, -0.08, 0.08);
            float r = texture(uSourceTex, clamp(vUv + vec2(off, 0.0), 0.0, 1.0)).r;
            float g = c.g;
            float b = texture(uSourceTex, clamp(vUv + vec2(0.0, off), 0.0, 1.0)).b;
            fragColor = vec4(r, g, b, c.a);
        """)
        "Pixelate" -> frag("""
            float px = max(0.0, uParam0.x);
            if (px <= 0.0001) {
                fragColor = c;
            } else {
                vec2 res = max(vec2(1.0), uScreenResolution);
                float baseGrid = clamp(512.0 / px, 2.0, max(res.x, res.y));
                vec2 uv1 = floor(vUv * baseGrid) / baseGrid;
                float gx = clamp(512.0 / max(0.001, uParam0.y), 2.0, res.x);
                float gy = clamp(512.0 / max(0.001, uParam0.z), 2.0, res.y);
                vec2 uv2 = (floor(uv1 * vec2(gx, gy)) + 0.5) / vec2(gx, gy);
                fragColor = vec4(texture(uSourceTex, clamp(uv2, 0.0, 1.0)).rgb, c.a);
            }
        """)
        "Handheld" -> frag("""
            vec2 grid = vec2(240.0, 180.0);
            vec2 uv = (floor(vUv * grid) + 0.5) / grid;
            vec3 col = texture(uSourceTex, uv).rgb;
            float lum = clamp(dot(col, vec3(0.299, 0.587, 0.114)) + uParam0.x * 0.2, 0.0, 1.0);
            float q = floor(lum * 3.999) / 3.0;
            vec3 pal = mix(vec3(0.06, 0.22, 0.06), vec3(0.61, 0.74, 0.06), q);
            fragColor = vec4(mix(c.rgb, pal, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "Arcade" -> frag("""
            vec2 uv = vUv * 2.0 - 1.0;
            uv *= 1.0 + 0.045 * dot(uv, uv);
            vec2 suv = uv * 0.5 + 0.5;
            vec3 fx;
            if (suv.x < 0.0 || suv.x > 1.0 || suv.y < 0.0 || suv.y > 1.0) {
                fx = vec3(0.0);
            } else {
                float scan = 0.90 + 0.10 * sin(suv.y * max(200.0, uScreenResolution.y) * 1.4);
                float r = texture(uSourceTex, clamp(suv + vec2(0.0014, 0.0), 0.0, 1.0)).r;
                float g = texture(uSourceTex, suv).g;
                float b = texture(uSourceTex, clamp(suv - vec2(0.0014, 0.0), 0.0, 1.0)).b;
                float vig = clamp(1.0 - dot(uv, uv) * 0.18, 0.55, 1.0);
                fx = vec3(r, g, b) * scan * vig;
            }
            fragColor = vec4(mix(c.rgb, fx, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "LED" -> frag("""
            float size = clamp(uParam0.x, 1.0, 24.0) * max(1.0, uScreenResolution.y / 720.0);
            vec2 res = max(vec2(1.0), uScreenResolution);
            vec2 cell = res / size;
            vec2 gv = fract(vUv * cell) - 0.5;
            vec2 suv = (floor(vUv * cell) + 0.5) / cell;
            vec3 col = texture(uSourceTex, clamp(suv, 0.0, 1.0)).rgb;
            float mask = 1.0 - smoothstep(0.32, 0.54, length(gv));
            vec3 fx = col * mix(0.68, 1.04, mask);
            fragColor = vec4(mix(c.rgb, fx, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "EightiesTV" -> frag("""
            float line = sin(vUv.y * 240.0 + uTimeX * 14.0);
            float wob = sin(vUv.y * 18.0 + uTimeX * 7.0) * 0.0012;
            vec2 uv = clamp(vec2(vUv.x + wob, vUv.y), 0.0, 1.0);
            float r = texture(uSourceTex, clamp(uv + vec2(0.0014, 0.0), 0.0, 1.0)).r;
            float g = texture(uSourceTex, uv).g;
            float b = texture(uSourceTex, clamp(uv - vec2(0.0014, 0.0), 0.0, 1.0)).b;
            vec3 col = vec3(r, g, b) * (0.95 + 0.05 * line);
            fragColor = vec4(mix(c.rgb, col, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "FiftiesTV" -> frag("""
            float jit = (hash12(vec2(floor(uTimeX * 24.0), 1.0)) - 0.5) * 0.0022;
            vec2 uv = clamp(vUv + vec2(jit * 0.5, jit), 0.0, 1.0);
            vec3 col = texture(uSourceTex, uv).rgb;
            float lum = dot(col, vec3(0.299, 0.587, 0.114));
            float n = (hash12(vUv * 400.0 + uTimeX * 37.0) - 0.5) * 0.045;
            float vig = clamp(1.0 - length(vUv - 0.5) * 0.45, 0.65, 1.0);
            vec3 fx = clamp(vec3(lum * 1.03, lum * 0.98, lum * 0.90) * vig + n, 0.0, 1.0);
            fragColor = vec4(mix(c.rgb, fx, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "VHS" -> frag("""
            float track = clamp(uParam0.x, 0.0, 1.5);
            float band = smoothstep(0.0, 0.15, abs(sin(vUv.y * 5.0 - uTimeX * 1.8)));
            float jitter = (hash12(vec2(floor(vUv.y * 180.0), floor(uTimeX * 30.0))) - 0.5) * track * 0.022 * (1.0 - band * 0.7);
            vec2 uv = clamp(vec2(vUv.x + jitter, vUv.y), 0.0, 1.0);
            float r = texture(uSourceTex, clamp(uv + vec2(track * 0.006, 0.0), 0.0, 1.0)).r;
            float g = texture(uSourceTex, uv).g;
            float b = texture(uSourceTex, clamp(uv - vec2(track * 0.006, 0.0), 0.0, 1.0)).b;
            float snow = (hash12(uv * 512.0 + uTimeX * 60.0) - 0.5) * 0.07 * track;
            fragColor = vec4(clamp(vec3(r, g, b) + snow, 0.0, 1.0), c.a);
        """)
        "Static" -> frag("""
            float fade = clamp(uParam0.x, 0.0, 1.0);
            float n = hash12(vUv * max(vec2(64.0), uScreenResolution) * 0.5 + uTimeX * 53.0);
            fragColor = vec4(mix(c.rgb, vec3(n), fade * 0.25), c.a);
        """)
        "Grain" -> frag("""
            float strength = clamp(uParam0.x / 32.0, 0.0, 2.0);
            float n = (hash12(vUv * max(vec2(64.0), uScreenResolution) + uTimeX * 41.0) - 0.5) * 0.055 * strength;
            fragColor = vec4(clamp(c.rgb + n, 0.0, 1.0), c.a);
        """)
        "Compression" -> frag("""
            float p = clamp(uParam0.x, 0.0, 9.0);
            float t = floor(uTimeX * 12.0);
            vec2 blkA = floor(vUv * vec2(24.0, 19.0)) * 4.0 * t;
            vec2 blkB = floor(vUv * vec2(38.0, 14.0)) * 4.0 * t;
            float hA = hash12(blkA);
            float hB = hash12(blkB);
            float hT = hash12(vec2(t * 2.0, t));
            float offX = clamp(hT * (hA * hA * hA) * (hB * hB * hB) * p * 0.02, 0.0, 0.14);
            fragColor = vec4(texture(uSourceTex, clamp(vec2(vUv.x + offX, vUv.y), 0.0, 1.0)).rgb, c.a);
        """)
        "Glitch" -> frag("""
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
        "Blur" -> frag("""
            vec2 pxStep = clamp(uParam0.x, 0.0, 8.0) / max(vec2(1.0), uScreenResolution);
            vec3 sum = vec3(0.0);
            for (int x = -1; x <= 1; x++) {
                float wx = (x == 0) ? 2.0 : 1.0;
                for (int y = -1; y <= 1; y++) {
                    float wy = (y == 0) ? 2.0 : 1.0;
                    sum += texture(uSourceTex, clamp(vUv + vec2(float(x), float(y)) * pxStep, 0.0, 1.0)).rgb * (wx * wy);
                }
            }
            fragColor = vec4(sum * 0.0625, c.a);
        """)
        "BlurFocus" -> frag("""
            float sz = clamp(uParam0.x, 0.0, 16.0);
            vec2 center = vec2(uParam0.y, uParam0.z) * 0.5 + 0.5;
            vec2 d = vUv - center;
            float r2 = dot(d, d);
            vec2 dir = d * r2;
            vec3 acc = c.rgb;
            for (int k = 1; k <= 6; k++) {
                float w = (float(k) / 6.0) * sz * 0.14;
                acc += texture(uSourceTex, clamp(vUv + dir * w, 0.0, 1.0)).rgb;
            }
            fragColor = vec4(acc / 7.0, c.a);
        """)
        "GaussianBlur" -> frag("""
            float sz = clamp(uParam0.x, 0.0, 12.0) * 0.45;
            vec2 texel = (1.0 / max(vec2(1.0), uScreenResolution)) * uParam1.xy * sz;
            vec3 sum = c.rgb * 0.227027;
            sum += (texture(uSourceTex, clamp(vUv + texel * 1.384615, 0.0, 1.0)).rgb
                  + texture(uSourceTex, clamp(vUv - texel * 1.384615, 0.0, 1.0)).rgb) * 0.316216;
            sum += (texture(uSourceTex, clamp(vUv + texel * 3.230769, 0.0, 1.0)).rgb
                  + texture(uSourceTex, clamp(vUv - texel * 3.230769, 0.0, 1.0)).rgb) * 0.070270;
            fragColor = vec4(sum, c.a);
        """)
        "RadialBlur" -> frag("""
            float inten = clamp(uParam0.x, -1.5, 1.5) * 0.008;
            vec2 dir = vUv - 0.5;
            vec3 sum = vec3(0.0);
            for (int i = 0; i < 8; i++) {
                float s = float(i) / 7.0;
                sum += texture(uSourceTex, clamp(vUv - dir * inten * s, 0.0, 1.0)).rgb;
            }
            fragColor = vec4(sum / 8.0, c.a);
        """)
        "Sharpen" -> frag("""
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
        "Fisheye" -> frag("""
            float d = clamp(uParam0.x, -2.0, 2.5) - 0.5;
            vec2 p = vUv - 0.5;
            float r = length(p);
            vec2 uv = vUv;
            if (d > 0.0001 && r > 0.0001) {
                float power = d * 4.442894;
                float bind = 0.5;
                float denom = max(0.0001, tan(min(1.45, bind * power)));
                uv = 0.5 + normalize(p) * tan(min(1.45, r * power)) * (bind / denom);
            } else if (d < -0.0001 && r > 0.0001) {
                float power = -d * 4.442894;
                float denom = max(0.0001, atan(0.5 * power * 10.0));
                uv = 0.5 + normalize(p) * atan(r * power * 10.0) * (0.5 / denom);
            }
            fragColor = vec4(texture(uSourceTex, clamp(uv, 0.0, 1.0)).rgb, c.a);
        """)
        "Waves" -> frag("""
            float waveInt = uParam0.x;
            float off = sin((uTimeX * 0.1 + vUv.y) * (waveInt - 10.0)) * 0.005
                      + sin((uTimeX * 0.07 + vUv.y) * waveInt) * 0.009;
            fragColor = vec4(texture(uSourceTex, clamp(vec2(vUv.x + off, vUv.y), 0.0, 1.0)).rgb, c.a);
        """)
        "Rain" -> frag("""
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
        "Blizzard" -> frag("""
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
        "PixelSnow" -> frag("""
            float thresh = clamp(uParam0.x, 0.5, 1.0);
            vec2 grid = vec2(64.0, 36.0);
            vec2 p = vUv * grid + vec2(sin(uTimeX) * 1.5, uTimeX * 8.0);
            vec2 id = floor(p);
            float h = hash12(id);
            float snow = step(1.0 - (1.01 - thresh) * 2.2, h);
            fragColor = vec4(mix(c.rgb, vec3(1.0), snow * 0.50), c.a);
        """)
        "HexagonBlack" -> frag("""
            float sz = clamp(uParam0.x, 0.1, 6.0);
            vec2 res = max(vec2(1.0), uScreenResolution);
            vec2 st = (vUv * res) / (22.0 * sz);
            vec2 r = vec2(1.0, 1.7320508);
            vec2 h = r * 0.5;
            vec2 a = mod(st, r) - h;
            vec2 b = mod(st - h, r) - h;
            vec2 gv = dot(a, a) < dot(b, b) ? a : b;
            vec2 id = st - gv;
            vec2 suv = clamp((id * (22.0 * sz)) / res, 0.0, 1.0);
            float edge = smoothstep(0.50, 0.44, max(abs(gv.x), dot(abs(gv), normalize(r))));
            vec3 col = texture(uSourceTex, suv).rgb * edge;
            fragColor = vec4(col, c.a);
        """)
        "Neon" -> frag("""
            float weight = clamp(uParam0.x, 0.5, 16.0);
            vec2 tx = (1.0 / max(vec2(1.0), uScreenResolution)) * weight * 0.14;
            vec3 g1 = texture(uSourceTex, vUv + tx).rgb - texture(uSourceTex, vUv - tx).rgb;
            vec3 g2 = texture(uSourceTex, vUv + vec2(-tx.x, tx.y)).rgb - texture(uSourceTex, vUv + vec2(tx.x, -tx.y)).rgb;
            vec3 edge = clamp((abs(g1) + abs(g2)) * 1.1, 0.0, 1.0);
            fragColor = vec4(mix(c.rgb, edge, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "EdgeBlackLine" -> frag("""
            vec2 tx = 1.0 / max(vec2(1.0), uScreenResolution);
            vec3 g1 = texture(uSourceTex, vUv + tx).rgb - texture(uSourceTex, vUv - tx).rgb;
            vec3 g2 = texture(uSourceTex, vUv + vec2(-tx.x, tx.y)).rgb - texture(uSourceTex, vUv + vec2(tx.x, -tx.y)).rgb;
            float e = length(abs(g1) + abs(g2));
            vec3 fx = mix(c.rgb, vec3(0.0), smoothstep(0.28, 0.72, e) * 0.65);
            fragColor = vec4(mix(c.rgb, fx, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "NightVision" -> frag("""
            float lum = dot(c.rgb, vec3(0.299, 0.587, 0.114));
            float scan = 0.92 + 0.08 * sin(vUv.y * 220.0);
            float n = (hash12(vUv * 420.0 + uTimeX * 30.0) - 0.5) * 0.05;
            float vig = smoothstep(1.05, 0.30, length(vUv - 0.5));
            vec3 nv = vec3(0.18, 0.92, 0.28) * clamp(lum * 1.05 + n, 0.0, 1.0) * scan * vig;
            fragColor = vec4(mix(c.rgb, nv, clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "Funk" -> frag("""
            float ang = uTimeX * 2.4;
            vec3 k = vec3(0.57735);
            float ca = cos(ang);
            vec3 rot = c.rgb * ca + cross(k, c.rgb) * sin(ang) + k * dot(k, c.rgb) * (1.0 - ca);
            fragColor = vec4(mix(c.rgb, clamp(rot * 1.02, 0.0, 1.0), clamp(uIntensity, 0.0, 1.0)), c.a);
        """)
        "Drawing" -> frag("""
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
        "OilPaint" -> frag("""
            float r = clamp(uParam0.x, 0.4, 2.4);
            vec2 tx = r / max(vec2(1.0), uScreenResolution);
            vec3 m0 = (texture(uSourceTex, vUv).rgb + texture(uSourceTex, vUv + vec2(-tx.x, 0.0)).rgb + texture(uSourceTex, vUv + vec2(0.0, -tx.y)).rgb) / 3.0;
            vec3 m1 = (texture(uSourceTex, vUv).rgb + texture(uSourceTex, vUv + vec2(tx.x, 0.0)).rgb + texture(uSourceTex, vUv + vec2(0.0, tx.y)).rgb) / 3.0;
            vec3 col = floor(mix(m0, m1, 0.5) * 16.0 + 0.5) / 16.0;
            fragColor = vec4(col, c.a);
        """)
        "SuperDot" -> frag("""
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
        "WaterDrop" -> frag("""
            float d = uParam0.x;
            float scale = mix(1.0, 4.5, clamp((64.0 - d) / 56.0, 0.0, 1.0));
            vec2 p = vUv * vec2(14.0, 9.0);
            vec2 id = floor(p);
            vec2 gv = fract(p) - 0.5;
            float r = length(gv);
            float has = step(0.62, hash12(id));
            float lens = smoothstep(0.40, 0.0, r) * has;
            vec2 uv = clamp(vUv - gv * lens * 0.011 * scale, 0.0, 1.0);
            fragColor = texture(uSourceTex, uv);
        """)
        "LightWater" -> frag("""
            float inten = clamp(uParam0.x, -2.5, 2.5);
            float w1 = sin(vUv.x * 24.0 + uTimeX * 3.0) * cos(vUv.y * 19.0 - uTimeX * 2.5);
            vec2 uv = clamp(vUv + vec2(w1, -w1) * 0.002 * inten, 0.0, 1.0);
            fragColor = texture(uSourceTex, uv);
        """)
        "Tunnel" -> frag("""
            vec2 p = vUv - 0.5;
            float r = length(p) * 2.0;
            float ang = atan(p.y, p.x) / 6.2831853 + 0.5;
            vec2 puv = vec2(fract(ang), clamp(r, 0.0, 1.0));
            fragColor = texture(uSourceTex, puv);
        """)
        "MotionBlur" -> frag("""
            float scale = clamp(uParam0.x, 0.0, 1.5);
            vec2 dir = (vUv - 0.5) * 0.010 * scale;
            vec3 acc = vec3(0.0);
            for (int i = 0; i < 6; i++) {
                float t = float(i) / 5.0 - 0.5;
                acc += texture(uSourceTex, clamp(vUv + dir * t, 0.0, 1.0)).rgb;
            }
            fragColor = vec4(acc / 6.0, c.a);
        """)
        "Weird3D" -> frag("""
            float off = 0.0028 * clamp(uIntensity, 0.0, 1.5);
            float r = texture(uSourceTex, clamp(vUv + vec2(off, 0.0), 0.0, 1.0)).r;
            float g = c.g;
            float b = texture(uSourceTex, clamp(vUv - vec2(off, 0.0), 0.0, 1.0)).b;
            fragColor = vec4(r, g, b, c.a);
        """)
        else -> frag("""
            fragColor = c;
        """)
    }

    private fun frag(body: String): String = """
#version 330 core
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
