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
    float Broken;         // 0..1 the picture is a broken pane
    float BrokenReach;    // how far out it has cracked, in screen heights
    float BrokenX;        // where it was hit
    float BrokenY;
    float BrokenSeed;     // a different pane every time
    float Frost;          // 0..1 how far frost has grown in from the edges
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

vec2 hash2(vec2 p) {
    return vec2(hash(p + 3.7), hash(p * 1.31 + 17.9));
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

// The pane. Where it was hit, straight cracks run out to the frame, and between two of those it breaks straight across,
// further apart the further out. Gives the piece's own number, how near its edge is, and which side of it you are on.
const float SPOKES = 11.0;

float spoke(float i) {
    return (i + 0.74 * (hash(vec2(mod(i, SPOKES) + 0.5, BrokenSeed + 1.7)) - 0.5)) * 6.2831853 / SPOKES;
}

float ring(float sector, float n) {
    return 0.026 * pow(1.72, n + 0.7 * (hash(vec2(sector + 2.3, n * 1.7 + BrokenSeed)) - 0.5));
}

// Not every piece broke across everywhere.
bool whole(float sector, float n) {
    return n > 0.5 && hash(vec2(sector * 3.1 + 4.7, n + BrokenSeed * 1.3)) > 0.6;
}

// Between two spokes: how far out you are, as straight lines across count it.
float across(float r, float a, float a0, float a1, float sector) {
    float off = a - 0.5 * (a0 + a1);
    float lean = 0.5 * (hash(vec2(sector + 0.7, BrokenSeed + 8.0)) - 0.5);
    return r * (cos(off) + lean * sin(off)) / cos(0.5 * (a1 - a0));
}

vec4 pane(vec2 p) {
    float r = length(p);
    float a = atan(p.y, p.x);
    if (a < 0.0) a += 6.2831853;
    float i = floor(a / 6.2831853 * SPOKES);
    if (a < spoke(i)) i -= 1.0;
    else if (a >= spoke(i + 1.0)) i += 1.0;
    float a0 = spoke(i), a1 = spoke(i + 1.0);
    float sector = mod(i, SPOKES);
    float side = min(r * sin(a - a0), r * sin(a1 - a));
    float u = across(r, a, a0, a1, sector);
    // Past one of the breaks straight across, the piece behind it split once more.
    float splits = 3.0 + floor(4.0 * hash(vec2(sector + 1.9, BrokenSeed + 3.0)));
    float edge = u - ring(sector, splits);
    if (edge > 0.0) {
        float mid = mix(a0, a1, 0.35 + 0.3 * hash(vec2(sector + 7.1, BrokenSeed)));
        side = min(side, r * sin(abs(a - mid)));
        if (a < mid) a1 = mid;
        else a0 = mid;
        sector += a < mid ? 20.0 : 40.0;
        u = across(r, a, a0, a1, sector);
        splits = -1.0;
    }
    float n = floor(log(max(u, 0.001) / 0.026) / log(1.72));
    if (u < ring(sector, n)) n -= 1.0;
    else if (u >= ring(sector, n + 1.0)) n += 1.0;
    float lo = n, hi = n + 1.0;
    for (int k = 0; k < 2; k++) {
        if (lo != splits && whole(sector, lo)) lo -= 1.0;
        if (hi != splits && whole(sector, hi)) hi += 1.0;
    }
    edge = min(abs(edge), min(u - ring(sector, lo), ring(sector, hi) - u));
    return vec4(sector, lo, min(side, edge), side < edge ? sign(a - 0.5 * (a0 + a1)) : 1.0);
}

// Frost flowers: every crystal grows its own way from its own middle, a stem with side needles, and needles on those.
vec2 fern(vec2 q, float scale) {
    vec2 g = q * scale, cell = floor(g);
    float best = 9.0, second = 9.0;
    vec2 at = vec2(0.0), id = vec2(0.0);
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 c = cell + vec2(x, y);
            vec2 d = g - c - 0.15 - 0.7 * hash2(c + scale);
            float l = dot(d, d);
            if (l < best) {
                second = best;
                best = l;
                at = d;
                id = c;
            } else if (l < second) {
                second = l;
            }
        }
    }
    float a = hash(id * 1.7 + scale) * 6.2831853;
    vec2 l = vec2(cos(a) * at.x + sin(a) * at.y, -sin(a) * at.x + cos(a) * at.y);
    float y = abs(l.y);
    float s = l.x * 9.0 - y * 5.2;
    float needle = abs(fract(s) - 0.5) * 2.0;
    float longest = 0.25 + 0.75 * hash(vec2(floor(s), id.x * 3.0 + id.y * 7.0));
    float one = smoothstep(0.62, 1.0, needle) * smoothstep(longest, longest * 0.3, y);
    float t = y * 26.0 + (fract(s) - 0.5) * 5.0;
    float small = smoothstep(0.6, 1.0, abs(fract(t) - 0.5) * 2.0) * smoothstep(0.0, 0.5, needle) * smoothstep(longest, longest * 0.3, y) * 0.45;
    float stem = smoothstep(0.03, 0.0, y);
    float border = smoothstep(0.05, 0.0, sqrt(second) - sqrt(best)) * 0.35;
    return vec2(max(max(one, small), max(stem, border)), hash(id + 3.3));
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

    // Broken: every piece shows the world from a slightly different place.
    float seam = 0.0, tilt = 0.0, rim = 0.0, sheen = 0.0, gone = 0.0;
    if (Broken > 0.003) {
        vec2 p = (texCoord - vec2(BrokenX, BrokenY)) * vec2(aspect, 1.0);
        float r = length(p);
        float cracked = smoothstep(BrokenReach, BrokenReach - 0.08, r);
        vec4 piece = pane(p);
        float own = hash(piece.xy + 5.0);
        vec2 way = hash2(piece.xy + 5.0) - 0.5;
        vec2 hit = vec2(BrokenX, BrokenY);
        uv += way * 0.07 * Broken * cracked;
        uv = mix(uv, hit + (uv - hit) * (1.0 + way.y * 0.16), Broken * cracked);
        // A hair thin far out, crushed to white where it was hit.
        float thin = 0.0011 + 0.0011 * smoothstep(0.5, 0.0, r);
        float shown = cracked * min(1.0, Broken * 2.5);
        seam = smoothstep(thin * 1.9, thin * 0.6, piece.z) * shown;
        seam = max(seam, smoothstep(0.02, 0.004, r) * shown);
        rim = smoothstep(thin * 7.0, thin * 1.5, piece.z) * piece.w * shown;
        // Each piece catches some other light, and a few near the middle have fallen out.
        float slope = dot(p, normalize(way + 0.001)) * 5.0 + own * 9.0;
        sheen = (0.35 * own + pow(0.5 + 0.5 * sin(slope), 6.0)) * shown;
        tilt = (own - 0.5) * shown;
        gone = step(0.9, hash(piece.xy * 1.7 + BrokenSeed)) * step(piece.y, 2.5) * shown;
    }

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

    if (Broken > 0.003) {
        // One side of a crack catches the light and the other is dark.
        float around = luma(pic(vec2(0.5, 0.75))) * 0.5 + 0.12;
        col *= 1.0 + tilt * 0.4;
        col = mix(col, vec3(0.012), gone * 0.93);
        col += vec3(0.8, 0.88, 1.0) * sheen * around * 0.16 * (1.0 - gone);
        col *= 1.0 - 0.45 * max(0.0, -rim);
        col += vec3(0.8, 0.88, 1.0) * max(0.0, rim) * around * 0.3;
        col = mix(col, vec3(0.86, 0.91, 0.97) * (0.35 + around), seam * (0.45 + 0.5 * hash(floor(texCoord * OutSize / 26.0))));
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

    // Frost: it grows in from the edges, crystal by crystal, and what is behind it goes pale and soft.
    if (Frost > 0.01) {
        vec2 q = texCoord * vec2(aspect, 1.0);
        vec2 e = min(texCoord, 1.0 - texCoord) * vec2(aspect, 1.0);
        float corner = min(e.x, e.y) + 0.35 * max(0.0, 0.3 - max(e.x, e.y)) * -1.0;
        vec2 warp = vec2(noise(q * 7.0), noise(q * 7.0 + 5.0)) - 0.5;
        vec2 big = fern(q + 0.05 * warp, 7.0);
        vec2 fine = fern(q + 0.03 * warp + 0.7, 19.0);
        float reach = Frost * 0.30;
        float grown = corner + 0.10 * (noise(q * 4.0) - 0.5) + 0.10 * (big.y - 0.5) + 0.03 * (fine.y - 0.5);
        float ice = smoothstep(reach, reach * 0.1, grown);
        float tips = smoothstep(reach * 1.2, reach * 0.7, grown);
        float rime = 0.55 * noise(q * 90.0) + 0.45 * noise(q * 210.0);
        vec2 o = vec2(0.008 / aspect, 0.008);
        vec3 behind = 0.2 * (pic(uv) + pic(uv + o) + pic(uv - o) + pic(uv + vec2(o.x, -o.y)) + pic(uv + vec2(-o.x, o.y)));
        // It has no light of its own: it shows what light there is.
        float lit = 0.10 + 0.8 * luma(behind);
        vec3 white = vec3(0.74, 0.85, 0.97);
        g = mix(g, behind * 0.4 + white * lit * (0.35 + 0.55 * rime + 0.25 * fine.y), ice * 0.9);
        g += white * lit * (big.x * (0.25 + 0.75 * rime) * tips * 0.55 + fine.x * rime * tips * 0.6);
        g += white * lit * 2.0 * smoothstep(0.985, 1.0, hash(floor(texCoord * OutSize * 0.5))) * ice;
    }

    // A breath of grain, like a film that has been copied too often.
    float n = hash(texCoord * OutSize + vec2(fract(Time * 7.0) * 100.0, fract(Time * 13.0) * 100.0)) - 0.5;
    g += n * (0.03 * Grade + 0.03 * Presence);

    fragColor = vec4(clamp(g, 0.0, 1.0), 1.0);
}
