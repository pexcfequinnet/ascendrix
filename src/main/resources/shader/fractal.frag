#version 450

layout(location = 0) in vec4 i_colour;
layout(location = 1) in vec2 i_uv;

layout(set = 2, binding = 0) uniform sampler2D u_dummy;

layout(set = 3, binding = 0) uniform FractalUniforms {
    vec4 u_timeRes; // x=timeSec, y=width, z=height, w=blend(0..1)
    vec4 u_params;  // x=patA, y=patB, z=intensity, w=decolor
    vec4 u_colorA;  // rgb=accentA, w=zoomA
    vec4 u_colorB;  // rgb=accentB, w=zoomB
};

layout(location = 0) out vec4 o_colour;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(
            mix(hash21(i), hash21(i + vec2(1.0, 0.0)), u.x),
            mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), u.x),
            u.y
    );
}

float fbm2(vec2 p) {
    float v = 0.5 * vnoise(p);
    p = vec2(1.616 * p.x - 1.212 * p.y, 1.212 * p.x + 1.616 * p.y) + vec2(1.7, 9.2);
    return v + 0.25 * vnoise(p);
}

float fbm3(vec2 p) {
    float v = 0.5 * vnoise(p);
    p = vec2(1.616 * p.x - 1.212 * p.y, 1.212 * p.x + 1.616 * p.y) + vec2(1.7, 9.2);
    v += 0.25 * vnoise(p);
    p = vec2(1.616 * p.x - 1.212 * p.y, 1.212 * p.x + 1.616 * p.y) + vec2(1.7, 9.2);
    return v + 0.125 * vnoise(p);
}

vec2 cmul(vec2 a, vec2 b) { return vec2(a.x * b.x - a.y * b.y, a.x * b.y + a.y * b.x); }
vec2 rotV(vec2 v, float a) { float c = cos(a), s = sin(a); return vec2(v.x * c - v.y * s, v.x * s + v.y * c); }

