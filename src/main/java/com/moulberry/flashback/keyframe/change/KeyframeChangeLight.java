package com.moulberry.flashback.keyframe.change;

import com.moulberry.flashback.compat.irlights.LightKeyframeData;
import com.moulberry.flashback.keyframe.handler.KeyframeHandler;

public record KeyframeChangeLight(LightKeyframeData data) implements KeyframeChange {

    @Override
    public void apply(KeyframeHandler keyframeHandler) {
        keyframeHandler.applyLight(this.data);
    }

    @Override
    public KeyframeChange interpolate(KeyframeChange to, double amount) {
        if (to instanceof KeyframeChangeLight other) {
            return new KeyframeChangeLight(LightKeyframeData.lerp(this.data, other.data, amount));
        }
        return this;
    }
}
