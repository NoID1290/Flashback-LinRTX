package com.moulberry.flashback.compat.irlights;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import com.moulberry.flashback.Interpolation;

import java.lang.reflect.Type;

/**
 * Pure-Java snapshot of all live global IRL-editor lighting settings
 * (Global Volumetrics, Global Shadows, Fresnel Outline, and Auto Block-Lights).
 */
public class GlobalLightSettingsData {

    public static final int FLOAT_COUNT = 16;
    public static final int INT_COUNT = 8;

    public static final int FLAG_VL_SHADOWS        = 1 << 0;
    public static final int FLAG_VL_NOISE          = 1 << 1;
    public static final int FLAG_VL_BLUE_NOISE     = 1 << 2;
    public static final int FLAG_VL_DITHER_TEMP    = 1 << 3;
    public static final int FLAG_VL_CLUSTER_CULL   = 1 << 4;
    public static final int FLAG_VL_SHADOW_HIZ     = 1 << 5;
    public static final int FLAG_SHADOWS_LIVE      = 1 << 6;
    public static final int FLAG_SHADOW_BLOCKS     = 1 << 7;
    public static final int FLAG_OUTLINE           = 1 << 8;
    public static final int FLAG_OUTLINE_FRONT     = 1 << 9;
    public static final int FLAG_OUTLINE_GLOW      = 1 << 10;
    public static final int FLAG_AUTO_LIGHTS       = 1 << 11;
    public static final int FLAG_AUTO_CULLING      = 1 << 12;
    public static final int FLAG_AUTO_SHADOWS      = 1 << 13;

    // Global volumetrics
    public float vlIntensity = 1.0f;
    public float vlMaxDist = 96f;
    public float vlTipBoost = 1.5f;
    public float vlTipRadius = 1.5f;
    public float vlNoiseAmount = 0.6f;
    public float vlNoiseScale = 2.0f;
    public float vlNoiseSpeed = 0.25f;
    public float vlNoiseMorph = 0f;
    public int vlSteps = 48;
    public int vlShadowStride = 2;
    public int vlNoiseStride = 2;
    public boolean vlShadows = true;
    public boolean vlNoise = true;
    public boolean vlBlueNoise = true;
    public boolean vlDitherTemporal = true;
    public boolean vlClusterCull = true;
    public boolean vlShadowHiz = true;

    // Global shadows
    public boolean shadowsLive = true;
    public float shadowSoftness = 0.10f;
    public boolean shadowBlocks = true;
    public int shadowBlockRadius = 24;

    // Outline
    public boolean outline = true;
    public int outlineTarget = 1; // 0=ALL, 1=ENTITIES, 2=BLOCKS
    public float outlineStrength = 0.65f;
    public int outlinePixelSize = 6;
    public float outlineFresnelPower = 2.2f;
    public float outlineBack = 1.0f;
    public boolean outlineFront = false;
    public float outlineFrontStrength = 0.3f;
    public boolean outlineGlow = false;
    public float outlineGlowStrength = 0.12f;

    // Auto block-lights
    public boolean autoLights = false;
    public boolean autoLightCulling = true;
    public boolean autoLightShadows = false;
    public float autoLightIntensity = 1.0f;
    public float autoLightReach = 1.0f;
    public int autoLightRadius = 48;
    public int autoLightMax = 200;

    public GlobalLightSettingsData copy() {
        GlobalLightSettingsData d = new GlobalLightSettingsData();
        d.vlIntensity = this.vlIntensity;
        d.vlMaxDist = this.vlMaxDist;
        d.vlTipBoost = this.vlTipBoost;
        d.vlTipRadius = this.vlTipRadius;
        d.vlNoiseAmount = this.vlNoiseAmount;
        d.vlNoiseScale = this.vlNoiseScale;
        d.vlNoiseSpeed = this.vlNoiseSpeed;
        d.vlNoiseMorph = this.vlNoiseMorph;
        d.vlSteps = this.vlSteps;
        d.vlShadowStride = this.vlShadowStride;
        d.vlNoiseStride = this.vlNoiseStride;
        d.vlShadows = this.vlShadows;
        d.vlNoise = this.vlNoise;
        d.vlBlueNoise = this.vlBlueNoise;
        d.vlDitherTemporal = this.vlDitherTemporal;
        d.vlClusterCull = this.vlClusterCull;
        d.vlShadowHiz = this.vlShadowHiz;

        d.shadowsLive = this.shadowsLive;
        d.shadowSoftness = this.shadowSoftness;
        d.shadowBlocks = this.shadowBlocks;
        d.shadowBlockRadius = this.shadowBlockRadius;

        d.outline = this.outline;
        d.outlineTarget = this.outlineTarget;
        d.outlineStrength = this.outlineStrength;
        d.outlinePixelSize = this.outlinePixelSize;
        d.outlineFresnelPower = this.outlineFresnelPower;
        d.outlineBack = this.outlineBack;
        d.outlineFront = this.outlineFront;
        d.outlineFrontStrength = this.outlineFrontStrength;
        d.outlineGlow = this.outlineGlow;
        d.outlineGlowStrength = this.outlineGlowStrength;

        d.autoLights = this.autoLights;
        d.autoLightCulling = this.autoLightCulling;
        d.autoLightShadows = this.autoLightShadows;
        d.autoLightIntensity = this.autoLightIntensity;
        d.autoLightReach = this.autoLightReach;
        d.autoLightRadius = this.autoLightRadius;
        d.autoLightMax = this.autoLightMax;
        return d;
    }

