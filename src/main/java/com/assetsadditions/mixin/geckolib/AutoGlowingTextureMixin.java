package com.assetsadditions.mixin.geckolib;

import com.assetsadditions.core.PackFx;
import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.TextureInspector;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import software.bernie.geckolib.cache.texture.AutoGlowingTexture;

/**
 * Makes GeckoLib's emissive texture lookup prefer the standard {@code _e} suffix over its own {@code _glowmask} one
 * <p>
 * If no {@code _e} file exists, GeckoLib's original {@code _glowmask} behaviour is used, so existing mods and packs keep working
 */
@Mixin(value = AutoGlowingTexture.class, remap = false)
public abstract class AutoGlowingTextureMixin {
	@WrapOperation(method = "getEmissiveResource",
			at = @At(value = "INVOKE", target = "appendToPath(Lnet/minecraft/resources/ResourceLocation;Ljava/lang/String;)Lnet/minecraft/resources/ResourceLocation;"))
	private static ResourceLocation packfx$preferEmissiveSuffix(ResourceLocation baseResource, String suffix, Operation<ResourceLocation> original) {
		final String forced = PackFx.GLOW_SUFFIX.get();

		if (forced != null)
			return original.call(baseResource, forced);

		if (PackFxConfig.emissive() && TextureInspector.exists(PackFx.emissiveTexture(baseResource)))
			return original.call(baseResource, PackFx.EMISSIVE_SUFFIX);

		return original.call(baseResource, suffix);
	}
}
