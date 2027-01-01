// Compact detector for 2D chess diagrams. RGB -> grid fit -> 64 independent classifications.
// Training and weight layout are documented in tools/train_vision.py.
#include <algorithm>
#include <array>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <vector>
#ifdef __ANDROID__
#include <jni.h>
#endif
using std::max;
using std::min;
using std::vector;
namespace {
constexpr int WEIGHTS = 50293, STRIDE = 272;
using RGB = uint32_t;
inline int R(RGB c) { return (c >> 16) & 255; }
inline int G(RGB c) { return (c >> 8) & 255; }
inline int B(RGB c) { return c & 255; }
inline float light(RGB c) { return (77 * R(c) + 150 * G(c) + 29 * B(c)) * (1.f / 256.f); }
inline int diff(RGB a, RGB b) {
    return max(abs(R(a) - R(b)), max(abs(G(a) - G(b)), abs(B(a) - B(b))));
}
struct Image {
    const RGB* src;
    int w, h;
    RGB pixel(float x, float y) const {
        return src[max(0, min(h - 1, (int)y)) * w + max(0, min(w - 1, (int)x))];
    }
    float luma(float x, float y) const {
        x = std::clamp(x - .5f, 0.f, float(w - 1));
        y = std::clamp(y - .5f, 0.f, float(h - 1));
        int i = min((int)x, w - 2), j = min((int)y, h - 2);
        const RGB* p = src + j * w + i;
        float fx = x - i, fy = y - j;
        return (1 - fy) * ((1 - fx) * light(p[0]) + fx * light(p[1])) +
               fy * ((1 - fx) * light(p[w]) + fx * light(p[w + 1]));
    }
};
template <int N>
RGB median(RGB* pts) {
    int r[N], g[N], b[N];
    for (int i = 0; i < N; i++) {
        r[i] = R(pts[i]);
        g[i] = G(pts[i]);
        b[i] = B(pts[i]);
    }
    std::nth_element(r, r + N / 2, r + N);
    std::nth_element(g, g + N / 2, g + N);
    std::nth_element(b, b + N / 2, b + N);
    return (r[N / 2] << 16) | (g[N / 2] << 8) | b[N / 2];
}
struct Box {
    int x = 0, y = 0, size = 0;
    float quality = 0;
};
RGB background(const Image& im, const Box& b, int sq) {
    float s = b.size * .125f, x = b.x + (sq % 8) * s, y = b.y + (sq / 8) * s;
    RGB sample[20];
    int n = 0;
    for (float a : {.09f, .21f, .48f, .78f, .91f}) {
        sample[n++] = im.pixel(x + .065f * s, y + a * s);
        sample[n++] = im.pixel(x + .935f * s, y + a * s);
        sample[n++] = im.pixel(x + a * s, y + .06f * s);
        sample[n++] = im.pixel(x + a * s, y + .94f * s);
    }
    return median<20>(sample);
}
// A real grid has long, regularly spaced boundaries and two alternating backgrounds.
float pattern(const Image& im, const Box& b) {
    RGB colors[2][32], squares[64];
    int idx[2] = {0, 0};
    for (int i = 0; i < 64; i++) {
        int parity = (i + i / 8) & 1;
        squares[i] = background(im, b, i);
        colors[parity][idx[parity]++] = squares[i];
    }
    RGB avg[2] = {median<32>(colors[0]), median<32>(colors[1])};
    int contrast = diff(avg[0], avg[1]);
    if (contrast < 16) return 0;
    int n = 0;
    float quality = 0;
    for (int i = 0; i < 64; i++) {
        int c = (i + i / 8) & 1;
        int delta = diff(squares[i], avg[c]);
        if (delta <= max(10, contrast / 3)) n++;
        quality += max(0.f, 1.f - delta / (contrast * .55f));
    }
    return n < 40 ? 0.f : quality / 64;
}
std::pair<float, int> axis(const vector<float>& v, int length) {
    const int n = (int)v.size() - length;
    int t[7];
    for (int i = 1; i <= 7; i++) t[i - 1] = (length * i + 4) / 8;
    std::pair<float, int> best{0, 0};
    for (int k = 0; k <= n; k++) {
        const float* p = v.data() + k;
        float sum = 0, peak = 0, low = 1e12;
        for (int j : t) {
            float x = p[j];
            sum += x;
            peak = max(peak, x);
            low = min(low, x);
        }
        float inner = sum - .75f * peak + low;
        float ends = (k == 0 ? sum / 7 : p[0]) + (k == n ? sum / 7 : p[length]);
        float score = inner + .19f * min(ends, sum / 3.f);
        if (score > best.first) best = {score, k};
    }
    return best;
}
Box locate(const Image& im) {
    vector<float> rows(im.h), cols(im.w);
    for (int y = 1; y < im.h; y++) {
        const RGB* p = im.src + y * im.w;
        for (int x = 1; x < im.w; x++) {
            auto edge = [](int d) -> float { return float(min(60, max(d - 5, 0))); };
            rows[y] += edge(diff(p[x], p[x - im.w]));
            cols[x] += edge(diff(p[x], p[x - 1]));
        }
    }
    auto smooth = [](vector<float>& a) {
        vector<float> old = a;
        for (int i = 2; i < (int)a.size() - 2; i++)
            a[i] += 0.54f * (old[i - 1] + old[i + 1]) + .12f * (old[i - 2] + old[i + 2]);
    };
    smooth(cols);
    smooth(rows);
    int small = min(im.w, im.h);
    vector<Box> candidates;
    for (int size = small; size >= max(98, small / 3); size--) {
        auto x = axis(cols, size), y = axis(rows, size);
        float score = std::sqrt(x.first * y.first);
        if (score >= size * 38) candidates.push_back(Box{x.second, y.second, size, score});
    }
    std::sort(candidates.begin(), candidates.end(),
              [](const Box& a, const Box& b) { return a.quality > b.quality; });
    Box best{};
    for (int i = 0; i < min(70, (int)candidates.size()); i++) {
        Box b = candidates[i];
        if (best.quality > b.quality) break;
        float grid = pattern(im, b);
        float score = grid * b.quality;
        if (grid > .57f && score > best.quality) {
            best = b;
            best.quality = score;
        }
        // A thick outside border can also look like the first internal division.
        if (grid < .955f && i < 14) {
            for (int shift = -2; shift <= 2; shift++)
                for (int d = -2; d <= 2; d++) {
                    if (!d && !shift) continue;
                    Box test{b.x + int(std::round(shift * b.size * .125f)),
                             b.y + int(std::round(d * b.size * .125f)), b.size, b.quality};
                    if (test.x < 0 || test.y < 0 || test.x + b.size > im.w ||
                        test.y + b.size > im.h)
                        continue;
                    float q = pattern(im, test);
                    if (q > .65f && q > grid + .045f && q * b.quality > best.quality) {
                        best = test;
                        best.quality = q * b.quality;
                    }
                }
        }
    }
    return best;
}
// Convolution + ReLU + max pooling, intermediate features in HWC order.
template <int I, int O, int W>
void layer(const float* in, float* __restrict out, const float*& weights) {
    const float* raw = weights;
    const float* bias = raw + I * O * 9;
    weights = bias + O;
    std::fill(out, out + (W / 2) * (W / 2) * O, 0.0f);
    for (int y = 0; y < W; y++)
        for (int x = 0; x < W; x++) {
            alignas(32) float v[O];
            std::copy(bias, bias + O, v);
            for (int yy = max(0, y - 1); yy <= min(W - 1, y + 1); yy++) {
                int begin = max(0, x - 1), end = min(W, x + 2);
                const float* src = in + (yy * W + begin) * I;
                const float* w = raw + ((yy - y + 1) * 3 + (begin - x + 1)) * I * O;
                for (int i = 0; i < (end - begin) * I; i++) {
                    float z = src[i];
                    for (int k = 0; k < O; k++) v[k] += z * w[k];
                    w += O;
                }
            }
            float* dest = out + ((y / 2) * (W / 2) + x / 2) * O;
            for (int k = 0; k < O; k++) dest[k] = max(dest[k], v[k]);
        }
}
template <int I, int O>
void dense(const float* src, float* out, const float*& weights, bool relu) {
    const float* bias = weights + I * O;
    for (int k = 0; k < O; k++) {
        float s = 0;
        for (int i = 0; i < I; i++) s += src[i] * weights[i];
        weights += I;
        out[k] = relu ? max(s + bias[k], 0.f) : s + bias[k];
    }
    weights += O;
}
void infer(const float* input, const float* weights, float* result) {
    alignas(32) float h1[16 * 16 * 12], h2[8 * 8 * 20], h3[4 * 4 * 32], linear[512], hidden[80];
    layer<2, 12, 32>(input, h1, weights);
    layer<12, 20, 16>(h1, h2, weights);
    layer<20, 32, 8>(h2, h3, weights);
    for (int c = 0; c < 32; c++)
        for (int i = 0; i < 16; i++) linear[c * 16 + i] = h3[i * 32 + c];
    dense<512, 80>(linear, hidden, weights, true);
    dense<80, 13>(hidden, result, weights, false);
}
void classify(const Image& im, Box b, int i, const float* weights, float* result) {
    const float side = b.size * .125f, step = side / 32;
    float x = b.x + (i % 8) * side, y = b.y + (i / 8) * side;
    RGB color = background(im, b, i);
    float bg = light(color);
    float in[32 * 32 * 2], strong = 0;
    for (int r = 0; r < 32; r++)
        for (int c = 0; c < 32; c++) {
            int z = (r * 32 + c) * 2;
            float v = 0;
            for (float fy : {.25f, .75f})
                for (float fx : {.25f, .75f})
                    v += im.luma(x + (c + fx) * step, y + (r + fy) * step);
            v *= .25f;
            in[z] = v / 127.5f - 1;
            in[z + 1] = std::abs(v - bg) / 127.5f;
            if (c >= 5 && c <= 26 && r >= 4 && r <= 28 && std::abs(v - bg) > 26) strong++;
        }
    infer(in, weights, result);
    // Small changes in sampling phase affect thin silhouettes, especially on tablets or
    // compressed images. Average a few translations only on ambiguous occupied tiles.
    float best = -1e7f, second = -1e7f;
    for (int k = 0; k < 13; k++) {
        if (result[k] > best) {
            second = best;
            best = result[k];
        } else
            second = max(second, result[k]);
    }
    if (best - second < 2.4f && strong > 65) {
        float shifted[32 * 32 * 2], v[13];
        for (const auto& offset :
             std::array<std::pair<int, int>, 4>{{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}}) {
            for (int row = 0; row < 32; row++)
                for (int col = 0; col < 32; col++) {
                    int src = (std::clamp(row + offset.second, 0, 31) * 32 +
                               std::clamp(col + offset.first, 0, 31)) *
                              2;
                    int dst = (row * 32 + col) * 2;
                    shifted[dst] = in[src];
                    shifted[dst + 1] = in[src + 1];
                }
            infer(shifted, weights, v);
            for (int k = 0; k < 13; k++) result[k] += v[k];
        }
        for (int k = 0; k < 13; k++) result[k] *= .2f;
    }
    result[13] = float(color);
    result[14] = strong;
    result[15] = bg;
    // Small in-memory signature for learning a theme from its starting position.
    for (int r = 0; r < 16; r++)
        for (int c = 0; c < 16; c++) {
            int k = (r * 64 + c * 2) * 2;
            float lum = (in[k] + in[k + 2] + in[k + 64] + in[k + 66]) * .25f;
            float diff = (in[k + 1] + in[k + 3] + in[k + 65] + in[k + 67]) * .25f;
            result[16 + 16 * r + c] = lum * std::min(1.f, diff * 3.0f);
        }
}
}  // namespace
extern "C" int vision(const uint32_t* pixels, int width, int height, const float* weights,
                      float* output, int cropX, int cropY, int cropSide) {
    if (!pixels || width < 96 || height < 96 || width > 8192 || height > 8192 || !weights ||
        !output)
        return 0;
    Image im{pixels, width, height};
    Box box;
    if (cropSide >= 96 && cropX >= 0 && cropY >= 0 && cropX <= width - cropSide &&
        cropY <= height - cropSide)
        box = Box{cropX, cropY, cropSide, 1};
    else
        box = locate(im);
    if (box.size == 0) return 0;
    output[0] = box.x;
    output[1] = box.y;
    output[2] = box.size;
    output[3] = box.quality;
    for (int i = 0; i < 64; i++) classify(im, box, i, weights, output + 4 + i * STRIDE);
    return 1;
}
#ifdef __ANDROID__
extern "C" JNIEXPORT jfloatArray JNICALL Java_dev_alfil_Vision_scanNative(JNIEnv* env, jclass,
                                                                          jintArray pixels, jint w,
                                                                          jint h, jobject model,
                                                                          jint x, jint y, jint n) {
    if (w <= 0 || h <= 0 || w > 8192 || h > 8192 || env->GetArrayLength(pixels) < int64_t(w) * h ||
        env->GetDirectBufferCapacity(model) < 4 * WEIGHTS)
        return nullptr;
    auto weights = static_cast<float*>(env->GetDirectBufferAddress(model));
    vector<float> out(4 + 64 * STRIDE);
    auto data = env->GetIntArrayElements(pixels, nullptr);
    if (!data) return nullptr;
    int ok = vision(reinterpret_cast<uint32_t*>(data), w, h, weights, out.data(), x, y, n);
    env->ReleaseIntArrayElements(pixels, data, JNI_ABORT);
    if (!ok) return nullptr;
    auto res = env->NewFloatArray(out.size());
    if (res) env->SetFloatArrayRegion(res, 0, out.size(), out.data());
    return res;
}
#endif
