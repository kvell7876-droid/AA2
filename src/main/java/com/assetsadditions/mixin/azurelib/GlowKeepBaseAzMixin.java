package com.assetsadditions.mixin.azurelib;

import com.assetsadditions.core.PackFxConfig;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.NativeImage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The same as {@code GlowKeepBaseMixin} for GeckoLib: the base pixel stays under a glow pixel (the keepBase option) */
@Mixin(targets = "mod.azure.azurelib.common.cache.texture.GeoGlowingTextureMeta", remap = false)
public abstract class GlowKeepBaseAzMixin {
	@WrapOperation(method = "createImageMask",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/NativeImage;setPixelRGBA(III)V", ordinal = 1), require = 0)
	private void packfx$keepBase(NativeImage image, int x, int y, int color, Operation<Void> original) {
		if (!PackFxConfig.on(PackFxConfig.KEEP_BASE))
			original.call(image, x, y, color);
	}
}
