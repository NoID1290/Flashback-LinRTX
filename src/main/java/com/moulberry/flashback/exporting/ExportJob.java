package com.moulberry.flashback.exporting;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.GpuSurface;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.SurfaceException;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.moulberry.flashback.*;
import com.moulberry.flashback.combo_options.ExportProjection;
import com.moulberry.flashback.combo_options.VideoContainer;
import com.moulberry.flashback.compat.irlights.IrlLightsCompat;
import com.moulberry.flashback.editor.ui.ReplayUI;
import com.moulberry.flashback.editor.ui.windows.ExportDoneWindow;
import com.moulberry.flashback.exporting.taskbar.TaskbarManager;
import com.moulberry.flashback.ext.WindowExt;
import com.moulberry.flashback.keyframe.change.KeyframeChangeTickrate;
import com.moulberry.flashback.keyframe.handler.KeyframeHandler;
import com.moulberry.flashback.keyframe.handler.MinecraftKeyframeHandler;
import com.moulberry.flashback.keyframe.handler.TickrateKeyframeCapture;
import com.moulberry.flashback.sound.FlashbackAudioManager;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.playback.ReplayServer;
import com.moulberry.flashback.visuals.AccurateEntityPositionHandler;
import com.moulberry.flashback.visuals.FlashbackDrawBuffer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.openal.SOFTLoopback;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

public class ExportJob {

    public static final int INITIAL_WARMUP_TARGET_FRAMES = 60;
    private static final Vector4f EMPTY_CLEAR_COLOUR = new Vector4f(0);

    private final ExportSettings settings;

    private boolean running = false;
    private boolean shouldChangeFramebufferSize = false;
    private long lastRenderMillis;
    private long escapeCancelStartMillis = -1;
    private long renderStartTime;

    private final Random particleRandom;
    private long currentClientTickSeed = 0L;
    private long currentInitialEntityTickSeed = 0L;

    private boolean showingDebug = false;
    private boolean pressedDebugKey = false;
    private long serverTickTimeNanos = 0;
    private long clientTickTimeNanos = 0;
    private long renderTimeNanos = 0;
    private long encodeTimeNanos = 0;
    private boolean patreonLinkClicked = false;

    // Preserved field name/type for backward compatibility with external mod mixins/reflection (e.g. LinRTX-MC)
    private int extraDummyFrames = 0;

    private volatile boolean warmupFrame = false;
    private volatile int currentExportFrameIndex = 0;
    private volatile int totalExportFrames = 0;
    private volatile int currentSubFrameIndex = 0;
    private volatile int totalSubFrames = 1;

    public int progressCount = 0;
    public int progressOutOf = 0;

    private double currentTickDouble = 0.0;

    private double audioSamples = 0.0;

    private final AtomicBoolean finishedServerTick = new AtomicBoolean(false);

    private NativeImage firstFrame = null;
    private int writtenFrames = 0;

    public Runnable saveDepthAfterLevel = null;

    public ExportJob(ExportSettings settings) {
        this.settings = settings;
        this.particleRandom = this.settings.resetRng() ? new Random(2000) : null;
    }

    public boolean isRunning() {
        return this.running;
    }

    /**
     * Returns {@code true} while rendering initial frame-0 warmup passes before exported frame 0's
     * convergence sub-frame loop begins.
     */
    public boolean isWarmupFrame() {
        return this.running && this.warmupFrame;
    }

    /**
     * Returns {@code true} on sub-frame {@code 0} of an exported frame (the first render after
     * advancing world time/camera pose from frame {@code K-1} to {@code K}).
     */
    public boolean isFirstSubFrame() {
        return this.running && !this.warmupFrame && this.currentSubFrameIndex == 0;
    }

    /**
     * Returns {@code true} on stationary convergence re-render sub-frames ({@code subFrameIndex > 0})
     * of an exported frame where world time and camera pose are frozen.
     */
    public boolean isConvergenceSubFrame() {
        return this.running && !this.warmupFrame && this.currentSubFrameIndex > 0;
    }

    /**
     * Returns {@code true} on the final sub-frame ({@code getCurrentSubFrameIndex() == getTotalSubFrames() - 1})
     * of an exported frame that will be downloaded/encoded to the output video.
     */
    public boolean isFinalExportedSubFrame() {
        return this.running && !this.warmupFrame && this.currentSubFrameIndex >= this.totalSubFrames - 1;
    }

    /**
     * Returns the 0-based sub-frame index within the current exported frame:
     * {@code 0} for the initial sample and {@code 1..getTotalSubFrames()-1} for stationary convergence passes.
     */
    public int getCurrentSubFrameIndex() {
        return this.currentSubFrameIndex;
    }

    /**
     * Returns total rendered samples per exported frame ({@code 1 + getConvergenceSubFrames()}, always {@code >= 1}).
     */
    public int getTotalSubFrames() {
        return Math.max(1, this.totalSubFrames);
    }

    /**
     * Returns the effective number of extra stationary convergence sub-frames per exported frame ({@code >= 0}).
     */
    public int getConvergenceSubFrames() {
        return Math.max(0, this.totalSubFrames - 1);
    }

    /**
     * Returns the 0-based exported frame index currently being rendered.
     */
    public int getExportFrameIndex() {
        return this.currentExportFrameIndex;
    }

    /**
     * Returns the total number of exported frames scheduled for this export job.
     */
    public int getTotalExportFrames() {
        return this.totalExportFrames;
    }

    /**
     * Returns the deterministic per-sub-frame delta time in seconds ({@code 1 / (framerate * totalSubFrames)}),
     * strictly positive so shaders (e.g. auto-exposure, DoF autofocus) integrate exact exported frame time
     * without dividing by zero.
     */
    public float getSubFrameDeltaSeconds() {
        return computeSubFrameDeltaSeconds(this.settings.framerate(), this.totalSubFrames);
    }

    public static int resolveEffectiveConvergenceSubFrames(int settingsSubFrames, int configDummyFrames, int externalExtraDummyFrames) {
        return Math.max(0, Math.max(settingsSubFrames, Math.max(configDummyFrames, externalExtraDummyFrames)));
    }

    public static int computeInitialWarmupFrames(int convergenceSubFrames) {
        return Math.max(0, INITIAL_WARMUP_TARGET_FRAMES - Math.max(0, convergenceSubFrames));
    }

    public static float computeSubFrameDeltaSeconds(double framerate, int totalSubFrames) {
        double safeFps = Math.max(1.0, framerate);
        int safeSubFrames = Math.max(1, totalSubFrames);
        return (float) (1.0 / (safeFps * safeSubFrames));
    }

    public static float computeSubFrameDeltaTicks(float frameDeltaTicks, int subFrameIndex, boolean warmupFrame, int warmupIndex, boolean hadPriorWarmup) {
        if (warmupFrame) {
            return warmupIndex == 0 ? frameDeltaTicks : 0.0f;
        }
        if (subFrameIndex == 0 && !hadPriorWarmup) {
            return frameDeltaTicks;
        }
        return 0.0f;
    }

