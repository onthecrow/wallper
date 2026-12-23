// A triangle over the whole target, without vertices of its own.
out vec2 vUv; // y goes down
void main() {
    vec2 q = vec2(gl_VertexID & 1, gl_VertexID >> 1) * 2.0;
    vUv = vec2(q.x, 1.0 - q.y);
    gl_Position = vec4(q * 2.0 - 1.0, 0.0, 1.0);
}
