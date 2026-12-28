#version 330

#moj_import <nuclearcraft:nuke_radiance.glsl>

uniform sampler2D DepthSampler;
uniform sampler2D NoiseSampler;
uniform sampler2D SurfaceSampler;

layout(std140) uniform NukeVolume {
    mat4 InverseProjection; // takes the raw depth-buffer value as z
    mat4 InverseView;
    mat4 ShapeA0;
    mat4 ShapeA1;
    mat4 ShapeA2;
    mat4 ShapeA3;
    mat4 ShapeB0;
    mat4 ShapeB1;
    mat4 ShapeB2;
    mat4 ShapeB3;
    vec4 Light;
    vec4 Ambient;
    int VolumeCount;
    int MaxSamples;
    int LightProbes;
};

in vec2 texCoord;

out vec4 fragColor;

const int MAX_INTERVALS = 8;
const int MAX_STEPS = 128;
const float FAR = 1.0e6;
const float MIN_TRANSMITTANCE = 0.01;
const float NOISE_SLICES = 64.0;
const float NOISE_GRID = 8.0;
const float NOISE_TILE = 66.0;
const float NOISE_ATLAS = 528.0;
const float FLOW_PERIOD = 6.0;
const float AERIAL_EXTINCTION = 13.0;
const float GROUND_EXTINCTION = 4.75;
const vec3 SMOKE_ALBEDO = vec3(0.56, 0.52, 0.49);
const vec3 DUST_ALBEDO = vec3(0.52, 0.44, 0.35);
const vec3 SUN_COLOR = vec3(1.0, 0.95, 0.86);

struct Volume {
    vec3 center;
    float r;
    float age;
    float morph;
    float fade;
    float seed;
    float fireball;
    float capY;
    float capRadius;
    float capThickness;
    float rim;
    float stem;
    float capExtent;
    float top;
    float bottom;
    float groundRadius;
    float groundY;
    float groundIntensity;
    float heat;
    float flash;
    float growth;
    float detail;
    float groundRingY;
    float groundExtent;
    float baseRadius;
    float baseHeight;
    float baseHeat;
    float surfaceSlot;
    float surfaceScale;
    float groundMin;
    float groundMax;
};

struct Sample {
    float sigma;
    vec3 emission;
    vec3 albedo;
    float ambient;
    float sunlight;
};

vec2 intervals[MAX_INTERVALS];

Volume unpack(mat4 a, mat4 b, float slot) {
    Volume v;
    v.center = a[0].xyz;
    v.r = max(a[0].w, 1.0);
    v.age = a[1].x;
    v.morph = a[1].y;
    v.fade = a[1].z;
    v.seed = a[1].w;
    v.fireball = a[2].x;
    v.capY = a[2].y;
    v.capRadius = max(a[2].z, 1.0e-3);
    v.capThickness = max(a[2].w, 1.0e-3);
    v.rim = a[3].x;
    v.stem = a[3].y;
    v.capExtent = a[3].z;
    v.top = a[3].w;
    v.bottom = b[0].x;
    v.groundRadius = b[0].y;
    v.groundY = b[0].z;
    v.groundIntensity = b[0].w;
    v.heat = b[1].x;
    v.flash = b[1].y;
    v.growth = b[1].z;
    v.detail = b[1].w;
    v.groundRingY = b[2].x;
    v.groundExtent = b[2].y;
    v.baseRadius = max(b[2].z, 1.0e-3);
    v.baseHeight = max(b[2].w, 1.0e-3);
    v.baseHeat = b[3].x;
    v.surfaceSlot = slot;
    v.surfaceScale = b[3].y;
    v.groundMin = b[3].z;
    v.groundMax = b[3].w;
    return v;
}

// Read uniforms directly to avoid dynamically indexing a per-fragment array in the ray march.
Volume volumeAt(int i) {
    if (i == 0) return unpack(ShapeA0, ShapeB0, 0.0);
    if (i == 1) return unpack(ShapeA1, ShapeB1, 1.0);
    if (i == 2) return unpack(ShapeA2, ShapeB2, 2.0);
    return unpack(ShapeA3, ShapeB3, 3.0);
}

vec3 viewPosition(vec2 uv, float depth) {
    vec4 p = InverseProjection * vec4(uv * 2.0 - 1.0, depth, 1.0);
    return p.xyz / p.w;
}

float interleavedGradientNoise(vec2 p) {
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

float smin(float a, float b, float k) {
    float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);
    return mix(b, a, h) - k * h * (1.0 - h);
}

