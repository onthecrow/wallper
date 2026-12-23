// The scan itself, its paint moved along the sky's streams. Several copies of it ride the flow, each as a whole and each a part of its way further
// than the one before; which of them a place shows goes stroke by stroke: a painted stroke comes and goes in its own time, in its place, and
// moves as it is meanwhile. So nothing the eye could follow over the picture tells where the copies change: no front, no wave.
in vec2 vUv;
layout(location = 0) out vec4 oColor;
layout(location = 1) out vec4 oHeight;
uniform sampler2D uSky, uLayers; // the sky and, under the hills, the village; the cypress, partly aside the land, and apart the steeple
uniform sampler2D uCells; // a number of its own for every stroke where it was painted, the sky's and the one's in uLayers; how much the cypress covers; whether it is a star's, and under LOW how much the village covers
uniform highp sampler2D uDrift; // the sky's even flow (`drift.mjs`): the way xy, whether the paint can only go a short one z, how deep it is under something w: over 0 it is hidden
uniform highp sampler2D uFrom;  // the sky's paint for a place that a star, the cypress or the hills hide, how far off it is: for paint that comes from there xy, for paint that goes there zw
uniform highp sampler2D uSide;  // near where one stream comes out from under another: on which side of that line, over or under 0; from the other side uFrom is what is seen here

const int COPIES = 4;
const float SKY = 0.0085, CYPRESS = 0.0026; // how fast the paint goes, in heights of the picture a second: as the strokes'
const float GRASS = 0.0085, LEAVES = 0.005; // how far the hills' paint and the trees' go forward and back
const float LONG = 12.0, SHORT = 4.0;       // seconds a copy is there for, and where the flow would stretch it; whole times in 5040
const float OWN = 0.8;                      // how much sooner or later than its copy a stroke comes and goes: under 1, or some would still be there when their copy starts over
const float SHARP = 8.0;                    // how quickly one gives way to another

vec2 along(vec2 p, float dist, bool ground) { // Follows the strokes, so that paint goes round with its star and not off it.
    float s = dist / 5.0;
    for (int i = 0; i < 5; i++) {
        vec4 a = textureLod(uField, toUv(p), 0.0) * 255.0 / 127.0 - 1.0; vec2 m = p + (ground ? a.zw : a.xy) * s * 0.5;
        vec4 b = textureLod(uField, toUv(m), 0.0) * 255.0 / 127.0 - 1.0; p += (ground ? b.zw : b.xy) * s;
    }
    return p;
}
vec2 ride(vec2 p, float dist) { // Follows the even flow, over a border where the streams go by or under each other too: on the way it went.
    float s = dist / 4.0; vec2 q = p, d = textureLod(uDrift, toUv(p), 0.0).xy;
    for (int i = 0; i < 4; i++) {
        vec2 v = textureLod(uDrift, toUv(q + d * s * 0.5), 0.0).xy; float n = length(v), same = dot(v, d);
        d = mix(d, same < 0.0 ? -v : v, smoothstep(0.1, 0.4, n) * smoothstep(0.1, 0.5, abs(same) / (n * length(d) + 1e-6))); q += d * s;
    }
    vec2 most = vec2(uAspect, 1.0), past = (q - clamp(q, vec2(0.0), most)) / (d * sign(dist) + vec2(1e-5)); // Past the picture's edge there is no paint: it goes back the way it came.
    q -= d * sign(dist) * 2.0 * clamp(max(past.x, past.y), 0.0, abs(dist));
    bool hidden = textureLod(uDrift, toUv(q), 0.0).w > 0.0; if (!hidden && textureLod(uSide, toUv(p), 0.0).r * textureLod(uSide, toUv(q), 0.0).r >= 0.0) return q;
    vec4 far = textureLod(uFrom, toUv(q), 0.0); bool comes = dist < 0.0; if (!hidden) return q + (comes ? far.xy : far.zw);
    if (textureLod(uDrift, toUv(p), 0.0).w > 0.0) { vec4 own = textureLod(uFrom, toUv(p), 0.0); comes = dot(own.xy, own.xy) <= dot(own.zw, own.zw) * 1.02; } // A place that is hidden itself has all its paint from its own side.
    return q + (comes ? far.xy : far.zw);
}
float light(vec3 c) { return dot(c, vec3(0.3, 0.5, 0.2)); }
vec4 paint(sampler2D t, vec2 p, float lod) { // colour, height: a stroke's ridges are lighter than what is round them
    vec3 c = textureLod(t, toUv(p), lod).rgb; float l = light(textureLod(t, toUv(p), lod + 1.3).rgb) - light(textureLod(t, toUv(p), 4.5).rgb);
    return vec4(c, clamp(0.45 + l * 0.9, 0.0, 1.0));
}

