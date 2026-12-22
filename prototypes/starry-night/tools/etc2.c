// Packs a picture (raw RGB, 8 bits a channel, on stdin) into ETC2 RGB8 blocks (on stdout), as OpenGL ES 3.0 reads them.
// Blocks are ETC1 ones (two halves, a colour and a table each) or planar ones (a gradient), whichever is nearer.
// clang -O3 etc2.c -o etc2 && ./etc2 width height < in.rgb > out.etc2
#include <limits.h>
#include <math.h>
#include <pthread.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static const int TABLE[8][2] = {{2, 8}, {5, 17}, {9, 29}, {13, 42}, {18, 60}, {24, 80}, {33, 106}, {47, 183}};
static int width, height;
static uint8_t *in, *out;

static int clamp(int v, int max) { return v < 0 ? 0 : v > max ? max : v; }
static int sq(int v) { return v * v; }
static int grow(int v, int bits) { return v << (8 - bits) | v >> (2 * bits - 8); }

typedef struct { int c[3], table, error; uint8_t index[8]; } Half;

// The best table for a base colour [c] (8 bits a channel): each pixel takes the nearest of the table's four shades.
static void shades(const int px[8][3], const int c[3], int limit, Half *best, const int packed[3]) {
    for (int t = 0; t < 8; t++) {
        const int step[4] = {TABLE[t][0], TABLE[t][1], -TABLE[t][0], -TABLE[t][1]};
        int error = 0; uint8_t index[8];
        for (int i = 0; i < 8 && error < limit && error < best->error; i++) {
            int near = INT_MAX;
            for (int k = 0; k < 4; k++) {
                int e = 0; for (int a = 0; a < 3; a++) e += sq(clamp(c[a] + step[k], 255) - px[i][a]);
                if (e < near) { near = e; index[i] = k; }
            }
            error += near;
        }
        if (error < best->error && error < limit) { best->error = error; best->table = t; memcpy(best->c, packed, sizeof best->c); memcpy(best->index, index, 8); }
    }
}

// Colours round the half's mean, [bits] a channel, within [low]..[high] of [from] where it is given (the differential mode).
static Half half(const int px[8][3], int bits, const int *from) {
    Half best = {.error = INT_MAX}; int mean[3] = {0}, max = (1 << bits) - 1, middle[3];
    for (int i = 0; i < 8; i++) for (int a = 0; a < 3; a++) mean[a] += px[i][a];
    for (int a = 0; a < 3; a++) middle[a] = (int) lround(mean[a] / 8.0 * max / 255.0);
    for (int pass = 0; pass < 2; pass++) {
        const int reach = pass ? 1 : 1; int centre[3]; memcpy(centre, middle, sizeof centre); if (pass) { if (best.error == INT_MAX) break; memcpy(centre, best.c, sizeof centre); }
        for (int r = -reach; r <= reach; r++) for (int g = -reach; g <= reach; g++) for (int b = -reach; b <= reach; b++) {
            int p[3] = {clamp(centre[0] + r, max), clamp(centre[1] + g, max), clamp(centre[2] + b, max)}, c[3], fits = 1;
            for (int a = 0; a < 3; a++) { if (from) { p[a] = clamp(p[a], from[a] + 3); if (p[a] < from[a] - 4) p[a] = from[a] - 4; if (p[a] < 0 || p[a] > max) fits = 0; } c[a] = grow(p[a], bits); }
            if (fits) shades(px, c, INT_MAX, &best, p);
        }
    }
    return best;
}

// A gradient over the block: its colour in the corner, one step right of the block and one below it.
static int planar(const int px[16][3], int o[3], int h[3], int v[3]) {
    static const int BITS[3] = {6, 7, 6}; int error = 0;
    for (int a = 0; a < 3; a++) {
        double s = 0, sx = 0, sy = 0; for (int i = 0; i < 16; i++) { int x = i & 3, y = i >> 2; s += px[i][a]; sx += (x - 1.5) * px[i][a]; sy += (y - 1.5) * px[i][a]; }
        const double dx = sx / 20, dy = sy / 20, corner = s / 16 - 1.5 * dx - 1.5 * dy; const int max = (1 << BITS[a]) - 1;
        const int near[3] = {clamp(lround(corner * max / 255), max), clamp(lround((corner + 4 * dx) * max / 255), max), clamp(lround((corner + 4 * dy) * max / 255), max)};
        int best = INT_MAX;
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) for (int k = -1; k <= 1; k++) {
            const int p[3] = {clamp(near[0] + i, max), clamp(near[1] + j, max), clamp(near[2] + k, max)}, O = grow(p[0], BITS[a]), H = grow(p[1], BITS[a]), V = grow(p[2], BITS[a]); int e = 0;
            for (int n = 0; n < 16; n++) e += sq(clamp(((n & 3) * (H - O) + (n >> 2) * (V - O) + 4 * O + 2) >> 2, 255) - px[n][a]);
            if (e < best) { best = e; o[a] = p[0]; h[a] = p[1]; v[a] = p[2]; }
        }
        error += best;
    }
    return error;
}

