// The sky's even flow, for `scan.frag` and for the table it may read (`ways.frag`).

// The way xy, whether the paint can only go a short one z, how deep it is under something w: over 0 it is hidden.
uniform sampler2D uDrift;

// As far as any copy goes along it, either way, in heights of the painting: half of what SKY does in LONG.
const float FARTHEST = 0.051;

// Where [dist] along the flow leads from [p], whose own way is [d].
vec2 carried(vec2 p, float dist, vec2 d) {
    float s = dist / 4.0;
    vec2 q = p;
    for (int i = 0; i < 4; i++) {
        vec2 v = textureLod(uDrift, toUv(q + d * s * 0.5), 0.0).xy;
        float n = length(v), same = dot(v, d);
        d = mix(d, same < 0.0 ? -v : v, smoothstep(0.1, 0.4, n) * smoothstep(0.1, 0.5, abs(same) / (n * length(d) + 1e-6)));
        q += d * s;
    }
    // Past the painting's edge there is no paint: it goes back the way it came.
    vec2 past = (q - clamp(q, vec2(0.0), vec2(uAspect, 1.0))) / (d * sign(dist) + vec2(1e-5));
    return q - d * sign(dist) * 2.0 * clamp(max(past.x, past.y), 0.0, abs(dist));
}
