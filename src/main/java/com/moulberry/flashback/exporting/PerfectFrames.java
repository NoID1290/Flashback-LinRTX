package com.moulberry.flashback.exporting;

import com.mojang.blaze3d.systems.RenderSystem;
import com.moulberry.flashback.Flashback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.world.level.lighting.LevelLightEngine;

import java.util.*;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

public class PerfectFrames {

    private static final long SKIN_TIMEOUT_MS = 15_000L;
    private static final long LIGHT_AND_CHUNK_TIMEOUT_MS = 5_000L;
    private static final int MAX_LIGHT_FLUSH_PASSES = 64;
    private static final int MAX_LIGHT_ENGINE_STEPS_PER_PASS = 1024;

    private static boolean isEnabled = false;
    static List<Consumer<Boolean>> frexFlawlessFrames = new ArrayList<>();

    private static final Set<UUID> ignoreSkinLoading = new HashSet<>();

    public static void enable() {
        isEnabled = true;
        ignoreSkinLoading.clear();
        for (Consumer<Boolean> frexFlawlessFramesConsumer : frexFlawlessFrames) {
            frexFlawlessFramesConsumer.accept(true);
        }
    }

    public static void disable() {
        isEnabled = false;
        ignoreSkinLoading.clear();
        for (Consumer<Boolean> frexFlawlessFramesConsumer : frexFlawlessFrames) {
            frexFlawlessFramesConsumer.accept(false);
        }
    }

    public static boolean isEnabled() {
        return isEnabled;
    }

    /**
     * Drains all queued client packets, main-thread tasks, {@link ClientLevel#lightUpdateQueue}
     * callbacks (bypassing Minecraft's per-frame cap of 10), and client {@link LevelLightEngine}
     * propagation work so world block states and light levels are settled before rendering.
     */
    public static void flushClientPacketsAndLighting() {
        Minecraft mc = Minecraft.getInstance();
        long deadlineNanos = System.nanoTime() + LIGHT_AND_CHUNK_TIMEOUT_MS * 1_000_000L;

        flushLoop(
            () -> {
                mc.packetProcessor().processQueuedPackets();
                mc.runAllTasks();
            },
            () -> {
                ClientLevel level = mc.level;
                if (level == null) {
                    return 0;
                }
                int drained = 0;
                Runnable lightUpdate;
                while ((lightUpdate = level.lightUpdateQueue.poll()) != null) {
                    lightUpdate.run();
                    drained++;
                }
                return drained;
            },
            () -> {
                ClientLevel level = mc.level;
                if (level == null) {
                    return false;
                }
                LevelLightEngine lightEngine = level.getChunkSource().getLightEngine();
                int steps = 0;
                while (lightEngine.hasLightWork() && steps < MAX_LIGHT_ENGINE_STEPS_PER_PASS) {
                    int remaining = lightEngine.runLightUpdates();
                    steps++;
                    if (remaining <= 0 && !lightEngine.hasLightWork()) {
                        break;
                    }
                }
                return lightEngine.hasLightWork() || !level.lightUpdateQueue.isEmpty();
            },
            MAX_LIGHT_FLUSH_PASSES,
            deadlineNanos
        );
    }

    /**
     * Bounded settle loop extracted for deterministic unit testing.
     *
     * @return {@code true} if all work settled cleanly, {@code false} if stopped by pass/time cap.
     */
    public static boolean flushLoop(
        Runnable packetAndTaskDrain,
        IntSupplier queueDrain,
        BooleanSupplier hasRemainingWork,
        int maxPasses,
        long deadlineNanos
    ) {
        int passes = Math.max(1, maxPasses);
        for (int pass = 0; pass < passes; pass++) {
            packetAndTaskDrain.run();
            int drained = queueDrain.getAsInt();
            boolean moreWork = hasRemainingWork.getAsBoolean();
            packetAndTaskDrain.run();
            if (drained == 0 && !moreWork) {
                return true;
            }
            if (System.nanoTime() >= deadlineNanos) {
                return false;
            }
        }
        return !hasRemainingWork.getAsBoolean();
    }

    /**
     * Synchronizes packets, client lighting, vanilla chunk section uploads, and player skins
     * so the next rendered frame (including convergence sub-frame 0) sees up-to-date geometry
     * and lighting.
     */
    public static void waitUntilFrameReady() {
        long start = System.currentTimeMillis();
        flushClientPacketsAndLighting();
        flushVanillaSections(Minecraft.getInstance());
        while (!isFrameReady(start)) {
            LockSupport.parkNanos("waiting for frame to be ready", 100_000L);
            flushClientPacketsAndLighting();
            flushVanillaSections(Minecraft.getInstance());
            RenderSystem.executePendingTasks();
        }
    }

    private static void flushVanillaSections(Minecraft mc) {
        LevelRenderer levelRenderer = mc.levelRenderer;
        if (levelRenderer == null) {
            return;
        }
        SectionRenderDispatcher dispatcher = levelRenderer.sectionRenderDispatcher();
        if (dispatcher != null) {
            dispatcher.uploadTerrainBuffersToGpu();
        }
    }

    private static boolean isFrameReady(long start) {
        long current = System.currentTimeMillis();
        long elapsed = current - start;
        boolean forceSkinsReady = elapsed > SKIN_TIMEOUT_MS;
        boolean forceChunksReady = elapsed > LIGHT_AND_CHUNK_TIMEOUT_MS;

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        SkinManager skinManager = mc.getSkinManager();

        if (!forceChunksReady && level != null) {
            if (!level.lightUpdateQueue.isEmpty() || level.getChunkSource().getLightEngine().hasLightWork()) {
                return false;
            }
            LevelRenderer levelRenderer = mc.levelRenderer;
            if (levelRenderer != null && !levelRenderer.hasRenderedAllSections()) {
                return false;
            }
        }

        if (level != null) {
            if (forceSkinsReady) {
                Flashback.LOGGER.error("Waiting for skin loading took too long, ignoring...");
                for (AbstractClientPlayer player : level.players()) {
                    if (player == mc.player) {
                        continue;
                    }
                    PlayerInfo playerInfo = player.getPlayerInfo();
                    if (playerInfo != null && !skinManager.get(playerInfo.getProfile()).isDone()) {
                        Flashback.LOGGER.error("Took too long to load skin for {}", player.getUUID());
                        ignoreSkinLoading.add(player.getUUID());
                    }
                }
            } else {
                for (AbstractClientPlayer player : level.players()) {
                    if (player == mc.player) {
                        continue;
                    }
                    if (ignoreSkinLoading.contains(player.getUUID())) {
                        continue;
                    }
                    PlayerInfo playerInfo = player.getPlayerInfo();
                    if (playerInfo != null && !skinManager.get(playerInfo.getProfile()).isDone()) {
                        return false;
                    }
                }
            }
        }

        return true;
    }

}