    public float[] packFloats() {
        return new float[]{
            vlIntensity, vlMaxDist, vlTipBoost, vlTipRadius,
            vlNoiseAmount, vlNoiseScale, vlNoiseSpeed, vlNoiseMorph,
            shadowSoftness,
            outlineStrength, outlineFresnelPower, outlineBack,
            outlineFrontStrength, outlineGlowStrength,
            autoLightIntensity, autoLightReach
        };
    }

    public int[] packInts() {
        return new int[]{
            vlSteps, vlShadowStride, vlNoiseStride,
            shadowBlockRadius, outlineTarget, outlinePixelSize,
            autoLightRadius, autoLightMax
        };
    }

    public int packFlags() {
        int flags = 0;
        if (vlShadows) flags |= FLAG_VL_SHADOWS;
        if (vlNoise) flags |= FLAG_VL_NOISE;
        if (vlBlueNoise) flags |= FLAG_VL_BLUE_NOISE;
        if (vlDitherTemporal) flags |= FLAG_VL_DITHER_TEMP;
        if (vlClusterCull) flags |= FLAG_VL_CLUSTER_CULL;
        if (vlShadowHiz) flags |= FLAG_VL_SHADOW_HIZ;
        if (shadowsLive) flags |= FLAG_SHADOWS_LIVE;
        if (shadowBlocks) flags |= FLAG_SHADOW_BLOCKS;
        if (outline) flags |= FLAG_OUTLINE;
        if (outlineFront) flags |= FLAG_OUTLINE_FRONT;
        if (outlineGlow) flags |= FLAG_OUTLINE_GLOW;
        if (autoLights) flags |= FLAG_AUTO_LIGHTS;
        if (autoLightCulling) flags |= FLAG_AUTO_CULLING;
        if (autoLightShadows) flags |= FLAG_AUTO_SHADOWS;
        return flags;
    }

    public static GlobalLightSettingsData unpack(float[] floats, int[] ints, int flags) {
        GlobalLightSettingsData d = new GlobalLightSettingsData();
        if (floats != null && floats.length >= FLOAT_COUNT) {
            d.vlIntensity = floats[0];
            d.vlMaxDist = floats[1];
            d.vlTipBoost = floats[2];
            d.vlTipRadius = floats[3];
            d.vlNoiseAmount = floats[4];
            d.vlNoiseScale = floats[5];
            d.vlNoiseSpeed = floats[6];
            d.vlNoiseMorph = floats[7];
            d.shadowSoftness = floats[8];
            d.outlineStrength = floats[9];
            d.outlineFresnelPower = floats[10];
            d.outlineBack = floats[11];
            d.outlineFrontStrength = floats[12];
            d.outlineGlowStrength = floats[13];
            d.autoLightIntensity = floats[14];
            d.autoLightReach = floats[15];
        }
        if (ints != null && ints.length >= INT_COUNT) {
            d.vlSteps = ints[0];
            d.vlShadowStride = ints[1];
            d.vlNoiseStride = ints[2];
            d.shadowBlockRadius = ints[3];
            d.outlineTarget = ints[4];
            d.outlinePixelSize = ints[5];
            d.autoLightRadius = ints[6];
            d.autoLightMax = ints[7];
        }
        d.vlShadows = (flags & FLAG_VL_SHADOWS) != 0;
        d.vlNoise = (flags & FLAG_VL_NOISE) != 0;
        d.vlBlueNoise = (flags & FLAG_VL_BLUE_NOISE) != 0;
        d.vlDitherTemporal = (flags & FLAG_VL_DITHER_TEMP) != 0;
        d.vlClusterCull = (flags & FLAG_VL_CLUSTER_CULL) != 0;
        d.vlShadowHiz = (flags & FLAG_VL_SHADOW_HIZ) != 0;
        d.shadowsLive = (flags & FLAG_SHADOWS_LIVE) != 0;
        d.shadowBlocks = (flags & FLAG_SHADOW_BLOCKS) != 0;
        d.outline = (flags & FLAG_OUTLINE) != 0;
        d.outlineFront = (flags & FLAG_OUTLINE_FRONT) != 0;
        d.outlineGlow = (flags & FLAG_OUTLINE_GLOW) != 0;
        d.autoLights = (flags & FLAG_AUTO_LIGHTS) != 0;
        d.autoLightCulling = (flags & FLAG_AUTO_CULLING) != 0;
        d.autoLightShadows = (flags & FLAG_AUTO_SHADOWS) != 0;
        d.sanitize();
        return d;
    }

