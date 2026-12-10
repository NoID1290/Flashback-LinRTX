package com.moulberry.flashback.exporting;

import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

import static org.junit.jupiter.api.Assertions.*;

class SubFrameAccumulatorTest {

    @Test
    void srgbLinearRoundTripExactForAllU8Values() {
        for (int v = 0; v <= 255; v++) {
            float linear = SubFrameAccumulator.srgbToLinear(v / 255.0f);
            int roundTrip = SubFrameAccumulator.linearToSrgbU8(linear);
            assertEquals(v, roundTrip, "Round-trip mismatch at sRGB value " + v);
        }
    }

    @Test
    void accumulatesRgbaU8InLinearLightSpace() {
        SubFrameAccumulator accumulator = new SubFrameAccumulator();

        try (ImageFrame black = new ImageFrame(2, 1, ImageFrame.Format.RGBA_U8, false);
             ImageFrame white = new ImageFrame(2, 1, ImageFrame.Format.RGBA_U8, false)) {
            // Pixel 0: (0, 0, 0, 255) and (255, 255, 255, 255) -> linear average 0.5 -> sRGB ~188
            // Pixel 1: (100, 150, 200, 100) and (100, 150, 200, 200) -> identical RGB, alpha average 150
            putRgba(black, 0, 0, 0, 0, 255);
            putRgba(black, 1, 100, 150, 200, 100);

            putRgba(white, 0, 255, 255, 255, 255);
            putRgba(white, 1, 100, 150, 200, 200);

            accumulator.accumulate(black);
            accumulator.accumulate(white);
            assertEquals(2, accumulator.getSampleCount());

            try (ImageFrame resolved = accumulator.resolveToImageFrame()) {
                int[] p0 = getRgba(resolved, 0);
                // 0.5 in linear light is ~0.73536 in sRGB -> 188 in u8
                assertEquals(188, p0[0]);
                assertEquals(188, p0[1]);
                assertEquals(188, p0[2]);
                assertEquals(255, p0[3]);

                int[] p1 = getRgba(resolved, 1);
                assertEquals(100, p1[0]);
                assertEquals(150, p1[1]);
                assertEquals(200, p1[2]);
                assertEquals(150, p1[3]);
            }
        }
    }

    @Test
    void accumulatesGrayF32AndSupportsReset() {
        SubFrameAccumulator accumulator = new SubFrameAccumulator();

        try (ImageFrame a = new ImageFrame(2, 1, ImageFrame.Format.GRAY_F32, false);
             ImageFrame b = new ImageFrame(2, 1, ImageFrame.Format.GRAY_F32, false)) {
            MemoryUtil.memPutFloat(a.pixels, 1.0f);
            MemoryUtil.memPutFloat(a.pixels + 4, 0.25f);
            MemoryUtil.memPutFloat(b.pixels, 3.0f);
            MemoryUtil.memPutFloat(b.pixels + 4, 0.75f);

            accumulator.accumulate(a);
            accumulator.accumulate(b);
            try (ImageFrame resolved = accumulator.resolveToImageFrame()) {
                assertEquals(2.0f, MemoryUtil.memGetFloat(resolved.pixels), 1e-6f);
                assertEquals(0.5f, MemoryUtil.memGetFloat(resolved.pixels + 4), 1e-6f);
            }

            accumulator.reset();
            assertEquals(0, accumulator.getSampleCount());
            accumulator.accumulate(a);
            try (ImageFrame resolved = accumulator.resolveToImageFrame()) {
                assertEquals(1.0f, MemoryUtil.memGetFloat(resolved.pixels), 1e-6f);
                assertEquals(0.25f, MemoryUtil.memGetFloat(resolved.pixels + 4), 1e-6f);
            }
        }
    }

    private static void putRgba(ImageFrame frame, int pixelIndex, int r, int g, int b, int a) {
        long offset = (long) pixelIndex * 4L;
        MemoryUtil.memPutByte(frame.pixels + offset, (byte) r);
        MemoryUtil.memPutByte(frame.pixels + offset + 1, (byte) g);
        MemoryUtil.memPutByte(frame.pixels + offset + 2, (byte) b);
        MemoryUtil.memPutByte(frame.pixels + offset + 3, (byte) a);
    }

    private static int[] getRgba(ImageFrame frame, int pixelIndex) {
        long offset = (long) pixelIndex * 4L;
        return new int[]{
            MemoryUtil.memGetByte(frame.pixels + offset) & 0xFF,
            MemoryUtil.memGetByte(frame.pixels + offset + 1) & 0xFF,
            MemoryUtil.memGetByte(frame.pixels + offset + 2) & 0xFF,
            MemoryUtil.memGetByte(frame.pixels + offset + 3) & 0xFF
        };
    }

}
