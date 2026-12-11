package com.limelight.binding.video;

/**
 * DELOS Pearl's three steps as plain arithmetic (#116, owner 2026-12-11): the CPU reference of the GLES passes
 * {@code assets/delos/pearl_deblock.frag}, {@code pearl_upscale.frag} and {@code pearl_sharpen.frag} that {@link Pearl}
 * runs, and the one place their constants are explained. Keep the shaders and this class in step: PearlFilterTest
 * checks that they carry the same constants.
 *
 * <p>The design follows the published idea of FidelityFX Super Resolution 1 (an edge-adaptive upscale followed by a
 * limited contrast-adaptive sharpen), which the local MetalFX study of 2026-12-11 measured to be what MetalFX Spatial
 * runs, and adds two steps for stream video that the study found to remove its compression artefacts without losing
 * sharpness: a light deblocking of the decoder's 8 px block grid before scaling, and a noise gate that leaves areas of
 * very low contrast (noise, banding steps, mosquito) unsharpened. The code is our own.
 *
 * <p>All values stay in the stream's encoding (SDR gamma, or the PQ/HLG code values of HDR video), 0..1, per colour
 * channel, as every presentation filter of the app does; the thresholds are code-value steps.
 */
final class PearlFilter {
    /** The decoder's block grid: borders between columns (rows) 8k-1 and 8k, counted from the picture's left (top). */
    static final int BLOCK = 8;
    /** A luma step across a block border at least this large is a real edge and stays. */
    static final float BLOCK_STEP = 0.06f;
    /** Both sides of a border must be smoother than this between the border pixel and the next one. */
    static final float BLOCK_FLAT = 0.012f;
    /** The most a border pixel moves towards the other side. */
    static final float BLOCK_SHIFT = 0.03f;

    /** Below this luma range of the five-pixel cross nothing is sharpened ... */
    static final float GATE_LOW = 1f / 255f;
    /** ... above this, sharpening is full; in between it fades in smoothly. */
    static final float GATE_HIGH = 6f / 255f;

    /** The upscale's kernel: its second lobe's term at no edge (reach sqrt 2) and on a clear edge (reach ~2.2). */
    static final float LOBE_FLAT = 0.5f;
    static final float LOBE_EDGE = 0.21f;
    /** The window term of the kernel, zero at distance 1 and 2: 25/16 (0.4 r^2 - 1)^2 - 9/16. */
    static final float WINDOW = 0.4f;
    /** A gradient shorter than this (squared) has no direction: the kernel stays round. */
    static final float DIRECTION_FLOOR = 1f / 32768f;
    /** Keeps the edge-length and sharpening ratios finite where their divisor is 0 (the numerator is then 0 too). */
    static final float RATIO_FLOOR = 1e-6f;

    /** The limited sharpen's strength in stops below its maximum: 0.2, the strength MetalFX runs (study, 2026-12-11). */
    static final float SHARPEN_STOPS = 0.2f;
    /** The largest negative lobe of the limited sharpen (0.25 - 1/16): the divisor 1 + 4 lobe never falls below 1/4. */
    static final float SHARPEN_LIMIT = 0.1875f;

    /**
     * The extra sharpening at the top of the Sharpness setting: SharpenOnly's contrast-adaptive sharpen at 50 %, behind
     * the noise gate (the study's C5, the iPad's MetalFX look without its artefact gain).
     */
    static final float EXTRA_MAX = 0.5f;

    /** BT.709 luma: what the deblocking and the noise gate judge. */
    static final float[] LUMA = {0.2126f, 0.7152f, 0.0722f};

    /** The twelve source pixels of the upscale around the 2x2 quad (0,0)..(1,1) the target position falls in. */
    static final int[][] TAPS = {{0, -1}, {1, -1}, {-1, 0}, {0, 0}, {1, 0}, {2, 0},
            {-1, 1}, {0, 1}, {1, 1}, {2, 1}, {0, 2}, {1, 2}};

    private PearlFilter() {}

    /** A picture of three colour planes, row by row from its top row. Reads outside it repeat the nearest edge pixel. */
    static final class Picture {
        final int width, height;
        final float[][] planes;

        Picture(int width, int height) {
            this.width = width;
            this.height = height;
            planes = new float[3][width * height];
        }

        float at(int channel, int x, int y) {
            x = Math.max(0, Math.min(width - 1, x));
            y = Math.max(0, Math.min(height - 1, y));
            return planes[channel][y * width + x];
        }