vec2 noiseAt(vec3 p) {
    vec3 c = fract(p) * NOISE_SLICES;
    float z = c.z - 0.5;
    float z0 = floor(z);
    float f = z - z0;
    float s0 = mod(z0, NOISE_SLICES);
    float s1 = mod(z0 + 1.0, NOISE_SLICES);
    vec2 t0 = vec2(mod(s0, NOISE_GRID), floor(s0 / NOISE_GRID)) * NOISE_TILE + 1.0;
    vec2 t1 = vec2(mod(s1, NOISE_GRID), floor(s1 / NOISE_GRID)) * NOISE_TILE + 1.0;
    vec2 a = texture(NoiseSampler, (t0 + c.xy) / NOISE_ATLAS).rg;
    vec2 b = texture(NoiseSampler, (t1 + c.xy) / NOISE_ATLAS).rg;
    return mix(a, b, f);
}

vec3 seedOffset(Volume v) {
    return vec3(17.31, 5.13, 11.71) * v.seed;
}

vec2 intersectBox(vec3 ro, vec3 inv, vec3 lo, vec3 hi) {
    vec3 a = (lo - ro) * inv;
    vec3 b = (hi - ro) * inv;
    vec3 near = min(a, b);
    vec3 far = max(a, b);
    return vec2(max(max(near.x, near.y), near.z), min(min(far.x, far.y), far.z));
}

vec2 aerialShape(Volume v, vec3 q, float rho) {
    vec3 c = q - vec3(0.0, v.capY, 0.0);
    float ry = c.y > 0.0 ? v.capThickness : v.capThickness * mix(1.0, 0.65, v.morph);
    // Use a steeper outer wall so displacement rounds the lip without stretching it into spikes.
    float e = length(vec2(rho / v.capRadius, c.y / ry));
    float d = (e - 1.0) * mix(ry, v.capRadius, smoothstep(0.55, 1.0, rho / v.capRadius));
    if (v.rim > 1.0e-3) {
        float rimMajor = max(v.capRadius - v.rim, 0.0);
        float rimY = v.capY - 0.12 * v.capThickness;
        float dRim = length(vec2(rho - rimMajor, q.y - rimY)) - v.rim;
        d = smin(d, dRim, 0.5 * v.rim);
    }
    if (v.stem > 1.0e-3) {
        float base = v.groundY - 0.1 * v.r;
        float span = max(v.capY - base, 1.0e-3);
        float h = clamp((q.y - base) / span, 0.0, 1.0);
        float flare = 1.0 + 1.1 * (1.0 - h) * (1.0 - h) + 1.35 * smoothstep(0.48, 0.94, h);
        float collar = (h - 0.45) * 13.0;
        flare += 0.65 * exp(-collar * collar);
        vec2 bend = vec2(sin(h * 2.5 + v.seed * 6.2831), cos(h * 2.1 + v.seed * 4.0)) * v.stem * 0.3 * h;
        float dStem = max(length(q.xz - bend) - v.stem * flare, max(base - q.y, q.y - v.capY));
        d = smin(d, dStem, v.stem * 0.9);
    }
    float baseScale = min(v.baseRadius, v.baseHeight);
    float dBase = (length(q / vec3(v.baseRadius, v.baseHeight, v.baseRadius)) - 1.0) * baseScale;
    float k = 0.35 * baseScale + 1.0e-3;
    float h = clamp(0.5 + 0.5 * (d - dBase) / k, 0.0, 1.0);
    return vec2(mix(d, dBase, h) - k * h * (1.0 - h), h);
}

vec3 flowVelocity(Volume v, vec3 q, float rho) {
    vec3 radial = rho > 1.0e-3 ? vec3(q.x, 0.0, q.z) / rho : vec3(0.0);
    vec3 azimuthal = vec3(-radial.z, 0.0, radial.x);
    float stemMask = (1.0 - smoothstep(v.stem, v.stem * 2.5 + 1.0e-3, rho))
            * (1.0 - smoothstep(v.capY - v.capThickness, v.capY, q.y));
    vec3 velocity = vec3(0.0, 0.08 + 0.12 * v.morph, 0.0) * stemMask;
    vec2 rel = vec2(rho - 0.75 * v.capRadius, q.y - v.capY) / (v.capThickness + v.rim);
    float roll = (0.1 + 0.08 * v.morph) * exp(-dot(rel, rel) * 0.7);
    velocity += (radial * rel.y - vec3(0.0, rel.x, 0.0)) * roll;
    vec2 baseRel = vec2(rho - 0.55 * v.baseRadius, q.y - 0.35 * v.baseHeight) / v.baseHeight;
    float baseRoll = 0.07 * exp(-dot(baseRel, baseRel) * 1.2);
    velocity += (radial * baseRel.y - vec3(0.0, baseRel.x, 0.0)) * baseRoll;
    velocity += azimuthal * (0.04 + 0.05 * sin(rho / v.r * 2.3 + v.seed * 6.2831));
    return velocity * v.r * (1.0 - 0.4 * v.growth);
}