    /**
     * Returns {@code true} only when the window swapchain surface actually requires reconfiguration
     * (unconfigured, suboptimal, or framebuffer dimensions changed). Avoiding redundant
     * {@link GpuSurface#configure} calls prevents external pipelines (such as LinRTX-MC / DLSS-RR)
     * from resetting temporal denoising history between exported frames.
     */
    public static boolean shouldReconfigureSurface(
        @Nullable Optional<GpuSurface.Configuration> currentConfig,
        boolean suboptimal,
        int width,
        int height
    ) {
        if (width <= 0 || height <= 0) {
            return false;
        }
        if (suboptimal || currentConfig == null || currentConfig.isEmpty()) {
            return true;
        }
        GpuSurface.Configuration cfg = currentConfig.get();
        return cfg.width() != width || cfg.height() != height;
    }

    public void onFinishedServerTick() {
        this.finishedServerTick.set(true);
    }

    public boolean shouldChangeFramebufferSize() {
        return this.running && this.shouldChangeFramebufferSize;
    }

    public int getWidth() {
        int resolutionX = this.settings.resolutionX();

        ExportProjection projection = this.settings.projection();
        if (projection == ExportProjection.CUBE_MAP) {
            resolutionX = (resolutionX + 3)/4;
        }

        if (this.settings.ssaa()) {
            resolutionX *= 2;
        }

        return resolutionX;
    }

    public int getHeight() {
        int resolutionY = this.settings.resolutionY();

        ExportProjection projection = this.settings.projection();
        if (projection == ExportProjection.CUBE_MAP) {
            resolutionY = (resolutionY + 2)/3;
        }

        if (this.settings.ssaa()) {
            resolutionY *= 2;
        }

        return resolutionY;
    }

    public double getCurrentTickDouble() {
        return this.currentTickDouble;
    }

    public Random getParticleRandom() {
        return this.particleRandom;
    }

    public long getSeedForCurrentClientTick() {
        return this.currentClientTickSeed;
    }

    public long getInitialEntitySeedForCurrentClientTick() {
        this.currentInitialEntityTickSeed += 1;
        return this.currentInitialEntityTickSeed;
    }

    public ExportSettings getSettings() {
        return this.settings;
    }

    private record TempFileInfo(String name, Path file, Path folder) {}