static void put(uint8_t *to, uint64_t bits) { for (int i = 0; i < 8; i++) to[i] = bits >> (56 - 8 * i); }

static void block(int bx, int by, uint8_t *to) {
    int px[16][3], best = INT_MAX; // row by row
    for (int i = 0; i < 16; i++) { const int x = clamp(bx * 4 + (i & 3), width - 1), y = clamp(by * 4 + (i >> 2), height - 1); for (int a = 0; a < 3; a++) px[i][a] = in[(y * width + x) * 3 + a]; }
    for (int flip = 0; flip < 2; flip++) {
        int part[2][8][3], where[2][8], n[2] = {0, 0};
        for (int x = 0; x < 4; x++) for (int y = 0; y < 4; y++) { const int s = flip ? y >> 1 : x >> 1; memcpy(part[s][n[s]], px[y * 4 + x], sizeof px[0]); where[s][n[s]++] = x * 4 + y; }
        for (int mode = 0; mode < 2; mode++) { // 4 bits a colour each, or 5 and a small difference
            const Half a = half(part[0], mode ? 5 : 4, NULL), b = half(part[1], mode ? 5 : 4, mode ? a.c : NULL); if (b.error == INT_MAX || a.error + b.error >= best) continue;
            best = a.error + b.error; uint64_t bits = 0;
            for (int k = 0; k < 3; k++) bits |= (uint64_t) (mode ? a.c[k] << 3 | ((b.c[k] - a.c[k]) & 7) : a.c[k] << 4 | b.c[k]) << (56 - 8 * k);
            bits |= (uint64_t) a.table << 37 | (uint64_t) b.table << 34 | (uint64_t) mode << 33 | (uint64_t) flip << 32;
            for (int s = 0; s < 2; s++) for (int i = 0; i < 8; i++) { const int index = (s ? b : a).index[i], at = where[s][i]; bits |= (uint64_t) (index >> 1) << (16 + at) | (uint64_t) (index & 1) << at; }
            put(to, bits);
        }
    }
    int o[3], h[3], v[3]; if (planar(px, o, h, v) >= best) return;
    // Planar is said by a blue that overflows in the differential mode, with red and green that don't: the free bits see to that.
    uint64_t bits = 0; const int RO = o[0], GO = o[1], BO = o[2], RH = h[0], GH = h[1], BH = h[2], RV = v[0], GV = v[1], BV = v[2];
    bits |= (uint64_t) RO << 57 | (uint64_t) (GO >> 6) << 56 | (uint64_t) (GO & 63) << 49 | (uint64_t) (BO >> 5) << 48 | (uint64_t) (BO >> 3 & 3) << 43 | (uint64_t) (BO & 7) << 39;
    bits |= (uint64_t) (RH >> 1) << 34 | 1ull << 33 | (uint64_t) (RH & 1) << 32 | (uint64_t) GH << 25 | (uint64_t) BH << 19 | (uint64_t) RV << 13 | (uint64_t) GV << 6 | BV;
    const int r = bits >> 59 & 15, dr = (int) (bits >> 56 & 7) - (bits >> 58 & 1 ? 8 : 0); if (r + dr < 0) bits |= 1ull << 63;
    const int g = bits >> 51 & 15, dg = (int) (bits >> 48 & 7) - (bits >> 50 & 1 ? 8 : 0); if (g + dg < 0) bits |= 1ull << 55;
    if ((bits >> 43 & 3) + (bits >> 40 & 3) >= 4) bits |= 7ull << 45; else bits |= 1ull << 42;
    put(to, bits);
}

static int next; static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
static void *work(void *unused) {
    const int across = (width + 3) / 4, down = (height + 3) / 4;
    for (;;) { pthread_mutex_lock(&lock); const int y = next++; pthread_mutex_unlock(&lock); if (y >= down) return unused; for (int x = 0; x < across; x++) block(x, y, out + ((size_t) y * across + x) * 8); }
}

int main(int argc, char **argv) {
    if (argc < 3) return 1;
    width = atoi(argv[1]); height = atoi(argv[2]); const size_t size = (size_t) width * height * 3, packed = (size_t) ((width + 3) / 4) * ((height + 3) / 4) * 8;
    in = malloc(size); out = malloc(packed); if (fread(in, 1, size, stdin) != size) { fprintf(stderr, "Too few pixels\n"); return 1; }
    pthread_t t[6]; for (int i = 0; i < 6; i++) pthread_create(&t[i], NULL, work, NULL); for (int i = 0; i < 6; i++) pthread_join(t[i], NULL);
    fwrite(out, 1, packed, stdout); return 0;
}