vec2 flowNoise(Volume v, vec3 q, float rho, out vec3 m0, out vec3 m1, out float w0) {
    vec3 velocity = flowVelocity(v, q, rho);
    float tau = v.age / FLOW_PERIOD;
    float p0 = fract(tau);
    float p1 = fract(tau + 0.5);
    w0 = 1.0 - abs(2.0 * p0 - 1.0);
    // Keep billows attached to the rising head as it separates from the fireball.
    q.y -= v.capY;
    float scale = 0.54 / v.r;
    vec3 base = seedOffset(v);
    m0 = (q - velocity * p0 * FLOW_PERIOD) * scale + base + floor(tau) * vec3(0.37, 0.11, 0.53);
    m1 = (q - velocity * p1 * FLOW_PERIOD) * scale + base + floor(tau + 0.5) * vec3(0.37, 0.11, 0.53) + 0.5;
    return mix(noiseAt(m1), noiseAt(m0), w0);
}

float billows(vec2 n) {
    return 1.35 * (n.x - 0.6) + 0.88 * (n.y - 0.5);
}

vec3 fireColor(float t) {
    vec3 orange = mix(vec3(0.85, 0.09, 0.012), vec3(1.0, 0.34, 0.055), smoothstep(0.3, 1.1, t));
    return mix(orange, vec3(1.0, 0.82, 0.48), smoothstep(1.05, 2.3, t)) * (t * t * 1.7);
}

// Both layers return extinction and temperature, then evaluate blends them by density.
vec2 sampleCloud(Volume v, vec3 q, float rho, float fireLife, bool detailed, inout Sample s) {
    if (rho >= v.capExtent || q.y < v.bottom || q.y > v.top) return vec2(0.0);
    vec2 shape = aerialShape(v, q, rho);
    float baseWeight = shape.y;
    float capLevel = (q.y - v.capY) / v.capThickness;
    float head = smoothstep(-1.25, -0.4, capLevel);
    float local = mix(mix(v.stem, v.capThickness, head), v.baseHeight, baseWeight);
    float amp = 0.61 * local;
    if (shape.x >= amp) return vec2(0.0);

    vec3 m0, m1;
    float w;
    vec2 n = flowNoise(v, q, rho, m0, m1, w);
    float relief = billows(n);
    float depth = amp * relief - shape.x;
    float soft = 0.12 * local + 0.012 * v.r;
    if (depth <= -soft) return vec2(0.0);

    float detail = n.y;
    if (detailed && v.detail > 0.0) {
        vec3 uv = q / (0.55 * v.r) + seedOffset(v) * 1.7;
        uv.y -= v.age * 0.035 + v.capY / (0.55 * v.r);
        detail = mix(detail, noiseAt(uv).g, v.detail);
        depth += (detail - 0.5) * 1.8 * soft;
    }
    if (depth <= 0.0) return vec2(0.0);
    float density = smoothstep(0.0, soft, depth);
    float core = smoothstep(0.0, 0.5 * local + soft, depth);
    float sigma = density * AERIAL_EXTINCTION / v.r * (1.0 - 0.3 * v.growth);

    // Estimate local sunlight from the same advected noise, independent of the broad shadow.
    vec3 offset = Light.xyz * 0.055;
    float sunRelief = billows(mix(noiseAt(m1 + offset), noiseAt(m0 + offset), w));
    s.sunlight = clamp(0.56 + (relief - sunRelief) * 3.2 + 1.35 * (detail - n.y), 0.04, 1.55) * (1.0 - 0.75 * core);
    s.ambient = mix(0.38, 1.1, smoothstep(-0.75, 0.95, capLevel));
    s.ambient = mix(s.ambient, 0.75, baseWeight);

    // Hot gas shows through gaps in the cooler skin and feeds the underside of the cap.
    float pockets = clamp(0.74 + 0.62 * (0.5 - detail) - 0.78 * relief + 0.38 * core, 0.1, 1.6);
    float underside = 1.0 - smoothstep(-0.7, 0.15, capLevel + relief * 0.58);
    float inner = 1.0 - smoothstep(0.36, 1.07, rho / v.capRadius);
    float column = 1.0 - smoothstep(0.9, 2.15, rho / max(v.stem, 0.01 * v.r));
    float feed = max(inner * underside, column * (1.0 - head));
    feed *= mix(0.38, 1.0, smoothstep(0.12, 0.53, q.y / max(v.capY, 0.01 * v.r)));
    float furnace = v.morph * fireLife * feed * (1.0 - baseWeight * 0.75);
    float hot = mix(v.heat, v.baseHeat, baseWeight);
    // Hot seams cool faster than the rising column.
    float fissures = smoothstep(0.065, 0.49, -relief + 0.68 * (0.5 - detail));
    hot += 1.04 * fissures * fireLife * (1.0 - 0.55 * smoothstep(8.0, 20.0, v.age))
            * (1.0 - 0.6 * baseWeight) * (1.0 - 0.55 * furnace);
    float fireball = (1.0 - smoothstep(2.0, 7.5, v.age)) * smoothstep(0.1, 3.0, v.age);
    float temperature = (2.15 * hot + 1.35 * furnace + 0.9 * fireball) * pockets + 0.36 * furnace + v.flash * 4.0;
    return vec2(sigma, temperature);
}

