// One stroke of the brush: a ribbon along its own line. 16 vertices, a triangle strip.
layout(location = 0) in vec4 aColor; // the paint and what it belongs to
layout(location = 1) in vec4 aShape; // half width, length, how much of its line there is, where it was painted
layout(location = 2) in vec4 aRandom; // how long its line is; when it comes, or how fast its star turns; two of chance
uniform highp usampler2D uPaths;
uniform sampler2D uSky;
uniform int uFirst;
out vec3 vColor; out vec2 vAt; out vec2 vPaint; out float vSeed; out float vThere; flat out vec3 vShift;

const float SKY = 0.0085, CYPRESS = 0.0026, MOON = 0.0060, TURN = 6.2831853; // how fast the paint goes, in heights of the picture a second
const float GRASS = 0.010, LEAVES = 0.006; // how far a stroke of the hills and of the trees goes forward and back: a crown keeps its shape

vec2 point(int stroke, int k) { return vec2(texelFetch(uPaths, ivec2((stroke & 127) * 16 + k, stroke >> 7), 0).xy) / 65535.0 * 2.0 - 0.25; }
// The place on the stroke's line and the way to its left there: a smooth curve through the points.
void line(int stroke, float s, float end, out vec2 p, out vec2 left) {
    int last = max(int(end * 15.0 + 0.5), 1); float x = clamp(s, 0.0, end) * 15.0; int k = clamp(int(x), 0, last - 1); float t = x - float(k);
    vec2 b = point(stroke, k), c = point(stroke, k + 1), a = k > 0 ? point(stroke, k - 1) : 2.0 * b - c, d = k + 1 < last ? point(stroke, k + 2) : 2.0 * c - b;
    vec2 m = (c - a) * 0.5, n = (d - b) * 0.5, u = c - b; p = b + t * (m + t * ((3.0 * u - 2.0 * m - n) + t * (m + n - 2.0 * u)));
    vec2 way = m + t * (2.0 * (3.0 * u - 2.0 * m - n) + 3.0 * t * (m + n - 2.0 * u)); left = vec2(-way.y, way.x) / (length(way) + 1e-6);
}

void main() {
    int stroke = uFirst + gl_InstanceID, kind = int(aColor.a * 255.0 + 0.5);
    float k = float(gl_VertexID >> 1) / 7.0, edge = float(gl_VertexID & 1) * 2.0 - 1.0;
    float half_ = aShape.x * 0.012, total = aRandom.x * 0.32, on = kind == 0 ? uOn.x : kind == 1 || kind > 5 ? uOn.y : kind < 4 ? uOn.z : uOn.w;

    // Is painted again: a little elsewhere, each stroke held for one to three repaintings. One that flows isn't thrown along its way.
    float held = floor((uTick + floor(aRandom.z * 6.0)) / (1.0 + floor(aRandom.w * 3.0)));
    vec4 r = vec4(hash(vec2(held, float(stroke))), hash(vec2(float(stroke), held + 17.0)), hash(vec2(held + 31.0, float(stroke))), hash(vec2(float(stroke) + 9.0, held))) - 0.5;
    float boil = uBoil * on * (kind == 5 ? 0.25 : kind > 5 ? 0.5 : kind < 2 ? 1.0 : 0.7), thrown = r.x * 0.03 * boil * (1.0 - uFlow);
    float width = half_ * (1.0 + r.z * 0.7 * boil), aside = r.y * half_ * 1.8 * boil;

    // Flows: the stroke rides along its line as it is, its length, its width and its paint its own, all at one speed.
    vec2 p, left; vThere = 1.0; vShift = vec3(0.0);
    if (kind == 1) { // A star turns as a whole: its strokes never come or go.
        vec2 from = point(stroke, 0), middle = point(stroke, 1), out_ = from - middle; float far = max(length(out_), 0.002), len = min(aShape.y * total, far * 2.0);
        float angle = atan(out_.y, out_.x) + (k - 0.5) * len / far, turned = angle + thrown / far + TURN * fract(uClock.y / 5040.0 * floor(aRandom.y * 255.0 + 0.5) * 2.0);
        vec2 own = point(stroke, 2) - middle; float paint = atan(own.y, own.x) + (k - 0.5) * len / far; // where on the picture its paint is
        left = -vec2(cos(paint), sin(paint)); vPaint = middle - left * (far - edge * half_);
        left = -vec2(cos(turned), sin(turned)); p = middle - left * (far - edge * width - aside);
    } else {
        float end = aShape.z, len = min(aShape.y, end), room = end - len, home = clamp(aShape.w - len * 0.5, 0.0, room), way = room * total, start = home;
        if ((kind < 3 || kind == 7) && way > 0.004) {
            float speed = kind == 0 ? SKY : kind == 7 ? MOON : CYPRESS, age = fract((kind == 0 ? uClock.x : kind == 7 ? uClock.y : uClock.z) / 5040.0 * max(floor(5040.0 * speed / way + 0.5), 1.0) + aRandom.y); // Whole times in the 5040 s the clock starts over after.
            float soft = min(2.4 * speed / way, 0.5); start = room * age; vThere = smoothstep(0.0, soft, age) * smoothstep(0.0, soft, 1.0 - age); // It comes and goes in its place, slowly.
        } else if (kind == 3 || kind == 4) // Like grass in the wind: forward and back along its line, less where the line ends.
            start += min(kind == 3 ? LEAVES : GRASS, min(home, room - home) * total * 0.6) / total * breeze(point(stroke, int(aShape.w * 15.0 + 0.5)), kind == 3 ? uClock.z : uClock.w, (aRandom.z - 0.5) * 0.8);
#ifdef CELLS
        start = home; // where it was painted
#endif
        start = clamp(start + thrown / total, 0.0, room);
        if (kind == 0) { line(stroke, home + 0.5 * len, end, p, left); vShift = aColor.rgb - textureLod(uSky, toUv(p), 2.5).rgb; } // From its own paint's colour to its way's.
        line(stroke, home + k * len, end, p, left); vPaint = p + left * edge * half_;
        line(stroke, start + k * len, end, p, left); p += left * (edge * width + aside);
    }
#ifdef CELLS
    vShift = vec3(hash(vec2(float(stroke), 5.0)), kind == 2 ? 1.0 : 0.0, kind == 1 ? 1.0 : 0.0); vThere = 1.0;
#else
    p += stir(p); if (kind > 1 && kind < 6) p += sway(p);
#endif

    vColor = aColor.rgb * (1.0 + r.w * 0.22 * boil);
    vAt = vec2(k, edge); vSeed = aRandom.w * 7.0 + aRandom.z;
    vec2 q = (p - uView.xy) / uView.zw;
    gl_Position = vec4(q.x * 2.0 - 1.0, 1.0 - q.y * 2.0, 0.0, 1.0);
}
