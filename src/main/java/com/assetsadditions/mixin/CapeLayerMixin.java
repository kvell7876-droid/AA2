package com.assetsadditions.mixin;

import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.CapePhysics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Optionally hides the vanilla cape while the worn chestplate draws its own geocape (config option {@code capePriority}) */
@Mixin(CapeLayer.class)
public abstract class CapeLayerMixin {
	@Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void packfx$hideVanillaCape(com.mojang.blaze3d.vertex.PoseStack poseStack, net.minecraft.client.renderer.MultiBufferSource buffer, int packedLight, AbstractClientPlayer player,
										float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
		switch (PackFxConfig.capePriority()) {
			case 1 -> {
				if (CapePhysics.hasArmorCape(player))
					ci.cancel();
			}
			case 3 -> ci.cancel();
			default -> {}
		}
	}
}
