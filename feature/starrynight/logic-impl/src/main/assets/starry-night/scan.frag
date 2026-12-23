#include "common.glsl"
#include "flow.glsl"
// The painting itself, its paint moved along the sky's streams. Several copies of it ride the flow, each as a whole
// and each a part of its way further than the one before; which of them a place shows goes stroke by stroke: a
// painted stroke comes and goes in its own time, in its place, and moves as it is meanwhile. So nothing the eye
// could follow over the picture tells where the copies change: no front, no wave.
in vec2 vUv;
layout(location = 0) out vec4 oColor;
layout(location = 1) out vec4 oHeight;
// The sky and, where the land hides it, the village, which stands still before the land.
uniform sampler2D uSky;
// The cypress, the land and the village's steeple, each painted on past its edge: the land goes on beneath the other two
// and has nothing of them in it. Part of it lies aside (ASIDE), the steeple apart (APART).
uniform sampler2D uLayers;
uniform sampler2D uMasks; // the land, the lit windows
uniform sampler2D uKinds; // the land's trees, how much of a star's halo it is
uniform sampler2D uField; // which way the stars' strokes go, xy, and those of what is there in uLayers, zw
// A number of its own for every stroke of the sky, and of what is there in uLayers; how much the cypress covers;
// whether a star's stroke is there and, under LOW, how much the village covers.
uniform sampler2D uCells;
// The sky's paint for a place that a star, the cypress or the hills hide, how far off it is: for paint that comes
// from there xy, for paint that goes there zw.
uniform sampler2D uFrom;
// Near where one stream comes out from under another: on which side of that line, over or under 0. From the other
// side uFrom is what is seen here.
uniform sampler2D uSide;
#ifdef FLOW_TABLE
// How far `carried` takes the paint of every place (`ways.frag`), a layer for each of FLOW_TABLE distances.
precision highp sampler3D;
uniform sampler3D uWays;
#endif

const int COPIES = 4;
// How fast the paint goes, in heights of the painting a second.
const float SKY = 0.0085, CYPRESS = 0.0026;
// How far the hills' paint and the trees' go forward and back.
const float GRASS = 0.0085, LEAVES = 0.005;
// Seconds a copy is there for, and where the flow would stretch it: whole times in LOOP.
const float LONG = 12.0, SHORT = 4.0;
// How much sooner or later than its copy a stroke comes and goes: under 1, or some would still be there when their
// copy starts over.
const float OWN = 0.8;
const float SHARP = 8.0; // how quickly one gives way to another
const int STREAM = 0, STAR = 1, TREE = 2;
// Next to the copy a place shows the most of: one with less of a part in it doesn't change its colour for the eye.
const float UNSEEN = 0.004;

vec4 field(vec2 p) { return textureLod(uField, toUv(p), 0.0) * 255.0 / 127.0 - 1.0; }

// Follows the strokes, so that paint goes round with its star and not off it.
vec2 along(vec2 p, float dist, bool ground) {
    float s = dist / 5.0;
    for (int i = 0; i < 5; i++) {
        vec4 a = field(p);
        vec4 b = field(p + (ground ? a.zw : a.xy) * s * 0.5);
        p += (ground ? b.zw : b.xy) * s;
    }
    return p;
}

// Where the paint for [p] is, [dist] along the sky's flow, over a border where the streams go by or under each other
// too. [here] and [side] are uDrift and uSide at [p], the same for every copy.
vec2 ride(vec2 p, float dist, vec4 here, float side) {
#ifdef FLOW_TABLE
    // The table's outermost layers are the farthest ways, each way in the middle of its layer.
    float layer = (dist / (2.0 * FARTHEST) + 0.5) * float(FLOW_TABLE - 1) + 0.5;
    vec2 q = p + textureLod(uWays, vec3(toUv(p), layer / float(FLOW_TABLE)), 0.0).xy;
#else
    vec2 q = carried(p, dist, here.xy);
#endif
    bool hidden = textureLod(uDrift, toUv(q), 0.0).w > 0.0, comes = dist < 0.0;
    if (!hidden && side * textureLod(uSide, toUv(q), 0.0).r >= 0.0) return q;
    vec4 far = textureLod(uFrom, toUv(q), 0.0);
    if (hidden && here.w > 0.0) { // A place that is hidden itself has all its paint from its own side.
        vec4 own = textureLod(uFrom, toUv(p), 0.0);
        comes = dot(own.xy, own.xy) <= dot(own.zw, own.zw) * 1.02;
    }
    return q + (comes ? far.xy : far.zw);
}

float light(vec3 c) { return dot(c, vec3(0.3, 0.5, 0.2)); }

// Colour and height: a stroke's ridges are lighter than what is round them.
vec4 paint(sampler2D t, vec2 p, float lod) {
    vec3 c = textureLod(t, toUv(p), lod).rgb;
    float l = light(textureLod(t, toUv(p), lod + 1.3).rgb) - light(textureLod(t, toUv(p), 4.085).rgb);
    return vec4(c, clamp(0.45 + l * 0.9, 0.0, 1.0));
}

