package com.assetsadditions.mixin.geckolib;

import com.assetsadditions.geckolib.GeoCit;

import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.cit.CitRules;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;

/**
 * Some mods override the entity renderer's {@code getTextureLocation} and pick the texture there, bypassing the model,
 * so rename rules are applied here too, on the texture the renderer actually ended up with
 */
@Mixin(value = GeoEntityRenderer.class, remap = false)
public abstract class GeoEntityRendererCitMixin {
	@Shadow protected Entity animatable;

	@ModifyVariable(method = "getRenderType", at = @At("HEAD"), argsOnly = true, require = 0)
	private ResourceLocation packfx$citTexture(ResourceLocation texture) {
		if (!PackFxConfig.cit() || texture == null || !(this.animatable instanceof GeoAnimatable geo))
			return texture;

		final CitRules.Match match = GeoCit.matchFor(geo, (GeoRenderer<?>)(Object)this);

		return match != null ? CitRules.texture(match, texture) : texture;
	}
}
