package com.assetsadditions.mixin.geckolib;

import com.assetsadditions.core.PackFxConfig;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.NativeImage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * GeckoLib cuts the glowing pixels out of the base texture and draws them only in the glow layer, so a glow pixel that isn't fully opaque (a soft mask, or a
 * frame of an animation) leaves a see-through hole in the model. With this the base pixel stays: the glow is drawn over it, like OptiFine's emissive textures
 */
@Mixin(targets = "software.bernie.geckolib.resource.GeoGlowingTextureMeta", remap = false)
public abstract class GlowKeepBaseMixin {
	/** The second {@code setPixelRGBA} call of the loop clears the pixel of the original image */
	@WrapOperation(method = "createImageMask",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/NativeImage;setPixelRGBA(III)V", ordinal = 1), require = 0)
	private void packfx$keepBase(NativeImage image, int x, int y, int color, Operation<Void> original) {
		if (!PackFxConfig.on(PackFxConfig.KEEP_BASE))
			original.call(image, x, y, color);
	}
}
