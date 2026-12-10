package com.moulberry.flashback.keyframe.impl;

import com.google.common.collect.Maps;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import com.moulberry.flashback.compat.irlights.IrlLightsCompat;
import com.moulberry.flashback.compat.irlights.LightKeyframeData;
import com.moulberry.flashback.editor.ui.ImGuiHelper;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.change.KeyframeChangeLight;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import com.moulberry.flashback.keyframe.types.LightKeyframeType;
import com.moulberry.flashback.spline.CatmullRom;
import com.moulberry.flashback.spline.Hermite;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiTreeNodeFlags;
import imgui.moulberry90.type.ImString;
import net.minecraft.client.resources.language.I18n;
import org.joml.Vector3d;

import java.lang.reflect.Type;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Per-light keyframe storing EVERY property of an IRL-editor {@code PlacedLight}.
 * Supports Linear, Smooth (Catmull-Rom), Ease In/Out/InOut, Hold, and Hermite interpolation.
 */
public class LightKeyframe extends Keyframe {

    public LightKeyframeData data;

    public LightKeyframe(LightKeyframeData data) {
        this(data, InterpolationType.getDefault());
    }

    public LightKeyframe(LightKeyframeData data, InterpolationType interpolationType) {
        super(interpolationType);
        this.data = data != null ? data.copy() : new LightKeyframeData();
    }

    @Override
    public KeyframeType<?> keyframeType() {
        return LightKeyframeType.INSTANCE;
    }

    @Override
    public Keyframe copy() {
        return new LightKeyframe(this.data.copy(), this.interpolationType());
    }

