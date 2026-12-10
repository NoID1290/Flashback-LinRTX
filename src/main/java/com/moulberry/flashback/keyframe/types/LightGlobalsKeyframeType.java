package com.moulberry.flashback.keyframe.types;

import com.moulberry.flashback.compat.irlights.IrlLightsCompat;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.change.KeyframeChangeLightGlobals;
import com.moulberry.flashback.keyframe.impl.LightGlobalsKeyframe;
import net.minecraft.client.resources.language.I18n;
import org.jetbrains.annotations.Nullable;

public class LightGlobalsKeyframeType implements KeyframeType<LightGlobalsKeyframe> {

    public static final LightGlobalsKeyframeType INSTANCE = new LightGlobalsKeyframeType();

    private LightGlobalsKeyframeType() {}

    @Override
    public Class<? extends KeyframeChange> keyframeChangeType() {
        return KeyframeChangeLightGlobals.class;
    }

    @Override
    public @Nullable String icon() {
        return "\ue429";
    }

    @Override
    public String name() {
        return I18n.get("flashback.keyframe.light_globals");
    }

    @Override
    public String id() {
        return "IRL_LIGHT_GLOBALS";
    }

    @Override
    public boolean canBeCreatedNormally() {
        return IrlLightsCompat.isLoaded();
    }

    @Override
    public boolean clampOutsideRange() {
        return true;
    }

    @Override
    public @Nullable LightGlobalsKeyframe createDirect() {
        if (!IrlLightsCompat.isLoaded()) return null;
        return new LightGlobalsKeyframe(IrlLightsCompat.captureGlobalSettings());
    }

    @Override
    public @Nullable KeyframeCreatePopup<LightGlobalsKeyframe> createPopup() {
        return null;
    }
}
