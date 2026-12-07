package com.assetsadditions.mixin;

import com.assetsadditions.core.ElytraTextures;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla elytra: the texture follows the worn GeckoLib chestplate, see {@link ElytraTextures} */
@Mixin(ElytraLayer.class)
public abstract class ElytraLayerMixin {
	private static final String RENDER = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V";

	@Inject(method = RENDER, at = @At("HEAD"), require = 0)
	private void packfx$begin(com.mojang.blaze3d.vertex.PoseStack poseStack, net.minecraft.client.renderer.MultiBufferSource buffer, int light, LivingEntity entity,
							  float a, float b, float c, float d, float e, float f, CallbackInfo ci) {
		ElytraTextures.begin(entity);
	}

	@Inject(method = RENDER, at = @At("RETURN"), require = 0)
	private void packfx$end(com.mojang.blaze3d.vertex.PoseStack poseStack, net.minecraft.client.renderer.MultiBufferSource buffer, int light, LivingEntity entity,
							float a, float b, float c, float d, float e, float f, CallbackInfo ci) {
		ElytraTextures.extraPasses(ElytraTextures.modelOf(this), poseStack, buffer, light);
		ElytraTextures.end();
	}

	@WrapOperation(method = RENDER,
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/RenderType;armorCutoutNoCull(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/RenderType;"),
			require = 0)
	private RenderType packfx$texture(ResourceLocation texture, Operation<RenderType> original) {
		return original.call(ElytraTextures.resolve(texture));
	}
}