    @Override
    public void renderEditKeyframe(Consumer<Consumer<Keyframe>> update) {
        LightKeyframeData d = this.data;

        if (IrlLightsCompat.isLoaded()) {
            if (ImGui.button(I18n.get("flashback.light.copy_from_live") + "##SyncLive")) {
                LightKeyframeData live = IrlLightsCompat.getLightByUid(d.uid);
                if (live == null) {
                    live = IrlLightsCompat.getSelectedLight();
                }
                if (live != null) {
                    LightKeyframeData snap = live.copy();
                    if (d.uid != null && !d.uid.isEmpty()) {
                        snap.uid = d.uid;
                    }
                    update.accept(kf -> ((LightKeyframe) kf).data = snap.copy());
                }
            }
            ImGui.sameLine();
            if (ImGui.button(I18n.get("flashback.light.select_in_editor") + "##SelectLive")) {
                IrlLightsCompat.selectLightByUid(d.uid);
                if (!IrlLightsCompat.isEditorVisible()) {
                    IrlLightsCompat.setEditorVisible(true);
                }
            }
            ImGui.separator();
        }

        // Enabled + Type
        if (ImGui.checkbox(I18n.get("flashback.light.enabled") + "##Enabled", d.enabled)) {
            boolean next = !d.enabled;
            update.accept(kf -> ((LightKeyframe) kf).data.enabled = next);
        }
        ImGui.sameLine();
        int[] typeArr = new int[]{ d.isSpot ? 1 : 0 };
        ImGui.setNextItemWidth(110);
        if (ImGuiHelper.combo(I18n.get("flashback.light.kind") + "##Kind", typeArr,
                new String[]{ I18n.get("flashback.light.point"), I18n.get("flashback.light.spot") })) {
            boolean spot = typeArr[0] == 1;
            update.accept(kf -> ((LightKeyframe) kf).data.isSpot = spot);
        }

        // Placement
        if (ImGui.collapsingHeader(I18n.get("flashback.light.section.placement") + "##Place", ImGuiTreeNodeFlags.DefaultOpen)) {
            float[] pos = new float[]{ (float) d.x, (float) d.y, (float) d.z };
            if (ImGuiHelper.inputFloat(I18n.get("flashback.position") + "##LPos", pos)) {
                if (pos[0] != (float) d.x) update.accept(kf -> ((LightKeyframe) kf).data.x = pos[0]);
                if (pos[1] != (float) d.y) update.accept(kf -> ((LightKeyframe) kf).data.y = pos[1]);
                if (pos[2] != (float) d.z) update.accept(kf -> ((LightKeyframe) kf).data.z = pos[2]);
            }

            if (d.isSpot) {
                float[] dir = new float[]{ d.dirX, d.dirY, d.dirZ };
                if (ImGuiHelper.inputFloat(I18n.get("flashback.light.direction") + "##LDir", dir)) {
                    float[] norm = LightKeyframeData.normalize(dir[0], dir[1], dir[2]);
                    update.accept(kf -> {
                        LightKeyframeData ld = ((LightKeyframe) kf).data;
                        ld.dirX = norm[0];
                        ld.dirY = norm[1];
                        ld.dirZ = norm[2];
                    });
                }
            }
        }

        // Basic (Color, Intensity, Radius/Range, Spot Angles)
        if (ImGui.collapsingHeader(I18n.get("flashback.light.section.basic") + "##Basic", ImGuiTreeNodeFlags.DefaultOpen)) {
            float[] rgba = new float[]{ d.r, d.g, d.b, d.a };
            if (ImGui.colorEdit4(I18n.get("flashback.color") + "##LCol", rgba)) {
                float nr = rgba[0], ng = rgba[1], nb = rgba[2], na = rgba[3];
                update.accept(kf -> {
                    LightKeyframeData ld = ((LightKeyframe) kf).data;
                    ld.r = nr; ld.g = ng; ld.b = nb; ld.a = na;
                });
            }

            float[] v = new float[]{ d.intensity };
            if (ImGui.sliderFloat(I18n.get("flashback.light.intensity") + "##LInt", v, 0f, 20f)) {
                float val = Math.max(0f, v[0]);
                update.accept(kf -> ((LightKeyframe) kf).data.intensity = val);
            }

            if (!d.isSpot) {
                v[0] = d.radius;
                if (ImGui.sliderFloat(I18n.get("flashback.light.radius") + "##LRad", v, 0.1f, 64f)) {
                    float val = Math.max(0.1f, v[0]);
                    update.accept(kf -> ((LightKeyframe) kf).data.radius = val);
                }
            } else {
                v[0] = d.range;
                if (ImGui.sliderFloat(I18n.get("flashback.light.range") + "##LRng", v, 0.1f, 128f)) {
                    float val = Math.max(0.1f, v[0]);
                    update.accept(kf -> ((LightKeyframe) kf).data.range = val);
                }
                v[0] = d.outerAngleDeg;
                if (ImGui.sliderFloat(I18n.get("flashback.light.outer_angle") + "##LOut", v, 1f, 175f)) {
                    float val = Math.max(1f, Math.min(175f, v[0]));
                    update.accept(kf -> {
                        LightKeyframeData ld = ((LightKeyframe) kf).data;
                        ld.outerAngleDeg = val;
                        if (ld.innerAngleDeg > val) ld.innerAngleDeg = val;
                    });
                }
                v[0] = d.innerAngleDeg;
                if (ImGui.sliderFloat(I18n.get("flashback.light.inner_angle") + "##LIn", v, 0f, Math.max(1f, d.outerAngleDeg))) {
                    float val = Math.max(0f, Math.min(d.outerAngleDeg, v[0]));
                    update.accept(kf -> ((LightKeyframe) kf).data.innerAngleDeg = val);
                }
            }
        }

        // Volumetrics
        if (ImGui.collapsingHeader(I18n.get("flashback.light.section.volumetrics") + "##Vol")) {
            float[] v = new float[]{ d.beamStrength };
            if (ImGui.sliderFloat(I18n.get("flashback.light.beam_strength") + "##LBeam", v, 0f, 5f)) {
                float val = Math.max(0f, v[0]);
                update.accept(kf -> ((LightKeyframe) kf).data.beamStrength = val);
            }
            v[0] = d.vlDensity;
            if (ImGui.sliderFloat(I18n.get("flashback.light.vl_density") + "##LDens", v, 0.005f, 0.5f)) {
                float val = Math.max(0.001f, Math.min(1f, v[0]));
                update.accept(kf -> ((LightKeyframe) kf).data.vlDensity = val);
            }
            v[0] = d.anisotropy;
            if (ImGui.sliderFloat(I18n.get("flashback.light.anisotropy") + "##LAniso", v, -0.95f, 0.95f)) {
                float val = Math.max(-0.95f, Math.min(0.95f, v[0]));
                update.accept(kf -> ((LightKeyframe) kf).data.anisotropy = val);
            }
        }

        // Shadows & Behavior
        if (ImGui.collapsingHeader(I18n.get("flashback.light.section.shadows") + "##Shad")) {
            if (ImGui.checkbox(I18n.get("flashback.light.shadows") + "##LShad", d.shadows)) {
                boolean next = !d.shadows;
                update.accept(kf -> ((LightKeyframe) kf).data.shadows = next);
            }
            float[] v = new float[]{ d.bulbSize };
            if (ImGui.sliderFloat(I18n.get("flashback.light.bulb_size") + "##LBulb", v, 0f, 2f)) {
                float val = Math.max(0f, Math.min(2f, v[0]));
                update.accept(kf -> ((LightKeyframe) kf).data.bulbSize = val);
            }
            if (ImGui.checkbox(I18n.get("flashback.light.entities_only") + "##LEntOnly", d.entitiesOnly)) {
                boolean next = !d.entitiesOnly;
                update.accept(kf -> {
                    LightKeyframeData ld = ((LightKeyframe) kf).data;
                    ld.entitiesOnly = next;
                    if (next) ld.blocksOnly = false;
                });
            }
            ImGui.sameLine();
            if (ImGui.checkbox(I18n.get("flashback.light.blocks_only") + "##LBlkOnly", d.blocksOnly)) {
                boolean next = !d.blocksOnly;
                update.accept(kf -> {
                    LightKeyframeData ld = ((LightKeyframe) kf).data;
                    ld.blocksOnly = next;
                    if (next) ld.entitiesOnly = false;
                });
            }
        }

        // Spot Cookie / Gobo
        if (d.isSpot && ImGui.collapsingHeader(I18n.get("flashback.light.section.cookie") + "##Cookie")) {
            ImString cookieBuf = ImGuiHelper.createResizableImString(d.cookie != null ? d.cookie : "");
            if (ImGui.inputText(I18n.get("flashback.light.cookie") + "##LCookie", cookieBuf)) {
                String val = ImGuiHelper.getString(cookieBuf).trim();
                update.accept(kf -> ((LightKeyframe) kf).data.cookie = val);
            }
            float[] deg = new float[]{ (float) Math.toDegrees(d.cookieRotation) };
            if (ImGui.sliderFloat(I18n.get("flashback.light.cookie_rotation") + "##LCRot", deg, -720f, 720f)) {
                float rad = (float) Math.toRadians(deg[0]);
                update.accept(kf -> ((LightKeyframe) kf).data.cookieRotation = rad);
            }
            float[] scale = new float[]{ d.cookieScale };
            if (ImGui.sliderFloat(I18n.get("flashback.light.cookie_scale") + "##LCScale", scale, 0.1f, 4f)) {
                float val = Math.max(0.05f, scale[0]);
                update.accept(kf -> ((LightKeyframe) kf).data.cookieScale = val);
            }
            if (ImGui.checkbox(I18n.get("flashback.light.cookie_invert") + "##LCInv", d.cookieInvert)) {
                boolean next = !d.cookieInvert;
                update.accept(kf -> ((LightKeyframe) kf).data.cookieInvert = next);
            }
        }
    }

