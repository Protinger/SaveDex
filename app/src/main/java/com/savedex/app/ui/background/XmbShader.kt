package com.savedex.app.ui.background

/**
 * XMB-style ambient background for API 33+: a deep emerald gradient, three parallax silk ribbons with a thin
 * bright edge and soft glow, a sprinkle of drifting sparkles, very faint hexagons and bokeh orbs, and a vignette.
 *
 * Only plain GLSL-compatible maths is used (float/float2/float3 aliases) so that the very same body is ported to
 * WebGL in `.claude/swarm/v3/bg_preview.html` for visual review. All motion is a function of `uTime` (seconds),
 * which comes from the shared 15 fps ambient clock; nothing here allocates per frame.
 */
internal const val XMB_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uFine;

float hash21(float2 p) {
    p = fract(p * float2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float orb(float2 p, float2 c, float r) {
    float2 v = (p - c) / r;
    float d2 = dot(v, v);
    return d2 < 4.0 ? exp(-d2 * 2.2) : 0.0;
}

// x: 0..1 across the screen, y: 0..1 bottom to top. A silk sheet: a crisp crest line, a soft glow around it and a
// body that fades away below the crest, plus two hair-thin strands following it. Returns (body, crest, glow).
float3 ribbon(float x, float y, float t, float px, float base, float amp, float freq, float speed,
              float phase, float thick, float tfreq, float tspeed) {
    float yc = base + amp * sin(x * freq + t * speed + phase)
        + 0.40 * amp * sin(x * freq * 2.3 - t * speed * 0.7 + phase * 1.7);
    float dy = y - yc;
    // Past here everything below rounds to nothing, and that is most of the screen.
    if (dy > px * 50.0 || dy < -4.6 * thick) return float3(0.0);

    float body = 0.0;
    float strands = 0.0;
    if (dy < 0.0) {
        float th = thick * (0.65 + 0.35 * sin(x * tfreq + t * tspeed + phase * 2.1));
        body = exp(dy / th) * (1.0 - exp(dy / (px * 3.0)));
        float s1 = (dy + th * (0.55 + 0.25 * sin(x * 5.3 + t * speed * 1.3 + phase))) / (px * 0.9);
        float s2 = (dy + th * (1.25 + 0.35 * sin(x * 3.7 - t * speed * 0.9 + phase * 0.6))) / (px * 0.9);
        strands = 0.45 * exp(-s1 * s1) + 0.30 * exp(-s2 * s2);
    }
    float e = dy / (px * 1.3);
    float crest = exp(-e * e);
    float glow = exp(-abs(dy) / (px * 14.0));

    float vis = 0.35 + 0.65 * smoothstep(-0.5, 0.9, sin(x * 1.25 + phase + t * 0.045));
    return float3(body, crest + strands, glow) * vis;
}

float sparkle(float2 p, float t, float scale, float density, float speed) {
    float2 g = p * scale;
    float2 id = floor(g);
    float2 f = fract(g) - 0.5;
    float h = hash21(id);
    if (h > density) return 0.0;
    float h2 = hash21(id + 17.3);
    float h3 = hash21(id + 41.7);
    float2 pos = 0.30 * float2(sin(t * speed * (0.6 + h2) + h * 40.0), cos(t * speed * (0.5 + h3) + h2 * 40.0));
    float d = length(f - pos);
    float tw = 0.5 + 0.5 * sin(t * (0.45 + h3 * 0.7) + h2 * 6.2831);
    float r = 0.025 + 0.025 * h3;
    return exp(-(d / r) * (d / r)) * tw * tw;
}

half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float aspect = res.x / res.y;
    float px = uFine / res.y;
    float2 uv = float2(fragCoord.x / res.x, 1.0 - fragCoord.y / res.y);
    float2 p = float2(uv.x * aspect, uv.y);
    float t = uTime;

    float3 cAbyss = float3(0.0118, 0.1412, 0.1216);  // #03241F
    float3 cDeep = float3(0.0353, 0.3451, 0.2471);   // #09583F
    float3 cMid = float3(0.0706, 0.6275, 0.4157);    // #12A06A
    float3 cBright = float3(0.2353, 0.7961, 0.4980); // #3CCB7F
    float3 cMist = float3(0.6588, 0.9373, 0.6275);   // #A8EFA0
    float3 cTeal = float3(0.0588, 0.6039, 0.6039);   // #0F9A9A

    // Deep gradient: brighter jade toward the centre-left, emerald then abyss at the edges, slowly shifting
    float2 c = float2(0.30 + 0.05 * sin(t * 0.05), 0.54 + 0.04 * cos(t * 0.043));
    float d = length((uv - c) * float2(0.95, 1.05));
    float3 col = mix(cMid * 0.66, cDeep * 0.85, smoothstep(0.05, 0.62, d));
    col = mix(col, cAbyss, smoothstep(0.42, 1.05, d));
    col += cBright * (0.10 * exp(-d * d * 7.0));
    float tide = 0.5 + 0.5 * sin(uv.x * 2.2 + uv.y * 1.6 + t * 0.06);
    col = mix(col, cTeal * 0.62, tide * smoothstep(0.25, 0.85, d) * 0.28);

    // Very faint legacy identity: two soft orbs
    col += cMist * (orb(p, float2(0.55 * aspect + 0.03 * sin(t * 0.11), 0.62 + 0.03 * cos(t * 0.13)), 0.20) * 0.070);
    col += cBright * (orb(p, float2(0.88 * aspect + 0.03 * cos(t * 0.09), 0.30 + 0.03 * sin(t * 0.12)), 0.15) * 0.055);

    // Silk ribbons, back to front, each with its own speed for parallax
    float3 r1 = ribbon(uv.x, uv.y, t, px, 0.70, 0.050, 4.2, 0.080, 0.8, 0.060, 2.6, 0.060);
    col += cMist * (r1.x * 0.085 + r1.y * 0.16 + r1.z * 0.030);

    float3 r2 = ribbon(uv.x, uv.y, t, px, 0.52, 0.080, 2.6, 0.110, 2.9, 0.120, 2.1, 0.080);
    col = mix(col, cTeal * 0.9, r2.x * 0.10);
    col += cMist * (r2.x * 0.100 + r2.y * 0.24 + r2.z * 0.045);

    float3 r3 = ribbon(uv.x, uv.y, t, px, 0.36, 0.060, 3.4, 0.140, 5.1, 0.100, 3.4, 0.100);
    col += cBright * (r3.x * 0.130 + r3.z * 0.045);
    col += cMist * (r3.y * 0.22);

    // Sparkles: a fine far layer and a sparser, larger near layer drifting differently
    float sp = sparkle(p + float2(t * 0.004, 0.0), t, 22.0, 0.22, 0.10) * 0.45
        + sparkle(p + float2(-t * 0.007, t * 0.002), t, 11.0, 0.18, 0.14) * 0.60;
    col += float3(0.85, 1.0, 0.88) * (sp * smoothstep(0.0, 0.25, uv.y) * 0.55);

    // Gentle vignette
    float vig = 1.0 - smoothstep(0.45, 1.25, length((uv - 0.5) * float2(1.15, 1.0)));
    col *= 0.76 + 0.24 * vig;

    // Dither against 8-bit banding in the smooth greens
    float noise = fract(sin(dot(fragCoord, float2(12.9898, 78.233))) * 43758.5453) - 0.5;
    col += noise * (1.0 / 255.0);

    return half4(half3(clamp(col, 0.0, 1.0)), half(1.0));
}
"""
