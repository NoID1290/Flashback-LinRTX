package com.moulberry.flashback.compat.irlights;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.editor.ui.ReplayUI;
import com.moulberry.flashback.keyframe.impl.LightGlobalsKeyframe;
import com.moulberry.flashback.keyframe.impl.LightKeyframe;
import com.moulberry.flashback.keyframe.types.LightGlobalsKeyframeType;
import com.moulberry.flashback.keyframe.types.LightKeyframeType;
import com.moulberry.flashback.playback.ReplayServer;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryAction;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.EditorStateManager;
import com.moulberry.flashback.state.KeyframeTrack;

import java.util.ArrayList;
import java.util.List;

/**
 * Public static entrypoint invoked (via reflection) by {@code irl-redactor} to query
 * Flashback's viewport/UI state and push light keyframes &amp; base scene lights directly
 * into Flashback's {@link EditorState} with full Undo/Redo support.
 */
public final class FlashbackLightHooks {

    private FlashbackLightHooks() {}

    public static boolean isReplayUiActive() {
        return ReplayUI.isActive();
    }

    public static boolean isCameraGrabbed() {
        return ReplayUI.isActive() && ReplayUI.imguiGlfw.isGrabbed();
    }

    public static boolean isWantTextInput() {
        return ReplayUI.isActive() && (ReplayUI.getIO().getWantTextInput() || ReplayUI.getIO().getWantCaptureKeyboard());
    }

    /**
     * True when Flashback's own ImGui windows (Timeline, Visuals, MenuBar, Popups, etc.)
     * are hovered/capturing mouse, as opposed to the 3D viewport area.
     */
    public static boolean isNonViewportUiHovered() {
        if (!ReplayUI.isActive()) return false;
        if (ReplayUI.hasAnyPopupOpen) return true;
        // If cursor is outside the 3D viewport rect, it's over Timeline / Visuals / MenuBar
        float mx = ReplayUI.getIO().getMousePosX();
        float my = ReplayUI.getIO().getMousePosY();
        if (mx < ReplayUI.frameX || mx > ReplayUI.frameX + ReplayUI.frameWidth
            || my < ReplayUI.frameY || my > ReplayUI.frameY + ReplayUI.frameHeight) {
            return true;
        }
        // Even inside the viewport rect, a floating Flashback window may be hovered
        return ReplayUI.getIO().getWantCaptureMouse() && !ReplayUI.isFrameHoveredPublic();
    }

    /** Writes [frameX, frameY, frameWidth, frameHeight] in window/ImGui screen coords. */
    public static void getViewportRect(float[] out4) {
        if (out4 == null || out4.length < 4) return;
        out4[0] = ReplayUI.frameX;
        out4[1] = ReplayUI.frameY;
        out4[2] = ReplayUI.frameWidth;
        out4[3] = ReplayUI.frameHeight;
    }

    public static float getCameraRollDeg() {
        EditorState state = EditorStateManager.getCurrent();
        if (state != null && state.replayVisuals.overrideRoll) {
            return state.replayVisuals.overrideRollAmount;
        }
        return 0f;
    }

    public static int getCurrentReplayTick() {
        ReplayServer server = Flashback.getReplayServer();
        return server != null ? server.getReplayTick() : -1;
    }