float surfaceHeight(Volume v, vec2 xz, float rho) {
    // Each square in the atlas uses the same cell centers as SurfaceHeightCache.
    vec2 size = vec2(textureSize(SurfaceSampler, 0));
    vec2 cell = clamp((xz * v.surfaceScale + 0.5) * size.x, vec2(0.5), vec2(size.x - 0.5));
    cell.y += v.surfaceSlot * size.x;
    vec3 surface = textureLod(SurfaceSampler, cell / size, 0.0).rgb;
    // The two normalized bytes encode (256 * high + low) / 65535, weighted by validity.
    float height = dot(surface.rg, vec2(256.0, 1.0)) / 257.0;
    float fallback = mix(v.groundY, v.groundRingY, clamp(rho / max(v.groundRadius, 1.0), 0.0, 1.0));
    return mix(fallback, v.groundMin, surface.b) + height * (v.groundMax - v.groundMin);
}

vec2 sampleDust(Volume v, vec3 q, float rho, float fireLife, out float sunlight) {
    sunlight = 1.0;
    if (v.groundRadius <= 0.5 || v.groundIntensity <= 1.0e-3 || rho >= v.groundExtent
            || q.y <= v.groundMin - 0.3 * v.r || q.y >= v.groundMax + 1.2 * v.r) return vec2(0.0);
    float g = v.groundRadius;
    float gy = q.y - surfaceHeight(v, q.xz, rho);
    float frontOffset = (rho - g) / (0.1 * g + 0.08 * v.r);
    float front = exp(-frontOffset * frontOffset);
    float inside = 1.0 - smoothstep(g * 0.98, g * 1.06, rho);
    float centralOffset = rho / (0.9 * v.r);
    float central = exp(-centralOffset * centralOffset);
    float life = sqrt(v.groundIntensity);
    float skirt = (rho / v.r - 1.25) * 1.55;
    float height = v.r * (0.08 * inside + 0.32 * front + 0.26 * central
            + 0.23 * inside * exp(-skirt * skirt)) * (0.4 + 0.6 * life);
    if (height <= 0.05 || gy <= -0.3 * v.r || gy >= height * 1.6) return vec2(0.0);

    vec3 drift = vec3(q.x, 0.0, q.z) * (0.27 * g / max(rho, 0.8 * g)) / v.r + vec3(0.0, v.age * 0.04, 0.0);
    vec2 n = noiseAt(vec3(q.x, q.y * 1.2, q.z) / (0.98 * v.r) + seedOffset(v) * 0.7 - drift);
    float h = height * clamp(0.95 + 1.15 * billows(n), 0.2, 1.6);
    float contact = 1.0 - smoothstep(1.5 * v.r, 3.0 * v.r, -v.groundY);
    float density = clamp((h - gy) / (0.65 * h + 0.5), 0.0, 1.0) * max(inside, front)
            * smoothstep(-0.3 * v.r, 0.0, gy) * life * contact;
    float sigma = density * GROUND_EXTINCTION / v.r;
    float crest = smoothstep(0.15, 0.95, gy / max(h, 0.01));
    float temperature = fireLife * (0.13 + 0.45 * crest + 0.52 * central + 0.30 * n.y);
    sunlight = 0.28 + 0.9 * crest;
    return vec2(sigma, temperature);
}