        void set(int channel, int x, int y, float value) { planes[channel][y * width + x] = value; }

        float luma(int x, int y) { return at(0, x, y) * LUMA[0] + at(1, x, y) * LUMA[1] + at(2, x, y) * LUMA[2]; }

        Picture copy() {
            Picture copy = new Picture(width, height);
            for (int c = 0; c < 3; c++) System.arraycopy(planes[c], 0, copy.planes[c], 0, planes[c].length);
            return copy;
        }
    }

    /** The Sharpness setting (0..1) as the strength of the gated extra sharpening: linear, 0 adds none. */
    static float extraStrength(float sharpness) {
        return EXTRA_MAX * Math.max(0f, Math.min(1f, sharpness));
    }

    /** Hermite fade from 0 to 1 between the gate's thresholds, as GLSL's smoothstep. */
    static float gate(float lumaRange) {
        float t = Math.max(0f, Math.min(1f, (lumaRange - GATE_LOW) / (GATE_HIGH - GATE_LOW)));
        return t * t * (3f - 2f * t);
    }

    // ---------------------------------------------------------------- step 1: deblocking, at the stream's size

    /**
     * Smooths the decoder's block borders: first every vertical border, then every horizontal one on that result. A
     * border is touched only where its luma step is small and both sides are flat (a block edge on smooth content, not
     * a real edge or texture); its two pixels then move towards each other by the H.264 in-loop filter's estimate of
     * the step, (4 (q0 - p0) + (p1 - q1)) / 8, at most {@link #BLOCK_SHIFT}. Luma decides, the three channels move.
     */
    static Picture deblock(Picture in) {
        Picture across = in.copy();
        for (int y = 0; y < in.height; y++)
            for (int border = BLOCK; border <= in.width - 2; border += BLOCK) smoothBorder(in, across, border, y, 1, 0);
        Picture out = across.copy();
        for (int x = 0; x < in.width; x++)
            for (int border = BLOCK; border <= in.height - 2; border += BLOCK) smoothBorder(across, out, x, border, 0, 1);
        return out;
    }

    /** One border: q0 at (x, y), p0 one step of (dx, dy) before it, p1 and q1 the next pixels out. */
    private static void smoothBorder(Picture src, Picture dst, int x, int y, int dx, int dy) {
        float lp1 = src.luma(x - 2 * dx, y - 2 * dy), lp0 = src.luma(x - dx, y - dy);
        float lq0 = src.luma(x, y), lq1 = src.luma(x + dx, y + dy);
        if (!(Math.abs(lp0 - lq0) < BLOCK_STEP && Math.abs(lp1 - lp0) < BLOCK_FLAT && Math.abs(lq1 - lq0) < BLOCK_FLAT))
            return;
        for (int c = 0; c < 3; c++) {
            float p1 = src.at(c, x - 2 * dx, y - 2 * dy), p0 = src.at(c, x - dx, y - dy);
            float q0 = src.at(c, x, y), q1 = src.at(c, x + dx, y + dy);
            float shift = Math.max(-BLOCK_SHIFT, Math.min(BLOCK_SHIFT, ((q0 - p0) * 4f + (p1 - q1)) / 8f));
            dst.set(c, x - dx, y - dy, p0 + shift);
            dst.set(c, x, y, q0 - shift);
        }
    }

    // ---------------------------------------------------------------- step 2: edge-adaptive upscale

    /** The luma the upscale analyses: 0.5 R + G + 0.5 B (twice a rough luma, cheap and colour-blind enough). */
    static float analysisLuma(Picture p, int x, int y) {
        return p.at(0, x, y) * 0.5f + p.at(1, x, y) + p.at(2, x, y) * 0.5f;
    }

    /** Scales {@code in} to {@code outWidth} x {@code outHeight}, pixel centres on pixel centres. */
    static Picture upscale(Picture in, int outWidth, int outHeight) {
        Picture out = new Picture(outWidth, outHeight);
        float[] rgb = new float[3];
        for (int oy = 0; oy < outHeight; oy++) {
            for (int ox = 0; ox < outWidth; ox++) {
                upscalePixel(in, (ox + 0.5f) * in.width / outWidth - 0.5f, (oy + 0.5f) * in.height / outHeight - 0.5f, rgb);
                for (int c = 0; c < 3; c++) out.set(c, ox, oy, rgb[c]);
            }
        }
        return out;
    }

