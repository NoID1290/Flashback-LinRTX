package com.moulberry.flashback.exporting;

import org.lwjgl.system.MemoryUtil;

import java.util.Arrays;

/**
 * Progressive linear-light accumulator for averaging multiple rendered sub-frames
 * of the same exported frame (e.g. raw Monte Carlo path-traced shaders without
 * temporal denoisers).
 *
 * <p>For {@link ImageFrame.Format#RGBA_U8}, RGB channels are decoded from sRGB to
 * linear light using the exact IEC 61966-2-1 transfer function, summed in 32-bit
 * floating point, averaged by {@code 1 / sampleCount}, and re-encoded to sRGB.
 * Alpha is averaged linearly.
 */
public final class SubFrameAccumulator {

    private static final float[] SRGB_TO_LINEAR_LUT = new float[256];

    static {
        for (int i = 0; i < 256; i++) {
            SRGB_TO_LINEAR_LUT[i] = srgbToLinear(i / 255.0f);
        }
    }

    private int width = 0;
    private int height = 0;
    private ImageFrame.Format format = null;
    private float[] accum = null;
    private int sampleCount = 0;

    public static float srgbToLinear(float c) {
        if (c <= 0.0f) {
            return 0.0f;
        }
        if (c >= 1.0f) {
            return 1.0f;
        }
        if (c <= 0.04045f) {
            return c / 12.92f;
        }
        return (float) Math.pow((c + 0.055) / 1.055, 2.4);
    }

    public static float linearToSrgb(float c) {
        if (c <= 0.0f || Float.isNaN(c)) {
            return 0.0f;
        }
        if (c >= 1.0f) {
            return 1.0f;
        }
        if (c <= 0.0031308f) {
            return c * 12.92f;
        }
        return (float) (1.055 * Math.pow(c, 1.0 / 2.4) - 0.055);
    }

    public static int linearToSrgbU8(float c) {
        return Math.max(0, Math.min(255, Math.round(linearToSrgb(c) * 255.0f)));
    }

    public void reset() {
        this.sampleCount = 0;
        if (this.accum != null) {
            Arrays.fill(this.accum, 0.0f);
        }
    }

    public int getSampleCount() {
        return this.sampleCount;
    }

    public void accumulate(ImageFrame frame) {
        if (frame == null) {
            throw new IllegalArgumentException("frame must not be null");
        }
        int channels = frame.format.channels();
        int totalFloats = Math.multiplyExact(Math.multiplyExact(frame.width, frame.height), channels);

        if (this.sampleCount == 0 || this.width != frame.width || this.height != frame.height || this.format != frame.format) {
            this.width = frame.width;
            this.height = frame.height;
            this.format = frame.format;
            if (this.accum == null || this.accum.length != totalFloats) {
                this.accum = new float[totalFloats];
            } else {
                Arrays.fill(this.accum, 0.0f);
            }
            this.sampleCount = 0;
        }

        int pixelCount = frame.width * frame.height;
        long ptr = frame.pixels;
        float[] buf = this.accum;

        if (frame.format == ImageFrame.Format.RGBA_U8) {
            for (int i = 0; i < pixelCount; i++) {
                long offset = (long) i * 4L;
                int r = MemoryUtil.memGetByte(ptr + offset) & 0xFF;
                int g = MemoryUtil.memGetByte(ptr + offset + 1) & 0xFF;
                int b = MemoryUtil.memGetByte(ptr + offset + 2) & 0xFF;
                int a = MemoryUtil.memGetByte(ptr + offset + 3) & 0xFF;

                int base = i * 4;
                buf[base] += SRGB_TO_LINEAR_LUT[r];
                buf[base + 1] += SRGB_TO_LINEAR_LUT[g];
                buf[base + 2] += SRGB_TO_LINEAR_LUT[b];
                buf[base + 3] += a * (1.0f / 255.0f);
            }
        } else if (frame.format == ImageFrame.Format.GRAY_F32) {
            for (int i = 0; i < pixelCount; i++) {
                buf[i] += MemoryUtil.memGetFloat(ptr + (long) i * 4L);
            }
        } else {
            throw new UnsupportedOperationException("Unsupported ImageFrame format for accumulation: " + frame.format);
        }

        this.sampleCount += 1;
    }

    public ImageFrame resolveToImageFrame() {
        if (this.sampleCount <= 0 || this.format == null || this.accum == null) {
            throw new IllegalStateException("Cannot resolve SubFrameAccumulator with no accumulated samples");
        }

        ImageFrame result = new ImageFrame(this.width, this.height, this.format, false);
        int pixelCount = this.width * this.height;
        float invSamples = 1.0f / this.sampleCount;
        long dst = result.pixels;
        float[] buf = this.accum;

        if (this.format == ImageFrame.Format.RGBA_U8) {
            for (int i = 0; i < pixelCount; i++) {
                int base = i * 4;
                int r = linearToSrgbU8(buf[base] * invSamples);
                int g = linearToSrgbU8(buf[base + 1] * invSamples);
                int b = linearToSrgbU8(buf[base + 2] * invSamples);
                int a = Math.max(0, Math.min(255, Math.round(buf[base + 3] * invSamples * 255.0f)));

                long offset = (long) i * 4L;
                MemoryUtil.memPutByte(dst + offset, (byte) r);
                MemoryUtil.memPutByte(dst + offset + 1, (byte) g);
                MemoryUtil.memPutByte(dst + offset + 2, (byte) b);
                MemoryUtil.memPutByte(dst + offset + 3, (byte) a);
            }
        } else if (this.format == ImageFrame.Format.GRAY_F32) {
            for (int i = 0; i < pixelCount; i++) {
                MemoryUtil.memPutFloat(dst + (long) i * 4L, buf[i] * invSamples);
            }
        } else {
            result.close();
            throw new UnsupportedOperationException("Unsupported ImageFrame format for accumulation: " + this.format);
        }

        return result;
    }
}
