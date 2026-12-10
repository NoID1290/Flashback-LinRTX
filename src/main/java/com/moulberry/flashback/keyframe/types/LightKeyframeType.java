package com.moulberry.flashback.keyframe.types;

import com.moulberry.flashback.compat.irlights.IrlLightsCompat;
import com.moulberry.flashback.compat.irlights.LightKeyframeData;
import com.moulberry.flashback.editor.ui.ReplayUI;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.change.KeyframeChangeLight;
import com.moulberry.flashback.keyframe.impl.LightKeyframe;
import com.moulberry.flashback.state.KeyframeTrack;
import imgui.moulberry90.ImGui;
import net.minecraft.client.resources.language.I18n;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class LightKeyframeType implements KeyframeType<LightKeyframe> {

    public static final LightKeyframeType INSTANCE = new LightKeyframeType();

    private LightKeyframeType() {}

    @Override
    public Class<? extends KeyframeChange> keyframeChangeType() {
        return KeyframeChangeLight.class;
    }

    @Override
    public @Nullable String icon() {
        return "\ue0f0";
    }

    @Override
    public String name() {
        return I18n.get("flashback.keyframe.light");
    }

    @Override
    public String id() {
        return "IRL_LIGHT";
    }

    @Override
    public boolean canBeCreatedNormally() {
        return IrlLightsCompat.isLoaded();
    }

    @Override
    public boolean allowApplyingDuplicateKeyframeChanges() {
        return true;
    }

    @Override
    public boolean clampOutsideRange() {
        return true;
    }

    @Override
    public @Nullable LightKeyframe createDirect() {
        if (!IrlLightsCompat.isLoaded()) return null;
        LightKeyframeData selected = IrlLightsCompat.getSelectedLight();
        if (selected != null) {
            return new LightKeyframe(selected);
        }
        List<LightKeyframeData> all = IrlLightsCompat.getSceneLights();
        if (all.size() == 1) {
            return new LightKeyframe(all.getFirst());
        }
        return null;
    }

    @Override
    public @Nullable LightKeyframe createDirectForTrack(KeyframeTrack track) {
        if (!IrlLightsCompat.isLoaded()) return null;
        if (track != null && track.targetLightUid != null && !track.targetLightUid.isEmpty()) {
            LightKeyframeData bound = IrlLightsCompat.getLightByUid(track.targetLightUid);
            if (bound != null) {
                return new LightKeyframe(bound);
            }
            // Fall back to copying last keyframe on the track if the light was deleted
            if (!track.keyframesByTick.isEmpty() && track.keyframesByTick.lastEntry().getValue() instanceof LightKeyframe last) {
                return (LightKeyframe) last.copy();
            }
        }
        LightKeyframe direct = createDirect();
        if (direct != null && track != null && (track.targetLightUid == null || track.targetLightUid.isEmpty())) {
            track.targetLightUid = direct.data.uid;
            if (track.customName == null) {
                track.customName = direct.data.name;
            }
            if (track.customColour == 0) {
                track.customColour = LightKeyframeData.rgbToAbgr(direct.data.r, direct.data.g, direct.data.b);
            }
        }
        return direct;
    }

    @Override
    public @Nullable KeyframeCreatePopup<LightKeyframe> createPopup() {
        if (!IrlLightsCompat.isLoaded()) return null;
        return () -> {
            List<LightKeyframeData> lights = IrlLightsCompat.getSceneLights();
            ImGui.textUnformatted(I18n.get("flashback.light.pick_light"));
            ImGui.separator();
            for (LightKeyframeData light : lights) {
                String label = light.name + (light.isSpot ? " [Spot]" : " [Point]") + "##" + light.uid;
                if (ImGui.selectable(label)) {
                    IrlLightsCompat.selectLightByUid(light.uid);
                    return new LightKeyframe(light);
                }
            }
            if (!lights.isEmpty()) {
                ImGui.separator();
            }
            if (ImGui.button(I18n.get("flashback.light.create_point"))) {
                LightKeyframeData created = IrlLightsCompat.createLight(false);
                if (created != null) {
                    return new LightKeyframe(created);
                }
            }
            ImGui.sameLine();
            if (ImGui.button(I18n.get("flashback.light.create_spot"))) {
                LightKeyframeData created = IrlLightsCompat.createLight(true);
                if (created != null) {
                    return new LightKeyframe(created);
                }
            }
            ImGui.sameLine();
            if (ImGui.button(I18n.get("gui.cancel")) || ReplayUI.consumeCancel()) {
                ImGui.closeCurrentPopup();
            }
            return null;
        };
    }
}
