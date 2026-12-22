#include "common.glsl"
// One stroke of the brush: a ribbon of 16 vertices, a triangle strip, that rides along its own line with its
// paint, its length and its width as they are.
layout(location = 0) in vec4 aColor;  // the paint's colour and what the stroke belongs to
layout(location = 1) in vec4 aShape;  // half its width, its length, how much of its line there is, where it was painted
layout(location = 2) in vec4 aRandom; // how long its line is; when it comes, or how fast its star turns; two of chance
layout(location = 3) in uint aStroke; // its number: the row of its line
uniform highp usampler2D uLines;      // 16 points of each stroke's line, 128 strokes a row
uniform sampler2D uPaint;             // the sky or the ground
out vec2 vAt;                         // along the stroke 0..1, across it -1..1
out vec2 vPaint;                      // where on the painting its paint is
out float vSeed;
out float vThere;
flat out vec3 vShift;

// How fast the paint goes, in heights of the painting a second.
const float SKY = 0.0085, CYPRESS = 0.0026, MOON = 0.0060;
// How far a stroke of the hills and of the trees goes forward and back: a crown keeps its shape.
const float GRASS = 0.010, LEAVES = 0.006;
// What a stroke belongs to. The moon has strokes that stay in place (6) and that flow (7).
const int IN_SKY = 0, STAR = 1, IN_CYPRESS = 2, TREES = 3, HILLS = 4, HOUSES = 5, MOON_FLOWS = 7;

vec2 point(int stroke, int k) {
    return vec2(texelFetch(uLines, ivec2((stroke & 127) * 16 + k, stroke >> 7), 0).xy) / 65535.0 * 2.0 - 0.25;
}

// The place on the stroke's line and the way to its left there: a smooth curve through the points.
void line(int stroke, float s, float end, out vec2 p, out vec2 left) {
    int last = max(int(end * 15.0 + 0.5), 1);
    float x = clamp(s, 0.0, end) * 15.0;
    int k = clamp(int(x), 0, last - 1);
    float t = x - float(k);
    vec2 b = point(stroke, k), c = point(stroke, k + 1);
    vec2 a = k > 0 ? point(stroke, k - 1) : 2.0 * b - c;
    vec2 d = k + 1 < last ? point(stroke, k + 2) : 2.0 * c - b;
    vec2 m = (c - a) * 0.5, n = (d - b) * 0.5, u = c - b;
    p = b + t * (m + t * ((3.0 * u - 2.0 * m - n) + t * (m + n - 2.0 * u)));
    vec2 way = m + t * (2.0 * (3.0 * u - 2.0 * m - n) + 3.0 * t * (m + n - 2.0 * u));
    left = vec2(-way.y, way.x) / (length(way) + 1e-6);
}

// The wind over the hills, -1..1: gusts from the left, one after another, and what stands near leans together.
float breeze(vec2 p, float own) {
    float quick = fract(uTime / LOOP * 1200.0) * TURN, slow = fract(uTime / LOOP * 530.0) * TURN;
    float gust = fract(uTime / LOOP * 250.0) * TURN;
    return (0.68 * sin(quick - p.x * 12.0 + p.y * 6.0 + own) + 0.32 * sin(slow - p.x * 7.0 - p.y * 4.0))
        * (0.7 + 0.3 * sin(gust - p.x * 4.0 + 4.0 * noise(p * 5.0)));
}

void main() {
    int stroke = int(aStroke), kind = int(aColor.a * 255.0 + 0.5);
    float k = float(gl_VertexID >> 1) / 7.0, edge = float(gl_VertexID & 1) * 2.0 - 1.0;
    float half_ = aShape.x * 0.012, total = aRandom.x * 0.32;
    vec2 p, left;
    vThere = 1.0;
    vShift = vec3(0.0);
    if (kind == STAR) { // A star turns as a whole, clockwise: its strokes never come or go.
        vec2 middle = point(stroke, 1), out_ = point(stroke, 0) - middle, own = point(stroke, 2) - middle;
        float far = max(length(out_), 0.002), len = min(aShape.y * total, far * 2.0), along = (k - 0.5) * len / far;
        float turned = atan(out_.y, out_.x) + along + TURN * fract(uTime / LOOP * floor(aRandom.y * 255.0 + 0.5) * 2.0);
        float paint = atan(own.y, own.x) + along;
        vPaint = middle + vec2(cos(paint), sin(paint)) * (far - edge * half_);
        p = middle + vec2(cos(turned), sin(turned)) * (far - edge * half_);
    } else {
        float end = aShape.z, len = min(aShape.y, end), room = end - len;
        float home = clamp(aShape.w - len * 0.5, 0.0, room), way = room * total, start = home;
        if ((kind == IN_SKY || kind == IN_CYPRESS || kind == MOON_FLOWS) && way > 0.004) {
            // Flows from its line's beginning to its end; comes and goes in its place, slowly.
            float speed = kind == IN_SKY ? SKY : kind == MOON_FLOWS ? MOON : CYPRESS;
            float age = fract(uTime / LOOP * max(floor(LOOP * speed / way + 0.5), 1.0) + aRandom.y);
            float soft = min(2.4 * speed / way, 0.5);
            start = room * age;
            vThere = smoothstep(0.0, soft, age) * smoothstep(0.0, soft, 1.0 - age);
        } else if (kind == TREES || kind == HILLS) {
            // Like grass in the wind: forward and back along its line, less where the line ends.
            float reach = min(kind == TREES ? LEAVES : GRASS, min(home, room - home) * total * 0.6) / total;
            start += reach * breeze(point(stroke, int(aShape.w * 15.0 + 0.5)), (aRandom.z - 0.5) * 0.8);
        }
        start = clamp(start, 0.0, room);
        if (kind == IN_SKY) { // From its own paint's colour to its way's.
            line(stroke, home + 0.5 * len, end, p, left);
            vShift = aColor.rgb - textureLod(uPaint, toUv(p), 2.085).rgb;
        }
        line(stroke, home + k * len, end, p, left);
        vPaint = p + left * edge * half_;
        line(stroke, start + k * len, end, p, left);
        p += left * edge * half_;
    }
    if (kind >= IN_CYPRESS && kind <= HOUSES) p += sway(p);

    vAt = vec2(k, edge);
    vSeed = aRandom.w * 7.0 + aRandom.z;
    vec2 q = (p - uView.xy) / uView.zw;
    gl_Position = vec4(q.x * 2.0 - 1.0, 1.0 - q.y * 2.0, 0.0, 1.0);
}