    /**
     * One target pixel at source position (sx, sy). The gradient of the analysis luma, weighted bilinearly over the 2x2
     * quad, gives the edge's direction; how consistently each quad pixel's neighbours step (a ramp, not a spike) gives how
     * much of an edge it is ("length", 0..1). The kernel is a Lanczos-2-like window of two polynomial factors over the
     * twelve taps, squeezed across the edge and stretched along it as the length grows, its negative lobe deepened with
     * it. The result is clamped to the quad's own range per channel, so the upscale itself never rings.
     */
    static void upscalePixel(Picture in, float sx, float sy, float[] rgb) {
        int bx = (int) Math.floor(sx), by = (int) Math.floor(sy);
        float ax = sx - bx, ay = sy - by;
        float[] l = new float[TAPS.length];
        for (int i = 0; i < TAPS.length; i++) l[i] = analysisLuma(in, bx + TAPS[i][0], by + TAPS[i][1]);
        // Quad pixels (0,0) (1,0) (0,1) (1,1) = taps 3, 4, 7, 8, each with its up, left, right and down taps
        float[] acc = new float[3]; // direction x, direction y, length
        analyse(acc, (1f - ax) * (1f - ay), l[0], l[2], l[3], l[4], l[7]);
        analyse(acc, ax * (1f - ay), l[1], l[3], l[4], l[5], l[8]);
        analyse(acc, (1f - ax) * ay, l[3], l[6], l[7], l[8], l[10]);
        analyse(acc, ax * ay, l[4], l[7], l[8], l[9], l[11]);
        float dirX = acc[0], dirY = acc[1];
        float d2 = dirX * dirX + dirY * dirY;
        if (d2 < DIRECTION_FLOOR) {
            dirX = 1f;
            dirY = 0f;
        } else {
            float inv = (float) (1.0 / Math.sqrt(d2));
            dirX *= inv;
            dirY *= inv;
        }
        float length = acc[2] * 0.5f;
        length *= length;
        // On an edge, distances across it grow (by up to sqrt 2 on a diagonal, where the 4x4 corner is nearer) and
        // distances along it shrink to half: the kernel narrows across the edge and lengthens along it
        float stretch = 1f / Math.max(Math.abs(dirX), Math.abs(dirY));
        float across = 1f + (stretch - 1f) * length, along = 1f - 0.5f * length;
        float lobe = LOBE_FLAT + (LOBE_EDGE - LOBE_FLAT) * length;
        float reach = 1f / lobe;
        float sr = 0f, sg = 0f, sb = 0f, total = 0f;
        for (int i = 0; i < TAPS.length; i++) {
            float offX = TAPS[i][0] - ax, offY = TAPS[i][1] - ay;
            float u = (offX * dirX + offY * dirY) * across;
            float v = (offX * -dirY + offY * dirX) * along;
            float w = weight(Math.min(u * u + v * v, reach), lobe);
            int x = bx + TAPS[i][0], y = by + TAPS[i][1];
            sr += in.at(0, x, y) * w;
            sg += in.at(1, x, y) * w;
            sb += in.at(2, x, y) * w;
            total += w;
        }
        float[] sums = {sr, sg, sb};
        for (int c = 0; c < 3; c++) {
            float f = in.at(c, bx, by), g = in.at(c, bx + 1, by), j = in.at(c, bx, by + 1), k = in.at(c, bx + 1, by + 1);
            float lo = Math.min(Math.min(f, g), Math.min(j, k)), hi = Math.max(Math.max(f, g), Math.max(j, k));
            rgb[c] = Math.max(lo, Math.min(hi, sums[c] / total));
        }
    }

    /** Adds one quad pixel's gradient and edge length, weighted by its bilinear weight {@code w}. */
    private static void analyse(float[] acc, float w, float up, float left, float centre, float right, float down) {
        float gx = right - left, gy = down - up;
        acc[0] += gx * w;
        acc[1] += gy * w;
        float ex = Math.min(1f, Math.abs(gx) / Math.max(Math.max(Math.abs(right - centre), Math.abs(centre - left)), RATIO_FLOOR));
        float ey = Math.min(1f, Math.abs(gy) / Math.max(Math.max(Math.abs(down - centre), Math.abs(centre - up)), RATIO_FLOOR));
        acc[2] += (ex * ex + ey * ey) * w;
    }