    public void run() {
        ReplayServer replayServer = Flashback.getReplayServer();
        if (this.running || replayServer == null) {
            throw new IllegalStateException("run() called twice");
        }
        this.running = true;
        Minecraft.getInstance().mouseHandler.releaseMouse();
        Minecraft.getInstance().getSoundManager().stop();
        Minecraft.getInstance().getSoundManager().tick(true);

        TaskbarManager.launchTaskbarManager();

        UUID uuid = UUID.randomUUID();

        TempFileInfo tempFileInfo = null;
        if (!this.settings.container().isImageSequence() || this.settings.pngSequenceFormat() == null) {
            String tempFileName = "replay_export_temp/" + uuid + "." + this.settings.container().extension();
            Path exportTempFile = Path.of(tempFileName);
            Path exportTempFolder = exportTempFile.getParent();
            tempFileInfo = new TempFileInfo(tempFileName, exportTempFile, exportTempFolder);
        }
        boolean keepTempFile = false;

        int oldGuiScale = Minecraft.getInstance().options.guiScale().get();

        // Populate extraDummyFrames before invoking doExport(...) so external mixins (e.g. LinRTX-MC)
        // injecting before doExport can inspect or raise it cleanly.
        this.extraDummyFrames = resolveEffectiveConvergenceSubFrames(
            this.settings.convergenceSubFrames(),
            Flashback.getConfig().exporting.exportRenderDummyFrames,
            0
        );
        this.totalSubFrames = 1 + this.extraDummyFrames;

        try {
            if (tempFileInfo != null) {
                Files.createDirectories(tempFileInfo.folder);
            }

            int resolutionX = this.settings.resolutionX();
            int resolutionY = this.settings.resolutionY();

            if (this.settings.projection() == ExportProjection.CUBE_MAP || this.settings.projection() == ExportProjection.EQUIRECTANGULAR) {
                if (this.settings.projection() == ExportProjection.CUBE_MAP) {
                    resolutionX = (resolutionX + 3)/4;
                    resolutionY = (resolutionY + 2)/3;
                }

                var camera = Minecraft.getInstance().gameRenderer.mainCamera();
                camera.enablePanoramicMode();
            }

            try (VideoWriter encoder = createVideoWriter(this.settings, tempFileInfo);
                 SaveableFramebufferQueue downloader = new SaveableFramebufferQueue(resolutionX, resolutionY)) {
                doExport(encoder, downloader);
            }

            Path outputLocation = this.settings.output();
            boolean errorMovingToOutput = false;
            if (tempFileInfo != null) {
                try {
                    Files.move(tempFileInfo.file, this.settings.output(), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e) {
                    Flashback.LOGGER.error("Error while moving temp file to export output", e);
                    outputLocation = tempFileInfo.file;
                    errorMovingToOutput = true;
                    keepTempFile = true;
                }
            }

            try {
                long size = 0;
                double duration = this.writtenFrames / this.settings.framerate();

                if (this.settings.container() != VideoContainer.PNG_SEQUENCE && Files.exists(outputLocation) && Files.isRegularFile(outputLocation)) {
                    size = Files.size(outputLocation);
                }

                ExportDoneWindow.addFinishedExportEntry(new ExportDoneWindow.FinishedExportEntry(this.settings, outputLocation, errorMovingToOutput, this.firstFrame, duration, size));
                this.firstFrame = null;
            } catch (IOException ignored) {}
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            this.running = false;
            this.shouldChangeFramebufferSize = false;
            this.warmupFrame = false;
            this.currentSubFrameIndex = 0;
            this.totalSubFrames = 1;
            this.currentExportFrameIndex = 0;
            this.totalExportFrames = 0;

            if (this.settings.projection() == ExportProjection.CUBE_MAP || this.settings.projection() == ExportProjection.EQUIRECTANGULAR) {
                Minecraft.getInstance().gameRenderer.mainCamera().disablePanoramicMode();
            }

            // Reset display size
            Minecraft.getInstance().options.guiScale().set(oldGuiScale);
            ((WindowExt)(Object)Minecraft.getInstance().getWindow()).flashback$updateScaledFramebuffer(true);

            // Refreeze server & client
            replayServer.replayPaused = true;
            ClientLevel level = Minecraft.getInstance().level;
            if (level != null) {
                level.tickRateManager().setFrozen(true);
            }

            Minecraft.getInstance().getSoundManager().stop();
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME, 1.0f));
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL, 1.0f));

            if (this.firstFrame != null) {
                this.firstFrame.close();
                this.firstFrame = null;
            }

            if (tempFileInfo != null) {
                if (!keepTempFile) {
                    try {
                        Files.deleteIfExists(tempFileInfo.file);
                    } catch (IOException ignored) {}
                }

                try {
                    Files.deleteIfExists(tempFileInfo.folder);
                } catch (IOException ignored) {}
            }
        }
    }

    private static VideoWriter createVideoWriter(ExportSettings settings, TempFileInfo tempFileInfo) {
        String filename;
        if (tempFileInfo != null) {
            filename = tempFileInfo.name;
        } else if (settings.pngSequenceFormat() != null) {
            String prefix;
            Path folder;

            if (Files.isDirectory(settings.output())) {
                prefix = "";
                folder = settings.output();
            } else {
                prefix = settings.output().getFileName().toString() + "-";
                folder = settings.output().getParent();
            }

            String formatter = prefix + settings.pngSequenceFormat();

            // Add extension if missing
            String extension = "." + settings.container().extension();
            if (!formatter.endsWith(extension)) {
                formatter = formatter + extension;
            }

            filename = folder.resolve(formatter).toString();
        } else {
            throw new IllegalStateException("settings.pngSequenceFormat() must not be null");
        }
        return new AsyncFFmpegVideoWriter(settings, filename);
    }

    private void doExport(VideoWriter videoWriter, SaveableFramebufferQueue downloader) {
        ReplayServer replayServer = Flashback.getReplayServer();
        if (replayServer == null) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();

        Random random = new Random(1000);
        Random mathRandom = this.settings.resetRng() ? Utils.getInternalMathRandom() : null;

        // Reconcile effective convergence sub-frames after any external mixin (e.g. LinRTX-MC) updated extraDummyFrames
        int convergenceSubFrames = resolveEffectiveConvergenceSubFrames(
            this.settings.convergenceSubFrames(),
            Flashback.getConfig().exporting.exportRenderDummyFrames,
            this.extraDummyFrames
        );
        this.extraDummyFrames = convergenceSubFrames;
        this.totalSubFrames = 1 + convergenceSubFrames;

        boolean linearAccumulate = this.settings.accumulateSubFrames() && !this.settings.depthMap() && this.totalSubFrames > 1;
        SubFrameAccumulator subFrameAccumulator = linearAccumulate ? new SubFrameAccumulator() : null;

        this.setup(replayServer);
        this.updateRandoms(random, mathRandom);

        shouldChangeFramebufferSize = true;
        // Double gui scale if using SSAA which doubles resolution
        if (this.settings.ssaa()) {
            mc.options.guiScale().set(mc.options.guiScale().get() * 2);
        }
        ((WindowExt)(Object)Minecraft.getInstance().getWindow()).flashback$updateScaledFramebuffer(true);

        List<TickInfo> ticks = calculateTicks(this.settings.editorState(), this.settings.startTick(), this.settings.endTick(), this.settings.framerate());
        this.totalExportFrames = ticks.size();

        int clientTickCount = 0;

        this.renderStartTime = System.currentTimeMillis();

        double lastClientTickDouble = 0;

        for (int tickIndex = 0; tickIndex < ticks.size(); tickIndex++) {
            this.currentExportFrameIndex = tickIndex;
            this.warmupFrame = false;
            this.currentSubFrameIndex = 0;

            TickInfo tickInfo = ticks.get(tickIndex);
            boolean frozen = tickInfo.frozen;
            this.currentTickDouble = tickInfo.serverTick;
            int targetServerTick = this.settings.startTick() + (int) currentTickDouble;

            float deltaTicksFloat = (float)(tickInfo.clientTick - lastClientTickDouble);
            lastClientTickDouble = tickInfo.clientTick;
            double partialClientTick = tickInfo.clientTick - (int) tickInfo.clientTick;

            // Wait until server is on correct replay tick (including pending server light updates)
            long start = System.nanoTime();
            this.setServerTickAndWait(replayServer, targetServerTick, false);
            serverTickTimeNanos += System.nanoTime() - start;

            // Tick client
            while (clientTickCount < (int) tickInfo.clientTick) {
                start = System.nanoTime();
                this.updateRandoms(random, mathRandom);
                this.runClientTick(frozen);
                clientTickTimeNanos += System.nanoTime() - start;

                clientTickCount += 1;
            }

            // Always drain queued packets (e.g. light updates, block changes) even on sub-tick frames
            PerfectFrames.flushClientPacketsAndLighting();

            this.applyFrameState(mc, frozen, deltaTicksFloat, partialClientTick, true);

            // Wait for any screen/overlay (e.g. resource reload overlay) to clear before settling frame
            long pauseScreenStart = System.currentTimeMillis();
            boolean waitedForOverlay = false;
            while (mc.gui.overlay() != null || mc.gui.screen() != null) {
                waitedForOverlay = true;
                this.runClientTick(frozen);

                RenderTarget renderTarget = mc.gameRenderer.mainRenderTarget();
                render(renderTarget, mc.deltaTracker);
                finishHiddenFrame();
                finishFrame(renderTarget, new ArrayList<>(List.of("Waiting for overlay to disappear")), true, false, false);

                LockSupport.parkNanos("waiting for pause overlay to disappear", 50_000_000L);

                // Force remove screens/overlays after 5s/15s respectively
                long currentTime = System.currentTimeMillis();
                if (pauseScreenStart > currentTime) {
                    pauseScreenStart = currentTime;
                }
                if (currentTime - pauseScreenStart > 5000) {
                    mc.gui.setScreen(null);
                }
                if (currentTime - pauseScreenStart > 15000) {
                    mc.gui.setOverlay(null);
                }
            }
            if (waitedForOverlay) {
                PerfectFrames.flushClientPacketsAndLighting();
                this.applyFrameState(mc, frozen, deltaTicksFloat, partialClientTick, false);
            }

            // Synchronize packets, client light updates, chunk section uploads, and skins BEFORE
            // any warmup or convergence sub-frame so sub-frame 0 sees settled geometry & lighting.
            PerfectFrames.waitUntilFrameReady();

            RenderTarget renderTarget = mc.gameRenderer.mainRenderTarget();

            // Initial frame-0 warmup pass (settles shader auto-exposure, BVH/chunks, temporal buffers)
            int warmupCount = (tickIndex == 0) ? computeInitialWarmupFrames(convergenceSubFrames) : 0;
            if (warmupCount > 0) {
                this.warmupFrame = true;
                for (int warmupIndex = 0; warmupIndex < warmupCount; warmupIndex++) {
                    this.currentSubFrameIndex = 0;
                    float subDeltaTicks = computeSubFrameDeltaTicks(deltaTicksFloat, 0, true, warmupIndex, false);
                    this.configureDeltaTracker(mc, frozen, subDeltaTicks, partialClientTick);

                    render(renderTarget, mc.deltaTracker);
                    finishHiddenFrame();

                    boolean showWarmup = (warmupIndex == warmupCount - 1) || (System.currentTimeMillis() - this.lastRenderMillis > 100L);
                    if (showWarmup) {
                        finishFrame(renderTarget, new ArrayList<>(List.of("Warming up... " + (warmupIndex + 1) + "/" + warmupCount)), true, false, false);
                    }
                }
                this.warmupFrame = false;
            }

            boolean hadPriorWarmup = warmupCount > 0;
            ExportProjection projection = this.settings.projection();

            if (projection == ExportProjection.CUBE_MAP || projection == ExportProjection.EQUIRECTANGULAR) {
                var player = mc.player;

                if (linearAccumulate) {
                    ImageFrame[] faceFrames = new ImageFrame[6];
                    FloatBuffer firstFaceAudio = null;
                    for (int i = 0; i < 6; i++) {
                        setCubeFaceRotation(player, i);
                        subFrameAccumulator.reset();

                        for (int subFrame = 0; subFrame < this.totalSubFrames; subFrame++) {
                            this.currentSubFrameIndex = subFrame;
                            float subDeltaTicks = computeSubFrameDeltaTicks(deltaTicksFloat, subFrame, false, 0, hadPriorWarmup || i > 0);
                            this.configureDeltaTracker(mc, frozen, subDeltaTicks, partialClientTick);

                            start = System.nanoTime();
                            render(renderTarget, mc.deltaTracker);
                            finishHiddenFrame();
                            renderTimeNanos += System.nanoTime() - start;

                            ImageFrame sample = captureImmediateFrame(renderTarget, downloader, this.settings.ssaa());
                            if (sample != null) {
                                try {
                                    subFrameAccumulator.accumulate(sample);
                                } finally {
                                    sample.close();
                                }
                            }
                        }

                        if (i == 0) {
                            firstFaceAudio = captureAudioBufferIfNeeded();
                        }
                        faceFrames[i] = subFrameAccumulator.resolveToImageFrame();
                    }
                    encodeCubeOrEquirectFrames(videoWriter, faceFrames, firstFaceAudio);
                } else {
                    for (int i = 0; i < 6; i++) {
                        setCubeFaceRotation(player, i);

                        SaveableFramebuffer saveable = downloader.take();
                        for (int subFrame = 0; subFrame < this.totalSubFrames; subFrame++) {
                            this.currentSubFrameIndex = subFrame;
                            boolean isFinalSubFrame = (subFrame == this.totalSubFrames - 1);
                            float subDeltaTicks = computeSubFrameDeltaTicks(deltaTicksFloat, subFrame, false, 0, hadPriorWarmup || i > 0);
                            this.configureDeltaTracker(mc, frozen, subDeltaTicks, partialClientTick);

                            if (isFinalSubFrame && this.settings.depthMap()) {
                                this.saveDepthAfterLevel = () -> downloader.startDepthDownload(renderTarget, saveable);
                            }

                            start = System.nanoTime();
                            render(renderTarget, mc.deltaTracker);
                            finishHiddenFrame();
                            renderTimeNanos += System.nanoTime() - start;
                        }

                        saveable.audioBuffer = (i == 0) ? captureAudioBufferIfNeeded() : null;

                        if (this.settings.depthMap()) {
                            this.tryDepthDownload();
                        } else {
                            downloader.startDownload(renderTarget, saveable, this.settings.ssaa());
                        }
                    }
                }
            } else if (linearAccumulate) {
                subFrameAccumulator.reset();
                for (int subFrame = 0; subFrame < this.totalSubFrames; subFrame++) {
                    this.currentSubFrameIndex = subFrame;
                    float subDeltaTicks = computeSubFrameDeltaTicks(deltaTicksFloat, subFrame, false, 0, hadPriorWarmup);
                    this.configureDeltaTracker(mc, frozen, subDeltaTicks, partialClientTick);

                    start = System.nanoTime();
                    render(renderTarget, mc.deltaTracker);
                    finishHiddenFrame();
                    renderTimeNanos += System.nanoTime() - start;

                    ImageFrame sample = captureImmediateFrame(renderTarget, downloader, this.settings.ssaa());
                    if (sample != null) {
                        try {
                            subFrameAccumulator.accumulate(sample);
                        } finally {
                            sample.close();
                        }
                    }
                }

                ImageFrame resolved = subFrameAccumulator.resolveToImageFrame();
                resolved.audioBuffer = captureAudioBufferIfNeeded();
                if (!this.settings.transparent()) {
                    resolved.makeOpaque();
                }
                if (this.firstFrame == null) {
                    this.firstFrame = resolved.toOpaqueRgbaU8NativeImage();
                }
                this.writtenFrames += 1;

                long encodeStart = System.nanoTime();
                videoWriter.encode(resolved);
                encodeTimeNanos += System.nanoTime() - encodeStart;
            } else {
                SaveableFramebuffer saveable = downloader.take();
                for (int subFrame = 0; subFrame < this.totalSubFrames; subFrame++) {
                    this.currentSubFrameIndex = subFrame;
                    boolean isFinalSubFrame = (subFrame == this.totalSubFrames - 1);
                    float subDeltaTicks = computeSubFrameDeltaTicks(deltaTicksFloat, subFrame, false, 0, hadPriorWarmup);
                    this.configureDeltaTracker(mc, frozen, subDeltaTicks, partialClientTick);

                    if (isFinalSubFrame && this.settings.depthMap()) {
                        this.saveDepthAfterLevel = () -> downloader.startDepthDownload(renderTarget, saveable);
                    }

                    start = System.nanoTime();
                    render(renderTarget, mc.deltaTracker);
                    finishHiddenFrame();
                    renderTimeNanos += System.nanoTime() - start;
                }

                saveable.audioBuffer = captureAudioBufferIfNeeded();

                if (this.settings.depthMap()) {
                    this.tryDepthDownload();
                } else {
                    downloader.startDownload(renderTarget, saveable, this.settings.ssaa());
                }
            }

            if (!linearAccumulate) {
                submitDownloadedFrames(videoWriter, downloader, false);
            }

            // Keep shouldChangeFramebufferSize = true so OS window events during pollEvents()
            // never wipe the export framebuffer override or trigger mid-export GameRenderer.resize().
            boolean cancel = finishFrameNormal(renderTarget, tickIndex, ticks.size());

            if (cancel) {
                ExportJobQueue.drainingQueue = false;
                break;
            }
        }

        submitDownloadedFrames(videoWriter, downloader, true);

        long finishStart = System.currentTimeMillis();
        videoWriter.finish(info -> {
            long time = System.currentTimeMillis() - finishStart;
            String progress = "Finalizing video (" + info + ")... " + time/1000 + "s";
            finishFrameFinal(Minecraft.getInstance().gameRenderer.mainRenderTarget(), progress, false);
        });
    }

    private void applyFrameState(Minecraft mc, boolean frozen, float deltaTicksFloat, double partialClientTick, boolean handleAudio) {
        this.configureDeltaTracker(mc, frozen, deltaTicksFloat, partialClientTick);
        AccurateEntityPositionHandler.apply(mc.level, mc.deltaTracker);

        if (handleAudio) {
            if (frozen) {
                FlashbackAudioManager.pauseAll();
            } else {
                FlashbackAudioManager.startHandling();
            }
        }
        try {
            KeyframeHandler keyframeHandler = new MinecraftKeyframeHandler(mc);
            this.settings.editorState().applyKeyframes(keyframeHandler, (float)(this.settings.startTick() + this.currentTickDouble));
        } finally {
            if (handleAudio && !frozen) {
                FlashbackAudioManager.finishHandling();
            }
        }
    }

    private void configureDeltaTracker(Minecraft mc, boolean frozen, float deltaTicksFloat, double partialClientTick) {
        this.updateClientFreeze(frozen);
        DeltaTracker.Timer timer = mc.deltaTracker;
        timer.updateFrozenState(frozen);
        timer.updatePauseState(false);
        timer.deltaTicks = deltaTicksFloat;
        timer.realtimeDeltaTicks = deltaTicksFloat;
        timer.deltaTickResidual = (float) partialClientTick;
        timer.pausedDeltaTickResidual = (float) partialClientTick;
    }

    private static void setCubeFaceRotation(LocalPlayer player, int faceIndex) {
        if (faceIndex < 4) {
            player.setYRot(90.0f * faceIndex - 90.0f);
            player.setXRot(0.0f);
        } else if (faceIndex == 4) {
            player.setYRot(0.0f);
            player.setXRot(-90.0f);
        } else if (faceIndex == 5) {
            player.setYRot(0.0f);
            player.setXRot(90.0f);
        }
        player.setOldRot();
    }

    private @Nullable FloatBuffer captureAudioBufferIfNeeded() {
        if (!this.settings.recordAudio()) {
            return null;
        }
        long device = Minecraft.getInstance().getSoundManager().soundEngine.library.currentDevice;

        this.audioSamples += 48000 / this.settings.framerate();
        int renderSamples = (int) this.audioSamples;
        this.audioSamples -= renderSamples;

        int channels = this.settings.stereoAudio() ? 2 : 1;

        FloatBuffer audioBuffer = ByteBuffer.allocateDirect(renderSamples * 4 * channels).order(ByteOrder.nativeOrder()).asFloatBuffer();
        SOFTLoopback.alcRenderSamplesSOFT(device, audioBuffer, renderSamples);
        return audioBuffer;
    }

    private static @Nullable ImageFrame captureImmediateFrame(RenderTarget renderTarget, SaveableFramebufferQueue downloader, boolean ssaa) {
        SaveableFramebuffer saveable = downloader.take();
        downloader.startDownload(renderTarget, saveable, ssaa);
        RenderSystem.getDevice().createCommandEncoder().submit();

        while (true) {
            RenderSystem.executePendingTasks();
            ImageFrame frame = downloader.finishDownload();
            if (frame != null) {
                return frame;
            }
            if (downloader.isEmpty()) {
                return null;
            }
            LockSupport.parkNanos("waiting for sub-frame download", 100_000L);
        }
    }

    public void tryDepthDownload() {
        if (this.saveDepthAfterLevel != null) {
            this.saveDepthAfterLevel.run();
            this.saveDepthAfterLevel = null;
        }
    }

    private static void render(RenderTarget renderTarget, DeltaTracker.Timer timer) {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.level != null) {
            minecraft.level.update();
        }
        minecraft.gameRenderer.update(timer);
        minecraft.gameRenderer.extract(timer, true);
        RenderSystem.executePendingTasks();

        FramebufferUtils.clear(renderTarget, EMPTY_CLEAR_COLOUR);
        minecraft.gameRenderer.render(timer, true);
    }

    private void updateRandoms(Random random, Random mathRandom) {
        if (!this.settings.resetRng()) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        long connectionSeed = random.nextLong();
        long levelSeed = random.nextLong();
        long entitySeed = random.nextLong();
        long mathSeed = random.nextLong();
        long particleSeed = random.nextLong();
        this.currentClientTickSeed = random.nextLong();
        this.currentInitialEntityTickSeed = random.nextLong();

        if (minecraft.getConnection() != null) {
            minecraft.getConnection().random.setSeed(connectionSeed);
        }
        if (minecraft.level != null) {
            minecraft.level.random.setSeed(levelSeed);

            for (Entity entity : minecraft.level.entitiesForRendering()) {
                if (entity == null) {
                    continue;
                }

                entity.getRandom().setSeed(entitySeed ^ entity.getUUID().getMostSignificantBits());
            }
        }
        if (mathRandom != null) {
            mathRandom.setSeed(mathSeed);
        }
        this.particleRandom.setSeed(particleSeed);
    }

    private void setup(ReplayServer replayServer) {
        Minecraft minecraft = Minecraft.getInstance();

        replayServer.setDesiredTickRate(20.0f, true);

        // Restore this export job's light scene & global light settings (handles queued exports & scene switches)
        EditorState exportState = this.settings.editorState();
        if (exportState != null) {
            IrlLightsCompat.onEnterReplay(null, exportState.baseLights, exportState.baseLightGlobals);
        }

        if (replayServer.getReplayTick() != this.settings.startTick()) {
            int currentTick = Math.max(0, this.settings.startTick() - 40);

            // Ensure replay server is paused at currentTick
            this.setServerTickAndWait(replayServer, currentTick, true);
            this.runClientTick(false);

            // Clear particles
            minecraft.particleEngine.clearParticles();

            // Reset all walk animations & tick counts
            if (minecraft.level != null) {
                for (Entity entity : minecraft.level.entitiesForRendering()) {
                    if (entity instanceof LivingEntity livingEntity) {
                        livingEntity.walkAnimation.stop();
                    }
                    entity.tickCount = 0;
                }
            }

            // Advance until tick is at start
            while (currentTick < this.settings.startTick()) {
                currentTick += 1;
                this.setServerTickAndWait(replayServer, currentTick, true);
                this.runClientTick(false);
            }

            // Apply initial position and keyframes at start tick
            LocalPlayer player = minecraft.player;
            if (player != null) {
                Vec3 position = this.settings.initialCameraPosition();
                player.snapTo(position.x, position.y, position.z, this.settings.initialCameraYaw(), this.settings.initialCameraPitch());
                player.getInterpolation().cancel();
                player.setDeltaMovement(Vec3.ZERO);
            }
            this.settings.editorState().applyKeyframes(new MinecraftKeyframeHandler(Minecraft.getInstance()), this.settings.startTick());
            this.runClientTick(false);

            // Ensured replay server is paused at startTick
            this.setServerTickAndWait(replayServer, this.settings.startTick(), true);
            this.runClientTick(false);
        }

        // Remove screen
        minecraft.gui.setScreen(null);
    }

    private void setServerTickAndWait(ReplayServer replayServer, int targetTick, boolean force) {
        if (force || replayServer.getReplayTick() != targetTick) {
            this.finishedServerTick.set(false);

            replayServer.jumpToTick = targetTick;
            replayServer.replayPaused = true;
            replayServer.sendFinishedServerTick.set(true);

            while (!this.finishedServerTick.compareAndExchange(true, false)) {
                LockSupport.parkNanos("waiting for server thread", 100000L);
            }
        }
    }

    private void runClientTick(boolean frozen) {
        this.updateClientFreeze(frozen);

        Minecraft minecraft = Minecraft.getInstance();

        minecraft.packetProcessor().processQueuedPackets();
        minecraft.runAllTasks();
        this.updateClientFreeze(frozen);
        if (!frozen) {
            minecraft.getTextureManager().tick();
        }
        minecraft.tick();
        this.updateSoundSource(minecraft);

        this.updateClientFreeze(frozen);
    }

    private void updateSoundSource(Minecraft minecraft) {
        EditorState editorState = this.settings.editorState();
        if (editorState != null) {
            Camera audioCamera = editorState.getAudioCamera();
            if (audioCamera != null) {
                minecraft.getSoundManager().updateSource(audioCamera);
                return;
            }
        }

        minecraft.getSoundManager().updateSource(Minecraft.getInstance().gameRenderer.mainCamera());
    }

    private void updateClientFreeze(boolean frozen) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            level.tickRateManager().setFrozen(frozen);
        }
    }

    private void encodeCubeOrEquirectFrames(VideoWriter videoWriter, ImageFrame[] frames, @Nullable FloatBuffer audioBuffer) {
        if (!this.settings.transparent()) {
            for (ImageFrame frame : frames) {
                frame.makeOpaque();
            }
        }

        int resolutionX = this.settings.resolutionX();
        int resolutionY = this.settings.resolutionY();

        ImageFrame target = new ImageFrame(resolutionX, resolutionY, frames[0].format, true);
        target.audioBuffer = audioBuffer != null ? audioBuffer : frames[0].audioBuffer;

        if (this.settings.projection() == ExportProjection.CUBE_MAP) {
            for (int i = 0; i < frames.length; i++) {
                int positionX;
                int positionY;

                if (i < 4) {
                    positionX = resolutionX * i / 4;
                    positionY = resolutionY / 3;
                } else if (i == 4) {
                    positionX = resolutionX / 4;
                    positionY = 0;
                } else if (i == 5) {
                    positionX = resolutionX / 4;
                    positionY = resolutionY * 2 / 3;
                } else {
                    break;
                }

                ImageFrame image = frames[i];
                int sizeX = Math.min(image.width, target.width - positionX);
                int sizeY = Math.min(image.height, target.height - positionY);
                image.copyRect(target, 0, 0, positionX, positionY, sizeX, sizeY);
            }
        } else {
            for (int y = 0; y < resolutionY; y++) {
                for (int x = 0; x < resolutionX; x++) {
                    double yaw = (double) x / resolutionX * 2.0 * Math.PI;
                    double pitch = (double) y / resolutionY * Math.PI - Math.PI/2.0;

                    // Sphere xyz
                    double sx = -Math.sin(yaw) * Math.cos(pitch);
                    double sy = Math.sin(pitch);
                    double sz = -Math.cos(yaw) * Math.cos(pitch);

                    // Cube xyz
                    double a = Math.max(Math.abs(sx), Math.max(Math.abs(sy), Math.abs(sz)));
                    double cx = sx / a;
                    double cy = sy / a;
                    double cz = sz / a;

                    if (cy == -1.0) {
                        ImageFrame image = frames[4];
                        int imageX = (int) Math.round((cx+1)/2 * (image.width-1));
                        int imageY = (int) Math.round((cz+1)/2 * (image.height-1));

                        image.copyPixel(target, imageX, imageY, x, y);
                    } else if (cy == 1.0) {
                        ImageFrame image = frames[5];
                        int imageX = (int) Math.round((cx+1)/2 * (image.width-1));
                        int imageY = image.height-1 - (int) Math.round((cz+1)/2 * (image.height-1));

                        image.copyPixel(target, imageX, imageY, x, y);
                    } else if (cz == -1.0) {
                        ImageFrame image = frames[3];
                        int imageX = image.width-1 - (int) Math.round((cx+1)/2 * (image.width-1));
                        int imageY = (int) Math.round((cy+1)/2 * (image.height-1));

                        image.copyPixel(target, imageX, imageY, x, y);
                    } else if (cz == 1.0) {
                        ImageFrame image = frames[1];
                        int imageX = (int) Math.round((cx+1)/2 * (image.width-1));
                        int imageY = (int) Math.round((cy+1)/2 * (image.height-1));

                        image.copyPixel(target, imageX, imageY, x, y);
                    } else if (cx == 1.0) {
                        ImageFrame image = frames[2];
                        int imageX = image.width-1 - (int) Math.round((cz+1)/2 * (image.width-1));
                        int imageY = (int) Math.round((cy+1)/2 * (image.height-1));

                        image.copyPixel(target, imageX, imageY, x, y);
                    } else if (cx == -1.0) {
                        ImageFrame image = frames[0];
                        int imageX = (int) Math.round((cz+1)/2 * (image.width-1));
                        int imageY = (int) Math.round((cy+1)/2 * (image.height-1));

                        image.copyPixel(target, imageX, imageY, x, y);
                    }
                }
            }
        }

        for (ImageFrame frame : frames) {
            frame.close();
        }

        if (this.firstFrame == null) {
            this.firstFrame = target.toOpaqueRgbaU8NativeImage();
        }
        this.writtenFrames += 1;

        long encodeStart = System.nanoTime();
        videoWriter.encode(target);
        encodeTimeNanos += System.nanoTime() - encodeStart;
    }

    private void submitDownloadedFrames(VideoWriter videoWriter, SaveableFramebufferQueue downloader, boolean drain) {
        long start = System.currentTimeMillis();
        boolean firstDrainFrame = true;
        while (true) {
            if (drain) {
                long time = System.currentTimeMillis() - start;
                String progress = "Capturing " + downloader.pendingCount() + " output frames... " + time/1000 + "s";
                finishFrameFinal(Minecraft.getInstance().gameRenderer.mainRenderTarget(), progress, firstDrainFrame);
                firstDrainFrame = false;
            } else {
                RenderSystem.executePendingTasks();
            }

            if (this.settings.projection() == ExportProjection.CUBE_MAP || this.settings.projection() == ExportProjection.EQUIRECTANGULAR) {
                var frames = downloader.finishDownloadMultiple(6);

                if (frames == null) {
                    if (drain && !downloader.isEmpty()) {
                        LockSupport.parkNanos("waiting for frame to download", 100000L);
                        continue;
                    } else {
                        break;
                    }
                }

                encodeCubeOrEquirectFrames(videoWriter, frames, null);
            } else {
                ImageFrame frame = downloader.finishDownload();

                if (frame == null) {
                    if (drain && !downloader.isEmpty()) {
                        LockSupport.parkNanos("waiting for frame to download", 100000L);
                        continue;
                    } else {
                        break;
                    }
                }

                if (!this.settings.transparent()) {
                    frame.makeOpaque();
                }

                if (this.firstFrame == null) {
                    this.firstFrame = frame.toOpaqueRgbaU8NativeImage();
                }
                this.writtenFrames += 1;

                long encodeStart = System.nanoTime();
                videoWriter.encode(frame);
                encodeTimeNanos += System.nanoTime() - encodeStart;
            }
        }
    }

    private static ProjectionMatrixBuffer projectionBuffers = null;
    private static Projection projection;

    private static RenderTarget displayTarget = null;

    private boolean finishFrameNormal(RenderTarget framebuffer, int currentFrame, int totalFrames) {
        this.progressCount = currentFrame;
        this.progressOutOf = totalFrames;

        if (currentFrame == totalFrames) {
            this.finishFrameFinal(framebuffer, "Saving...", true);
            return false;
        }

        List<String> lines = new ArrayList<>();

        lines.add("Exported Frames: " + currentFrame + "/" + totalFrames);

        long currentTime = System.currentTimeMillis();
        long elapsed = currentTime - this.renderStartTime;
        lines.add("Time elapsed: " + formatTime(elapsed));

        if (currentFrame >= this.settings.framerate()) {
            long estimatedRemaining = (currentTime - this.renderStartTime) * (totalFrames - currentFrame) / currentFrame;
            lines.add("Estimated time remaining: " + formatTime(estimatedRemaining));
        } else {
            lines.add("Estimated time remaining: ~");
        }

        return this.finishFrame(framebuffer, lines, false, true, false);
    }

    private void finishFrameFinal(RenderTarget framebuffer, String customProgress, boolean forceShow) {
        List<String> lines = new ArrayList<>();
        lines.add(customProgress);
        this.finishFrame(framebuffer, lines, forceShow, false, false);
    }

    private static void finishHiddenFrame() {
        RenderSystem.executePendingTasks();
        RenderSystem.pollEvents();
        RenderSystem.getDevice().createCommandEncoder().submit();
        RenderSystem.getDynamicUniforms().reset();
        Minecraft.getInstance().levelRenderer.endFrame();
    }

    private boolean finishFrame(RenderTarget framebuffer, List<String> lines, boolean forceShow, boolean showCancel, boolean endLevelFrame) {
        RenderSystem.executePendingTasks();
        RenderSystem.pollEvents();

        long currentTime = System.currentTimeMillis();
        if (currentTime - this.lastRenderMillis > 1000/60 || forceShow) {
            this.lastRenderMillis = currentTime;
        } else {
            if (endLevelFrame) {
                RenderSystem.getDevice().createCommandEncoder().submit();
                RenderSystem.getDynamicUniforms().reset();
                Minecraft.getInstance().levelRenderer.endFrame();
            }
            return false;
        }

        boolean cancel = false;

        Window window = Minecraft.getInstance().getWindow();

        Font font = Minecraft.getInstance().font;

        int windowFramebufferWidth = WindowSizeTracker.getWidth(window);
        int windowFramebufferHeight = WindowSizeTracker.getHeight(window);
        if (windowFramebufferWidth <= 0 || windowFramebufferHeight <= 0) {
            if (endLevelFrame) {
                RenderSystem.getDevice().createCommandEncoder().submit();
                RenderSystem.getDynamicUniforms().reset();
                Minecraft.getInstance().levelRenderer.endFrame();
            }
            return false;
        }

        displayTarget = FramebufferUtils.resizeOrCreateFramebuffer(displayTarget, windowFramebufferWidth, windowFramebufferHeight, true);
        FramebufferUtils.clear(displayTarget, FramebufferUtils.BLACK_CLEAR_COLOUR);

        // Copy framebuffer to display
        float aspectWidth = framebuffer.width / (float) windowFramebufferWidth;
        float aspectHeight = framebuffer.height / (float) windowFramebufferHeight;
        float framebufferX1, framebufferY1, framebufferX2, framebufferY2;
        if (aspectWidth > aspectHeight) {
            framebufferX1 = 0;
            framebufferX2 = 1;
            framebufferY1 = 0.5f - aspectHeight/aspectWidth/2;
            framebufferY2 = 0.5f + aspectHeight/aspectWidth/2;
        } else {
            framebufferY1 = 0;
            framebufferY2 = 1;
            framebufferX1 = 0.5f - aspectWidth/aspectHeight/2;
            framebufferX2 = 0.5f + aspectWidth/aspectHeight/2;
        }
        FramebufferUtils.blitTo(framebuffer.getColorTextureView(), displayTarget, framebufferX1, framebufferY1, framebufferX2, framebufferY2);

        float guiScale = Math.max(1.0f, Math.min(windowFramebufferWidth / 420, windowFramebufferHeight / 240));
        int scaledWidth = Math.max(1, (int) Math.ceil(windowFramebufferWidth / guiScale));
        int scaledHeight = Math.max(1, (int) Math.ceil(windowFramebufferHeight / guiScale));

        if (projectionBuffers == null) {
            projectionBuffers = new ProjectionMatrixBuffer("flashback export");
            projection = new Projection();
            projection.setupOrtho(-1.0f, 1.0f, scaledWidth, scaledHeight, true);
        } else if (projection.width() != scaledWidth || projection.height() != scaledHeight) {
            projection.setSize(scaledWidth, scaledHeight);
        }

        var buffer = projectionBuffers.getBuffer(projection);
        RenderSystem.setProjectionMatrix(buffer, ProjectionType.ORTHOGRAPHIC);

        if (this.settings.name() != null) {
            lines.add(0, this.settings.name());
            lines.add(1, "");
        }

        lines.add("");

        boolean debugPressed = GLFW.glfwGetKey(Minecraft.getInstance().getWindow().handle(), GLFW.GLFW_KEY_F3) != GLFW.GLFW_RELEASE;
        if (pressedDebugKey != debugPressed) {
            pressedDebugKey = debugPressed;
            if (pressedDebugKey) {
                showingDebug = !showingDebug;
            }
        }

        if (showingDebug) {
            lines.add("ST: " + serverTickTimeNanos/1000000 + ", CT: " + clientTickTimeNanos/1000000);
            lines.add("RT: " + renderTimeNanos/1000000 + ", ET: " + encodeTimeNanos/1000000);
            lines.add("Sub-frames: " + this.totalSubFrames + (this.settings.accumulateSubFrames() && this.totalSubFrames > 1 ? " (Linear Acc)" : " (Temporal)"));
        } else {
            lines.add("Press [F3] to show debug info");
        }

        lines.add("");

        if (showCancel) {
            if (GLFW.glfwGetKey(Minecraft.getInstance().getWindow().handle(), GLFW.GLFW_KEY_ESCAPE) != GLFW.GLFW_RELEASE) {
                long current = System.currentTimeMillis();
                if (this.escapeCancelStartMillis <= 0 || current < this.escapeCancelStartMillis) {
                    this.escapeCancelStartMillis = current;
                }
                if (current - this.escapeCancelStartMillis > 3000) {
                    cancel = true;
                    lines.add("Saving...");
                } else {
                    long remainingSeconds = 3 - (current - this.escapeCancelStartMillis) / 1000;
                    lines.add("Hold [ESC] to cancel (" + remainingSeconds + "s)");
                }
            } else {
                lines.add("Hold [ESC] to cancel");
                this.escapeCancelStartMillis = -1;
            }
        }

        List<Font.PreparedText> preparedTexts = new ArrayList<>();

        int x = scaledWidth / 2;
        int y = scaledHeight / 2 - font.lineHeight * (lines.size() + 1)/2;
        for (String line : lines) {
            if (line.isEmpty()) {
                y += font.lineHeight / 2 + 1;
            } else {
                var prepared = font.prepareText(line, x - font.width(line)/2f, y, -1, true, 0);
                preparedTexts.add(prepared);
                y += font.lineHeight;
            }
        }

        double mouseX = ReplayUI.imguiGlfw.rawMouseX / window.getScreenWidth() * scaledWidth;
        double mouseY = ReplayUI.imguiGlfw.rawMouseY / window.getScreenHeight() * scaledHeight;

        y += font.lineHeight / 2 + 1;

        String patreon = "https://www.patreon.com/flashbackmod";
        int patreonWidth = font.width(patreon);
        if (mouseX > x - patreonWidth/2f && mouseX < x + patreonWidth/2f && mouseY > y && mouseY < y + font.lineHeight) {
            var underlined = Component.literal(patreon).withStyle(ChatFormatting.UNDERLINE);
            var prepared = font.prepareText(underlined.getVisualOrderText(), x - patreonWidth/2f, y, -1, true, false, 0);
            preparedTexts.add(prepared);

            if (GLFW.glfwGetMouseButton(window.handle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) != 0) {
                if (!this.patreonLinkClicked) {
                    this.patreonLinkClicked = true;
                    Util.getPlatform().openUri(patreon);
                }
            } else {
                this.patreonLinkClicked = false;
            }
        } else {
            var prepared = font.prepareText(patreon, x - patreonWidth/2f, y, -1, true, 0);
            preparedTexts.add(prepared);
            this.patreonLinkClicked = false;
        }

        LinkedHashMap<RenderType, List<TextRenderable>> textRenderablesForType = new LinkedHashMap<>();

        for (Font.PreparedText preparedText : preparedTexts) {
            preparedText.visit(new Font.GlyphVisitor() {
                @Override
                public void acceptRenderable(TextRenderable renderable) {
                    var renderType = renderable.renderType(Font.DisplayMode.POLYGON_OFFSET);
                    var renderables = textRenderablesForType.computeIfAbsent(renderType, k -> new ArrayList<>());
                    renderables.add(renderable);
                }
            });
        }

        try (ByteBufferBuilder byteBufferBuilder = new ByteBufferBuilder(1024)) {
            for (var entry : textRenderablesForType.entrySet()) {
                var renderType = entry.getKey();
                var renderables = entry.getValue();

                BufferBuilder bufferBuilder = new BufferBuilder(byteBufferBuilder, renderType.primitiveTopology(), renderType.format());

                var identity = new Matrix4f();
                for (var renderable : renderables) {
                    renderable.render(identity, bufferBuilder, LightCoordsUtil.FULL_BRIGHT, false);
                }

                MeshData meshData = bufferBuilder.build();

                if (meshData != null) {
                    try (FlashbackDrawBuffer drawBuffer = new FlashbackDrawBuffer(GpuBuffer.USAGE_MAP_WRITE)) {
                        drawBuffer.upload(meshData);
                        PreparedRenderType prepared = renderType.prepare();
                        PreparedRenderType withCustomTarget = new PreparedRenderType(prepared.pipeline(), new OutputTarget("Flashback Info", () -> displayTarget),
                            prepared.dynamicTransforms(), prepared.scissorState(), prepared.textures());
                        drawBuffer.drawRenderType(withCustomTarget);
                    }
                }
            }
        }

        if (!window.isMinimized()) {
            var windowSurface = Minecraft.getInstance().windowSurface();

            try {
                Optional<GpuSurface.Configuration> currentConfig = windowSurface.currentConfiguration();
                if (shouldReconfigureSurface(currentConfig, windowSurface.isSuboptimal(), windowFramebufferWidth, windowFramebufferHeight)) {
                    GpuSurface.PresentMode presentMode = currentConfig
                        .map(GpuSurface.Configuration::presentMode)
                        .filter(mode -> windowSurface.supportedPresentModes().contains(mode))
                        .orElse(GpuSurface.PresentMode.FIFO);
                    GpuSurface.Configuration config = new GpuSurface.Configuration(windowFramebufferWidth, windowFramebufferHeight, presentMode);
                    windowSurface.configure(config);
                }
                windowSurface.acquireNextTexture();
            } catch (SurfaceException ignored) {}

            if (windowSurface.isAcquired()) {
                windowSurface.blitFromTexture(RenderSystem.getDevice().createCommandEncoder(), displayTarget.getColorTextureView());
            }

            RenderSystem.getDevice().createCommandEncoder().submit();

            if (windowSurface.isAcquired()) {
                windowSurface.present();
            }
        } else {
            RenderSystem.getDevice().createCommandEncoder().submit();
        }

        RenderSystem.getDynamicUniforms().reset();
        if (endLevelFrame) {
            Minecraft.getInstance().levelRenderer.endFrame();
        }

        return cancel;
    }

    private String formatTime(long millis) {
        long seconds = (millis / 1000) % 60;
        long minutes = (millis / 1000 / 60) % 60;
        long hours = millis / 1000 / 60 / 60;

        if (hours > 0) {
            return hours + "h " + minutes + "m " + seconds + "s";
        } else if (minutes > 0) {
            return minutes + "m " + seconds + "s";
        } else {
            return seconds + "s";
        }
    }

    private record TickInfo(double serverTick, double clientTick, boolean frozen) {}

    private static List<TickInfo> calculateTicks(EditorState editorState, int startTick, int endTick, double fps) {
        List<TickInfo> ticks = new ArrayList<>();

        ticks.add(new TickInfo(0, 0, false));

        BigDecimal lastResidual = BigDecimal.ZERO;
        BigDecimal residual = BigDecimal.ZERO;
        BigDecimal fpsReciprocal = BigDecimal.ONE.divide(BigDecimal.valueOf(fps), MathContext.DECIMAL128);
        int currentTick = 0;

        TickrateKeyframeCapture capture = new TickrateKeyframeCapture();

        int count = endTick - startTick;
        int startFrozen = -1;
        while (currentTick <= count) {
            BigDecimal remainingFrame = BigDecimal.ONE;

            while (remainingFrame.compareTo(BigDecimal.ZERO) > 0) {
                capture.tickrate = 20.0f;
                capture.frozen = false;
                editorState.applyKeyframes(capture, startTick + currentTick + residual.floatValue());

                capture.tickrate = Math.max(KeyframeChangeTickrate.MIN_TICKRATE, capture.tickrate);

                BigDecimal ticksThisFrame = BigDecimal.valueOf(capture.tickrate).multiply(fpsReciprocal).multiply(remainingFrame);
                if (ticksThisFrame.compareTo(BigDecimal.ONE) > 0) {
                    residual = residual.add(BigDecimal.ONE);
                    // remainingFrame *= 1 - 1/ticksThisFrame
                    BigDecimal lastRemainingFrame = remainingFrame;
                    remainingFrame = remainingFrame.multiply(BigDecimal.ONE.subtract(BigDecimal.ONE.divide(ticksThisFrame, MathContext.DECIMAL128))).round(MathContext.DECIMAL128);
                    if (remainingFrame.compareTo(lastRemainingFrame) >= 0) {
                        throw new IllegalStateException("remainingFrame >= lastRemainingFrame");
                    }
                } else {
                    residual = residual.add(ticksThisFrame);
                    break;
                }
            }

            int roundedResidual = residual.intValue();
            residual = residual.subtract(BigDecimal.valueOf(roundedResidual));
            currentTick += roundedResidual;

            if (currentTick >= count) {
                break;
            }

            double currentTickDouble = currentTick + residual.doubleValue();
            if (roundedResidual > 0 && currentTickDouble % 1.0 == 0.0) {
                residual = BigDecimal.ZERO;
            }

            // Sanity checks to make sure we don't get into an infinite loop
            if (roundedResidual < 0) {
                throw new IllegalStateException("roundedResidual < 0");
            } else if (roundedResidual == 0 && residual.compareTo(lastResidual) <= 0) {
                throw new IllegalStateException("roundedResidual == 0 && residual <= lastResidual)");
            }
            lastResidual = residual;

            if (!capture.frozen) {
                startFrozen = -1;
                ticks.add(new TickInfo(currentTickDouble, currentTickDouble, false));
            } else {
                if (startFrozen < 0) {
                    startFrozen = currentTick;
                }

                if (capture.frozenDelay == 0) {
                    ticks.add(new TickInfo(currentTickDouble, Math.min(currentTickDouble, startFrozen), true));
                    continue;
                }

                double deltaFromStart = currentTickDouble - startFrozen;
                double freezeClientTicks = capture.frozenDelay <= 5 ? 0.999 : 1.999;
                double freezeDerivative = capture.frozenDelay <= 5 ? 1.0 : 0.5;
                if (deltaFromStart > capture.frozenDelay) {
                    ticks.add(new TickInfo(currentTickDouble, Math.min(currentTickDouble, startFrozen + freezeClientTicks), true));
                } else if (capture.frozenDelay == 1) {
                    ticks.add(new TickInfo(currentTickDouble, Math.min(currentTickDouble, startFrozen + freezeClientTicks), false));
                } else {
                    double freezePowerBase = FreezeSlowdownFormula.getFreezePowerBase(capture.frozenDelay, freezeDerivative);
                    double clientTicks = freezeClientTicks * FreezeSlowdownFormula.calculateFreezeClientTick(deltaFromStart, capture.frozenDelay, freezePowerBase);
                    ticks.add(new TickInfo(currentTickDouble, Math.min(currentTickDouble, startFrozen + clientTicks), false));
                }
            }
        }

        return ticks;
    }

}
