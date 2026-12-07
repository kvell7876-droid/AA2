package com.assetsadditions.azurelib.layer;

import com.assetsadditions.core.PackFx;
import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.TextureInspector;
import com.assetsadditions.core.render.PackRenderTypes;
import mod.azure.azurelib.common.model.AzBone;
import mod.azure.azurelib.common.render.AzRendererPipelineContext;
import mod.azure.azurelib.common.render.layer.AzRenderLayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws the model a second time with the translucency companion texture ({@code foo_t.png} next to {@code foo.png}), after everything else, as {@code PackTranslucentGeoLayer}
 * does for GeckoLib: the main texture is drawn as usual (opaque, writing depth), then the companion texture, which holds only the semi-transparent parts, is blended on top.
 * Nothing is drawn for textures without a companion file
 */
public class PackTranslucentAzLayer<K, T> implements AzRenderLayer<K, T> {
	private static boolean failed;

	@Override
	public void preRender(AzRendererPipelineContext<K, T> context) {}

	@Override
	public void renderForBone(AzRendererPipelineContext<K, T> context, AzBone bone) {}

	/** Drawn over the model's own surfaces, after all sorted geometry */
	@Override
	public boolean sortsTranslucency() {
		return false;
	}

	@Override
	public void render(AzRendererPipelineContext<K, T> context) {
		if (failed || !PackFxConfig.translucency() || !PackFxConfig.translucentCompanion())
			return;

		final float fade = AzRules.fade(context);

		if (fade <= 0f || AzRules.invisible(context) || AzRules.inGui())
			return;

		try {
			final ResourceLocation texture = context.rendererPipeline().config().textureLocation(context.currentEntity(), context.animatable());

			if (texture == null)
				return;

			final TextureInspector.Companions companions = TextureInspector.companions(texture);

			if (!companions.translucentCompanion())
				return;

			final RenderType type = PackRenderTypes.translucentLayer(companions.translucentId());

			AzRules.drawPass(context, type, AzRules.withAlpha(context.renderColor(), fade));
		}
		catch (RuntimeException ex) {
			// Never take the game down over a cosmetic overlay: log it once and stop drawing it
			failed = true;

			PackFx.LOGGER.error("The translucency layer (AzureLib) failed and has been disabled until the game is restarted", ex);
		}
	}
}
