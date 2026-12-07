package com.assetsadditions.mixin.geckolib;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/** Remembers how the item is being drawn (first person, third person, inventory...), for the diagnostics of the glow layer */
@Mixin(value = GeoItemRenderer.class, remap = false)
public abstract class GeoItemRendererMixin {
	@Inject(method = "renderByItem", at = @At("HEAD"), require = 0)
	private void packfx$context(ItemStack stack, ItemDisplayContext context, PoseStack poseStack, MultiBufferSource buffer, int light, int overlay, CallbackInfo ci) {
		com.assetsadditions.geckolib.layer.PackEmissiveGeoLayer.context = context;
	}
}
