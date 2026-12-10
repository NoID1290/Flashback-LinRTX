package com.moulberry.flashback.compat.irlights;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.textures.GpuTexture;
import com.moulberry.flashback.Flashback;
import net.fabricmc.loader.api.FabricLoader;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Soft reflection bridge from Flashback to {@code irl-redactor}'s
 * {@code org.qualet.irlredactor.flashback.FlashbackLightApi}.
 *
 * <p>Safe when {@code irl-redactor} is absent: every method degrades to a cheap no-op.</p>
 */
public final class IrlLightsCompat {

    private static final boolean MOD_LOADED = FabricLoader.getInstance().isModLoaded("irl-redactor");

    private static boolean resolved = false;
    private static boolean available = false;

    private static Method mIsEditorVisible;
    private static Method mSetEditorVisible;
    private static Method mToggleEditorVisible;
    private static Method mWantsMouse;
    private static Method mWantsKeyboard;
    private static Method mIsDispatchingGlfw;

    private static Method mOnGlfwMouseButton;
    private static Method mOnGlfwScroll;
    private static Method mOnGlfwKey;
    private static Method mOnGlfwChar;
    private static Method mOnGlfwCursorPos;

    private static Method mRenderOverlayOnTarget;

    private static Method mGetSceneLightsPacked;
    private static Method mGetSelectedLightPacked;
    private static Method mGetLightByUidPacked;
    private static Method mSelectLightByUid;
    private static Method mCreateLightPacked;
    private static Method mApplyLightState;

    private static Method mCaptureGlobalSettingsPacked;
    private static Method mApplyGlobalSettings;

    private static Method mOnEnterReplay;
    private static Method mOnExitReplay;

    private IrlLightsCompat() {}

    public static boolean isLoaded() {
        if (!MOD_LOADED) return false;
        resolve();
        return available;
    }

    private static void resolve() {
        if (resolved) return;
        resolved = true;
        try {
            Class<?> api = Class.forName("org.qualet.irlredactor.flashback.FlashbackLightApi");
            mIsEditorVisible = api.getMethod("isEditorVisible");
            mSetEditorVisible = api.getMethod("setEditorVisible", boolean.class);
            mToggleEditorVisible = api.getMethod("toggleEditorVisible");
            mWantsMouse = api.getMethod("wantsMouse");
            mWantsKeyboard = api.getMethod("wantsKeyboard");
            mIsDispatchingGlfw = api.getMethod("isDispatchingGlfwCallback");

            mOnGlfwMouseButton = api.getMethod("onGlfwMouseButton", long.class, int.class, int.class, int.class);
            mOnGlfwScroll = api.getMethod("onGlfwScroll", long.class, double.class, double.class);
            mOnGlfwKey = api.getMethod("onGlfwKey", long.class, int.class, int.class, int.class, int.class);
            mOnGlfwChar = api.getMethod("onGlfwChar", long.class, int.class);
            mOnGlfwCursorPos = api.getMethod("onGlfwCursorPos", long.class, double.class, double.class);

            mRenderOverlayOnTarget = api.getMethod("renderOverlayOnTarget", int.class, int.class, int.class);

            mGetSceneLightsPacked = api.getMethod("getSceneLightsPacked");
            mGetSelectedLightPacked = api.getMethod("getSelectedLightPacked");
            mGetLightByUidPacked = api.getMethod("getLightByUidPacked", String.class);
            mSelectLightByUid = api.getMethod("selectLightByUid", String.class);
            mCreateLightPacked = api.getMethod("createLightPacked", boolean.class);
            mApplyLightState = api.getMethod("applyLightState",
                String.class, String.class, String.class, double[].class, float[].class, int.class);

            mCaptureGlobalSettingsPacked = api.getMethod("captureGlobalSettingsPacked", float[].class, int[].class);
            mApplyGlobalSettings = api.getMethod("applyGlobalSettings", float[].class, int[].class, int.class);

            mOnEnterReplay = api.getMethod("onEnterReplay",
                String.class, List.class, float[].class, int[].class, int.class, boolean.class);
            mOnExitReplay = api.getMethod("onExitReplay");

            available = true;
            Flashback.LOGGER.info("IRLights (irl-redactor) detected. Enabling full Flashback light keyframe integration.");
        } catch (Throwable t) {
            available = false;
            Flashback.LOGGER.warn("irl-redactor is loaded, but FlashbackLightApi could not be resolved: {}", t.toString());
        }
    }

