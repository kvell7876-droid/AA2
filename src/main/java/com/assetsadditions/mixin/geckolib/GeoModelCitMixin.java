package com.assetsadditions.mixin.geckolib;

import com.assetsadditions.geckolib.GeoCit;

import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.cit.CitContext;
import com.assetsadditions.core.cit.CitRules;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;

/**
 * Rename-based resource pack rules (see {@link CitRules}): swaps the texture, model and animation file of GeckoLib items and armor
 * depending on the item and its custom name
 */
@Mixin(value = GeoModel.class, remap = false)
public abstract class GeoModelCitMixin {
	@ModifyReturnValue(method = "getTextureResource(Lsoftware/bernie/geckolib/animatable/GeoAnimatable;Lsoftware/bernie/geckolib/renderer/GeoRenderer;)Lnet/minecraft/resources/ResourceLocation;",
			at = @At("RETURN"), require = 0)
	private ResourceLocation packfx$citTexture(ResourceLocation original, GeoAnimatable animatable, @Nullable GeoRenderer<?> renderer) {
		if (!PackFxConfig.cit())
			return original;

		final CitRules.Match match = GeoCit.matchFor(animatable, renderer);

		return match != null ? CitRules.texture(match, original) : original;
	}

	@ModifyReturnValue(method = "getModelResource(Lsoftware/bernie/geckolib/animatable/GeoAnimatable;Lsoftware/bernie/geckolib/renderer/GeoRenderer;)Lnet/minecraft/resources/ResourceLocation;",
			at = @At("RETURN"), require = 0)
	private ResourceLocation packfx$citModel(ResourceLocation original, GeoAnimatable animatable, @Nullable GeoRenderer<?> renderer) {
		if (!PackFxConfig.cit())
			return original;

		final CitRules.Match match = GeoCit.matchFor(animatable, renderer);

		return match != null ? CitRules.model(match, original) : original;
	}

	// Animation lookups only get the item, so remember the stack for the duration of the animation pass
	@Inject(method = "handleAnimations(Lsoftware/bernie/geckolib/animatable/GeoAnimatable;JLsoftware/bernie/geckolib/animation/AnimationState;F)V", at = @At("HEAD"), require = 0)
	private void packfx$citContextStart(GeoAnimatable animatable, long instanceId, AnimationState<?> animationState, float partialTick, CallbackInfo ci) {
		CitContext.stack = animationState.getData(DataTickets.ITEMSTACK);
		CitContext.entity = animationState.getData(DataTickets.ENTITY);
	}

	@Inject(method = "handleAnimations(Lsoftware/bernie/geckolib/animatable/GeoAnimatable;JLsoftware/bernie/geckolib/animation/AnimationState;F)V", at = @At("RETURN"), require = 0)
	private void packfx$citContextEnd(GeoAnimatable animatable, long instanceId, AnimationState<?> animationState, float partialTick, CallbackInfo ci) {
		CitContext.stack = null;
		CitContext.entity = null;
	}

	@WrapOperation(method = "getAnimation(Lsoftware/bernie/geckolib/animatable/GeoAnimatable;Ljava/lang/String;)Lsoftware/bernie/geckolib/animation/Animation;",
			at = @At(value = "INVOKE", target = "Lsoftware/bernie/geckolib/model/GeoModel;getAnimationResource(Lsoftware/bernie/geckolib/animatable/GeoAnimatable;)Lnet/minecraft/resources/ResourceLocation;"),
			require = 0)
	private ResourceLocation packfx$citAnimation(GeoModel<?> instance, GeoAnimatable animatable, Operation<ResourceLocation> original) {
		if (PackFxConfig.cit()) {
			// Items and armor carry a stack. Armor also has an entity (its wearer), which must not be mistaken for a mob being renamed
			final Entity entity = animatable instanceof Entity own ? own : CitContext.entity;
			final CitRules.Match match = animatable instanceof net.minecraft.world.level.block.entity.BlockEntity block ? CitRules.matchBlock(block)
					: CitContext.stack != null ? CitRules.match(CitContext.stack) : CitRules.matchEntity(entity);

			if (match != null)
				return CitRules.animation(match, original.call(instance, animatable));
		}

		return original.call(instance, animatable);
	}
}
