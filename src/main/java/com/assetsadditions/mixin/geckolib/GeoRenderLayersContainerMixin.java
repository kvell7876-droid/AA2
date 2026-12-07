package com.assetsadditions.mixin.geckolib;

import com.assetsadditions.geckolib.layer.PackBonesGeoLayer;
import com.assetsadditions.geckolib.layer.PackFgmBreastGeoLayer;
import com.assetsadditions.geckolib.layer.PackDynamicTextureGeoLayer;
import com.assetsadditions.geckolib.layer.PackEmissiveGeoLayer;
import com.assetsadditions.geckolib.layer.PackTrackerGeoLayer;
import com.assetsadditions.geckolib.layer.PackTranslucentGeoLayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.renderer.GeoArmorRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayersContainer;

import java.util.List;

/**
 * Attaches a {@link PackEmissiveGeoLayer} to every GeckoLib renderer once its layers have been compiled,
 * unless the owning mod already added an {@link AutoGlowingGeoLayer} itself
 */
@Mixin(value = GeoRenderLayersContainer.class, remap = false)
public abstract class GeoRenderLayersContainerMixin<T extends GeoAnimatable> {
	@Shadow @Final private GeoRenderer<T> renderer;
	@Shadow @Final private List<GeoRenderLayer<T>> layers;

	@Inject(method = "fireCompileRenderLayersEvent", at = @At("TAIL"))
	private void packfx$addAutomaticLayers(CallbackInfo ci) {
		this.layers.add(new PackTrackerGeoLayer<>(this.renderer));

		boolean hasAutoGlowing = false;
		int firstGlow = -1;

		for (int i = 0; i < this.layers.size() - 1; i++) {
			if (this.layers.get(i) instanceof AutoGlowingGeoLayer<?>) {
				hasAutoGlowing = true;

				if (firstGlow < 0)
					firstGlow = i;
			}
		}

		// The _idt texture, blended over the model by a rule: under every glow layer, so it never covers a glow
		this.layers.add(firstGlow < 0 ? this.layers.size() - 1 : firstGlow, new PackDynamicTextureGeoLayer<>(this.renderer));

		if (!hasAutoGlowing)
			this.layers.add(new PackEmissiveGeoLayer<>(this.renderer));

		// The glow of an _iet texture, which a rule (nearGlow...) changes; the _e glow above always shines
		this.layers.add(new PackEmissiveGeoLayer<>(this.renderer, true));

		// Armor gets the universal 'geobelt' / 'geocape' bone support
		if (this.renderer instanceof GeoArmorRenderer<?> || this.renderer instanceof software.bernie.geckolib.renderer.GeoItemRenderer<?> || this.renderer instanceof software.bernie.geckolib.renderer.GeoEntityRenderer<?>
				|| this.renderer instanceof software.bernie.geckolib.renderer.GeoReplacedEntityRenderer<?, ?> || this.renderer instanceof software.bernie.geckolib.renderer.GeoBlockRenderer<?>)
			this.layers.add(new PackBonesGeoLayer<>(this.renderer));

		// Breast bones: posed when Female Gender Mod is installed, hidden otherwise
		if (this.renderer instanceof GeoArmorRenderer<?>)
			this.layers.add(new PackFgmBreastGeoLayer<>(this.renderer));

		// Last, so the translucent pass is drawn on top of the model and of its glow layer
		this.layers.add(new PackTranslucentGeoLayer<>(this.renderer));
	}
}
