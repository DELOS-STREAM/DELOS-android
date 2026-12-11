package com.limelight.binding.video;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;

/** DELOS Pearl's steps (PearlFilter, the CPU reference of the GLES passes) on small synthetic pictures. */
public class PearlFilterTest {
    private interface Shade { float at(int x, int y); }

    /** A grey picture: the same value in all three channels. */
    private static PearlFilter.Picture grey(int w, int h, Shade shade) {
        PearlFilter.Picture p = new PearlFilter.Picture(w, h);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) for (int c = 0; c < 3; c++) p.set(c, x, y, shade.at(x, y));
        return p;
    }

    private static float largestStep(PearlFilter.Picture p) {
        float step = 0f;
        for (int y = 0; y < p.height; y++) for (int x = 0; x < p.width; x++) {
            if (x > 0) step = Math.max(step, Math.abs(p.at(1, x, y) - p.at(1, x - 1, y)));
            if (y > 0) step = Math.max(step, Math.abs(p.at(1, x, y) - p.at(1, x, y - 1)));
        }
        return step;
    }

    private static float largestStepAcross(PearlFilter.Picture p) {
        float step = 0f;
        for (int y = 0; y < p.height; y++) for (int x = 1; x < p.width; x++)
            step = Math.max(step, Math.abs(p.at(1, x, y) - p.at(1, x - 1, y)));
        return step;
    }

    private static float min(PearlFilter.Picture p) { float v = 1f; for (float f : p.planes[1]) v = Math.min(v, f); return v; }

    private static float max(PearlFilter.Picture p) { float v = 0f; for (float f : p.planes[1]) v = Math.max(v, f); return v; }

    /** Standard deviation of the green plane, a margin of {@code border} pixels left out. */
    private static float deviation(PearlFilter.Picture p, int border) {
        double sum = 0, squares = 0;
        int n = 0;
        for (int y = border; y < p.height - border; y++) for (int x = border; x < p.width - border; x++) {
            double v = p.at(1, x, y);
            sum += v;
            squares += v * v;
            n++;
        }
        double mean = sum / n;
        return (float) Math.sqrt(squares / n - mean * mean);
    }

    /** The limited sharpen without the noise gate, for comparison. */
    private static PearlFilter.Picture ungatedSharpen(PearlFilter.Picture in) {
        PearlFilter.Picture out = new PearlFilter.Picture(in.width, in.height);
        float[] rgb = new float[3];
        for (int y = 0; y < in.height; y++) for (int x = 0; x < in.width; x++) {
            PearlFilter.limitedSharpen(in, x, y, rgb);
            for (int c = 0; c < 3; c++) out.set(c, x, y, rgb[c]);
        }
        return out;
    }

    // ---------------------------------------------------------------- deblocking

    @Test
    public void theBlockGridOfASmoothGradientIsRemoved() {
        // Flat 8x8 blocks stepping 0.02 to the right and 0.015 down, as a starved encoder leaves a gradient
        PearlFilter.Picture blocky = grey(40, 40, (x, y) -> 0.3f + 0.02f * (x / 8) + 0.015f * (y / 8));
        // Each border's step is spread over its two pixels: 3/8, 2/8 and 3/8 of it
        assertEquals(0.02f * 3f / 8f, largestStep(PearlFilter.deblock(blocky)), 1e-6f);
        // Through the whole of Pearl (1.5x, both ends of the Sharpness setting) the steps stay below 40 % of the
        // block step, where upscaling and sharpening the blocky picture without the deblocking makes them sharper still
        for (float sharpness : new float[]{0f, 1f}) {
            float with = largestStepAcross(PearlFilter.run(blocky, 60, 60, sharpness));
            float without = largestStepAcross(PearlFilter.sharpen(PearlFilter.upscale(blocky, 60, 60), sharpness));
            assertTrue("with " + with, with < 0.02f * 0.4f);
            assertTrue("without " + without, without > 0.02f * 1.5f);
        }
    }

    @Test
    public void realEdgesTextureAndStepsOffTheGridAreLeftAlone() {
        // A real edge on the grid
        PearlFilter.Picture edge = grey(24, 16, (x, y) -> x < 8 ? 0.2f : 0.5f);
        assertArrayEquals(edge.planes[1], PearlFilter.deblock(edge).planes[1], 0f);
        // A small step on the grid with texture on one side
        PearlFilter.Picture textured = grey(24, 16, (x, y) -> x < 8 ? 0.3f + ((x & 1) == 0 ? 0.02f : 0f) : 0.32f);
        assertArrayEquals(textured.planes[1], PearlFilter.deblock(textured).planes[1], 0f);
        // A small step between two grid lines
        PearlFilter.Picture offGrid = grey(24, 16, (x, y) -> x < 5 ? 0.3f : 0.32f);
        assertArrayEquals(offGrid.planes[1], PearlFilter.deblock(offGrid).planes[1], 0f);
    }

    @Test
    public void theLargestBlockStepIsSpreadWithoutCrossingOver() {
        // Just below the edge threshold (0.059): each border pixel moves 3/8 of the step towards the other block, so the
        // two sides keep their order and the bright block's edge pixel stays the brighter one
        PearlFilter.Picture step = grey(16, 8, (x, y) -> x < 8 ? 0.4f : 0.459f);
        PearlFilter.Picture out = PearlFilter.deblock(step);
        assertEquals(0.4f + 0.059f * 3f / 8f, out.at(1, 7, 3), 1e-6f);
        assertEquals(0.459f - 0.059f * 3f / 8f, out.at(1, 8, 3), 1e-6f);
        // One more code value over the threshold and the step counts as a real edge
        PearlFilter.Picture edge = grey(16, 8, (x, y) -> x < 8 ? 0.4f : 0.4f + PearlFilter.BLOCK_STEP + 1f / 255f);
        assertArrayEquals(edge.planes[1], PearlFilter.deblock(edge).planes[1], 0f);
    }

    // ---------------------------------------------------------------- upscale

    @Test
    public void flatAreasStayFlatAtAnyScale() {
        PearlFilter.Picture flat = grey(12, 10, (x, y) -> 0.37f);
        for (int[] size : new int[][]{{24, 20}, {18, 15}, {12, 10}, {31, 17}}) {
            PearlFilter.Picture out = PearlFilter.run(flat, size[0], size[1], 1f);
            assertEquals(0.37f, min(out), 1e-6f);
            assertEquals(0.37f, max(out), 1e-6f);
        }
    }

    // ---------------------------------------------------------------- sharpening

    @Test
    public void flatAreaNoiseIsNotAmplified() {
        // Compression noise of up to two code values on flat grey, upscaled 2x
        Random random = new Random(116);
        PearlFilter.Picture noisy = grey(48, 48, (x, y) -> 0.5f + (random.nextFloat() * 2f - 1f) * 2f / 255f);
        PearlFilter.Picture upscaled = PearlFilter.upscale(PearlFilter.deblock(noisy), 96, 96);
        float before = deviation(upscaled, 2);
        // Without the gate the limited sharpen raises the noise by half
        assertTrue(deviation(ungatedSharpen(upscaled), 2) > before * 1.4f);
        // With it the noise stays where it was, also at the top of the Sharpness setting
        assertTrue(deviation(PearlFilter.sharpen(upscaled, 0f), 2) < before * 1.02f);
        assertTrue(deviation(PearlFilter.sharpen(upscaled, 1f), 2) < before * 1.03f);
    }

    @Test
    public void edgesAreSharpenedMoreTowardsTheTopOfTheSetting() {
        // A soft edge 0.2 -> 0.8 over five pixels, upscaled 2x: the steepest step grows with the sharpening
        PearlFilter.Picture soft = grey(24, 16, (x, y) -> x < 10 ? 0.2f : x >= 14 ? 0.8f : 0.2f + 0.6f * (x - 9) / 5f);
        float upscaled = largestStepAcross(PearlFilter.upscale(PearlFilter.deblock(soft), 48, 32));
        float c2 = largestStepAcross(PearlFilter.run(soft, 48, 32, 0f));
        float c5 = largestStepAcross(PearlFilter.run(soft, 48, 32, 1f));
        assertTrue(c2 > upscaled * 1.3f);
        assertTrue(c5 > c2 * 1.3f);
    }

    @Test
    public void anImpulseGainsContrastWithAShallowRing() {
        // A 20 % dot on mid grey, upscaled 2x
        PearlFilter.Picture dot = grey(16, 16, (x, y) -> x == 8 && y == 8 ? 0.7f : 0.5f);
        PearlFilter.Picture upscaled = PearlFilter.upscale(PearlFilter.deblock(dot), 32, 32);
        PearlFilter.Picture c2 = PearlFilter.run(dot, 32, 32, 0f), c5 = PearlFilter.run(dot, 32, 32, 1f);
        assertTrue(max(c2) > max(upscaled) + 0.05f);
        assertTrue(max(c5) > max(c2) + 0.03f);
        // The dark ring around it stays a fraction of the dot: a fifth at the default, two fifths at the top
        assertTrue(min(c2) > 0.5f - 0.2f * 0.2f);
        assertTrue(min(c5) > 0.5f - 0.2f * 0.4f);
    }

    @Test
    public void theLimiterKeepsTheHaloOfAHardEdgeSmall() {
        // A hard edge 0.2 | 0.8 upscaled 2x: at most 6 % of the step beyond each side at the default, 10 % at the top
        PearlFilter.Picture edge = grey(24, 16, (x, y) -> x < 12 ? 0.2f : 0.8f);
        PearlFilter.Picture c2 = PearlFilter.run(edge, 48, 32, 0f), c5 = PearlFilter.run(edge, 48, 32, 1f);
        assertTrue(min(c2) > 0.2f - 0.6f * 0.06f && max(c2) < 0.8f + 0.6f * 0.06f);
        assertTrue(min(c5) > 0.2f - 0.6f * 0.10f && max(c5) < 0.8f + 0.6f * 0.10f);
    }

    @Test
    public void anEdgeBetweenBlackAndWhiteGetsNoRingAtAll() {
        // No room below black or above white: the limiter and the extra sharpening leave the upscale as it is
        PearlFilter.Picture edge = grey(24, 16, (x, y) -> x < 12 ? 0f : 1f);
        PearlFilter.Picture upscaled = PearlFilter.upscale(PearlFilter.deblock(edge), 48, 32);
        for (float sharpness : new float[]{0f, 0.5f, 1f})
            assertArrayEquals(upscaled.planes[1], PearlFilter.run(edge, 48, 32, sharpness).planes[1], 0f);
    }

    @Test
    public void documentedValuesOfTheLimitedSharpen() {
        // Centre 0.48 in a cross of 0.45 (up, left) and 0.55 (right, down): room for a lobe of -0.2045 on both sides,
        // capped at -0.1875 and 0.2 stops weaker (-0.16323): (2.0 * -0.16323 + 0.48) / (1 - 4 * 0.16323) = 0.44238
        PearlFilter.Picture cross = grey(3, 3, (x, y) -> x == 1 && y == 1 ? 0.48f : x + y < 2 ? 0.45f : x + y > 2 ? 0.55f : 0.5f);
        float[] rgb = new float[3];
        PearlFilter.limitedSharpen(cross, 1, 1, rgb);
        assertEquals(0.44238f, rgb[1], 1e-5f);
        // Next to black there is no room downwards: no change
        PearlFilter.Picture dark = grey(3, 3, (x, y) -> x == 1 && y == 1 ? 0.1f : x == 0 ? 0f : 0.3f);
        PearlFilter.limitedSharpen(dark, 1, 1, rgb);
        assertEquals(0.1f, rgb[1], 1e-6f);
    }

    @Test
    public void theGateOpensBetweenOneAndSixCodeValues() {
        assertEquals(0f, PearlFilter.gate(0f), 0f);
        assertEquals(0f, PearlFilter.gate(1f / 255f), 0f);
        assertEquals(0.5f, PearlFilter.gate(3.5f / 255f), 1e-6f);
        assertEquals(1f, PearlFilter.gate(6f / 255f), 0f);
        assertEquals(1f, PearlFilter.gate(0.5f), 0f);
    }

    @Test
    public void sharpnessMapsLinearlyFromTheGatedDefaultToTheGatedIpadLook() {
        assertEquals(0f, PearlFilter.extraStrength(0f), 0f);
        assertEquals(0.25f, PearlFilter.extraStrength(0.5f), 0f);
        assertEquals(0.5f, PearlFilter.extraStrength(1f), 0f);
        assertEquals(0f, PearlFilter.extraStrength(-1f), 0f);
        assertEquals(0.5f, PearlFilter.extraStrength(3f), 0f);
    }

    // ---------------------------------------------------------------- the shaders

    private static final Pattern SCALAR = Pattern.compile("const\\s+(?:float|int)\\s+(\\w+)\\s*=\\s*([-0-9.eE]+)\\s*;");

    private static String shader(String asset) throws IOException {
        return new String(Files.readAllBytes(new File("src/main/assets", asset).toPath()), StandardCharsets.UTF_8);
    }

    private static Map<String, Float> constants(String source) {
        Map<String, Float> found = new HashMap<>();
        Matcher m = SCALAR.matcher(source);
        while (m.find()) found.put(m.group(1), Float.parseFloat(m.group(2)));
        return found;
    }

    private static void assertConstants(String asset, Map<String, Float> expected) throws IOException {
        Map<String, Float> found = constants(shader(asset));
        assertEquals(asset, expected.keySet(), found.keySet());
        for (Map.Entry<String, Float> e : expected.entrySet())
            assertEquals(asset + " " + e.getKey(), e.getValue(), found.get(e.getKey()), Math.ulp(e.getValue()));
    }

    private static void assertLuma(String asset) throws IOException {
        Matcher m = Pattern.compile("const vec3 LUMA = vec3\\(([0-9.]+), ([0-9.]+), ([0-9.]+)\\);").matcher(shader(asset));
        assertTrue(asset, m.find());
        for (int c = 0; c < 3; c++) assertEquals(asset, PearlFilter.LUMA[c], Float.parseFloat(m.group(c + 1)), 0f);
    }

    @Test
    public void theShadersCarryTheReferencesConstants() throws IOException {
        Map<String, Float> deblock = new HashMap<>();
        deblock.put("BLOCK", (float) PearlFilter.BLOCK);
        deblock.put("BLOCK_STEP", PearlFilter.BLOCK_STEP);
        deblock.put("BLOCK_FLAT", PearlFilter.BLOCK_FLAT);
        deblock.put("BLOCK_SHIFT", PearlFilter.BLOCK_SHIFT);
        assertConstants(Pearl.DEBLOCK, deblock);
        assertLuma(Pearl.DEBLOCK);

        Map<String, Float> upscale = new HashMap<>();
        upscale.put("LOBE_FLAT", PearlFilter.LOBE_FLAT);
        upscale.put("LOBE_EDGE", PearlFilter.LOBE_EDGE);
        upscale.put("WINDOW", PearlFilter.WINDOW);
        upscale.put("DIRECTION_FLOOR", PearlFilter.DIRECTION_FLOOR);
        upscale.put("RATIO_FLOOR", PearlFilter.RATIO_FLOOR);
        assertConstants(Pearl.UPSCALE, upscale);
        Matcher taps = Pattern.compile("TAPS\\[12\\] = ivec2\\[12\\]\\(([^;]*)\\);").matcher(shader(Pearl.UPSCALE));
        assertTrue(taps.find());
        Matcher tap = Pattern.compile("ivec2\\((-?\\d+), (-?\\d+)\\)").matcher(taps.group(1));
        for (int[] expected : PearlFilter.TAPS) {
            assertTrue(tap.find());
            assertArrayEquals(expected, new int[]{Integer.parseInt(tap.group(1)), Integer.parseInt(tap.group(2))});
        }

        Map<String, Float> sharpen = new HashMap<>();
        sharpen.put("GATE_LOW", PearlFilter.GATE_LOW);
        sharpen.put("GATE_HIGH", PearlFilter.GATE_HIGH);
        sharpen.put("SHARPEN_STOPS", PearlFilter.SHARPEN_STOPS);
        sharpen.put("SHARPEN_LIMIT", PearlFilter.SHARPEN_LIMIT);
        sharpen.put("RATIO_FLOOR", PearlFilter.RATIO_FLOOR);
        sharpen.put("MAX_PEAK", SharpenOnly.MAX_PEAK);
        sharpen.put("MIN_MAX", SharpenOnly.MIN_MAX);
        assertConstants(Pearl.SHARPEN, sharpen);
        assertLuma(Pearl.SHARPEN);
    }
}
