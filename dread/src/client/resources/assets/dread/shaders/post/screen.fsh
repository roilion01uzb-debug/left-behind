#version 330
#extension GL_ARB_separate_shader_objects : require

// Dread's screen effect: effect frames (sideways tears, colour split, rolling), the stare's sick grade and
// closing-in, and the presence's heavier dark edge on the side it is on.

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform DreadFx {
    float Grade;          // 0..1 washed-out, red-black shadows, crushed
    float Split;          // 0..1 colour channels pulled apart
    float Tear;           // 0..1 bands of the picture torn sideways
    float Seed;           // changes with every effect frame
    float Presence;       // 0..1 something unseen is near
    float PresenceSide;   // -1 left .. 1 right
    float PresenceBehind; // 0 ahead .. 1 behind
    float Pinch;          // 0..1 the picture draws in toward the middle
    float Time;           // seconds, for the grain and the breathing
};

layout(location = 0) out vec4 fragColor;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

void main() {
    vec2 uv = texCoord;
    float t = Time;

    // Torn bands: a few horizontal strips jump sideways, each frame a different few.
    float bands = 18.0 + floor(hash(vec2(Seed, 3.1)) * 30.0);
    float band = floor(uv.y * bands);
    float pick = hash(vec2(band, Seed));
    if (pick < Tear * 0.45) {
        uv.x += (hash(vec2(band, Seed + 7.0)) - 0.5) * 0.12 * Tear;
    }
    // The whole frame slips a little up or down.
    uv.y += (hash(vec2(Seed, 9.0)) - 0.5) * 0.012 * Tear;

    // Drawing in: the middle swells slightly toward you, the edges pull away.
    vec2 c = uv - 0.5;
    float r2 = dot(c, c);
    uv = 0.5 + c * (1.0 - Pinch * 0.22 * (0.6 - r2));

    // Presence: the picture leans very slightly toward where it is, breathing.
    uv.x += PresenceSide * Presence * 0.004 * sin(t * 0.9);

    // Colours pulled apart outward from the middle.
    vec2 dir = uv - 0.5;
    float s = Split * 0.014 + Tear * 0.004;
    vec3 col;
    col.r = texture(InSampler, clamp(uv + dir * s, 0.0, 1.0)).r;
    col.g = texture(InSampler, clamp(uv, 0.0, 1.0)).g;
    col.b = texture(InSampler, clamp(uv - dir * s, 0.0, 1.0)).b;

    // The stare's grade: colour drains away, shadows sink to a deep red-black, contrast hardens.
    float luma = dot(col, vec3(0.299, 0.587, 0.114));
    vec3 g = mix(col, vec3(luma), Grade * 0.8);
    vec3 shadowTint = vec3(0.32, 0.03, 0.05);
    g = mix(g, g * (1.0 - Grade * 0.3) + shadowTint * (1.0 - luma) * 0.18 * Grade, Grade);
    g = pow(max(g, 0.0), vec3(1.0 + Grade * 0.6));

    // Presence: the side it is on is darker, and more so when it is behind you.
    vec2 vc = vec2(0.5 - PresenceSide * 0.22, 0.5);
    float v = smoothstep(0.28, 0.9, length((texCoord - vc) * vec2(1.4, 1.0)));
    g *= 1.0 - v * Presence * (0.55 + 0.3 * PresenceBehind);
    g = mix(g, vec3(dot(g, vec3(0.333))), Presence * 0.25);

    // Scanlines while the frames skip.
    g *= 1.0 - Tear * 0.18 * step(0.5, fract(texCoord.y * OutSize.y * 0.5));

    // Fine grain that never sits still.
    float n = hash(texCoord * OutSize + vec2(fract(t * 7.0) * 100.0, fract(t * 13.0) * 100.0)) - 0.5;
    g += n * (0.04 * Grade + 0.05 * Presence + 0.07 * Tear);

    fragColor = vec4(clamp(g, 0.0, 1.0), 1.0);
}
