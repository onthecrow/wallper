#include "common.glsl"
#include "flow.glsl"
// Drawn once for each layer of the table `scan.frag` may read: how far off the sky's flow takes the paint of every
// place on uWay.
in vec2 vUv;
layout(location = 0) out vec4 oWay;
uniform float uWay; // of the farthest one, -1 back to 1 forward

void main() {
    vec2 p = onPainting(vUv);
    oWay = vec4(carried(p, uWay * FARTHEST, textureLod(uDrift, toUv(p), 0.0).xy) - p, 0.0, 1.0);
}
