package com.assetsadditions.mixin.azurelib;

import com.assetsadditions.azurelib.AzCit;
import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.cit.CitRules;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import mod.azure.azurelib.common.animation.AzAnimator;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The animation file of the rename rules: the animator asks for the file of the animatable (the item stack, the mob, the block entity) whenever it looks an animation up */
@Mixin(value = AzAnimator.class, remap = false)
public abstract class AzAnimatorCitMixin {
	@WrapOperation(method = "getAnimation(Ljava/lang/Object;Ljava/lang/String;)Lmod/azure/azurelib/common/animation/primitive/AzBakedAnimation;",
			at = @At(value = "INVOKE", target = "Lmod/azure/azurelib/common/animation/AzAnimator;getAnimationLocation(Ljava/lang/Object;)Lnet/minecraft/resources/ResourceLocation;"))
	private ResourceLocation packfx$citAnimation(AzAnimator<?, ?> instance, Object animatable, Operation<ResourceLocation> original) {
		final ResourceLocation location = original.call(instance, animatable);

		if (!PackFxConfig.cit())
			return location;

		final CitRules.Match match = AzCit.matchFor(animatable);

		return match != null ? CitRules.animation(match, location) : location;
	}
}
