package com.assetsadditions.mixin.geckolib;

import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.render.PackRenderTypes;
import com.assetsadditions.core.TextureInspector;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import software.bernie.geckolib.model.GeoModel;

/**
 * Switches GeckoLib's default (cutout) render type to a translucent one when the texture contains semi-transparent pixels,
 * so resource packs can ship translucent textures for any GeckoLib model without code changes
 * <p>
 * Renderers/models that override {@code getRenderType} with their own render type are left alone
 */
@Mixin(value = GeoModel.class, remap = false)
public abstract class GeoModelMixin {
	@WrapOperation(method = "getRenderType",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/RenderType;entityCutoutNoCull(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/RenderType;"),
			require = 0)
	private RenderType packfx$translucentIfNeeded(ResourceLocation texture, Operation<RenderType> original) {
		return PackFxConfig.translucency() && TextureInspector.isTranslucent(texture) ? PackRenderTypes.translucent(texture) : original.call(texture);
	}

	/** Bone animations are added once the model's own animations have been played */
	@org.spongepowered.asm.mixin.injection.Inject(method = "handleAnimations", at = @At("RETURN"), require = 0)
	private void packfx$afterAnimations(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		com.assetsadditions.geckolib.layer.PackBonesGeoLayer.afterAnimations(this);
	}
}