void copies(sampler2D t, vec2 p, float speed, int what, float lod, float life, float less, float rim, inout vec4 sum, inout float all) {
    vec4 here = vec4(0.0);
    float side = 0.0, most = 0.0, seen[COPIES];
    vec2 from[COPIES];
    if (what == STREAM) {
        here = textureLod(uDrift, toUv(p), 0.0);
        side = textureLod(uSide, toUv(p), 0.0).r;
    }
    for (int i = 0; i < COPIES; i++) {
        float x = uTime / life + float(i) / float(COPIES), a = fract(x), dist = -(a - 0.5) * speed * life;
        float there = 1.0 - abs(a * 2.0 - 1.0) - less;
        vec2 q = what == STREAM ? ride(p, dist, here, side) : along(p, dist, what == TREE);
        vec4 cell = textureLod(uCells, toUv(q), 0.0);
        // Another moment for the stroke in each life of its copy.
        float chance = hash(vec2(mod(floor(x), LOOP / life), float(i) + 0.5));
        float own = abs(fract((what == TREE ? cell.g : cell.r) + chance) * 2.0 - 1.0);
        // A halo's part behind the cypress was made up: it stays there. And at its edge there are only its own strokes.
        if (what == STAR) there -= max(textureLod(uMasks, toUv(q), 2.0).r, cell.b) * 1.5 + rim * (1.0 - cell.a);
        from[i] = q;
        seen[i] = exp((there + (own - 0.5) * OWN) * SHARP) * smoothstep(0.0, 0.06, 0.5 - abs(a - 0.5));
        most = max(most, seen[i]);
    }
    for (int i = 0; i < COPIES; i++) {
#ifdef SKIP_UNSEEN
        if (seen[i] < most * UNSEEN) continue;
#endif
        sum += paint(t, from[i], lod) * seen[i];
        all += seen[i];
    }
}

// halo: 1 inside a star's, 0 outside, between them at its edge.
vec4 flowing(sampler2D t, vec2 p, float speed, int what, float lod, float halo) {
    vec4 sum = vec4(0.0);
    float all = 0.0, brief = what == STREAM ? textureLod(uDrift, toUv(p), 0.0).z : 0.0;
    if (halo < 0.98) {
        if (brief < 0.98) copies(t, p, speed, what, lod, LONG, brief * 1.5 + halo, 0.0, sum, all);
        if (brief > 0.02) copies(t, p, speed, what, lod, SHORT, (1.0 - brief) * 1.5 + halo, 0.0, sum, all);
    }
    if (halo > 0.02) copies(t, p, speed, STAR, lod, LONG, max(1.0 - 3.0 * halo, -0.5), 2.0 * (1.0 - halo), sum, all);
    return sum / all;
}

// There are no stars under LOW and no village over it. Over STEEPLE the village is its steeple only.
const float LOW = 0.632, STEEPLE = 0.7948874;
const vec2 APART = vec2(0.0, -0.2130250);

vec4 village(vec2 p, float lod) { return p.y < STEEPLE ? paint(uLayers, p + APART, lod) : paint(uSky, p, lod); }

// The land in uLayers: left of the middle it lies over there, so that it goes on beneath the cypress.
const float MIDDLE = 0.5;
const vec2 ASIDE = vec2(0.4375, -0.6494218);

// The hills and their trees go forward and back like grass, each stroke a little apart from its neighbours.
vec4 hills(vec2 p, float lod) {
    float reach = mix(GRASS, LEAVES, textureLod(uKinds, toUv(p), 0.0).r);
    vec2 q = p.x < MIDDLE * uAspect ? p + ASIDE * vec2(uAspect, 1.0) : p;
    float own = textureLod(uCells, toUv(along(q, -breeze(p, 0.0) * reach, true)), 0.0).g;
    return paint(uLayers, along(q, -breeze(p, (own - 0.5) * 1.6) * reach, true), lod);
}

void main() {
    // The cypress leans over what is behind it, and that stays where it is.
    vec2 p = onPainting(vUv), g = p - sway(p);
    float lod = max(0.0, log2(abs(dFdy(vUv.y)) * length(uScreen.zw) * float(textureSize(uSky, 0).y)));
    float cypress = textureLod(uCells, toUv(g), 0.0).b, land = textureLod(uMasks, toUv(p), 0.0).r;
    float house = p.y > LOW ? textureLod(uCells, toUv(p), 0.0).a : 0.0;
    vec4 c = vec4(0.0);
    if (cypress < 0.996) {
        if (max(land, house) < 0.996) {
            float halo = textureLod(uKinds, toUv(p), 0.0).g;
            c = flowing(uSky, p, SKY, halo > 0.98 ? STAR : STREAM, lod, halo);
        }
        if (land > 0.004 && house < 0.996) c = mix(c, hills(p, lod), land);
        if (house > 0.004) c = mix(c, village(p, lod), house);
    }
    if (cypress > 0.004) c = mix(c, flowing(uLayers, g, CYPRESS, TREE, lod, 0.0), cypress);
    oColor = vec4(c.rgb, 1.0);
    oHeight = vec4(c.a, 0.0, 0.0, 1.0);
}
