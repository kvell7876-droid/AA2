package com.assetsadditions.azurelib.layer;

import com.assetsadditions.core.NearGlow;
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
 * The {@code _idt} texture (immersive dynamic texture) for AzureLib: a normal texture of the same size as the base texture that is blended over it, more or less depending on a
 * rule ({@code "idt"} in the {@code .png.mcmeta}, for example the health of the wearer). Without a rule it is simply drawn over the base texture
 */
public class PackDynamicTextureAzLayer<K, T> implements AzRenderLayer<K, T> {
	private static boolean failed;
	private static long lastLog;

	@Override
	public void preRender(AzRendererPipelineContext<K, T> context) {}

	@Override
	public void renderForBone(AzRendererPipelineContext<K, T> context, AzBone bone) {}

	@Override
	public boolean sortsTranslucency() {
		return false;
	}

	@Override
	public void render(AzRendererPipelineContext<K, T> context) {
		if (failed)
			return;

		final ResourceLocation texture = context.rendererPipeline().config().textureLocation(context.currentEntity(), context.animatable());

		if (texture == null || !TextureInspector.hasDynamicTexture(texture) || AzRules.skipDynamic(context) || AzRules.invisible(context) || AzRules.inGui())
			return;

		final float fade = AzRules.fade(context);

		// too far away: no need to search for anything
		if (fade < 0.01f)
			return;

		final NearGlow.Rule rule = TextureInspector.rule(texture, "idt");
		final float amount = (rule == null ? 1f : AzRules.factor(rule, context)) * fade;

		if (PackFxConfig.verbose() && System.currentTimeMillis() - lastLog > 1000L) {
			lastLog = System.currentTimeMillis();
			PackFx.LOGGER.info("Dynamic texture (AzureLib) of {}: rule {}, amount {}", texture, rule != null, amount);
		}

		if (amount < 0.01f)
			return;

		try {
			final RenderType type = PackRenderTypes.translucentLayer(TextureInspector.companions(texture).dynamicTextureId());

			AzRules.drawPass(context, type, AzRules.withAlpha(context.renderColor(), Math.min(1f, amount)));
		}
		catch (RuntimeException ex) {
			failed = true;

			PackFx.LOGGER.error("The dynamic texture layer (AzureLib) failed and has been disabled until the game is restarted", ex);
		}
	}
}