float evalPattern(int id, vec2 p, float t) {
    if (id == 0) { // Classic Julia
        vec2 z = p * 1.1;
        vec2 c = vec2(-0.75 + 0.08 * sin(t * 0.31), 0.16 + 0.09 * cos(t * 0.23));
        float i = 0.0;
        for (; i < 36.0; i += 1.0) {
            float x2 = z.x * z.x, y2 = z.y * z.y;
            if (x2 + y2 > 8.0) break;
            z = vec2(x2 - y2, 2.0 * z.x * z.y) + c;
        }
        float sm = i - log2(max(log2(max(dot(z, z), 2.0)), 1.0));
        return clamp(sm * (1.0 / 36.0), 0.0, 1.0);
    }
    if (id == 1) { // Phoenix Fractal
        vec2 z = rotV(p, t * 0.05) * 0.95;
        vec2 zp = vec2(0.0);
        vec2 c = vec2(0.5667 + 0.03 * sin(t * 0.22), -0.5 + 0.03 * cos(t * 0.19));
        float i = 0.0;
        for (; i < 32.0; i += 1.0) {
            float x2 = z.x * z.x, y2 = z.y * z.y;
            if (x2 + y2 > 8.0) break;
            vec2 zn = vec2(x2 - y2, 2.0 * z.x * z.y) + c - 0.5 * zp;
            zp = z;
            z = zn;
        }
        return smoothstep(0.0, 1.0, i * (1.0 / 32.0));
    }
    if (id == 2) { // Multibrot z^3 + c (Marathon 2)
        vec2 z = rotV(p, t * 0.07);
        vec2 c = vec2(0.45 * cos(t * 0.2), 0.45 * sin(t * 0.2));
        float i = 0.0;
        for (; i < 28.0; i += 1.0) {
            float x2 = z.x * z.x, y2 = z.y * z.y;
            if (x2 + y2 > 8.0) break;
            z = vec2(z.x * (x2 - 3.0 * y2), z.y * (3.0 * x2 - y2)) + c;
        }
        return pow(clamp(i * (1.0 / 28.0), 1e-4, 1.0), 1.35);
    }
    if (id == 3) { // Burning Ship (Marathon 3)
        vec2 z = vec2(p.x, -p.y) * 0.9 + vec2(-0.45, -0.5);
        vec2 c = z + vec2(0.03 * sin(t * 0.25), 0.02 * cos(t * 0.19));
        float i = 0.0;
        for (; i < 32.0; i += 1.0) {
            float x2 = z.x * z.x, y2 = z.y * z.y;
            if (x2 + y2 > 12.0) break;
            z = vec2(x2 - y2, 2.0 * abs(z.x * z.y)) + c;
        }
        return pow(clamp(i * (1.0 / 32.0), 1e-4, 1.0), 1.65);
    }
    if (id == 4) { // Newton z^3 - 1 (Master 1, Master Extra 1)
        vec2 z = rotV(p, t * 0.08) * 1.15;
        float acc = 0.0;
        for (int i = 0; i < 18; i++) {
            float x2 = z.x * z.x, y2 = z.y * z.y;
            vec2 z2 = vec2(x2 - y2, 2.0 * z.x * z.y);
            float r2 = x2 + y2;
            vec2 invZ2 = vec2(z2.x, -z2.y) / max(r2 * r2, 1e-6);
            vec2 d = (z - invZ2) * (1.0 / 3.0);
            z -= d;
            acc += exp(-12.0 * length(d));
            if (acc >= 14.0) break;
        }
        return pow(clamp(1.0 - acc * (1.0 / 14.0), 0.0001, 1.0), 1.45);
    }
    if (id == 5) { // Nova z^4 - 1 + c (Master 2, Master Extra 2)
        vec2 z = rotV(p, -t * 0.09);
        vec2 c = vec2(0.18 * sin(t * 0.27), 0.18 * cos(t * 0.21));
        float minD2 = 100.0;
        for (int i = 0; i < 18; i++) {
            vec2 z2 = cmul(z, z);
            vec2 z3 = cmul(z2, z);
            vec2 invZ3 = vec2(z3.x, -z3.y) / max(dot(z3, z3), 1e-6);
            vec2 stepZ = (z - invZ3) * 0.25;
            z = z - stepZ + c;
            minD2 = min(minD2, dot(stepZ, stepZ));
        }
        return clamp(exp(-7.5 * sqrt(minD2)), 0.0, 1.0);
    }
    if (id == 6) { // Orbit Trap: Pickover Stalks (Master 3, Master Extra 3)
        vec2 z = p * 1.05;
        vec2 c = vec2(-0.7 + 0.06 * sin(t * 0.21), 0.27 + 0.05 * cos(t * 0.17));
        float trap = 10.0;
        for (int i = 0; i < 24; i++) {
            z = vec2(z.x * z.x - z.y * z.y, 2.0 * z.x * z.y) + c;
            trap = min(trap, min(abs(z.x), abs(z.y)));
            if (dot(z, z) > 16.0) break;
        }
        return clamp(exp(-13.5 * trap), 0.0, 1.0);
    }
    if (id == 7) { // Orbit Trap: Concentric Rings (Master 4 / Roll, Master Extra 4 / Roll)
        vec2 z = rotV(p, t * 0.06);
        vec2 c = vec2(-0.4 + 0.1 * cos(t * 0.19), 0.6 + 0.08 * sin(t * 0.23));
        float trap = 10.0;
        for (int i = 0; i < 22; i++) {
            z = vec2(z.x * z.x - z.y * z.y, 2.0 * z.x * z.y) + c;
            trap = min(trap, abs(length(z) - 0.85));
            if (dot(z, z) > 16.0) break;
        }
        return clamp(exp(-12.0 * trap), 0.0, 1.0);
    }
    if (id == 8) { // Geometric IFS (Hex/Triangle fold)
        vec2 z = rotV(p, t * 0.05) * 1.3;
        vec2 n = vec2(0.8660254, -0.5);
        float a = 0.22 + 0.06 * sin(t * 0.3);
        float rc = cos(a) * 1.48, rs = sin(a) * 1.48;
        float glow = 0.0;
        for (int i = 0; i < 8; i++) {
            z = abs(z) - 0.42;
            z -= (2.0 * min(dot(z, n), 0.0)) * n;
            z = vec2(z.x * rc - z.y * rs, z.x * rs + z.y * rc);
            glow += exp(-10.0 * abs(length(z) - 0.55));
        }
        return clamp(glow * 0.28, 0.0, 1.0);
    }
    if (id == 9) { // Apollonian Circle Inversion
        vec2 z = rotV(p, t * 0.04) * 1.25;
        vec2 shift = vec2(0.08 * sin(t * 0.2), 0.08 * cos(t * 0.17));
        float glow = 0.0;
        for (int i = 0; i < 9; i++) {
            z = 2.0 * clamp(z, -1.0, 1.0) - z;
            float r2 = max(dot(z, z), 0.04);
            z = z * clamp(1.0 / r2, 0.35, 3.0) + shift;
            glow += exp(-9.0 * abs(length(z) - 0.72));
        }
        return clamp(glow * 0.26, 0.0, 1.0);
    }
    if (id == 10 || id == 11) { // Kaliset (10) & Hyper-Fold Kaliset (11)
        const float c18 = 0.98384369, s18 = 0.17902957;
        float tight = (id == 11) ? 0.56 : 0.72;
        vec2 z = rotV(p, t * 0.04);
        vec2 c = vec2(tight + 0.05 * sin(t * 0.18), tight * 0.9 + 0.04 * cos(t * 0.14));
        float acc = 0.0;
        for (int i = 0; i < 12; i++) {
            z = abs(z) * (1.0 / max(dot(z, z), 0.008)) - c;
            if (id == 11) z = vec2(z.x * c18 - z.y * s18, z.x * s18 + z.y * c18);
            acc += exp(-6.0 * abs(length(z) - 0.45));
        }
        return clamp(acc * 0.16, 0.0, 1.0);
    }
    // 12: Domain-Warped fBM
    vec2 q = vec2(fbm2(p * 1.4 + vec2(t * 0.06, 0.0)), fbm2(p * 1.4 + vec2(5.2, -t * 0.05)));
    return clamp(fbm3(p * 1.2 + 1.8 * q) * 1.15, 0.0, 1.0);
}

