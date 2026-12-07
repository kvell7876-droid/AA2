package com.assetsadditions.mixin.azurelib;

import com.assetsadditions.core.ArmorSets;
import com.assetsadditions.core.ElytraTextures;
import mod.azure.azurelib.common.render.AzRendererPipelineContext;
import mod.azure.azurelib.common.render.armor.AzArmorRendererPipeline;
import mod.azure.azurelib.common.render.armor.AzArmorRendererPipelineContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

/**
 * Remembers what an armor piece was drawn with (the texture, with the rename rules applied, and the model): the elytra that go with the chestplate and the helmet
 * detection of the armor sets read it right after, in the same frame
 */
@Mixin(value = AzArmorRendererPipeline.class, remap = false)
public abstract class AzArmorRendererPipelineMixin {
	@Inject(method = "preRender", at = @At("TAIL"))
	private void packfx$record(AzRendererPipelineContext<UUID, ItemStack> context, boolean isReRender, CallbackInfo ci) {
		if (isReRender || !(context instanceof AzArmorRendererPipelineContext armor) || armor.currentEntity() == null)
			return;

		final var config = ((AzArmorRendererPipeline)(Object)this).config();

		ElytraTextures.record(armor.currentEntity(), armor.currentSlot(), config.textureLocation(armor.currentEntity(), armor.animatable()), armor.currentStack());
		ArmorSets.recordModel(armor.currentEntity(), armor.currentSlot(), config.modelLocation(armor.currentEntity(), armor.animatable()));
	}
}