    /** The kernel at squared distance r2 (already capped at its reach): window (1 at 0, 0 at 1 and 2) times lobe term. */
    static float weight(float r2, float lobe) {
        float window = WINDOW * r2 - 1f;
        window = 25f / 16f * window * window - 9f / 16f;
        float shape = lobe * r2 - 1f;
        return window * shape * shape;
    }

    // ---------------------------------------------------------------- step 3: gated limited sharpen

    /**
     * The final picture: every pixel's limited sharpen behind the noise gate, then, for a Sharpness above 0, the gated
     * extra sharpening of that result ({@link #extraStrength}).
     */
    static Picture sharpen(Picture in, float sharpness) {
        Picture base = new Picture(in.width, in.height);
        float[] rgb = new float[3];
        for (int y = 0; y < in.height; y++) {
            for (int x = 0; x < in.width; x++) {
                limitedSharpen(in, x, y, rgb);
                float g = gate(crossLumaRange(in, x, y));
                for (int c = 0; c < 3; c++) {
                    float e = in.at(c, x, y);
                    base.set(c, x, y, e + (rgb[c] - e) * g);
                }
            }
        }
        float strength = extraStrength(sharpness);
        Picture out = new Picture(in.width, in.height);
        for (int y = 0; y < in.height; y++) {
            for (int x = 0; x < in.width; x++) {
                float g = strength > 0f ? gate(crossLumaRange(base, x, y)) : 0f;
                for (int c = 0; c < 3; c++) {
                    float o = base.at(c, x, y);
                    if (g > 0f) {
                        float cas = SharpenOnly.channel(o, base.at(c, x, y - 1), base.at(c, x - 1, y),
                                base.at(c, x + 1, y), base.at(c, x, y + 1), strength);
                        o += (cas - o) * g;
                    }
                    out.set(c, x, y, Math.max(0f, Math.min(1f, o)));
                }
            }
        }
        return out;
    }

    /** The luma range (max - min) of the pixel and its four neighbours: the noise gate's measure of contrast. */
    static float crossLumaRange(Picture p, int x, int y) {
        float e = p.luma(x, y), b = p.luma(x, y - 1), d = p.luma(x - 1, y), f = p.luma(x + 1, y), h = p.luma(x, y + 1);
        return Math.max(Math.max(Math.max(e, b), Math.max(d, f)), h) - Math.min(Math.min(Math.min(e, b), Math.min(d, f)), h);
    }

    /**
     * The limited sharpen of one pixel without the gate: e minus a lobe of its four neighbours, normalised. The lobe is
     * the strongest that keeps every channel inside 0..1 (it shrinks to 0 next to black or white), at most
     * {@link #SHARPEN_LIMIT}, then {@link #SHARPEN_STOPS} weaker. One lobe for all three channels, so colour does not shift.
     */
    static void limitedSharpen(Picture p, int x, int y, float[] rgb) {
        float lobe = -Float.MAX_VALUE;
        for (int c = 0; c < 3; c++) {
            float e = p.at(c, x, y), b = p.at(c, x, y - 1), d = p.at(c, x - 1, y), f = p.at(c, x + 1, y), h = p.at(c, x, y + 1);
            float mn = Math.min(Math.min(b, d), Math.min(f, h)), mx = Math.max(Math.max(b, d), Math.max(f, h));
            float toLow = Math.min(mn, e) / Math.max(4f * mx, RATIO_FLOOR);
            float toHigh = (1f - Math.max(mx, e)) / Math.min(4f * mn - 4f, -RATIO_FLOOR);
            lobe = Math.max(lobe, Math.max(-toLow, toHigh));
        }
        lobe = Math.max(-SHARPEN_LIMIT, Math.min(0f, lobe)) * (float) Math.pow(2.0, -SHARPEN_STOPS);
        for (int c = 0; c < 3; c++) {
            float ring = p.at(c, x, y - 1) + p.at(c, x - 1, y) + p.at(c, x + 1, y) + p.at(c, x, y + 1);
            rgb[c] = (lobe * ring + p.at(c, x, y)) / (4f * lobe + 1f);
        }
    }

    /** The whole of DELOS Pearl: deblock, upscale to the target size, gated sharpen with the Sharpness setting (0..1). */
    static Picture run(Picture stream, int outWidth, int outHeight, float sharpness) {
        return sharpen(upscale(deblock(stream), outWidth, outHeight), sharpness);
    }
}