    public void sanitize() {
        vlIntensity = Math.max(0f, vlIntensity);
        vlMaxDist = clamp(vlMaxDist, 16f, 256f);
        vlTipBoost = clamp(vlTipBoost, 0f, 4f);
        vlTipRadius = clamp(vlTipRadius, 0.5f, 4f);
        vlNoiseAmount = clamp(vlNoiseAmount, 0f, 1f);
        vlNoiseScale = clamp(vlNoiseScale, 0.5f, 6f);
        vlNoiseSpeed = clamp(vlNoiseSpeed, 0f, 3f);
        vlNoiseMorph = clamp(vlNoiseMorph, 0f, 3f);
        vlSteps = clampInt(vlSteps, 8, 64);
        vlShadowStride = clampInt(vlShadowStride, 1, 4);
        vlNoiseStride = clampInt(vlNoiseStride, 1, 4);

        shadowSoftness = clamp(shadowSoftness, 0f, 0.8f);
        shadowBlockRadius = clampInt(shadowBlockRadius, 4, 64);

        outlineTarget = clampInt(outlineTarget, 0, 2);
        outlineStrength = clamp(outlineStrength, 0f, 3f);
        outlinePixelSize = clampInt(outlinePixelSize, 1, 6);
        outlineFresnelPower = clamp(outlineFresnelPower, 1f, 4f);
        outlineBack = clamp(outlineBack, 0f, 2f);
        outlineFrontStrength = clamp(outlineFrontStrength, 0f, 1.5f);
        outlineGlowStrength = clamp(outlineGlowStrength, 0f, 0.75f);

        autoLightIntensity = clamp(autoLightIntensity, 0f, 5f);
        autoLightReach = clamp(autoLightReach, 0.2f, 4f);
        autoLightRadius = clampInt(autoLightRadius, 8, 96);
        autoLightMax = clampInt(autoLightMax, 0, 256);
    }

