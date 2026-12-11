package com.limelight.binding.video;

import android.content.Context;
import android.opengl.GLES31;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * DELOS Pearl, the upscaler (#116; owner 2026-12-11: our own edge-adaptive upscaler, which replaced the FSRCNNX network).
 * Three GLES passes, each the GLSL twin of a step of {@link PearlFilter}, the CPU reference that explains them:
 * <ol>
 *     <li>{@link #DEBLOCK} at the stream's size: smooths the decoder's 8 px block borders on flat content;</li>
 *     <li>{@link #UPSCALE} to the target size: the edge-adaptive 12-tap upscale;</li>
 *     <li>{@link #SHARPEN} into the caller's framebuffer: the limited sharpen behind the noise gate, plus the Sharpness
 *     setting's gated extra sharpening.</li>
 * </ol>
 * Values stay in the stream's encoding (SDR gamma or HDR PQ/HLG code values); the two intermediate pictures are RGBA8 for
 * SDR, as the study's measurements used, and RGBA16F for ten-bit video, like the stream copy.
 */
final class Pearl {
    static final String DEBLOCK = "delos/pearl_deblock.frag";
    static final String UPSCALE = "delos/pearl_upscale.frag";
    static final String SHARPEN = "delos/pearl_sharpen.frag";

    private static final String VERTEX = "#version 310 es\n" +
            "void main(){ vec2 p=vec2(float(gl_VertexID&1),float(gl_VertexID>>1)); gl_Position=vec4(p*2.0-1.0,0,1); }";

    private final boolean tenBit;
    private final int deblockProgram, deblockSource, deblockTopRowLast;
    private final int upscaleProgram, upscaleSource, upscaleScale;
    private final int sharpenProgram, sharpenSource, sharpenExtra;
    private final int framebuffer;
    private int deblocked, upscaled;
    private int streamWidth, streamHeight, targetWidth, targetHeight;

    /** {@code tenBit}: the stream copy is ten-bit video (RGBA16F), so the intermediates keep that precision. */
    Pearl(Context app, boolean tenBit) throws IOException {
        this.tenBit = tenBit;
        int deblock = 0, upscale = 0, sharpen;
        try {
            deblock = DelosOutput.program(VERTEX, asset(app, DEBLOCK));
            upscale = DelosOutput.program(VERTEX, asset(app, UPSCALE));
            sharpen = DelosOutput.program(VERTEX, asset(app, SHARPEN));
        } catch (IOException | RuntimeException e) {
            if (deblock != 0) GLES31.glDeleteProgram(deblock);
            if (upscale != 0) GLES31.glDeleteProgram(upscale);
            throw e;
        }
        deblockProgram = deblock;
        upscaleProgram = upscale;
        sharpenProgram = sharpen;
        deblockSource = GLES31.glGetUniformLocation(deblockProgram, "source");
        deblockTopRowLast = GLES31.glGetUniformLocation(deblockProgram, "topRowLast");
        upscaleSource = GLES31.glGetUniformLocation(upscaleProgram, "source");
        upscaleScale = GLES31.glGetUniformLocation(upscaleProgram, "scale");
        sharpenSource = GLES31.glGetUniformLocation(sharpenProgram, "source");
        sharpenExtra = GLES31.glGetUniformLocation(sharpenProgram, "extra");
        int[] id = new int[1];
        GLES31.glGenFramebuffers(1, id, 0);
        framebuffer = id[0];
    }

    private static String asset(Context app, String name) throws IOException {
        try (InputStream input = app.getAssets().open(name); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            for (int n; (n = input.read(buffer)) > 0; ) bytes.write(buffer, 0, n);
            return bytes.toString(StandardCharsets.UTF_8.name());
        }
    }

    /** (Re)allocates {@code texture} (0: a new one) at the given size in the intermediates' format. */
    private int intermediate(int texture, int w, int h) {
        if (texture == 0) {
            int[] id = new int[1];
            GLES31.glGenTextures(1, id, 0);
            texture = id[0];
        }
        GLES31.glBindTexture(GLES31.GL_TEXTURE_2D, texture);
        GLES31.glTexParameteri(GLES31.GL_TEXTURE_2D, GLES31.GL_TEXTURE_MIN_FILTER, GLES31.GL_NEAREST);
        GLES31.glTexParameteri(GLES31.GL_TEXTURE_2D, GLES31.GL_TEXTURE_MAG_FILTER, GLES31.GL_NEAREST);
        GLES31.glTexParameteri(GLES31.GL_TEXTURE_2D, GLES31.GL_TEXTURE_WRAP_S, GLES31.GL_CLAMP_TO_EDGE);
        GLES31.glTexParameteri(GLES31.GL_TEXTURE_2D, GLES31.GL_TEXTURE_WRAP_T, GLES31.GL_CLAMP_TO_EDGE);
        GLES31.glTexImage2D(GLES31.GL_TEXTURE_2D, 0, tenBit ? GLES31.GL_RGBA16F : GLES31.GL_RGBA8, w, h, 0,
                GLES31.GL_RGBA, tenBit ? GLES31.GL_HALF_FLOAT : GLES31.GL_UNSIGNED_BYTE, null);
        return texture;
    }

    private void drawInto(int texture, int w, int h) {
        GLES31.glBindFramebuffer(GLES31.GL_FRAMEBUFFER, framebuffer);
        GLES31.glFramebufferTexture2D(GLES31.GL_FRAMEBUFFER, GLES31.GL_COLOR_ATTACHMENT0, GLES31.GL_TEXTURE_2D, texture, 0);
        GLES31.glViewport(0, 0, w, h);
    }

    /**
     * Upscales the stream picture {@code source} ({@code w} x {@code h}) into the framebuffer {@code outputFramebuffer} of
     * {@code outW} x {@code outH}. {@code topRowLast}: the picture's top row is the texture's last row (where the decoder's
     * block grid starts). {@code sharpness}: the Sharpness setting, 0..1.
     */
    void render(int source, int w, int h, boolean topRowLast, int outputFramebuffer, int outW, int outH, float sharpness) {
        if (w != streamWidth || h != streamHeight) {
            deblocked = intermediate(deblocked, w, h);
            streamWidth = w;
            streamHeight = h;
        }
        if (outW != targetWidth || outH != targetHeight) {
            upscaled = intermediate(upscaled, outW, outH);
            targetWidth = outW;
            targetHeight = outH;
        }
        GLES31.glDisable(GLES31.GL_BLEND);
        GLES31.glActiveTexture(GLES31.GL_TEXTURE0);

        drawInto(deblocked, w, h);
        GLES31.glUseProgram(deblockProgram);
        GLES31.glBindTexture(GLES31.GL_TEXTURE_2D, source);
        GLES31.glUniform1i(deblockSource, 0);
        GLES31.glUniform1i(deblockTopRowLast, topRowLast ? 1 : 0);
        GLES31.glDrawArrays(GLES31.GL_TRIANGLE_STRIP, 0, 4);

        drawInto(upscaled, outW, outH);
        GLES31.glUseProgram(upscaleProgram);
        GLES31.glBindTexture(GLES31.GL_TEXTURE_2D, deblocked);
        GLES31.glUniform1i(upscaleSource, 0);
        GLES31.glUniform2f(upscaleScale, (float) w / outW, (float) h / outH);
        GLES31.glDrawArrays(GLES31.GL_TRIANGLE_STRIP, 0, 4);

        GLES31.glBindFramebuffer(GLES31.GL_FRAMEBUFFER, outputFramebuffer);
        GLES31.glViewport(0, 0, outW, outH);
        GLES31.glUseProgram(sharpenProgram);
        GLES31.glBindTexture(GLES31.GL_TEXTURE_2D, upscaled);
        GLES31.glUniform1i(sharpenSource, 0);
        GLES31.glUniform1f(sharpenExtra, PearlFilter.extraStrength(sharpness));
        GLES31.glDrawArrays(GLES31.GL_TRIANGLE_STRIP, 0, 4);
    }

    void release() {
        GLES31.glDeleteProgram(deblockProgram);
        GLES31.glDeleteProgram(upscaleProgram);
        GLES31.glDeleteProgram(sharpenProgram);
        if (deblocked != 0) GLES31.glDeleteTextures(1, new int[]{deblocked}, 0);
        if (upscaled != 0) GLES31.glDeleteTextures(1, new int[]{upscaled}, 0);
        GLES31.glDeleteFramebuffers(1, new int[]{framebuffer}, 0);
    }
}
