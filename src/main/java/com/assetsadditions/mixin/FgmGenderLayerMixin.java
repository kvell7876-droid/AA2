package com.assetsadditions.mixin;

import com.assetsadditions.core.compat.FgmArmorConfigs;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Female Gender Mod (optional): for chestplates whose file sets {@code skin_breasts}, the breast drawn from the wearer's skin is made a little smaller (so a model
 * with cut-outs can show it without the two surfaces fighting) and the mod's own armor-textured breast box is left out, as the armor model draws the breasts.
 * Skipped when that mod is absent
 */
@Pseudo
@Mixin(targets = {"com.wildfire.render.GenderLayer", "com.wildfire.client.render.GenderLayer"}, remap = false)
public abstract class FgmGenderLayerMixin {
	private static final String RENDER_BREAST = "renderBreast(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/RenderType;IIFZZ)V";

	/** The only ItemStack argument is the worn chestplate, for which the mod draws an armor box over the breast: not wanted here */
	@ModifyVariable(method = RENDER_BREAST, at = @At("HEAD"), argsOnly = true, require = 0)
	private ItemStack packfx$noArmorBox(ItemStack stack) {
		return FgmArmorConfigs.skinScale(stack) > 0f ? ItemStack.EMPTY : stack;
	}

	@Inject(method = RENDER_BREAST, at = @At("HEAD"), require = 0)
	private void packfx$shrinkBegin(LivingEntity entity, ItemStack stack, PoseStack poseStack, MultiBufferSource buffer, RenderType type, int light, int overlay, float alpha,
								   boolean left, boolean jacket, CallbackInfo ci) {
		final float scale = FgmArmorConfigs.skinScale(entity.getItemBySlot(EquipmentSlot.CHEST));

		if (scale > 0f && scale < 1f) {
			// The box of one breast spans 4 x 5 pixels and hangs from the chest wall (z = 0): shrink around its middle, keeping it attached to the body
			final float centerX = (left ? -2f : 2f) / 16f;
			final float centerY = 2.5f / 16f;

			poseStack.pushPose();
			poseStack.translate(centerX, centerY, 0f);
			poseStack.scale(scale, scale, scale);
			poseStack.translate(-centerX, -centerY, 0f);
		}
	}

	@Inject(method = RENDER_BREAST, at = @At("RETURN"), require = 0)
	private void packfx$shrinkEnd(LivingEntity entity, ItemStack stack, PoseStack poseStack, MultiBufferSource buffer, RenderType type, int light, int overlay, float alpha,
								 boolean left, boolean jacket, CallbackInfo ci) {
		final float scale = FgmArmorConfigs.skinScale(entity.getItemBySlot(EquipmentSlot.CHEST));

		if (scale > 0f && scale < 1f)
			poseStack.popPose();
	}
}
