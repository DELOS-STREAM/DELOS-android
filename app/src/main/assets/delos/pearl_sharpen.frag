#version 310 es
// Copyright (c) 2026 DELOS team. GPL-3.0-or-later.
// DELOS Pearl, pass 3 of 3, at the target's size: the limited sharpen of the upscaled picture (the strongest lobe that
// keeps every channel inside 0..1, at most SHARPEN_LIMIT, SHARPEN_STOPS weaker), faded out by the noise gate where the
// five-pixel luma range is below GATE_HIGH; then, for a Sharpness above 0, Sharpen only's contrast-adaptive sharpen of
// that result at `extra` behind the same gate. PearlFilter.sharpen is the CPU reference and explains the constants;
// keep the two in step. Per colour channel, in the stream's encoding.
precision highp float;
precision highp int;
uniform highp sampler2D source;
// The Sharpness setting's extra sharpening, 0 (none) to EXTRA_MAX (PearlFilter.extraStrength)
uniform float extra;
out vec4 color;

const float GATE_LOW = 0.00392156862745098;
const float GATE_HIGH = 0.023529411764705882;
const float SHARPEN_STOPS = 0.2;
const float SHARPEN_LIMIT = 0.1875;
const float RATIO_FLOOR = 0.000001;
// SharpenOnly.MAX_PEAK and SharpenOnly.MIN_MAX: the extra sharpening is Sharpen only's filter
const float MAX_PEAK = 0.2;
const float MIN_MAX = 0.0001;
const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

ivec2 last;

vec3 at(ivec2 q) { return texelFetch(source, clamp(q, ivec2(0), last), 0).rgb; }

float lumaRange(vec3 e, vec3 b, vec3 d, vec3 f, vec3 h) {
    float le = dot(e, LUMA), lb = dot(b, LUMA), ld = dot(d, LUMA), lf = dot(f, LUMA), lh = dot(h, LUMA);
    return max(max(max(le, lb), max(ld, lf)), lh) - min(min(min(le, lb), min(ld, lf)), lh);
}

// The gated limited sharpen of the pixel q (inside the picture)
vec3 limited(ivec2 q) {
    vec3 e = at(q), b = at(q + ivec2(0, -1)), d = at(q + ivec2(-1, 0)), f = at(q + ivec2(1, 0)), h = at(q + ivec2(0, 1));
    vec3 mn = min(min(b, d), min(f, h)), mx = max(max(b, d), max(f, h));
    vec3 toLow = min(mn, e) / max(4.0 * mx, vec3(RATIO_FLOOR));
    vec3 toHigh = (1.0 - max(mx, e)) / min(4.0 * mn - 4.0, vec3(-RATIO_FLOOR));
    vec3 room = max(-toLow, toHigh);
    float lobe = clamp(max(room.r, max(room.g, room.b)), -SHARPEN_LIMIT, 0.0) * exp2(-SHARPEN_STOPS);
    vec3 sharp = (lobe * (b + d + f + h) + e) / (4.0 * lobe + 1.0);
    return mix(e, sharp, smoothstep(GATE_LOW, GATE_HIGH, lumaRange(e, b, d, f, h)));
}

void main() {
    last = textureSize(source, 0) - 1;
    ivec2 q = ivec2(gl_FragCoord.xy);
    vec3 o = limited(q);
    if (extra > 0.0) {
        vec3 b = limited(clamp(q + ivec2(0, -1), ivec2(0), last)), d = limited(clamp(q + ivec2(-1, 0), ivec2(0), last));
        vec3 f = limited(clamp(q + ivec2(1, 0), ivec2(0), last)), h = limited(clamp(q + ivec2(0, 1), ivec2(0), last));
        vec3 mn = min(min(min(d, o), min(f, b)), h), mx = max(max(max(d, o), max(f, b)), h);
        vec3 amp = sqrt(clamp(min(mn, 1.0 - mx) / max(mx, vec3(MIN_MAX)), 0.0, 1.0));
        vec3 w = -amp * (MAX_PEAK * sqrt(extra));
        vec3 cas = clamp(((b + d + f + h) * w + o) / (1.0 + 4.0 * w), 0.0, 1.0);
        o = mix(o, cas, smoothstep(GATE_LOW, GATE_HIGH, lumaRange(o, b, d, f, h)));
    }
    color = vec4(clamp(o, 0.0, 1.0), 1.0);
}