    @Override
    public KeyframeChange createChange() {
        return new KeyframeChangeLight(this.data.copy());
    }

    @Override
    public KeyframeChange createSmoothInterpolatedChange(Keyframe p1, Keyframe p2, Keyframe p3,
                                                         float t0, float t1, float t2, float t3, float amount) {
        LightKeyframeData d0 = this.data;
        LightKeyframeData d1 = ((LightKeyframe) p1).data;
        LightKeyframeData d2 = ((LightKeyframe) p2).data;
        LightKeyframeData d3 = ((LightKeyframe) p3).data;

        float time1 = t1 - t0;
        float time2 = t2 - t0;
        float time3 = t3 - t0;

        LightKeyframeData out = d1.copy();

        Vector3d pos = CatmullRom.position(
            new Vector3d(d0.x, d0.y, d0.z),
            new Vector3d(d1.x, d1.y, d1.z),
            new Vector3d(d2.x, d2.y, d2.z),
            new Vector3d(d3.x, d3.y, d3.z),
            time1, time2, time3, amount);
        out.x = pos.x;
        out.y = pos.y;
        out.z = pos.z;

        Vector3d dir = CatmullRom.position(
            new Vector3d(d0.dirX, d0.dirY, d0.dirZ),
            new Vector3d(d1.dirX, d1.dirY, d1.dirZ),
            new Vector3d(d2.dirX, d2.dirY, d2.dirZ),
            new Vector3d(d3.dirX, d3.dirY, d3.dirZ),
            time1, time2, time3, amount);
        if (dir.lengthSquared() < 1e-6) {
            float[] slerped = LightKeyframeData.slerpDir(d1.dirX, d1.dirY, d1.dirZ, d2.dirX, d2.dirY, d2.dirZ, amount);
            out.dirX = slerped[0]; out.dirY = slerped[1]; out.dirZ = slerped[2];
        } else {
            dir.normalize();
            out.dirX = (float) dir.x; out.dirY = (float) dir.y; out.dirZ = (float) dir.z;
        }

        out.r = CatmullRom.value(d0.r, d1.r, d2.r, d3.r, time1, time2, time3, amount);
        out.g = CatmullRom.value(d0.g, d1.g, d2.g, d3.g, time1, time2, time3, amount);
        out.b = CatmullRom.value(d0.b, d1.b, d2.b, d3.b, time1, time2, time3, amount);
        out.a = CatmullRom.value(d0.a, d1.a, d2.a, d3.a, time1, time2, time3, amount);
        out.intensity = CatmullRom.value(d0.intensity, d1.intensity, d2.intensity, d3.intensity, time1, time2, time3, amount);
        out.radius = CatmullRom.value(d0.radius, d1.radius, d2.radius, d3.radius, time1, time2, time3, amount);
        out.range = CatmullRom.value(d0.range, d1.range, d2.range, d3.range, time1, time2, time3, amount);
        out.outerAngleDeg = CatmullRom.value(d0.outerAngleDeg, d1.outerAngleDeg, d2.outerAngleDeg, d3.outerAngleDeg, time1, time2, time3, amount);
        out.innerAngleDeg = CatmullRom.value(d0.innerAngleDeg, d1.innerAngleDeg, d2.innerAngleDeg, d3.innerAngleDeg, time1, time2, time3, amount);
        out.beamStrength = CatmullRom.value(d0.beamStrength, d1.beamStrength, d2.beamStrength, d3.beamStrength, time1, time2, time3, amount);
        out.anisotropy = CatmullRom.value(d0.anisotropy, d1.anisotropy, d2.anisotropy, d3.anisotropy, time1, time2, time3, amount);
        out.vlDensity = CatmullRom.value(d0.vlDensity, d1.vlDensity, d2.vlDensity, d3.vlDensity, time1, time2, time3, amount);
        out.bulbSize = CatmullRom.value(d0.bulbSize, d1.bulbSize, d2.bulbSize, d3.bulbSize, time1, time2, time3, amount);
        out.cookieRotation = CatmullRom.value(d0.cookieRotation, d1.cookieRotation, d2.cookieRotation, d3.cookieRotation, time1, time2, time3, amount);
        out.cookieScale = CatmullRom.value(d0.cookieScale, d1.cookieScale, d2.cookieScale, d3.cookieScale, time1, time2, time3, amount);

        LightKeyframeData discrete = amount >= 1.0f ? d2 : d1;
        out.isSpot = discrete.isSpot;
        out.enabled = discrete.enabled;
        out.shadows = discrete.shadows;
        out.entitiesOnly = discrete.entitiesOnly;
        out.blocksOnly = discrete.blocksOnly;
        out.cookie = discrete.cookie;
        out.cookieInvert = discrete.cookieInvert;

        out.sanitize();
        return new KeyframeChangeLight(out);
    }