    public static boolean isLightTracked(String lightUid) {
        if (lightUid == null || lightUid.isEmpty()) return false;
        EditorState state = EditorStateManager.getCurrent();
        if (state == null) return false;
        long stamp = state.acquireRead();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            for (KeyframeTrack track : scene.keyframeTracks) {
                if (track.keyframeType == LightKeyframeType.INSTANCE && lightUid.equals(track.targetLightUid)) {
                    return true;
                }
            }
            return false;
        } finally {
            state.release(stamp);
        }
    }

    public static boolean hasKeyframeAtCurrentTick(String lightUid) {
        if (lightUid == null || lightUid.isEmpty()) return false;
        int tick = getCurrentReplayTick();
        if (tick < 0) return false;
        EditorState state = EditorStateManager.getCurrent();
        if (state == null) return false;
        long stamp = state.acquireRead();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            for (KeyframeTrack track : scene.keyframeTracks) {
                if (track.keyframeType == LightKeyframeType.INSTANCE && lightUid.equals(track.targetLightUid)) {
                    if (track.keyframesByTick.containsKey(tick)) {
                        return true;
                    }
                }
            }
            return false;
        } finally {
            state.release(stamp);
        }
    }

    /**
     * Stamps a {@link LightKeyframe} at the current replay tick for the given light.
     * Reuses the existing track bound to {@code uid} or creates a new track automatically.
     */
    public static boolean keyframeLight(String uid, String name, String cookie,
                                        double[] pos3, float[] floats18, int flags) {
        ReplayServer server = Flashback.getReplayServer();
        EditorState state = EditorStateManager.getCurrent();
        if (server == null || state == null) return false;

        LightKeyframeData data = LightKeyframeData.unpack(uid, name, cookie, pos3, floats18, flags);
        int tick = server.getReplayTick();

        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            int trackIndex = -1;
            for (int i = 0; i < scene.keyframeTracks.size(); i++) {
                KeyframeTrack track = scene.keyframeTracks.get(i);
                if (track.keyframeType == LightKeyframeType.INSTANCE && data.uid.equals(track.targetLightUid)) {
                    trackIndex = i;
                    break;
                }
            }

            if (trackIndex < 0) {
                trackIndex = scene.keyframeTracks.size();
                List<EditorSceneHistoryAction> undo = new ArrayList<>();
                List<EditorSceneHistoryAction> redo = new ArrayList<>();
                undo.add(new EditorSceneHistoryAction.RemoveTrack(LightKeyframeType.INSTANCE, trackIndex));
                redo.add(new EditorSceneHistoryAction.AddTrack(LightKeyframeType.INSTANCE, trackIndex));
                scene.push(new EditorSceneHistoryEntry(undo, redo, "Created Light track: " + data.name));

                KeyframeTrack created = scene.keyframeTracks.get(trackIndex);
                created.targetLightUid = data.uid;
                created.customName = data.name;
                created.customColour = LightKeyframeData.rgbToAbgr(data.r, data.g, data.b);
            }

            scene.setKeyframe(trackIndex, tick, new LightKeyframe(data));
            upsertBaseLight(state, data);
            state.markDirty();
        } finally {
            state.release(stamp);
        }

        ReplayUI.setInfoOverlayShort("Keyframed light \"" + data.name + "\" at tick " + tick);
        return true;
    }

    /**
     * Stamps a {@link LightGlobalsKeyframe} at the current replay tick with all global settings.
     */
    public static boolean keyframeGlobalSettings(float[] floats16, int[] ints8, int flags) {
        ReplayServer server = Flashback.getReplayServer();
        EditorState state = EditorStateManager.getCurrent();
        if (server == null || state == null) return false;

        GlobalLightSettingsData data = GlobalLightSettingsData.unpack(floats16, ints8, flags);
        int tick = server.getReplayTick();

        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            int trackIndex = -1;
            for (int i = 0; i < scene.keyframeTracks.size(); i++) {
                KeyframeTrack track = scene.keyframeTracks.get(i);
                if (track.keyframeType == LightGlobalsKeyframeType.INSTANCE) {
                    trackIndex = i;
                    break;
                }
            }

            if (trackIndex < 0) {
                trackIndex = scene.keyframeTracks.size();
                List<EditorSceneHistoryAction> undo = new ArrayList<>();
                List<EditorSceneHistoryAction> redo = new ArrayList<>();
                undo.add(new EditorSceneHistoryAction.RemoveTrack(LightGlobalsKeyframeType.INSTANCE, trackIndex));
                redo.add(new EditorSceneHistoryAction.AddTrack(LightGlobalsKeyframeType.INSTANCE, trackIndex));
                scene.push(new EditorSceneHistoryEntry(undo, redo, "Created Light Settings track"));
            }

            scene.setKeyframe(trackIndex, tick, new LightGlobalsKeyframe(data));
            state.baseLightGlobals = data.copy();
            state.markDirty();
        } finally {
            state.release(stamp);
        }

        ReplayUI.setInfoOverlayShort("Keyframed light settings at tick " + tick);
        return true;
    }

    /**
     * Persists the live {@code LightScene} + {@code LightConfig} globals into Flashback's
     * current {@link EditorState} so they are saved alongside the replay.
     */
    public static void syncSceneLights(List<Object[]> packedLights, float[] globalFloats, int[] globalInts, int globalFlags) {
        if (!Flashback.isInReplay() || Flashback.isExporting()) return;
        EditorState state = EditorStateManager.getCurrent();
        if (state == null) return;

        List<LightKeyframeData> list = new ArrayList<>();
        if (packedLights != null) {
            for (Object[] tuple : packedLights) {
                LightKeyframeData d = LightKeyframeData.unpackTuple(tuple);
                if (d != null) list.add(d);
            }
        }
        GlobalLightSettingsData globals = (globalFloats != null && globalInts != null)
            ? GlobalLightSettingsData.unpack(globalFloats, globalInts, globalFlags)
            : null;

        long stamp = state.acquireWrite();
        try {
            state.baseLights = list;
            if (globals != null) {
                state.baseLightGlobals = globals;
            }
            state.markDirty();
        } finally {
            state.release(stamp);
        }
    }

    public static void renameLightTrack(String lightUid, String oldName, String newName) {
        if (lightUid == null || lightUid.isEmpty() || newName == null || newName.isEmpty()) return;
        EditorState state = EditorStateManager.getCurrent();
        if (state == null) return;
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            for (KeyframeTrack track : scene.keyframeTracks) {
                if (track.keyframeType == LightKeyframeType.INSTANCE && lightUid.equals(track.targetLightUid)) {
                    if (track.customName == null || track.customName.equals(oldName)) {
                        track.customName = newName;
                        state.markDirty();
                    }
                }
            }
        } finally {
            state.release(stamp);
        }
    }

    private static void upsertBaseLight(EditorState state, LightKeyframeData data) {
        if (state.baseLights == null) {
            state.baseLights = new ArrayList<>();
        }
        for (int i = 0; i < state.baseLights.size(); i++) {
            LightKeyframeData existing = state.baseLights.get(i);
            if (existing != null && data.uid.equals(existing.uid)) {
                state.baseLights.set(i, data.copy());
                return;
            }
        }
        state.baseLights.add(data.copy());
    }
}
