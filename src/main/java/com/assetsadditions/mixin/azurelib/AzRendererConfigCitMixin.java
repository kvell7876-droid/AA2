package com.assetsadditions.mixin.azurelib;

import com.assetsadditions.azurelib.AzCit;
import com.assetsadditions.core.PackFx;
import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.TextureInspector;
import com.assetsadditions.core.render.PackRenderTypes;
import com.assetsadditions.core.cit.CitRules;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import mod.azure.azurelib.common.render.AzRendererConfig;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Rename-based resource pack rules (see {@link CitRules}): swaps the texture and the model of AzureLib items, armor, mobs and block entities depending on the item and its
 * custom name, the mob's name tag or the block. Every renderer, the provider that fetches the baked model and the render layers ask the config, so this is the one place
 */
@Mixin(value = AzRendererConfig.class, remap = false)
public abstract class AzRendererConfigCitMixin {
	@ModifyReturnValue(method = "textureLocation(Lnet/minecraft/world/entity/Entity;Ljava/lang/Object;)Lnet/minecraft/resources/ResourceLocation;", at = @At("RETURN"))
	private ResourceLocation packfx$citTexture(ResourceLocation original, @Nullable Entity entity, Object animatable) {
		if (!PackFxConfig.cit() || AzCit.bypass)
			return original;

		final CitRules.Match match = AzCit.matchFor(animatable);

		return match != null ? CitRules.texture(match, original) : original;
	}

	/**
	 * The render type of the config was made from the texture of the pack: the same kind is made for the texture of the rule. A cutout render type of a texture with
	 * semi-transparent pixels (or {@code "translucent": true} in its {@code .png.mcmeta}) is replaced by the translucent one, as GeckoLib's is
	 */
	@ModifyReturnValue(method = "getRenderType(Lnet/minecraft/world/entity/Entity;Ljava/lang/Object;)Lnet/minecraft/client/renderer/RenderType;", at = @At("RETURN"))
	@SuppressWarnings({"rawtypes", "unchecked"})
	private RenderType packfx$citRenderType(RenderType original, @Nullable Entity entity, Object animatable) {
		if (AzCit.bypass)
			return original;

		final AzRendererConfig config = (AzRendererConfig)(Object)this;
		RenderType result = original;

		if (PackFxConfig.cit() && AzCit.matchFor(animatable) != null) {
			final ResourceLocation from;

			AzCit.bypass = true;

			try {
				from = config.textureLocation(entity, animatable);
			}
			finally {
				AzCit.bypass = false;
			}

			final ResourceLocation to = config.textureLocation(entity, animatable);

			if (!from.equals(to))
				result = AzCit.retarget(original, from, to);
		}

		if (!PackFxConfig.translucency())
			return result;

		final ResourceLocation texture = config.textureLocation(entity, animatable);

		if (texture == null || !AzCit.isCutout(result, texture) || !TextureInspector.isTranslucent(texture))
			return result;

		if (PackFxConfig.verbose() && AzCit.LOGGED_TRANSLUCENT.add(texture))
			PackFx.LOGGER.info("The render type of {} is made translucent (AzureLib): the texture has semi-transparent pixels or \"translucent\": true in its .png.mcmeta", texture);

		return PackRenderTypes.translucent(texture);
	}

	@ModifyReturnValue(method = "modelLocation(Lnet/minecraft/world/entity/Entity;Ljava/lang/Object;)Lnet/minecraft/resources/ResourceLocation;", at = @At("RETURN"))
	private ResourceLocation packfx$citModel(ResourceLocation original, @Nullable Entity entity, Object animatable) {
		if (!PackFxConfig.cit())
			return original;

		final CitRules.Match match = AzCit.matchFor(animatable);

		return match != null ? CitRules.model(match, original) : original;
	}
}
