package com.assetsadditions.mixin.azurelib;

import com.assetsadditions.azurelib.layer.PackFgmBreastAzLayer;
import mod.azure.azurelib.common.model.AzBone;
import mod.azure.azurelib.common.render.AzRendererPipelineContext;
import mod.azure.azurelib.common.render.armor.AzArmorModelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

/** Poses the Female Gender Mod breast bones of an armor right before each is drawn: AzureLib runs the animation after the render layers' preRender, which would undo an earlier pose */
@Mixin(value = AzArmorModelRenderer.class, remap = false)
public abstract class AzArmorModelRendererMixin {
	@Inject(method = "renderRecursively", at = @At("HEAD"))
	private void packfx$before(AzRendererPipelineContext<UUID, net.minecraft.world.item.ItemStack> context, AzBone bone, boolean isReRender, CallbackInfo ci) {
		PackFgmBreastAzLayer.before(bone);
	}

	@Inject(method = "renderRecursively", at = @At("TAIL"))
	private void packfx$after(AzRendererPipelineContext<UUID, net.minecraft.world.item.ItemStack> context, AzBone bone, boolean isReRender, CallbackInfo ci) {
		PackFgmBreastAzLayer.after(bone);
	}
}
