package com.moulberry.flashback.mixin.compat.iris;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.moulberry.flashback.Flashback;
import com.moulberry.mixinconstraints.annotations.IfModLoaded;
import net.irisshaders.iris.gl.uniform.UniformHolder;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import net.irisshaders.iris.uniforms.CommonUniforms;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.BooleanSupplier;

/**
 * Ensures Iris shaderpacks (e.g. CineX, Camellia) do not see {@code hideGUI == true}
 * during offline Flashback video exports, which would otherwise trigger F1 still-image
 * accumulation or BVH freezing across moving replay frames.
 */
@IfModLoaded("iris")
@Pseudo
@Mixin(value = CommonUniforms.class, remap = false)
public class MixinIrisCommonUniforms {

    @WrapOperation(
        method = "generalCommonUniforms",
        at = @At(
            value = "INVOKE",
            target = "Lnet/irisshaders/iris/gl/uniform/UniformHolder;uniform1b(Lnet/irisshaders/iris/gl/uniform/UniformUpdateFrequency;Ljava/lang/String;Ljava/util/function/BooleanSupplier;)Lnet/irisshaders/iris/gl/uniform/UniformHolder;"
        ),
        require = 0
    )
    private static UniformHolder flashback$guardHideGuiDuringExport(
        UniformHolder instance,
        UniformUpdateFrequency frequency,
        String name,
        BooleanSupplier value,
        Operation<UniformHolder> original
    ) {
        if ("hideGUI".equals(name) && value != null) {
            BooleanSupplier guarded = () -> !Flashback.isExporting() && value.getAsBoolean();
            return original.call(instance, frequency, name, guarded);
        }
        return original.call(instance, frequency, name, value);
    }

}
