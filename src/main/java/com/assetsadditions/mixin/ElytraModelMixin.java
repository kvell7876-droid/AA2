package com.assetsadditions.mixin;

import com.assetsadditions.core.PackFxConfig;
import net.minecraft.client.model.ElytraModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets the wings of the (vanilla) elytra model sway when walking, running and jumping. Only entities that are not gliding are touched,
 * so the flight animation stays exactly vanilla. Applies to Elytra Slot too, which reuses this model
 */
@Mixin(ElytraModel.class)
public abstract class ElytraModelMixin {
	@Shadow @org.spongepowered.asm.mixin.Final private ModelPart rightWing;
	@Shadow @org.spongepowered.asm.mixin.Final private ModelPart leftWing;

	@Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"), require = 0)
	private void packfx$sway(LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
		if (!PackFxConfig.elytraPhysics() || entity.isFallFlying())
			return;

		final float fade = PackFxConfig.fade(entity);

		if (fade <= 0f)
			return;

		final float speed = Mth.clamp(limbSwingAmount, 0f, 1f) * fade;
		final float vertical = Mth.clamp((float)entity.getDeltaMovement().y, -1f, 1f) * fade;
		// walking: the wings lean back and open a little, with a faint flutter; rising spreads them, falling folds them in
		final float lean = speed * 0.22f + Mth.clamp(-vertical, 0f, 0.6f) * 0.15f;
		final float open = speed * 0.10f + Mth.clamp(vertical, -0.5f, 0.6f) * 0.35f + Mth.sin(limbSwing * 0.6662f) * speed * 0.05f;

		this.leftWing.xRot += lean;
		this.rightWing.xRot += lean;
		this.leftWing.zRot -= open;
		this.rightWing.zRot += open;
	}
}