Sample evaluate(Volume v, vec3 p, bool detailed) {
    Sample s;
    s.sigma = 0.0;
    s.emission = vec3(0.0);
    s.albedo = SMOKE_ALBEDO;
    s.ambient = 1.0;
    s.sunlight = 1.0;
    vec3 q = p - v.center;
    float rho = length(q.xz);
    float fireLife = 1.0 - smoothstep(5.0, 38.0, v.age);
    vec2 cloud = sampleCloud(v, q, rho, fireLife, detailed, s);
    float dustLight;
    vec2 dust = sampleDust(v, q, rho, fireLife, dustLight);
    float sigma = cloud.x + dust.x;
    if (sigma <= 0.0) return s;
    s.sigma = sigma * v.fade;
    float wa = cloud.x / sigma;
    s.albedo = mix(DUST_ALBEDO, SMOKE_ALBEDO, wa);
    s.ambient = mix(0.65, s.ambient, wa);
    s.sunlight = mix(dustLight, s.sunlight, wa);
    s.emission = fireColor(mix(dust.y, cloud.y, wa));
    return s;
}

float shadowDensity(vec3 p) {
    float sigma = 0.0;
    for (int i = 0; i < VolumeCount; i++) {
        Volume v = volumeAt(i);
        vec3 q = p - v.center;
        // Broad occlusion only. Surface detail is sampled along the light in evaluate().
        float rho2 = dot(q.xz, q.xz);
        float cy = (q.y - v.capY) / v.capThickness;
        float by = q.y / v.baseHeight;
        float cap = 1.0 - rho2 / (v.capRadius * v.capRadius) - cy * cy;
        float base = 1.0 - rho2 / (v.baseRadius * v.baseRadius) - by * by;
        float stem = q.y < v.capY && q.y > v.groundY ? 1.0 - rho2 / (v.stem * v.stem + 0.001) : 0.0;
        sigma += clamp(max(max(cap, base), stem) * 2.0, 0.0, 1.0) * 7.0 / v.r * v.fade;
    }
    return sigma;
}

float shadow(vec3 p, float probeStep) {
    float optical = 0.0;
    for (int k = 0; k < LightProbes; k++) {
        optical += shadowDensity(p + Light.xyz * probeStep * (float(k) + 0.5));
    }
    return exp(-optical * probeStep);
}

float phaseHG(float cosTheta, float g) {
    float g2 = g * g;
    return (1.0 - g2) / pow(1.0 + g2 - 2.0 * g * cosTheta, 1.5);
}

int collectIntervals(vec3 ro, vec3 rd, float limit) {
    vec3 inv = 1.0 / rd;
    int count = 0;
    for (int i = 0; i < VolumeCount; i++) {
        Volume v = volumeAt(i);
        vec3 lo = v.center + vec3(-v.capExtent, v.bottom, -v.capExtent);
        vec3 hi = v.center + vec3(v.capExtent, v.top, v.capExtent);
        vec2 hit = intersectBox(ro, inv, lo, hi);
        hit.x = max(hit.x, 0.0);
        hit.y = min(hit.y, limit);
        if (hit.y > hit.x) intervals[count++] = hit;
        if (v.groundRadius > 0.5 && v.groundIntensity > 1.0e-3) {
            float g0 = v.groundMin - 0.3 * v.r;
            float g1 = v.groundMax + v.r * mix(1.2, 0.7, smoothstep(1.6, 3.8, v.groundRadius / v.r));
            lo = v.center + vec3(-v.groundExtent, g0, -v.groundExtent);
            hi = v.center + vec3(v.groundExtent, g1, v.groundExtent);
            hit = intersectBox(ro, inv, lo, hi);
            hit.x = max(hit.x, 0.0);
            hit.y = min(hit.y, limit);
            if (hit.y > hit.x) intervals[count++] = hit;
        }
    }
    for (int i = 1; i < count; i++) {
        vec2 key = intervals[i];
        int j = i - 1;
        while (j >= 0 && intervals[j].x > key.x) {
            intervals[j + 1] = intervals[j];
            j--;
        }
        intervals[j + 1] = key;
    }
    int merged = 0;
    for (int i = 0; i < count; i++) {
        if (merged > 0 && intervals[i].x <= intervals[merged - 1].y) {
            intervals[merged - 1].y = max(intervals[merged - 1].y, intervals[i].y);
        } else {
            intervals[merged++] = intervals[i];
        }
    }
    return merged;
}

