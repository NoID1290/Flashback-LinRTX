package com.moulberry.flashback.mixin.compat;

import com.moulberry.flashback.exporting.PerfectFrames;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.EditorStateManager;
import com.moulberry.mixinconstraints.annotations.IfModLoaded;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@IfModLoaded(value = "sodium", aliases = "embeddium")
@Pseudo
@Mixin(targets = {"net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer", "me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer"})
public class MixinSodiumWorldRenderer {

    @Inject(method = "renderBlockEntities", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    public void renderBlockEntities(CallbackInfo ci) {
        EditorState editorState = EditorStateManager.getCurrent();
        if (editorState != null && !editorState.replayVisuals.renderBlocks) {
            ci.cancel();
        }
    }

    /**
     * Forces synchronous chunk rebuilds and GPU uploads in Sodium's {@code setupTerrain}
     * whenever Flashback's {@link PerfectFrames} mode is active.
     *
     * <p>In particular, Iris's {@code ShadowRenderer.renderShadows} calls
     * {@code SodiumWorldRenderer.setupTerrain(..., spectator, false, matrix)} with
     * {@code updateChunksImmediately = false} hardcoded, bypassing FREX Flawless Frames.
     * For GPU BVH path-traced shaders that capture terrain and emissives in the shadow pass,
     * forcing immediate updates eliminates 1–3 frames of deferred geometry/lighting lag.
     */
    @ModifyVariable(method = "setupTerrain", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0, remap = false)
    private boolean flashback$forceImmediateChunkUpdates(boolean updateChunksImmediately) {
        if (PerfectFrames.isEnabled()) {
            return true;
        }
        return updateChunksImmediately;
    }

}
