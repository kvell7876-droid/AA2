package com.assetsadditions.mixin.azurelib;

import com.assetsadditions.core.PackFx;
import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.TextureInspector;
import mod.azure.azurelib.common.cache.texture.AutoGlowingTexture;
import mod.azure.azurelib.common.cache.texture.AzAbstractTexture;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Makes AzureLib's emissive texture lookup prefer the standard {@code _e} suffix over its own {@code _glowmask} one (the same as for GeckoLib)
 * <p>
 * If no {@code _e} file exists, AzureLib's original behaviour is used, so existing mods and packs keep working
 */
@Mixin(value = AzAbstractTexture.class, remap = false)
public abstract class AzAbstractTextureMixin {
	@Inject(method = "getEmissiveResource", at = @At("HEAD"), cancellable = true)
	private static void packfx$preferEmissiveSuffix(ResourceLocation baseResource, CallbackInfoReturnable<ResourceLocation> cir) {
		String suffix = PackFx.GLOW_SUFFIX.get();

		if (suffix == null && PackFxConfig.emissive() && TextureInspector.exists(PackFx.emissiveTexture(baseResource)))
			suffix = PackFx.EMISSIVE_SUFFIX;

		if (suffix == null)
			return;

		// AzureLib remembers its own lookups by the base texture only, so a lookup with another suffix is made here, without that cache
		final ResourceLocation path = AzAbstractTexture.appendToPath(baseResource, suffix);

		com.assetsadditions.azurelib.TextureAccess.generate(path, textureManager -> textureManager.register(path, new AutoGlowingTexture(baseResource, path)));

		cir.setReturnValue(path);
	}
}
