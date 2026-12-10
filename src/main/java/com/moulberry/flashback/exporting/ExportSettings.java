package com.moulberry.flashback.exporting;

import com.moulberry.flashback.combo_options.AudioCodec;
import com.moulberry.flashback.combo_options.ExportProjection;
import com.moulberry.flashback.combo_options.VideoCodec;
import com.moulberry.flashback.combo_options.VideoContainer;
import com.moulberry.flashback.state.EditorState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;

public record ExportSettings(@Nullable String name, EditorState editorState,
                             // Initial state
                             Vec3 initialCameraPosition, float initialCameraYaw, float initialCameraPitch,
                             // Capture
                             int resolutionX, int resolutionY, int startTick, int endTick,
                             ExportProjection projection, float orthographicZoom,
                             double framerate, boolean resetRng, boolean depthMap,
                             int convergenceSubFrames, boolean accumulateSubFrames,
                             // Video
                             VideoContainer container, VideoCodec codec, String encoder, int bitrate, boolean transparent, boolean ssaa, boolean noGui,
                             // Audio
                             boolean stereoAudio, AudioCodec audioCodec,
                             // Output
                             Path output, @Nullable String pngSequenceFormat) {

    public ExportSettings {
        convergenceSubFrames = Math.max(0, convergenceSubFrames);
    }

    /**
     * Backward-compatible constructor preserving the pre-convergence signature.
     */
    public ExportSettings(@Nullable String name, EditorState editorState,
                          Vec3 initialCameraPosition, float initialCameraYaw, float initialCameraPitch,
                          int resolutionX, int resolutionY, int startTick, int endTick,
                          ExportProjection projection, float orthographicZoom,
                          double framerate, boolean resetRng, boolean depthMap,
                          VideoContainer container, VideoCodec codec, String encoder, int bitrate, boolean transparent, boolean ssaa, boolean noGui,
                          boolean stereoAudio, AudioCodec audioCodec,
                          Path output, @Nullable String pngSequenceFormat) {
        this(name, editorState,
            initialCameraPosition, initialCameraYaw, initialCameraPitch,
            resolutionX, resolutionY, startTick, endTick,
            projection, orthographicZoom,
            framerate, resetRng, depthMap,
            0, false,
            container, codec, encoder, bitrate, transparent, ssaa, noGui,
            stereoAudio, audioCodec,
            output, pngSequenceFormat);
    }

    public boolean recordAudio() {
        return this.audioCodec != null;
    }

}
