#version 330
#extension GL_ARB_separate_shader_objects : require

// Dread's screen effect: seeing double, impact frames (a flash too bright to see in), the stare's drained colours and closing in, and the presence's
// heavier dark edge on the side it is on. Nothing in here tears, stutters or has scanlines: he isn't a broken screen.

uniform sampler2D InSampler;
// Both from photographs (tools/fx/photos.py), and what is in them isn't colour.
uniform sampler2D IceSampler;    // r: how the ice is shaped, g: how thick, b: when it gets there
uniform sampler2D GlassSampler;  // rg: which way each piece leans, b: the cracks

layout(location = 0) in vec2 texCoord;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform DreadFx {
    float Grade;          // 0..1 colour drains, shadows sink
    float Twice;          // 0..1 two pictures of the world, apart
    float Impact;         // 1..2 an impact frame, from its first to its last moment; 1..0 your eyes recovering from it
    float Seed;           // which way they slide apart
    float Presence;       // 0..1 something unseen is near
    float PresenceSide;   // -1 left .. 1 right
    float PresenceBehind; // 0 ahead .. 1 behind
    float Pinch;          // 0..1 the picture draws in toward the middle
    float Time;           // seconds
    float Broken;         // 0..1 the picture is a broken pane
    float BrokenReach;    // how far out it has cracked, in screen heights
    float BrokenX;        // where it was hit
    float BrokenY;
    float BrokenSeed;     // a different pane every time
    float Frost;          // 0..1 how far frost has grown in from the edges
    float Stopped;        // 0..1 time stands still
    float Passing;        // 0..1 something cold is going through you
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

// The glass around the place it was hit, turned and mirrored so that it isn't the same every time.
vec2 broken(vec2 p) {
    float a = (hash(vec2(BrokenSeed, 4.2)) - 0.5) * 0.9;
    p = vec2(cos(a) * p.x - sin(a) * p.y, sin(a) * p.x + cos(a) * p.y);
    if (mod(BrokenSeed, 2.0) > 0.5) p.x = -p.x;
    if (mod(BrokenSeed, 4.0) > 1.5) p.y = -p.y;
    return 0.5 + p * vec2(0.52, -0.78);
}

// What the picture looks like out of focus.
vec3 dim(vec2 uv, float reach, float aspect, float turn) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 12; i++) {
        float a = float(i) * 2.399963 + turn, r = sqrt((float(i) + 0.5) / 12.0) * reach;
        sum += pic(uv + vec2(cos(a) / aspect, sin(a)) * r);
    }
    return sum / 12.0;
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

    // Broken: every piece leans its own way, and shows the world from a slightly different place.
    vec3 split = vec3(0.0);
    float cracks = 0.0, under = 0.0, lean = 0.0, shown = 0.0;
    if (Broken > 0.003) {
        vec2 p = (texCoord - vec2(BrokenX, BrokenY)) * vec2(aspect, 1.0);
        float r = length(p);
        shown = smoothstep(BrokenReach, BrokenReach - 0.12, r);
        vec3 piece = texture(GlassSampler, broken(p)).rgb;
        vec2 way = (piece.rg - 0.5) * shown;
        uv += way * vec2(1.0 / aspect, 1.0) * 0.16 * Broken;
        float firm = shown * min(1.0, Broken * 2.0);
        cracks = smoothstep(0.12, 0.95, piece.b) * firm;
        // The crack has a depth: on its other side lies its shadow.
        under = smoothstep(0.12, 0.95, texture(GlassSampler, broken(p + vec2(0.0016, 0.0024))).b) * firm;
        lean = dot(way, vec2(0.6, 0.8)) * Broken;
        // Along a crack light is bent far more, and red and blue part.
        float bent = smoothstep(0.02, 0.4, cracks);
        split = bent * vec3(0.012, 0.0, -0.012);
    }

    // An impact frame: for an instant far more light than an eye or a lens can take. Everything smears out from the middle,
    // red furthest, what was bright burns out and spills over, and what stands in front of it is nothing but its shape.
    if (Impact > 1.0) {
        float gone = Impact - 1.0;
        vec2 d = uv - 0.5;
        float jitter = hash(texCoord * OutSize + Seed);
        vec3 lit = vec3(0.0);
        vec3 sum = vec3(0.0);
        for (int i = 0; i < 18; i++) {
            float t = (float(i) + jitter) / 18.0;
            float w = 1.0 - 0.75 * t;
            vec3 one = vec3(pic(0.5 + d * (1.0 - 0.21 * t)).r, pic(0.5 + d * (1.0 - 0.18 * t)).g, pic(0.5 + d * (1.0 - 0.15 * t)).b);
            lit += one * w;
            sum += w;
        }
        lit /= sum;
        float around = 0.0;
        vec3 spill = vec3(0.0);
        for (int i = 0; i < 24; i++) {
            float a = float(i) * 2.399963 + jitter * 6.2831853, r = sqrt((float(i) + 0.5) / 24.0);
            around += luma(pic(vec2(fract(float(i) * 0.618 + 0.13), (float(i) + 0.5) / 24.0)));
            vec3 near = pic(uv + vec2(cos(a) / aspect, sin(a)) * r * 0.09);
            spill += near * smoothstep(0.0, 0.5, luma(near));
        }
        around = max(around / 24.0, 0.02);
        vec3 x = mix(lit, pic(uv), 0.25) / around;
        float bare = luma(x);
        x = mix(vec3(bare), x, 0.22);
        x = pow(max(x, 0.0), vec3(2.3)) * mix(1.9, 0.75, gone) * vec3(0.93, 0.97, 1.1);
        x += spill / 24.0 / around * mix(1.3, 0.5, gone) * vec3(1.05, 0.95, 1.0);
        vec3 shown = 1.0 - exp(-x * 0.62);
        shown *= 1.0 - 0.45 * smoothstep(0.35, 0.95, length(d * vec2(1.25, 1.0)));
        shown += (hash(texCoord * OutSize + Seed * 3.1) - 0.5) * 0.07;
        fragColor = vec4(clamp(shown, 0.0, 1.0), 1.0);
        return;
    }

    vec3 col = pic(uv);
    if (split.x > 0.0) col = vec3(pic(uv + split.x).r, col.g, pic(uv + split.z).b);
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

    if (Broken > 0.003) {
        // A piece that leans toward the light is brighter, and shines a little. The cracks catch whatever light there is.
        vec3 light = dim(vec2(0.5, 0.7), 0.4, aspect, 0.0);
        float around = luma(light) + 0.05;
        col *= 1.0 + lean * 2.2;
        col += light * max(0.0, lean) * 0.35;
        col *= 1.0 - 0.6 * max(0.0, under - cracks);
        col = mix(col, light * 0.6 + vec3(0.8, 0.88, 1.0) * around * 1.5 + 0.10, min(1.0, cracks * (0.55 + cracks)));
    }

    // After an impact frame your eyes have to get used to the dark again: dim, grey, soft, a violet stain where it was bright.
    // What burns is bright enough to be seen at once.
    if (Impact > 0.003) {
        vec3 soft = dim(uv, 0.012 * Impact, aspect, 6.2831853 * hash(texCoord * OutSize));
        float was = luma(soft);
        float burns = max(smoothstep(0.18, 0.5, col.r - 0.75 * col.b), smoothstep(0.80, 0.92, luma(col)));
        col = mix(col, soft, min(1.0, Impact * 1.6) * (1.0 - 0.7 * burns));
        col = mix(col, mix(vec3(was), vec3(0.35, 0.3, 0.45) * (0.10 + 0.25 * was), 0.6), Impact * 0.85 * (1.0 - 0.9 * burns));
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

    // Time stands still: the colour has stopped as well. What is left is the grey of an old photograph, sharp and a little cold.
    if (Stopped > 0.003) {
        vec2 o = 1.0 / OutSize;
        float here = luma(g);
        float round = 0.25 * (luma(pic(uv + vec2(o.x, 0.0))) + luma(pic(uv - vec2(o.x, 0.0))) + luma(pic(uv + vec2(0.0, o.y))) + luma(pic(uv - vec2(0.0, o.y))));
        float sharp = max(0.0, here + (here - round) * 0.7);
        vec3 plate = 1.12 * pow(sharp, 0.70) * vec3(0.93, 1.0, 1.10);
        plate = plate / (1.0 + 0.12 * plate);
        plate *= 1.0 - 0.5 * smoothstep(0.35, 0.95, length((texCoord - 0.5) * vec2(1.3, 1.0)));
        g = mix(g, plate, Stopped * 0.93);
    }

    // He goes through you: the light goes out from the edges, and what is left of it is his colour.
    if (Passing > 0.003) {
        float r = length((texCoord - 0.5) * vec2(1.25, 1.0));
        vec3 his = vec3(luma(dim(uv, 0.02 * Passing, aspect, 0.0))) * vec3(0.55, 0.78, 1.15);
        g = mix(g, his, Passing * 0.85) * (1.0 - Passing * (0.35 + 0.6 * smoothstep(0.1, 0.75, r)));
    }

    // Frost: it grows in from the edges, feather by feather. You see the world through it bent and out of focus.
    if (Frost > 0.01) {
        vec2 o = 1.0 / vec2(1600.0, 900.0);
        vec3 ice = texture(IceSampler, texCoord).rgb;
        vec2 slope = vec2(ice.r - texture(IceSampler, texCoord + vec2(o.x, 0.0)).r, ice.r - texture(IceSampler, texCoord + vec2(0.0, o.y)).r);
        float age = Frost * 0.62 - ice.b;
        float feather = smoothstep(-0.015, 0.05, age) * ice.g;
        float solid = smoothstep(0.02, 0.17, age);
        float cover = clamp(solid * (0.55 + 0.45 * ice.g) + feather * 0.75, 0.0, 1.0);
        vec3 behind = dim(uv + slope * vec2(0.10, 0.17), 0.018, aspect, 6.2831853 * hash(texCoord * OutSize));
        // It has no light of its own: it shows what light there is, brighter where the ice stands up to it.
        float lit = 0.075 + luma(behind) * 1.1 + 0.12 * luma(dim(vec2(0.5, 0.6), 0.45, aspect, 0.0));
        float shape = clamp((ice.r - 0.5) * 2.6 + dot(slope, vec2(-0.5, 1.0)) * 3.0, -0.75, 1.6);
        vec3 rime = mix(behind, vec3(0.80, 0.89, 1.0) * lit, 0.55) * (1.0 + shape);
        rime += vec3(0.85, 0.93, 1.0) * lit * pow(max(0.0, shape), 2.0) * 0.5;
        g = mix(g, rime, cover * 0.94);
    }

    // A breath of grain, like a film that has been copied too often.
    float n = hash(texCoord * OutSize + vec2(fract(Time * 7.0) * 100.0, fract(Time * 13.0) * 100.0)) - 0.5;
    g += n * (0.03 * Grade + 0.03 * Presence);

    fragColor = vec4(clamp(g, 0.0, 1.0), 1.0);
}
