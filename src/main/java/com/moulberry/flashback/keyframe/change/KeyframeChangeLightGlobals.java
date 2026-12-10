package com.moulberry.flashback.keyframe.change;

import com.moulberry.flashback.compat.irlights.GlobalLightSettingsData;
import com.moulberry.flashback.keyframe.handler.KeyframeHandler;

public record KeyframeChangeLightGlobals(GlobalLightSettingsData data) implements KeyframeChange {

    @Override
    public void apply(KeyframeHandler keyframeHandler) {
        keyframeHandler.applyLightGlobals(this.data);
    }

    @Override
    public KeyframeChange interpolate(KeyframeChange to, double amount) {
        if (to instanceof KeyframeChangeLightGlobals other) {
            return new KeyframeChangeLightGlobals(GlobalLightSettingsData.lerp(this.data, other.data, amount));
        }
        return this;
    }
}