    public static boolean isEditorVisible() {
        if (!isLoaded()) return false;
        try {
            return Boolean.TRUE.equals(mIsEditorVisible.invoke(null));
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setEditorVisible(boolean visible) {
        if (!isLoaded()) return;
        try {
            mSetEditorVisible.invoke(null, visible);
        } catch (Throwable ignored) {}
    }

    public static void toggleEditorVisible() {
        if (!isLoaded()) return;
        try {
            mToggleEditorVisible.invoke(null);
        } catch (Throwable ignored) {}
    }

    public static boolean wantsMouse() {
        if (!isLoaded()) return false;
        try {
            return Boolean.TRUE.equals(mWantsMouse.invoke(null));
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean wantsKeyboard() {
        if (!isLoaded()) return false;
        try {
            return Boolean.TRUE.equals(mWantsKeyboard.invoke(null));
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isDispatchingGlfwCallback() {
        if (!isLoaded()) return false;
        try {
            return Boolean.TRUE.equals(mIsDispatchingGlfw.invoke(null));
        } catch (Throwable t) {
            return false;
        }
    }

    public static void forwardMouseButton(long window, int button, int action, int mods) {
        if (!isLoaded()) return;
        try {
            mOnGlfwMouseButton.invoke(null, window, button, action, mods);
        } catch (Throwable ignored) {}
    }

    public static void forwardScroll(long window, double xoff, double yoff) {
        if (!isLoaded()) return;
        try {
            mOnGlfwScroll.invoke(null, window, xoff, yoff);
        } catch (Throwable ignored) {}
    }

    public static void forwardKey(long window, int key, int scancode, int action, int mods) {
        if (!isLoaded()) return;
        try {
            mOnGlfwKey.invoke(null, window, key, scancode, action, mods);
        } catch (Throwable ignored) {}
    }

    public static void forwardChar(long window, int codepoint) {
        if (!isLoaded()) return;
        try {
            mOnGlfwChar.invoke(null, window, codepoint);
        } catch (Throwable ignored) {}
    }

    public static void forwardCursorPos(long window, double xpos, double ypos) {
        if (!isLoaded()) return;
        try {
            mOnGlfwCursorPos.invoke(null, window, xpos, ypos);
        } catch (Throwable ignored) {}
    }

    public static void renderOverlay(RenderTarget target) {
        if (!isLoaded() || target == null || Flashback.isExporting()) return;
        GpuTexture colorTex = target.getColorTexture();
        if (!(colorTex instanceof GlTexture glTex) || glTex.glId() <= 0 || glTex.isClosed()) {
            return;
        }
        try {
            mRenderOverlayOnTarget.invoke(null, glTex.glId(), target.width, target.height);
        } catch (Throwable t) {
            Flashback.LOGGER.debug("Failed rendering IRLights overlay", t);
        }
    }

    @SuppressWarnings("unchecked")
    public static List<LightKeyframeData> getSceneLights() {
        if (!isLoaded()) return Collections.emptyList();
        try {
            List<Object[]> packed = (List<Object[]>) mGetSceneLightsPacked.invoke(null);
            if (packed == null || packed.isEmpty()) return Collections.emptyList();
            List<LightKeyframeData> out = new ArrayList<>(packed.size());
            for (Object[] tuple : packed) {
                LightKeyframeData d = LightKeyframeData.unpackTuple(tuple);
                if (d != null) out.add(d);
            }
            return out;
        } catch (Throwable t) {
            return Collections.emptyList();
        }
    }

    public static @Nullable LightKeyframeData getSelectedLight() {
        if (!isLoaded()) return null;
        try {
            Object[] tuple = (Object[]) mGetSelectedLightPacked.invoke(null);
            return LightKeyframeData.unpackTuple(tuple);
        } catch (Throwable t) {
            return null;
        }
    }

    public static @Nullable LightKeyframeData getLightByUid(String uid) {
        if (!isLoaded() || uid == null || uid.isEmpty()) return null;
        try {
            Object[] tuple = (Object[]) mGetLightByUidPacked.invoke(null, uid);
            return LightKeyframeData.unpackTuple(tuple);
        } catch (Throwable t) {
            return null;
        }
    }

    public static void selectLightByUid(String uid) {
        if (!isLoaded() || uid == null || uid.isEmpty()) return;
        try {
            mSelectLightByUid.invoke(null, uid);
        } catch (Throwable ignored) {}
    }

    public static @Nullable LightKeyframeData createLight(boolean isSpot) {
        if (!isLoaded()) return null;
        try {
            Object[] tuple = (Object[]) mCreateLightPacked.invoke(null, isSpot);
            return LightKeyframeData.unpackTuple(tuple);
        } catch (Throwable t) {
            return null;
        }
    }

    public static void applyLightState(LightKeyframeData data) {
        if (!isLoaded() || data == null) return;
        try {
            mApplyLightState.invoke(null,
                data.uid,
                data.name,
                data.cookie != null ? data.cookie : "",
                data.packPos(),
                data.packFloats(),
                data.packFlags());
        } catch (Throwable ignored) {}
    }

    public static GlobalLightSettingsData captureGlobalSettings() {
        if (!isLoaded()) return new GlobalLightSettingsData();
        try {
            float[] floats = new float[GlobalLightSettingsData.FLOAT_COUNT];
            int[] ints = new int[GlobalLightSettingsData.INT_COUNT];
            int flags = (Integer) mCaptureGlobalSettingsPacked.invoke(null, floats, ints);
            return GlobalLightSettingsData.unpack(floats, ints, flags);
        } catch (Throwable t) {
            return new GlobalLightSettingsData();
        }
    }

    public static void applyGlobalSettings(GlobalLightSettingsData data) {
        if (!isLoaded() || data == null) return;
        try {
            mApplyGlobalSettings.invoke(null, data.packFloats(), data.packInts(), data.packFlags());
        } catch (Throwable ignored) {}
    }

    public static void onEnterReplay(@Nullable UUID replayUuid, @Nullable List<LightKeyframeData> baseLights,
                                     @Nullable GlobalLightSettingsData baseGlobals) {
        if (!isLoaded()) return;
        try {
            List<Object[]> packed = new ArrayList<>();
            if (baseLights != null) {
                for (LightKeyframeData d : baseLights) {
                    if (d != null) {
                        packed.add(d.packTuple());
                    }
                }
            }
            boolean hasGlobals = baseGlobals != null;
            float[] gFloats = hasGlobals ? baseGlobals.packFloats() : null;
            int[] gInts = hasGlobals ? baseGlobals.packInts() : null;
            int gFlags = hasGlobals ? baseGlobals.packFlags() : 0;
            mOnEnterReplay.invoke(null,
                replayUuid != null ? replayUuid.toString() : "",
                packed, gFloats, gInts, gFlags, hasGlobals);
        } catch (Throwable t) {
            Flashback.LOGGER.warn("Failed notifying IRLights of replay enter", t);
        }
    }

    public static void onExitReplay() {
        if (!isLoaded()) return;
        try {
            mOnExitReplay.invoke(null);
        } catch (Throwable ignored) {}
    }
}