vec3 halo(vec3 ro, vec3 rd, float sceneDistance) {
    vec3 glow = vec3(0.0);
    for (int i = 0; i < VolumeCount; i++) {
        Volume v = volumeAt(i);
        float afterglow = 1.0 - smoothstep(1.0, 20.0, v.age);
        if (afterglow <= 0.0) continue;
        vec3 oc = v.center - ro + vec3(0.0, 0.68 * v.capY, 0.0);
        float along = max(dot(oc, rd), 0.0);
        float miss = length(oc - rd * along);
        float visible = smoothstep(-v.fireball - 0.01, 0.0, sceneDistance - along);
        float width = 2.5 * v.fireball + 1.0;
        vec3 tint = vec3(1.0, 0.26, 0.04) * afterglow * 0.29 + vec3(1.0, 0.95, 0.85) * v.flash * 1.5;
        glow += tint * v.fade * exp(-miss * miss / (width * width)) * visible;
    }
    return glow;
}

void main() {
    ivec2 depthSize = textureSize(DepthSampler, 0);
    ivec2 pixel = clamp(ivec2(texCoord * vec2(depthSize)), ivec2(0), depthSize - 1);
    vec2 uv = (vec2(pixel) + 0.5) / vec2(depthSize);
    float depth = texelFetch(DepthSampler, pixel, 0).r;

    vec4 eye = InverseProjection * vec4(0.0, 0.0, -1.0, 0.0);
    vec3 originView = eye.xyz / eye.w;
    vec3 rayView = normalize(viewPosition(uv, 0.5) - originView);
    // Depth is reversed: 1 at the near plane, 0 where nothing was drawn.
    float sceneDistance = depth <= 0.0 ? FAR : length(viewPosition(uv, depth) - originView);
    vec3 ro = (InverseView * vec4(originView, 1.0)).xyz;
    vec3 rd = normalize(mat3(InverseView) * rayView);

    vec3 color = halo(ro, rd, sceneDistance);
    float transmittance = 1.0;
    int count = collectIntervals(ro, rd, sceneDistance);
    if (count == 0) {
        fragColor = vec4(encodeNukeRadiance(color), 1.0);
        return;
    }

    float total = 0.0;
    float minR = FAR;
    for (int i = 0; i < count; i++) total += intervals[i].y - intervals[i].x;
    for (int i = 0; i < VolumeCount; i++) minR = min(minR, volumeAt(i).r);
    float dt = max(total / float(max(MaxSamples, 1)), 0.01 * minR);
    float probeStep = 1.8 * minR / float(max(LightProbes, 1));
    float jitter = mix(0.5, interleavedGradientNoise(gl_FragCoord.xy), 0.52);
    float cosTheta = dot(rd, Light.xyz);
    float phase = mix(1.0, phaseHG(cosTheta, 0.35), 0.6);
    vec3 ambientColor = mix(vec3(0.62), Ambient.rgb, 0.55) * Ambient.w;
    vec3 sunColor = SUN_COLOR * Light.w;
    int budget = MaxSamples + MAX_INTERVALS;
    int steps = 0;
    int occupied = 0;
    float lastShadow = 1.0;

    for (int k = 0; k < count; k++) {
        float t = intervals[k].x + dt * jitter;
        float end = intervals[k].y;
        for (int s = 0; s < MAX_STEPS; s++) {
            if (t >= end || steps >= budget || transmittance < MIN_TRANSMITTANCE) break;
            steps++;
            vec3 p = ro + rd * t;
            float sigma = 0.0;
            vec3 source = vec3(0.0);
            for (int i = 0; i < VolumeCount; i++) {
                Sample smp = evaluate(volumeAt(i), p, transmittance > 0.2);
                if (smp.sigma <= 0.0) continue;
                if ((occupied & 1) == 0) lastShadow = shadow(p, probeStep);
                occupied++;
                vec3 lit = sunColor * lastShadow * smp.sunlight * phase * 1.8
                        + (ambientColor * 0.64 + 0.12) * smp.ambient;
                sigma += smp.sigma;
                source += smp.sigma * (smp.albedo * lit + smp.emission);
            }
            if (sigma > 0.0) {
                float opacity = 1.0 - exp(-sigma * dt);
                color += transmittance * (source / sigma) * opacity;
                transmittance *= 1.0 - opacity;
            }
            t += dt;
        }
    }
    fragColor = vec4(encodeNukeRadiance(color), clamp(transmittance, 0.0, 1.0));
}
