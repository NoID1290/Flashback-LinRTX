package com.moulberry.flashback.exporting;

import com.mojang.blaze3d.systems.GpuSurface;
import com.moulberry.flashback.combo_options.ExportProjection;
import com.moulberry.flashback.combo_options.VideoCodec;
import com.moulberry.flashback.combo_options.VideoContainer;
import com.moulberry.flashback.configuration.FlashbackConfigV1;
import com.moulberry.flashback.configuration.ForceDefaultExportSettings;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ExportJobConvergenceTest {

    @Test
    void resolveEffectiveConvergenceSubFramesTakesHighestNonNegativeValue() {
        assertEquals(0, ExportJob.resolveEffectiveConvergenceSubFrames(0, 0, 0));
        assertEquals(0, ExportJob.resolveEffectiveConvergenceSubFrames(-5, -2, -1));
        assertEquals(8, ExportJob.resolveEffectiveConvergenceSubFrames(8, 0, 0));
        assertEquals(12, ExportJob.resolveEffectiveConvergenceSubFrames(8, 12, 4));
        assertEquals(16, ExportJob.resolveEffectiveConvergenceSubFrames(8, 4, 16));
    }

    @Test
    void computeInitialWarmupFramesTargetsSixtyTotalSamples() {
        assertEquals(60, ExportJob.computeInitialWarmupFrames(0));
        assertEquals(52, ExportJob.computeInitialWarmupFrames(8));
        assertEquals(44, ExportJob.computeInitialWarmupFrames(16));
        assertEquals(0, ExportJob.computeInitialWarmupFrames(60));
        assertEquals(0, ExportJob.computeInitialWarmupFrames(64));
        assertEquals(60, ExportJob.computeInitialWarmupFrames(-4));
    }

    @Test
    void computeSubFrameDeltaSecondsPreservesTotalExportedFrameTime() {
        float dt24x9 = ExportJob.computeSubFrameDeltaSeconds(24.0, 9);
        assertTrue(dt24x9 > 0.0f);
        assertEquals(1.0f / 24.0f, dt24x9 * 9, 1e-6f);

        float dt60x1 = ExportJob.computeSubFrameDeltaSeconds(60.0, 1);
        assertEquals(1.0f / 60.0f, dt60x1, 1e-6f);

        float dt240x65 = ExportJob.computeSubFrameDeltaSeconds(240.0, 65);
        assertTrue(dt240x65 > 0.0f);
        assertEquals(1.0f / 240.0f, dt240x65 * 65, 1e-6f);

        // Guard invalid inputs against NaN/Inf
        assertTrue(Float.isFinite(ExportJob.computeSubFrameDeltaSeconds(0.0, 0)));
        assertTrue(ExportJob.computeSubFrameDeltaSeconds(0.0, 0) > 0.0f);
    }

    @Test
    void computeSubFrameDeltaTicksZeroesStationaryConvergenceAndWarmupPasses() {
        float frameDelta = 20.0f / 24.0f;

        // Frame 0 with warmup: only warmup index 0 carries delta; subsequent warmup & frame-0 sub-frames are stationary
        assertEquals(frameDelta, ExportJob.computeSubFrameDeltaTicks(frameDelta, 0, true, 0, false));
        assertEquals(0.0f, ExportJob.computeSubFrameDeltaTicks(frameDelta, 0, true, 1, false));
        assertEquals(0.0f, ExportJob.computeSubFrameDeltaTicks(frameDelta, 0, false, 0, true));
        assertEquals(0.0f, ExportJob.computeSubFrameDeltaTicks(frameDelta, 1, false, 0, true));

        // Frames 1..N (no prior warmup): sub-frame 0 gets real delta for K-1 -> K motion vectors; 1..M get exact 0
        assertEquals(frameDelta, ExportJob.computeSubFrameDeltaTicks(frameDelta, 0, false, 0, false));
        assertEquals(0.0f, ExportJob.computeSubFrameDeltaTicks(frameDelta, 1, false, 0, false));
        assertEquals(0.0f, ExportJob.computeSubFrameDeltaTicks(frameDelta, 8, false, 0, false));
    }

    @Test
    void shouldReconfigureSurfaceSkipsRedundantConfigureWhenUnchanged() {
        GpuSurface.Configuration config = new GpuSurface.Configuration(1920, 1080, GpuSurface.PresentMode.IMMEDIATE);

        // Unchanged dimensions and healthy surface -> MUST NOT reconfigure (preserves DLSS-RR / SVGF history)
        assertFalse(ExportJob.shouldReconfigureSurface(Optional.of(config), false, 1920, 1080));

        // Minimized / zero dimensions -> skip
        assertFalse(ExportJob.shouldReconfigureSurface(Optional.of(config), false, 0, 1080));
        assertFalse(ExportJob.shouldReconfigureSurface(Optional.of(config), false, 1920, 0));

        // Unconfigured, suboptimal, or actual resize -> reconfigure
        assertTrue(ExportJob.shouldReconfigureSurface(Optional.empty(), false, 1920, 1080));
        assertTrue(ExportJob.shouldReconfigureSurface(null, false, 1920, 1080));
        assertTrue(ExportJob.shouldReconfigureSurface(Optional.of(config), true, 1920, 1080));
        assertTrue(ExportJob.shouldReconfigureSurface(Optional.of(config), false, 2560, 1440));
        assertTrue(ExportJob.shouldReconfigureSurface(Optional.of(config), false, 1920, 1082));
    }

    @Test
    void exportSettingsSupportsConvergenceAndLegacyConstructor() {
        ExportSettings legacy = new ExportSettings(
            "test", null,
            Vec3.ZERO, 0.0f, 0.0f,
            1920, 1080, 0, 100,
            ExportProjection.PERSPECTIVE, 1.0f,
            24.0, false, false,
            VideoContainer.MP4, VideoCodec.H264, "libx264", 20_000_000, false, false, true,
            false, null,
            Path.of("out.mp4"), null
        );
        assertEquals(0, legacy.convergenceSubFrames());
        assertFalse(legacy.accumulateSubFrames());

        ExportSettings converged = new ExportSettings(
            "pt", null,
            Vec3.ZERO, 0.0f, 0.0f,
            1920, 1080, 0, 100,
            ExportProjection.PERSPECTIVE, 1.0f,
            24.0, false, false,
            12, true,
            VideoContainer.MP4, VideoCodec.H264, "libx264", 20_000_000, false, false, true,
            false, null,
            Path.of("out.mp4"), null
        );
        assertEquals(12, converged.convergenceSubFrames());
        assertTrue(converged.accumulateSubFrames());

        ExportSettings clamped = new ExportSettings(
            "clamped", null,
            Vec3.ZERO, 0.0f, 0.0f,
            1920, 1080, 0, 100,
            ExportProjection.PERSPECTIVE, 1.0f,
            24.0, false, false,
            -7, false,
            VideoContainer.MP4, VideoCodec.H264, "libx264", 20_000_000, false, false, true,
            false, null,
            Path.of("out.mp4"), null
        );
        assertEquals(0, clamped.convergenceSubFrames());
    }

    @Test
    void forceDefaultExportSettingsAppliesConvergenceFields() {
        FlashbackConfigV1.SubcategoryInternalExport internal = new FlashbackConfigV1.SubcategoryInternalExport();
        ForceDefaultExportSettings forced = new ForceDefaultExportSettings();
        forced.convergenceSubFrames = 8;
        forced.accumulateSubFrames = true;

        forced.apply(internal);
        assertArrayEquals(new int[]{8}, internal.convergenceSubFrames);
        assertTrue(internal.accumulateSubFrames);

        forced.convergenceSubFrames = -3;
        forced.apply(internal);
        assertArrayEquals(new int[]{0}, internal.convergenceSubFrames);
    }

    @Test
    void exportJobPreservesLinRtxCompatContractAndPublicApi() throws Exception {
        // LinRTX-MC FlashbackCompat & FlashbackExportMixin reflection/mixin contract
        Field extraDummyField = ExportJob.class.getDeclaredField("extraDummyFrames");
        assertEquals(int.class, extraDummyField.getType());

        Method doExportMethod = ExportJob.class.getDeclaredMethod("doExport", VideoWriter.class, SaveableFramebufferQueue.class);
        assertEquals(void.class, doExportMethod.getReturnType());

        // New clean public compatibility getters
        ExportSettings settings = new ExportSettings(
            "api", null,
            Vec3.ZERO, 0.0f, 0.0f,
            1920, 1080, 0, 100,
            ExportProjection.PERSPECTIVE, 1.0f,
            24.0, false, false,
            8, false,
            VideoContainer.MP4, VideoCodec.H264, "libx264", 20_000_000, false, false, true,
            false, null,
            Path.of("out.mp4"), null
        );
        ExportJob job = new ExportJob(settings);
        assertFalse(job.isRunning());
        assertFalse(job.isWarmupFrame());
        assertFalse(job.isFirstSubFrame());
        assertFalse(job.isConvergenceSubFrame());
        assertFalse(job.isFinalExportedSubFrame());
        assertEquals(0, job.getCurrentSubFrameIndex());
        assertEquals(1, job.getTotalSubFrames());
        assertEquals(0, job.getConvergenceSubFrames());
        assertEquals(0, job.getExportFrameIndex());
        assertEquals(0, job.getTotalExportFrames());
        assertEquals(1.0f / 24.0f, job.getSubFrameDeltaSeconds(), 1e-6f);
    }

}