    public static GlobalLightSettingsData lerp(GlobalLightSettingsData from, GlobalLightSettingsData to, double amount) {
        GlobalLightSettingsData out = from.copy();
        float f = (float) amount;

        out.vlIntensity = Interpolation.linear(from.vlIntensity, to.vlIntensity, f);
        out.vlMaxDist = Interpolation.linear(from.vlMaxDist, to.vlMaxDist, f);
        out.vlTipBoost = Interpolation.linear(from.vlTipBoost, to.vlTipBoost, f);
        out.vlTipRadius = Interpolation.linear(from.vlTipRadius, to.vlTipRadius, f);
        out.vlNoiseAmount = Interpolation.linear(from.vlNoiseAmount, to.vlNoiseAmount, f);
        out.vlNoiseScale = Interpolation.linear(from.vlNoiseScale, to.vlNoiseScale, f);
        out.vlNoiseSpeed = Interpolation.linear(from.vlNoiseSpeed, to.vlNoiseSpeed, f);
        out.vlNoiseMorph = Interpolation.linear(from.vlNoiseMorph, to.vlNoiseMorph, f);
        out.vlSteps = Math.round(Interpolation.linear(from.vlSteps, to.vlSteps, f));
        out.vlShadowStride = Math.round(Interpolation.linear(from.vlShadowStride, to.vlShadowStride, f));
        out.vlNoiseStride = Math.round(Interpolation.linear(from.vlNoiseStride, to.vlNoiseStride, f));

        out.shadowSoftness = Interpolation.linear(from.shadowSoftness, to.shadowSoftness, f);
        out.shadowBlockRadius = Math.round(Interpolation.linear(from.shadowBlockRadius, to.shadowBlockRadius, f));

        out.outlineStrength = Interpolation.linear(from.outlineStrength, to.outlineStrength, f);
        out.outlinePixelSize = Math.round(Interpolation.linear(from.outlinePixelSize, to.outlinePixelSize, f));
        out.outlineFresnelPower = Interpolation.linear(from.outlineFresnelPower, to.outlineFresnelPower, f);
        out.outlineBack = Interpolation.linear(from.outlineBack, to.outlineBack, f);
        out.outlineFrontStrength = Interpolation.linear(from.outlineFrontStrength, to.outlineFrontStrength, f);
        out.outlineGlowStrength = Interpolation.linear(from.outlineGlowStrength, to.outlineGlowStrength, f);

        out.autoLightIntensity = Interpolation.linear(from.autoLightIntensity, to.autoLightIntensity, f);
        out.autoLightReach = Interpolation.linear(from.autoLightReach, to.autoLightReach, f);
        out.autoLightRadius = Math.round(Interpolation.linear(from.autoLightRadius, to.autoLightRadius, f));
        out.autoLightMax = Math.round(Interpolation.linear(from.autoLightMax, to.autoLightMax, f));

        GlobalLightSettingsData discrete = amount >= 1.0 ? to : from;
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
        return out;
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    private static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    public static class TypeAdapter implements JsonSerializer<GlobalLightSettingsData>, JsonDeserializer<GlobalLightSettingsData> {
        @Override
        public GlobalLightSettingsData deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) throws JsonParseException {
            JsonObject o = json.getAsJsonObject();
            GlobalLightSettingsData d = new GlobalLightSettingsData();
            if (o.has("vlIntensity")) d.vlIntensity = o.get("vlIntensity").getAsFloat();
            if (o.has("vlMaxDist")) d.vlMaxDist = o.get("vlMaxDist").getAsFloat();
            if (o.has("vlTipBoost")) d.vlTipBoost = o.get("vlTipBoost").getAsFloat();
            if (o.has("vlTipRadius")) d.vlTipRadius = o.get("vlTipRadius").getAsFloat();
            if (o.has("vlNoiseAmount")) d.vlNoiseAmount = o.get("vlNoiseAmount").getAsFloat();
            if (o.has("vlNoiseScale")) d.vlNoiseScale = o.get("vlNoiseScale").getAsFloat();
            if (o.has("vlNoiseSpeed")) d.vlNoiseSpeed = o.get("vlNoiseSpeed").getAsFloat();
            if (o.has("vlNoiseMorph")) d.vlNoiseMorph = o.get("vlNoiseMorph").getAsFloat();
            if (o.has("vlSteps")) d.vlSteps = o.get("vlSteps").getAsInt();
            if (o.has("vlShadowStride")) d.vlShadowStride = o.get("vlShadowStride").getAsInt();
            if (o.has("vlNoiseStride")) d.vlNoiseStride = o.get("vlNoiseStride").getAsInt();
            if (o.has("vlShadows")) d.vlShadows = o.get("vlShadows").getAsBoolean();
            if (o.has("vlNoise")) d.vlNoise = o.get("vlNoise").getAsBoolean();
            if (o.has("vlBlueNoise")) d.vlBlueNoise = o.get("vlBlueNoise").getAsBoolean();
            if (o.has("vlDitherTemporal")) d.vlDitherTemporal = o.get("vlDitherTemporal").getAsBoolean();
            if (o.has("vlClusterCull")) d.vlClusterCull = o.get("vlClusterCull").getAsBoolean();
            if (o.has("vlShadowHiz")) d.vlShadowHiz = o.get("vlShadowHiz").getAsBoolean();
            if (o.has("shadowsLive")) d.shadowsLive = o.get("shadowsLive").getAsBoolean();
            if (o.has("shadowSoftness")) d.shadowSoftness = o.get("shadowSoftness").getAsFloat();
            if (o.has("shadowBlocks")) d.shadowBlocks = o.get("shadowBlocks").getAsBoolean();
            if (o.has("shadowBlockRadius")) d.shadowBlockRadius = o.get("shadowBlockRadius").getAsInt();
            if (o.has("outline")) d.outline = o.get("outline").getAsBoolean();
            if (o.has("outlineTarget")) d.outlineTarget = o.get("outlineTarget").getAsInt();
            if (o.has("outlineStrength")) d.outlineStrength = o.get("outlineStrength").getAsFloat();
            if (o.has("outlinePixelSize")) d.outlinePixelSize = o.get("outlinePixelSize").getAsInt();
            if (o.has("outlineFresnelPower")) d.outlineFresnelPower = o.get("outlineFresnelPower").getAsFloat();
            if (o.has("outlineBack")) d.outlineBack = o.get("outlineBack").getAsFloat();
            if (o.has("outlineFront")) d.outlineFront = o.get("outlineFront").getAsBoolean();
            if (o.has("outlineFrontStrength")) d.outlineFrontStrength = o.get("outlineFrontStrength").getAsFloat();
            if (o.has("outlineGlow")) d.outlineGlow = o.get("outlineGlow").getAsBoolean();
            if (o.has("outlineGlowStrength")) d.outlineGlowStrength = o.get("outlineGlowStrength").getAsFloat();
            if (o.has("autoLights")) d.autoLights = o.get("autoLights").getAsBoolean();
            if (o.has("autoLightCulling")) d.autoLightCulling = o.get("autoLightCulling").getAsBoolean();
            if (o.has("autoLightShadows")) d.autoLightShadows = o.get("autoLightShadows").getAsBoolean();
            if (o.has("autoLightIntensity")) d.autoLightIntensity = o.get("autoLightIntensity").getAsFloat();
            if (o.has("autoLightReach")) d.autoLightReach = o.get("autoLightReach").getAsFloat();
            if (o.has("autoLightRadius")) d.autoLightRadius = o.get("autoLightRadius").getAsInt();
            if (o.has("autoLightMax")) d.autoLightMax = o.get("autoLightMax").getAsInt();
            d.sanitize();
            return d;
        }

        @Override
        public JsonElement serialize(GlobalLightSettingsData src, Type typeOfSrc, JsonSerializationContext context) {
            JsonObject o = new JsonObject();
            o.addProperty("vlIntensity", src.vlIntensity);
            o.addProperty("vlMaxDist", src.vlMaxDist);
            o.addProperty("vlTipBoost", src.vlTipBoost);
            o.addProperty("vlTipRadius", src.vlTipRadius);
            o.addProperty("vlNoiseAmount", src.vlNoiseAmount);
            o.addProperty("vlNoiseScale", src.vlNoiseScale);
            o.addProperty("vlNoiseSpeed", src.vlNoiseSpeed);
            o.addProperty("vlNoiseMorph", src.vlNoiseMorph);
            o.addProperty("vlSteps", src.vlSteps);
            o.addProperty("vlShadowStride", src.vlShadowStride);
            o.addProperty("vlNoiseStride", src.vlNoiseStride);
            o.addProperty("vlShadows", src.vlShadows);
            o.addProperty("vlNoise", src.vlNoise);
            o.addProperty("vlBlueNoise", src.vlBlueNoise);
            o.addProperty("vlDitherTemporal", src.vlDitherTemporal);
            o.addProperty("vlClusterCull", src.vlClusterCull);
            o.addProperty("vlShadowHiz", src.vlShadowHiz);
            o.addProperty("shadowsLive", src.shadowsLive);
            o.addProperty("shadowSoftness", src.shadowSoftness);
            o.addProperty("shadowBlocks", src.shadowBlocks);
            o.addProperty("shadowBlockRadius", src.shadowBlockRadius);
            o.addProperty("outline", src.outline);
            o.addProperty("outlineTarget", src.outlineTarget);
            o.addProperty("outlineStrength", src.outlineStrength);
            o.addProperty("outlinePixelSize", src.outlinePixelSize);
            o.addProperty("outlineFresnelPower", src.outlineFresnelPower);
            o.addProperty("outlineBack", src.outlineBack);
            o.addProperty("outlineFront", src.outlineFront);
            o.addProperty("outlineFrontStrength", src.outlineFrontStrength);
            o.addProperty("outlineGlow", src.outlineGlow);
            o.addProperty("outlineGlowStrength", src.outlineGlowStrength);
            o.addProperty("autoLights", src.autoLights);
            o.addProperty("autoLightCulling", src.autoLightCulling);
            o.addProperty("autoLightShadows", src.autoLightShadows);
            o.addProperty("autoLightIntensity", src.autoLightIntensity);
            o.addProperty("autoLightReach", src.autoLightReach);
            o.addProperty("autoLightRadius", src.autoLightRadius);
            o.addProperty("autoLightMax", src.autoLightMax);
            return o;
        }
    }
}
