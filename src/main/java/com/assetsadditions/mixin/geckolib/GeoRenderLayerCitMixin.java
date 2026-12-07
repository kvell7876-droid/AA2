package com.assetsadditions.mixin.geckolib;

import com.assetsadditions.geckolib.GeoCit;

import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.cit.CitRules;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.renderer.GeoArmorRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Render layers (emissive, translucent) ask the renderer for the texture; for armor whose renderer picks its own texture, apply the rename rules there too
 */
@Mixin(value = GeoRenderLayer.class, remap = false)
public abstract class GeoRenderLayerCitMixin<T extends GeoAnimatable> {
	@ModifyReturnValue(method = "getTextureResource", at = @At("RETURN"), require = 0)
	private ResourceLocation packfx$citTexture(ResourceLocation original, T animatable) {
		final GeoRenderLayer<T> self = (GeoRenderLayer<T>)(Object)this;

		if (!PackFxConfig.cit() || !(self.getRenderer() instanceof GeoArmorRenderer<?>))
			return original;

		final CitRules.Match match = GeoCit.matchFor(animatable, self.getRenderer());

		return match != null ? CitRules.texture(match, original) : original;
	}
}
