package com.moulberry.flashback.keyframe.impl;

import com.google.common.collect.Maps;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import com.moulberry.flashback.compat.irlights.GlobalLightSettingsData;
import com.moulberry.flashback.compat.irlights.IrlLightsCompat;
import com.moulberry.flashback.editor.ui.ImGuiHelper;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.change.KeyframeChangeLightGlobals;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import com.moulberry.flashback.keyframe.types.LightGlobalsKeyframeType;
import com.moulberry.flashback.spline.CatmullRom;
import com.moulberry.flashback.spline.Hermite;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiTreeNodeFlags;
import net.minecraft.client.resources.language.I18n;

import java.lang.reflect.Type;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Global lighting settings keyframe covering ALL global IRL-editor properties
 * (Volumetrics, Shadows, Fresnel Outline, and Auto Block-Lights).
 */
public class LightGlobalsKeyframe extends Keyframe {

    public GlobalLightSettingsData data;

    public LightGlobalsKeyframe(GlobalLightSettingsData data) {
        this(data, InterpolationType.getDefault());
    }

    public LightGlobalsKeyframe(GlobalLightSettingsData data, InterpolationType interpolationType) {
        super(interpolationType);
        this.data = data != null ? data.copy() : new GlobalLightSettingsData();
    }

    @Override
    public KeyframeType<?> keyframeType() {
        return LightGlobalsKeyframeType.INSTANCE;
    }

    @Override
    public Keyframe copy() {
        return new LightGlobalsKeyframe(this.data.copy(), this.interpolationType());
    }

    @Override
    public void renderEditKeyframe(Consumer<Consumer<Keyframe>> update) {
        GlobalLightSettingsData d = this.data;

        if (IrlLightsCompat.isLoaded()) {
            if (ImGui.button(I18n.get("flashback.light_globals.copy_from_live") + "##SyncGlobals")) {
                GlobalLightSettingsData snap = IrlLightsCompat.captureGlobalSettings();
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data = snap.copy());
            }
            ImGui.separator();
        }