    @Override
    public KeyframeChange createHermiteInterpolatedChange(Map<Float, Keyframe> keyframes, float tick) {
        LightKeyframeData out = this.data.copy();

        Vector3d pos = Hermite.position(Maps.transformValues(keyframes,
            k -> new Vector3d(((LightKeyframe) k).data.x, ((LightKeyframe) k).data.y, ((LightKeyframe) k).data.z)), tick);
        out.x = pos.x;
        out.y = pos.y;
        out.z = pos.z;

        Vector3d dir = Hermite.position(Maps.transformValues(keyframes,
            k -> new Vector3d(((LightKeyframe) k).data.dirX, ((LightKeyframe) k).data.dirY, ((LightKeyframe) k).data.dirZ)), tick);
        if (dir.lengthSquared() > 1e-6) {
            dir.normalize();
            out.dirX = (float) dir.x;
            out.dirY = (float) dir.y;
            out.dirZ = (float) dir.z;
        }

        out.r = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightKeyframe) k).data.r), tick);
        out.g = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightKeyframe) k).data.g), tick);
        out.b = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightKeyframe) k).data.b), tick);
        out.a = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightKeyframe) k).data.a), tick);
        out.intensity = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightKeyframe) k).data.intensity), tick);
        out.radius = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightKeyframe) k).data.radius), tick);
        out.range = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightKeyframe) k).data.range), tick);
        out.outerAngleDeg = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightKeyframe) k).data.outerAngleDeg), tick);
        out.innerAngleDeg = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightKeyframe) k).data.innerAngleDeg), tick);
        out.beamStrength = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightKeyframe) k).data.beamStrength), tick);
        out.anisotropy = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightKeyframe) k).data.anisotropy), tick);
        out.vlDensity = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightKeyframe) k).data.vlDensity), tick);
        out.bulbSize = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightKeyframe) k).data.bulbSize), tick);
        out.cookieRotation = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightKeyframe) k).data.cookieRotation), tick);
        out.cookieScale = (float) Hermite.value(Maps.transformValues(keyframes, k -> (double) ((LightKeyframe) k).data.cookieScale), tick);

        out.sanitize();
        return new KeyframeChangeLight(out);
    }

    public static class TypeAdapter implements JsonSerializer<LightKeyframe>, JsonDeserializer<LightKeyframe> {
        @Override
        public LightKeyframe deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) throws JsonParseException {
            JsonObject o = json.getAsJsonObject();
            LightKeyframeData data = context.deserialize(o.get("data"), LightKeyframeData.class);
            InterpolationType interp = context.deserialize(o.get("interpolation_type"), InterpolationType.class);
            return new LightKeyframe(data, interp);
        }

        @Override
        public JsonElement serialize(LightKeyframe src, Type typeOfSrc, JsonSerializationContext context) {
            JsonObject o = new JsonObject();
            o.addProperty("type", "irl_light");
            o.add("data", context.serialize(src.data, LightKeyframeData.class));
            o.add("interpolation_type", context.serialize(src.interpolationType()));
            return o;
        }
    }
}
