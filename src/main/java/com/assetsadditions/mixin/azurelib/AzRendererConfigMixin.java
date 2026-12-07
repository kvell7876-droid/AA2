package com.assetsadditions.mixin.azurelib;

import com.assetsadditions.azurelib.layer.PackBonesAzLayer;
import com.assetsadditions.azurelib.layer.PackDynamicTextureAzLayer;
import com.assetsadditions.azurelib.layer.PackEmissiveAzLayer;
import com.assetsadditions.azurelib.layer.PackFgmBreastAzLayer;
import com.assetsadditions.azurelib.layer.PackTranslucentAzLayer;
import mod.azure.azurelib.common.render.AzRendererConfig;
import mod.azure.azurelib.common.render.layer.AzAutoGlowingLayer;
import mod.azure.azurelib.common.render.layer.AzRenderLayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * Attaches the layers of the addon to every AzureLib renderer: AzureLib has no hook for that, a renderer gets the layers its config was built with, so the list the
 * config gives out is extended once (the {@code _e} glow is not added if the owning mod already has an {@link AzAutoGlowingLayer}, which then uses the {@code _e} file too)
 */
@Mixin(value = AzRendererConfig.class, remap = false)
public abstract class AzRendererConfigMixin<K, T> {
	@Shadow @Final private List<AzRenderLayer<K, T>> renderLayers;
	@Unique private List<AzRenderLayer<K, T>> packfx$layers;

	@Inject(method = "renderLayers", at = @At("RETURN"), cancellable = true)
	private void packfx$addLayers(CallbackInfoReturnable<List<AzRenderLayer<K, T>>> cir) {
		if (this.packfx$layers == null) {
			final List<AzRenderLayer<K, T>> all = new ArrayList<>(this.renderLayers);
			int firstGlow = -1;

			for (int i = 0; i < all.size(); i++) {
				if (all.get(i) instanceof AzAutoGlowingLayer<?, ?> && firstGlow < 0)
					firstGlow = i;
			}

			// The _idt texture, blended over the model by a rule: under every glow layer, so it never covers a glow
			all.add(firstGlow < 0 ? all.size() : firstGlow, new PackDynamicTextureAzLayer<>());

			if (firstGlow < 0)
				all.add(new PackEmissiveAzLayer<>());

			// The glow of an _iet texture, which a rule (nearGlow...) changes; the _e glow above always shines
			all.add(new PackEmissiveAzLayer<>(true));

			// Last, so the translucent pass is drawn on top of the model and of its glow layers
			all.add(new PackTranslucentAzLayer<>());

			// Armor: the breast bones of Female Gender Mod (after the passes above, so they are posed too)
			if ((Object)this instanceof mod.azure.azurelib.common.render.armor.AzArmorRendererConfig)
				all.add(new PackFgmBreastAzLayer<>());

			// Very last: puts the bones changed for this render back, once every pass is done
			all.add(new PackBonesAzLayer<>());

			this.packfx$layers = java.util.Collections.unmodifiableList(all);
		}

		cir.setReturnValue(this.packfx$layers);
	}
}