        // Volumetrics
        if (ImGui.collapsingHeader(I18n.get("flashback.light.section.volumetrics") + "##GVol", ImGuiTreeNodeFlags.DefaultOpen)) {
            float[] f = new float[1];
            int[] iv = new int[1];

            f[0] = d.vlIntensity;
            if (ImGui.sliderFloat("VL Intensity##GVLInt", f, 0f, 5f)) {
                float val = Math.max(0f, f[0]);
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.vlIntensity = val);
            }
            f[0] = d.vlMaxDist;
            if (ImGui.sliderFloat("VL Max Dist##GVLDist", f, 16f, 256f)) {
                float val = f[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.vlMaxDist = val);
            }
            iv[0] = d.vlSteps;
            if (ImGui.sliderInt("VL Steps##GVLSteps", iv, 8, 64)) {
                int val = iv[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.vlSteps = val);
            }
            f[0] = d.vlTipBoost;
            if (ImGui.sliderFloat("VL Tip Boost##GVLTipB", f, 0f, 4f)) {
                float val = f[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.vlTipBoost = val);
            }
            f[0] = d.vlTipRadius;
            if (ImGui.sliderFloat("VL Tip Radius##GVLTipR", f, 0.5f, 4f)) {
                float val = f[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.vlTipRadius = val);
            }
            if (ImGui.checkbox("VL Shadows##GVLShad", d.vlShadows)) {
                boolean next = !d.vlShadows;
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.vlShadows = next);
            }
            iv[0] = d.vlShadowStride;
            if (ImGui.sliderInt("VL Shadow Stride##GVLSStr", iv, 1, 4)) {
                int val = iv[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.vlShadowStride = val);
            }
            if (ImGui.checkbox("VL Noise##GVLNoise", d.vlNoise)) {
                boolean next = !d.vlNoise;
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.vlNoise = next);
            }
            f[0] = d.vlNoiseAmount;
            if (ImGui.sliderFloat("VL Noise Amount##GVLNAmt", f, 0f, 1f)) {
                float val = f[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.vlNoiseAmount = val);
            }
            f[0] = d.vlNoiseScale;
            if (ImGui.sliderFloat("VL Noise Scale##GVLNScl", f, 0.5f, 6f)) {
                float val = f[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.vlNoiseScale = val);
            }
            f[0] = d.vlNoiseSpeed;
            if (ImGui.sliderFloat("VL Noise Speed##GVLNSpd", f, 0f, 3f)) {
                float val = Math.round(f[0] * 4f) / 4f;
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.vlNoiseSpeed = val);
            }
            f[0] = d.vlNoiseMorph;
            if (ImGui.sliderFloat("VL Noise Morph##GVLNMrp", f, 0f, 3f)) {
                float val = Math.round(f[0] * 4f) / 4f;
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.vlNoiseMorph = val);
            }
            iv[0] = d.vlNoiseStride;
            if (ImGui.sliderInt("VL Noise Stride##GVLNStr", iv, 1, 4)) {
                int val = iv[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.vlNoiseStride = val);
            }
            if (ImGui.checkbox("Temporal Dither##GVLTempD", d.vlDitherTemporal)) {
                boolean next = !d.vlDitherTemporal;
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.vlDitherTemporal = next);
            }
        }

        // Shadows
        if (ImGui.collapsingHeader(I18n.get("flashback.light.section.shadows") + "##GShad")) {
            if (ImGui.checkbox("Shadows Live##GShadLive", d.shadowsLive)) {
                boolean next = !d.shadowsLive;
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.shadowsLive = next);
            }
            float[] f = new float[]{ d.shadowSoftness };
            if (ImGui.sliderFloat("Shadow Softness##GShadSoft", f, 0f, 0.8f)) {
                float val = f[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.shadowSoftness = val);
            }
            if (ImGui.checkbox("Block Shadows##GShadBlk", d.shadowBlocks)) {
                boolean next = !d.shadowBlocks;
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.shadowBlocks = next);
            }
            int[] iv = new int[]{ d.shadowBlockRadius };
            if (ImGui.sliderInt("Block Shadow Radius##GShadRad", iv, 4, 64)) {
                int val = iv[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.shadowBlockRadius = val);
            }
        }

        // Outline
        if (ImGui.collapsingHeader(I18n.get("flashback.light_globals.section.outline") + "##GOut")) {
            if (ImGui.checkbox("Outline##GOutline", d.outline)) {
                boolean next = !d.outline;
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.outline = next);
            }
            int[] tgt = new int[]{ d.outlineTarget };
            if (ImGuiHelper.combo("Outline Target##GOutTgt", tgt, new String[]{ "ALL", "ENTITIES", "BLOCKS" })) {
                int val = tgt[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.outlineTarget = val);
            }
            float[] f = new float[1];
            f[0] = d.outlineStrength;
            if (ImGui.sliderFloat("Outline Strength##GOutStr", f, 0f, 3f)) {
                float val = f[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.outlineStrength = val);
            }
            int[] iv = new int[]{ d.outlinePixelSize };
            if (ImGui.sliderInt("Outline Thickness##GOutPx", iv, 1, 6)) {
                int val = iv[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.outlinePixelSize = val);
            }
            f[0] = d.outlineFresnelPower;
            if (ImGui.sliderFloat("Fresnel Power##GOutFr", f, 1f, 4f)) {
                float val = f[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.outlineFresnelPower = val);
            }
            f[0] = d.outlineBack;
            if (ImGui.sliderFloat("Backlight Rim##GOutBk", f, 0f, 2f)) {
                float val = f[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.outlineBack = val);
            }
            if (ImGui.checkbox("Front Catch-Light##GOutFrOn", d.outlineFront)) {
                boolean next = !d.outlineFront;
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.outlineFront = next);
            }
            f[0] = d.outlineFrontStrength;
            if (ImGui.sliderFloat("Front Strength##GOutFrStr", f, 0f, 1.5f)) {
                float val = f[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.outlineFrontStrength = val);
            }
            if (ImGui.checkbox("Inner Glow##GOutGlOn", d.outlineGlow)) {
                boolean next = !d.outlineGlow;
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.outlineGlow = next);
            }
            f[0] = d.outlineGlowStrength;
            if (ImGui.sliderFloat("Glow Strength##GOutGlStr", f, 0f, 0.75f)) {
                float val = f[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.outlineGlowStrength = val);
            }
        }

        // Auto Block-Lights
        if (ImGui.collapsingHeader(I18n.get("flashback.light_globals.section.auto_lights") + "##GAuto")) {
            if (ImGui.checkbox("Auto Block-Lights##GAutoOn", d.autoLights)) {
                boolean next = !d.autoLights;
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.autoLights = next);
            }
            if (ImGui.checkbox("Auto Shadows##GAutoShad", d.autoLightShadows)) {
                boolean next = !d.autoLightShadows;
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.autoLightShadows = next);
            }
            if (ImGui.checkbox("Auto Culling##GAutoCull", d.autoLightCulling)) {
                boolean next = !d.autoLightCulling;
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.autoLightCulling = next);
            }
            float[] f = new float[]{ d.autoLightIntensity };
            if (ImGui.sliderFloat("Auto Intensity##GAutoInt", f, 0f, 5f)) {
                float val = f[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.autoLightIntensity = val);
            }
            f[0] = d.autoLightReach;
            if (ImGui.sliderFloat("Auto Reach##GAutoRch", f, 0.2f, 4f)) {
                float val = f[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.autoLightReach = val);
            }
            int[] iv = new int[]{ d.autoLightRadius };
            if (ImGui.sliderInt("Auto Scan Radius##GAutoRad", iv, 8, 96)) {
                int val = iv[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.autoLightRadius = val);
            }
            iv[0] = d.autoLightMax;
            if (ImGui.sliderInt("Auto Max Lights##GAutoMax", iv, 0, 256)) {
                int val = iv[0];
                update.accept(kf -> ((LightGlobalsKeyframe) kf).data.autoLightMax = val);
            }
        }
    }

    @Override
    public KeyframeChange createChange() {
        return new KeyframeChangeLightGlobals(this.data.copy());
    }

    @Override
    public KeyframeChange createSmoothInterpolatedChange(Keyframe p1, Keyframe p2, Keyframe p3,
                                                         float t0, float t1, float t2, float t3, float amount) {
        GlobalLightSettingsData d0 = this.data;
        GlobalLightSettingsData d1 = ((LightGlobalsKeyframe) p1).data;
        GlobalLightSettingsData d2 = ((LightGlobalsKeyframe) p2).data;
        GlobalLightSettingsData d3 = ((LightGlobalsKeyframe) p3).data;

        float time1 = t1 - t0;
        float time2 = t2 - t0;
        float time3 = t3 - t0;

        GlobalLightSettingsData out = d1.copy();
        out.vlIntensity = CatmullRom.value(d0.vlIntensity, d1.vlIntensity, d2.vlIntensity, d3.vlIntensity, time1, time2, time3, amount);
        out.vlMaxDist = CatmullRom.value(d0.vlMaxDist, d1.vlMaxDist, d2.vlMaxDist, d3.vlMaxDist, time1, time2, time3, amount);
        out.vlTipBoost = CatmullRom.value(d0.vlTipBoost, d1.vlTipBoost, d2.vlTipBoost, d3.vlTipBoost, time1, time2, time3, amount);
        out.vlTipRadius = CatmullRom.value(d0.vlTipRadius, d1.vlTipRadius, d2.vlTipRadius, d3.vlTipRadius, time1, time2, time3, amount);
        out.vlNoiseAmount = CatmullRom.value(d0.vlNoiseAmount, d1.vlNoiseAmount, d2.vlNoiseAmount, d3.vlNoiseAmount, time1, time2, time3, amount);
        out.vlNoiseScale = CatmullRom.value(d0.vlNoiseScale, d1.vlNoiseScale, d2.vlNoiseScale, d3.vlNoiseScale, time1, time2, time3, amount);
        out.vlNoiseSpeed = CatmullRom.value(d0.vlNoiseSpeed, d1.vlNoiseSpeed, d2.vlNoiseSpeed, d3.vlNoiseSpeed, time1, time2, time3, amount);
        out.vlNoiseMorph = CatmullRom.value(d0.vlNoiseMorph, d1.vlNoiseMorph, d2.vlNoiseMorph, d3.vlNoiseMorph, time1, time2, time3, amount);
        out.vlSteps = Math.round(CatmullRom.value(d0.vlSteps, d1.vlSteps, d2.vlSteps, d3.vlSteps, time1, time2, time3, amount));
        out.vlShadowStride = Math.round(CatmullRom.value(d0.vlShadowStride, d1.vlShadowStride, d2.vlShadowStride, d3.vlShadowStride, time1, time2, time3, amount));
        out.vlNoiseStride = Math.round(CatmullRom.value(d0.vlNoiseStride, d1.vlNoiseStride, d2.vlNoiseStride, d3.vlNoiseStride, time1, time2, time3, amount));

        out.shadowSoftness = CatmullRom.value(d0.shadowSoftness, d1.shadowSoftness, d2.shadowSoftness, d3.shadowSoftness, time1, time2, time3, amount);
        out.shadowBlockRadius = Math.round(CatmullRom.value(d0.shadowBlockRadius, d1.shadowBlockRadius, d2.shadowBlockRadius, d3.shadowBlockRadius, time1, time2, time3, amount));

        out.outlineStrength = CatmullRom.value(d0.outlineStrength, d1.outlineStrength, d2.outlineStrength, d3.outlineStrength, time1, time2, time3, amount);
        out.outlinePixelSize = Math.round(CatmullRom.value(d0.outlinePixelSize, d1.outlinePixelSize, d2.outlinePixelSize, d3.outlinePixelSize, time1, time2, time3, amount));
        out.outlineFresnelPower = CatmullRom.value(d0.outlineFresnelPower, d1.outlineFresnelPower, d2.outlineFresnelPower, d3.outlineFresnelPower, time1, time2, time3, amount);
        out.outlineBack = CatmullRom.value(d0.outlineBack, d1.outlineBack, d2.outlineBack, d3.outlineBack, time1, time2, time3, amount);
        out.outlineFrontStrength = CatmullRom.value(d0.outlineFrontStrength, d1.outlineFrontStrength, d2.outlineFrontStrength, d3.outlineFrontStrength, time1, time2, time3, amount);
        out.outlineGlowStrength = CatmullRom.value(d0.outlineGlowStrength, d1.outlineGlowStrength, d2.outlineGlowStrength, d3.outlineGlowStrength, time1, time2, time3, amount);

        out.autoLightIntensity = CatmullRom.value(d0.autoLightIntensity, d1.autoLightIntensity, d2.autoLightIntensity, d3.autoLightIntensity, time1, time2, time3, amount);
        out.autoLightReach = CatmullRom.value(d0.autoLightReach, d1.autoLightReach, d2.autoLightReach, d3.autoLightReach, time1, time2, time3, amount);
        out.autoLightRadius = Math.round(CatmullRom.value(d0.autoLightRadius, d1.autoLightRadius, d2.autoLightRadius, d3.autoLightRadius, time1, time2, time3, amount));
        out.autoLightMax = Math.round(CatmullRom.value(d0.autoLightMax, d1.autoLightMax, d2.autoLightMax, d3.autoLightMax, time1, time2, time3, amount));

        GlobalLightSettingsData discrete = amount >= 1.0f ? d2 : d1;
        out.vlShadows = discrete.vlShadows;
        out.vlNoise = discrete.vlNoise;
        out.vlBlueNoise = discrete.vlBlueNoise;
        out.vlDitherTemporal = discrete.vlDitherTemporal;
        out.vlClusterCull = discrete.vlClusterCull;
        out.vlShadowHiz = discrete.vlShadowHiz;
        out.shadowsLive = discrete.shadowsLive;
        out.shadowBlocks = discrete.shadowBlocks;
        out.outline = discrete.outline;
        out.outlineTarget = discrete.outlineTarget;
        out.outlineFront = discrete.outlineFront;
        out.outlineGlow = discrete.outlineGlow;
        out.autoLights = discrete.autoLights;
        out.autoLightCulling = discrete.autoLightCulling;
        out.autoLightShadows = discrete.autoLightShadows;

        out.sanitize();
        return new KeyframeChangeLightGlobals(out);
    }

    @Override
    public KeyframeChange createHermiteInterpolatedChange(Map<Float, Keyframe> keyframes, float tick) {
        GlobalLightSettingsData out = this.data.copy();
        out.vlIntensity = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.vlIntensity), tick);
        out.vlMaxDist = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.vlMaxDist), tick);
        out.vlTipBoost = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.vlTipBoost), tick);
        out.vlTipRadius = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.vlTipRadius), tick);
        out.vlNoiseAmount = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.vlNoiseAmount), tick);
        out.vlNoiseScale = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.vlNoiseScale), tick);
        out.vlNoiseSpeed = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.vlNoiseSpeed), tick);
        out.vlNoiseMorph = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.vlNoiseMorph), tick);
        out.vlSteps = (int) Math.round(Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.vlSteps), tick));
        out.vlShadowStride = (int) Math.round(Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.vlShadowStride), tick));
        out.vlNoiseStride = (int) Math.round(Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.vlNoiseStride), tick));

        out.shadowSoftness = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.shadowSoftness), tick);
        out.shadowBlockRadius = (int) Math.round(Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.shadowBlockRadius), tick));

        out.outlineStrength = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.outlineStrength), tick);
        out.outlinePixelSize = (int) Math.round(Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.outlinePixelSize), tick));
        out.outlineFresnelPower = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.outlineFresnelPower), tick);
        out.outlineBack = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.outlineBack), tick);
        out.outlineFrontStrength = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.outlineFrontStrength), tick);
        out.outlineGlowStrength = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.outlineGlowStrength), tick);

        out.autoLightIntensity = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.autoLightIntensity), tick);
        out.autoLightReach = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.autoLightReach), tick);
        out.autoLightRadius = (int) Math.round(Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.autoLightRadius), tick));
        out.autoLightMax = (int) Math.round(Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightGlobalsKeyframe) k).data.autoLightMax), tick));

        out.sanitize();
        return new KeyframeChangeLightGlobals(out);
    }

    public static class TypeAdapter implements JsonSerializer<LightGlobalsKeyframe>, JsonDeserializer<LightGlobalsKeyframe> {
        @Override
        public LightGlobalsKeyframe deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) throws JsonParseException {
            JsonObject o = json.getAsJsonObject();
            GlobalLightSettingsData data = context.deserialize(o.get("data"), GlobalLightSettingsData.class);
            InterpolationType interp = context.deserialize(o.get("interpolation_type"), InterpolationType.class);
            return new LightGlobalsKeyframe(data, interp);
        }

        @Override
        public JsonElement serialize(LightGlobalsKeyframe src, Type typeOfSrc, JsonSerializationContext context) {
            JsonObject o = new JsonObject();
            o.addProperty("type", "irl_light_globals");
            o.add("data", context.serialize(src.data, GlobalLightSettingsData.class));
            o.add("interpolation_type", context.serialize(src.interpolationType()));
            return o;
        }
    }
}
