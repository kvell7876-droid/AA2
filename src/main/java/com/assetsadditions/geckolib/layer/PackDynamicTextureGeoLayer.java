package com.assetsadditions.geckolib.layer;

import com.assetsadditions.core.NearGlow;
import com.assetsadditions.core.PackFx;
import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.render.PackRenderTypes;
import com.assetsadditions.core.TextureInspector;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * The {@code _idt} texture (immersive dynamic texture): a normal texture of the same size as the base texture that is blended over it, more or less depending on a
 * rule ({@code "idt"} in the {@code .png.mcmeta}, for example the health of the wearer). Without a rule it is simply drawn over the base texture
 */
public class PackDynamicTextureGeoLayer<T extends GeoAnimatable> extends GeoRenderLayer<T> {
	private static boolean failed;
	private static long lastLog;

	public PackDynamicTextureGeoLayer(GeoRenderer<T> renderer) {
		super(renderer);
	}

	@Override
	public void render(PoseStack poseStack, T animatable, BakedGeoModel bakedModel, @Nullable RenderType renderType, MultiBufferSource bufferSource, @Nullable VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
		if (failed)
			return;

		final ResourceLocation texture = getTextureResource(animatable);

		if (!TextureInspector.hasDynamicTexture(texture) || RuleHolder.skipDynamic(animatable, getRenderer()))
			return;

		if (animatable instanceof Entity entity && entity.isInvisible())
			return;

		// GUI previews (inventory screens, etc.) render with an orthographic projection; the blended pass is kept out of that fragile context
		if (RenderSystem.getVertexSorting() == VertexSorting.ORTHOGRAPHIC_Z)
			return;

		final float fade = animatable instanceof Entity far ? PackFxConfig.fade(far) : 1f;

		// too far away: no need to search for anything
		if (fade < 0.01f)
			return;

		final NearGlow.Rule rule = TextureInspector.rule(texture, "idt");
		final float amount = (rule == null ? 1f : RuleHolder.factor(rule, animatable, getRenderer())) * fade;

		if (PackFxConfig.verbose() && System.currentTimeMillis() - lastLog > 1000L) {
			lastLog = System.currentTimeMillis();
			PackFx.LOGGER.info("Dynamic texture of {}: rule {}, amount {}", texture, rule != null, amount);
		}

		if (amount < 0.01f)
			return;

		try {
			final ResourceLocation companion = TextureInspector.companions(texture).dynamicTextureId();
			final RenderType type = PackRenderTypes.translucentLayer(companion);

			// see PackTranslucentGeoLayer: every buffer request inside this pass is answered with the one buffer of the pass
			final MultiBufferSource singleBuffer = t -> bufferSource.getBuffer(type);
			final int argb = getRenderer().getRenderColor(animatable, partialTick, packedLight).argbInt();

			getRenderer().reRender(bakedModel, poseStack, singleBuffer, animatable, type, singleBuffer.getBuffer(type), partialTick, packedLight, packedOverlay,
								   Math.round((argb >>> 24) * Math.min(1f, amount)) << 24 | (argb & 0xFFFFFF));
		}
		catch (RuntimeException ex) {
			failed = true;

			PackFx.LOGGER.error("The dynamic texture layer failed and has been disabled until the game is restarted", ex);
		}
	}
}