void main() {
    vec2 uv = i_uv;
    float aspect = u_timeRes.y / max(u_timeRes.z, 1.0);
    vec2 p = (uv * 2.0 - 1.0) * vec2(aspect, 1.0);

    float t = u_timeRes.x;
    float blend = clamp(u_timeRes.w, 0.0, 1.0);
    int patA = int(u_params.x + 0.5);
    int patB = int(u_params.y + 0.5);

    float val;
    if (blend <= 0.001) {
        val = evalPattern(patA, p * u_colorA.w, t);
    } else if (blend >= 0.999) {
        val = evalPattern(patB, p * u_colorB.w, t);
    } else if (patA == patB && abs(u_colorA.w - u_colorB.w) < 0.001) {
        val = evalPattern(patA, p * u_colorA.w, t);
    } else {
        float vA = evalPattern(patA, p * u_colorA.w, t);
        float vB = evalPattern(patB, p * u_colorB.w, t);
        val = mix(vA, vB, blend);
    }

    float edge = clamp(fwidth(val), 0.0, 0.35);
    val = clamp(val + (val - 0.25) * edge * 0.55, 0.0, 1.0);

    vec3 accent = mix(u_colorA.rgb, u_colorB.rgb, blend);
    float lum = dot(accent, vec3(0.299, 0.587, 0.114));
    accent = mix(accent, vec3(lum * 1.15), clamp(u_params.w, 0.0, 1.0));

    float vigMul = 1.0 - 0.55 * smoothstep(0.25, 1.65, length(p * vec2(0.75, 1.0)));
    vec3 base = vec3(0.043, 0.055, 0.078); // #0B0E14
    vec3 col = base + accent * (val * 0.30 * u_params.z) * vigMul;

    vec4 tex = texture(u_dummy, uv);
    o_colour = vec4(col, 1.0) * tex * i_colour;
}