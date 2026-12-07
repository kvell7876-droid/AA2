package com.assetsadditions.mixin.geckolib;

import com.assetsadditions.geckolib.GeoCit;

import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.ElytraTextures;
import com.assetsadditions.core.render.PackRenderTypes;
import com.assetsadditions.core.TextureInspector;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.renderer.GeoArmorRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;
import org.spongepowered.asm.mixin.Unique;
import com.assetsadditions.core.cit.CitRules;

/**
 * Same as {@link GeoModelMixin}, for armor, which uses its own default render type
 */
@Mixin(value = GeoArmorRenderer.class, remap = false)
public abstract class GeoArmorRendererMixin {
	@WrapOperation(method = "getRenderType",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/RenderType;armorCutoutNoCull(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/RenderType;"),
			require = 0)
	private RenderType packfx$translucentIfNeeded(ResourceLocation texture, Operation<RenderType> original) {
		return PackFxConfig.translucency() && TextureInspector.isTranslucent(texture) ? PackRenderTypes.translucent(texture) : original.call(texture);
	}

	/**
	 * Some mods override the armor renderer's {@code getTextureLocation} and pick the texture there, bypassing the model,
	 * so the rename rules are applied here too, on the texture the renderer actually ended up with
	 */
	@WrapOperation(method = {"renderToBuffer", "updateAnimatedTextureFrame"},
			at = @At(value = "INVOKE", target = "Lsoftware/bernie/geckolib/renderer/GeoArmorRenderer;getTextureLocation(Lsoftware/bernie/geckolib/animatable/GeoAnimatable;)Lnet/minecraft/resources/ResourceLocation;"), require = 0)
	private ResourceLocation packfx$citTextureA(GeoArmorRenderer<?> self, GeoAnimatable animatable, Operation<ResourceLocation> original) {
		return packfx$apply(self, animatable, original.call(self, animatable));
	}

	/** Same, in case the compiler referenced the interface as the owner of the call */
	@WrapOperation(method = {"renderToBuffer", "updateAnimatedTextureFrame"},
			at = @At(value = "INVOKE", target = "Lsoftware/bernie/geckolib/renderer/GeoRenderer;getTextureLocation(Lsoftware/bernie/geckolib/animatable/GeoAnimatable;)Lnet/minecraft/resources/ResourceLocation;"), require = 0)
	private ResourceLocation packfx$citTextureB(GeoRenderer<?> self, GeoAnimatable animatable, Operation<ResourceLocation> original) {
		return packfx$apply(self, animatable, original.call(self, animatable));
	}

	/** Undo what {@code hide_bones} did to the (shared) model as soon as this armor piece has been drawn */
	@org.spongepowered.asm.mixin.injection.Inject(method = "renderToBuffer", at = @At("RETURN"), require = 0)
	private void packfx$restoreBones(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		com.assetsadditions.geckolib.layer.PackFgmBreastGeoLayer.restore();
		com.assetsadditions.geckolib.layer.PackBonesGeoLayer.restore();
	}

	@Unique
	private static ResourceLocation packfx$apply(GeoRenderer<?> self, GeoAnimatable animatable, ResourceLocation texture) {
		ResourceLocation result = texture;

		if (PackFxConfig.cit()) {
			final CitRules.Match match = GeoCit.matchFor(animatable, self);

			if (match != null)
				result = CitRules.texture(match, texture);
		}

		// The elytra drawn with this chestplate pick their texture from the one the armor ended up with
		if (self instanceof GeoArmorRenderer<?> armor && com.assetsadditions.core.ArmorSets.any()) {
			try {
				com.assetsadditions.core.ArmorSets.recordModel(armor.getCurrentEntity(), armor.getCurrentSlot(), ((software.bernie.geckolib.model.GeoModel)self.getGeoModel()).getModelResource(animatable, self));
			}
			catch (RuntimeException ignored) {
				// only used to tell armor sets apart
			}
		}

		if (self instanceof GeoArmorRenderer<?> armor)
			ElytraTextures.record(armor.getCurrentEntity(), armor.getCurrentSlot(), result, armor.getCurrentStack());

		return result;
	}
}
