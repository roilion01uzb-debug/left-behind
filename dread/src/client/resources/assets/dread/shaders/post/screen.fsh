#version 330
#extension GL_ARB_separate_shader_objects : require

// Dread's screen effect: seeing double, impact frames, the stare's drained colours and closing in, and the presence's
// heavier dark edge on the side it is on. Nothing in here tears, stutters or has scanlines: he isn't a broken screen.

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform DreadFx {
    float Grade;          // 0..1 colour drains, shadows sink
    float Twice;          // 0..1 two pictures of the world, apart
    float Impact;         // 0, or 1 white on black, or 2 black on white
    float Seed;           // which way they slide apart
    float Presence;       // 0..1 something unseen is near
    float PresenceSide;   // -1 left .. 1 right
    float PresenceBehind; // 0 ahead .. 1 behind
    float Pinch;          // 0..1 the picture draws in toward the middle
    float Time;           // seconds
};

layout(location = 0) out vec4 fragColor;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

vec3 pic(vec2 uv) {
    return texture(InSampler, clamp(uv, 0.0, 1.0)).rgb;
}

float luma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

void main() {
    vec2 uv = texCoord;
    float aspect = OutSize.x / max(OutSize.y, 1.0);

    // Drawing in: the middle swells slightly toward you, the edges pull away.
    vec2 c = uv - 0.5;
    float r2 = dot(c, c);
    uv = 0.5 + c * (1.0 - Pinch * 0.2 * (0.6 - r2));

    // Presence: the picture leans very slightly toward where it is, breathing.
    uv.x += PresenceSide * Presence * 0.004 * sin(Time * 0.9);

    // An impact frame: black and white, with the edges dragged out from the middle like ink lines.
    if (Impact > 0.5) {
        vec2 d = uv - 0.5;
        float l = 0.0;
        for (int i = 0; i < 8; i++) l += luma(pic(0.5 + d * (1.0 - 0.018 * float(i))));
        l /= 8.0;
        float around = 0.0;
        for (int i = 0; i < 12; i++) around += luma(pic(vec2(fract(float(i) * 0.618 + 0.13), (float(i) + 0.5) / 12.0)));
        around /= 12.0;
        float ang = atan(d.y, d.x * aspect);
        float line = hash(vec2(floor(ang * 46.0), Seed + Impact));
        float far = smoothstep(0.16, 0.62, length(d * vec2(aspect, 1.0)));
        float ink = smoothstep(-0.03, 0.03, l - mix(max(around * 0.9, 0.05), line * 0.7, far * 0.65));
        if (Impact > 1.5) ink = 1.0 - ink;
        fragColor = vec4(vec3(ink) * vec3(0.98, 0.97, 0.94), 1.0);
        return;
    }

    vec3 col = pic(uv);
    if (Twice > 0.004) {
        // The second picture is a little larger, a little late, and drifts. Where they disagree it goes soft and dark.
        float a = Seed + Time * 0.7;
        vec2 off = vec2(cos(a), sin(a * 0.8) * 0.45) * 0.016 * Twice;
        vec2 one = 0.5 + (uv - 0.5) * (1.0 - 0.014 * Twice) + off;
        vec2 two = 0.5 + (uv - 0.5) * (1.0 + 0.010 * Twice) - off;
        vec3 both = 0.5 * (pic(one) + pic(two));
        vec3 dark = min(pic(one), pic(two));
        col = mix(col, mix(both, dark, 0.35), min(1.0, Twice * 1.3));
    }

    // The stare: colour drains away and the shadows sink.
    float l = luma(col);
    vec3 g = mix(col, vec3(l), Grade * 0.85);
    g = mix(g, g * (1.0 - Grade * 0.3), Grade);
    g = pow(max(g, 0.0), vec3(1.0 + Grade * 0.7));

    // Presence: the side it is on is darker, and more so when it is behind you.
    vec2 vc = vec2(0.5 - PresenceSide * 0.22, 0.5);
    float v = smoothstep(0.28, 0.9, length((texCoord - vc) * vec2(1.4, 1.0)));
    g *= 1.0 - v * Presence * (0.55 + 0.3 * PresenceBehind);
    g = mix(g, vec3(dot(g, vec3(0.333))), Presence * 0.3);

    // A breath of grain, like a film that has been copied too often.
    float n = hash(texCoord * OutSize + vec2(fract(Time * 7.0) * 100.0, fract(Time * 13.0) * 100.0)) - 0.5;
    g += n * (0.03 * Grade + 0.03 * Presence);

    fragColor = vec4(clamp(g, 0.0, 1.0), 1.0);
}
