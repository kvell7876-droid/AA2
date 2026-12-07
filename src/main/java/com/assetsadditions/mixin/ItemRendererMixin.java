package com.assetsadditions.mixin;

import com.assetsadditions.core.cit.CitRules;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets a rename rule give the item another model for the inventory, item frames and the ground ({@code icon=} in the rule), see {@link CitRules} */
@Mixin(ItemRenderer.class)
public abstract class ItemRendererMixin {
	@Unique
	private static boolean packfx$busy;

	/** Remembers how the item is drawn (first person hand, third person, inventory...) while its renderer runs: AzureLib's item renderer does not tell it */
	@Inject(method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V",
			at = @At("HEAD"), require = 0)
	private void packfx$remember(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack poseStack, MultiBufferSource buffer, int light, int overlay, BakedModel model, CallbackInfo ci) {
		com.assetsadditions.core.render.HandContext.set(context);
	}

	@Inject(method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V",
			at = @At("RETURN"), require = 0)
	private void packfx$forget(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack poseStack, MultiBufferSource buffer, int light, int overlay, BakedModel model, CallbackInfo ci) {
		com.assetsadditions.core.render.HandContext.set(null);
	}

	@Inject(method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void packfx$icon(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack poseStack, MultiBufferSource buffer, int light, int overlay, BakedModel model, CallbackInfo ci) {
		if (packfx$busy || !CitRules.hasIcons())
			return;

		final ResourceLocation id = CitRules.iconFor(stack, context.getSerializedName());

		if (id == null)
			return;

		final var manager = Minecraft.getInstance().getModelManager();
		final BakedModel icon = manager.getModel(ModelResourceLocation.standalone(id));

		if (icon == null || icon == manager.getMissingModel())
			return;

		packfx$busy = true;

		try {
			((ItemRenderer)(Object)this).render(stack, context, leftHand, poseStack, buffer, light, overlay, icon);
		}
		finally {
			packfx$busy = false;
		}

		ci.cancel();
	}
}