const int STREAM = 0, STAR = 1, TREE = 2;
void copies(sampler2D t, vec2 p, float speed, float boil, int what, float lod, float life, float less, float rim, inout vec4 sum, inout float all) {
    for (int i = 0; i < COPIES; i++) {
        float x = uFlowTime / life + float(i) / float(COPIES), a = fract(x), dist = -(a - 0.5) * speed * life * uFlow + boil, there = 1.0 - abs(a * 2.0 - 1.0) - less;
        vec2 q = what == STREAM ? ride(p, dist) : along(p, dist, what == TREE);
        vec4 cell = textureLod(uCells, toUv(q), 0.0);
        float own = abs(fract((what == TREE ? cell.g : cell.r) + hash(vec2(mod(floor(x), 5040.0 / life), float(i) + 0.5))) * 2.0 - 1.0); // another one in each life
        if (what == STAR) there -= max(textureLod(uMask, toUv(q), 2.0).r, cell.b) * 1.5 + rim * (1.0 - cell.a); // A halo's part behind the cypress was made up: it stays there. And at its edge there are only its own strokes.
        float w = exp((there + (own - 0.5) * OWN) * SHARP) * smoothstep(0.0, 0.06, 0.5 - abs(a - 0.5));
        sum += paint(t, q, lod) * w; all += w;
    }
}
vec4 flowing(sampler2D t, vec2 p, float speed, float boil, int what, float lod, float halo) { // halo: 1 inside a star's, 0 outside, between them at its edge
    if (speed * uFlow < 0.00002) return paint(t, what == STREAM ? ride(p, boil) : along(p, boil, what == TREE), lod);
    vec4 sum = vec4(0.0); float all = 0.0, brief = what == STREAM ? textureLod(uDrift, toUv(p), 0.0).z : 0.0;
    if (halo < 0.98) {
        if (brief < 0.98) copies(t, p, speed, boil, what, lod, LONG, brief * 1.5 + halo, 0.0, sum, all);
        if (brief > 0.02) copies(t, p, speed, boil, what, lod, SHORT, (1.0 - brief) * 1.5 + halo, 0.0, sum, all);
    }
    if (halo > 0.02) copies(t, p, speed, boil, STAR, lod, LONG, max(1.0 - 3.0 * halo, -0.5), 2.0 * (1.0 - halo), sum, all);
    return sum / all;
}
// The land in the picture of the layers (`layers.mjs`): left of the middle it lies over there, so that it goes on beneath the cypress.
const float MIDDLE = 0.5; const vec2 ASIDE = vec2(0.4375, -0.6494218);
// The village (`layers.mjs`) stands still before the land. There are no stars under LOW and no village over it, and the steeple, over STEEPLE, lies APART.
const float LOW = 0.632, STEEPLE = 0.7948874; const vec2 APART = vec2(0.0, -0.2130250);
vec4 village(vec2 p, float lod) { return p.y < STEEPLE ? paint(uLayers, p + APART, lod) : paint(uSky, p, lod); }
// The hills and their trees go forward and back like grass, each stroke a little apart from its neighbours.
vec4 hills(vec2 p, vec2 wild, float j2, float boil, float lod) {
    vec4 m = textureLod(uMask, toUv(p), 0.0); float on = mix(uOn.w, uOn.z, m.g), reach = mix(GRASS, LEAVES, m.g) * uFlow * on, clock = m.g > 0.5 ? uClock.z : uClock.w;
    vec2 b = p + (p.x < MIDDLE * uAspect ? ASIDE * vec2(uAspect, 1.0) : vec2(0.0)) + wild * 0.002 * on;
    float own = textureLod(uCells, toUv(along(b, -breeze(p, clock, 0.0) * reach, true)), 0.0).g;
    vec4 c = paint(uLayers, along(b, -breeze(p, clock, (own - 0.5) * 1.6) * reach + boil * 0.6 * on, true), lod);
    c.rgb *= 1.0 + j2 * 0.10 * uBoil * on; return c;
}
void main() {
    vec2 screen = uView.xy + vUv * uView.zw, p = screen - stir(screen);
    float lod = max(0.0, log2(abs(dFdy(vUv.y)) * uView.w * float(textureSize(uSky, 0).y)));
    vec2 seed = vec2(hash(vec2(uTick, 3.0)), hash(vec2(uTick, 7.0))) * 60.0;
    float j = noise(p * 38.0 + seed) - 0.5, j2 = noise(p * 90.0 - seed) - 0.5, boil = j * 0.02 * uBoil;
    // The cypress leans over what is behind it, and that stays where it is.
    vec2 g = p - sway(p), wild = vec2(j2, j) * uBoil; float cypress = textureLod(uCells, toUv(g), 0.0).b, land = textureLod(uMask, toUv(p), 0.0).r, house = p.y > LOW ? textureLod(uCells, toUv(p), 0.0).a : 0.0; vec4 c = vec4(0.0);
    if (cypress < 0.996) {
        if (max(land, house) < 0.996) {
            vec4 star = textureLod(uStarMap, toUv(p), 0.0); float halo = star.a, gain = mix(uOn.x, uOn.y, star.r);
            c = flowing(uSky, p + wild * 0.0035 * gain, SKY * gain, boil * gain, halo > 0.98 ? STAR : STREAM, lod, halo); c.rgb *= 1.0 + j2 * 0.10 * uBoil * gain;
        }
        if (land > 0.004 && house < 0.996) c = mix(c, hills(p, wild, j2, boil, lod), land);
        if (house > 0.004) c = mix(c, village(p, lod), house);
    }
    if (cypress > 0.004) {
        vec4 tree = flowing(uLayers, g + wild * 0.002 * uOn.z, CYPRESS * uOn.z, boil * 0.6 * uOn.z, TREE, lod, 0.0); tree.rgb *= 1.0 + j2 * 0.10 * uBoil * uOn.z;
        c = mix(c, tree, cypress);
    }
    oColor = vec4(c.rgb, 1.0); oHeight = vec4(c.a, 0.0, 0.0, 1.0);
}
