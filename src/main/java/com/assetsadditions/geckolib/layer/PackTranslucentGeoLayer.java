package com.assetsadditions.geckolib.layer;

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
 * Draws the model a second time with the translucency companion texture ({@code foo_t.png} next to {@code foo.png}), after everything else.
 * <p>
 * Works like GeckoLib's own glow layer: the main texture is drawn as usual (opaque, writing depth), then the companion texture, which holds only the semi-transparent
 * parts (glass, lenses, ghostly effects), is blended on top. Opaque parts behind translucent ones therefore never disappear, regardless of the camera angle.
 * <p>
 * Nothing is drawn for textures without a companion file
 */
public class PackTranslucentGeoLayer<T extends GeoAnimatable> extends GeoRenderLayer<T> {
	public PackTranslucentGeoLayer(GeoRenderer<T> renderer) {
		super(renderer);
	}

	private static boolean failed;

	@Override
	public void render(PoseStack poseStack, T animatable, BakedGeoModel bakedModel, @Nullable RenderType renderType, MultiBufferSource bufferSource, @Nullable VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
		if (failed || !PackFxConfig.translucency() || !PackFxConfig.translucentCompanion())
			return;

		final float fade = animatable instanceof Entity far ? PackFxConfig.fade(far) : 1f;

		if (fade <= 0f)
			return;

		if (animatable instanceof Entity entity && entity.isInvisible())
			return;

		// GUI previews (inventory screens, etc.) render with an orthographic projection. The overlay pass isn't drawn there, keeping it out of that fragile context
		if (RenderSystem.getVertexSorting() == VertexSorting.ORTHOGRAPHIC_Z)
			return;

		try {
			final TextureInspector.Companions companions = TextureInspector.companions(getTextureResource(animatable));

			if (!companions.translucentCompanion())
				return;

			final ResourceLocation companion = companions.translucentId();

			final RenderType translucentType = PackRenderTypes.translucentLayer(companion);

			// Some renderers (e.g. dynamic ones swapping render types per bone) request other buffers while drawing, which makes the buffer source close the one in use
			// ("Not building!"). Inside this pass every request is answered with the one translucent buffer, so it's never closed mid-pass
			final MultiBufferSource singleBuffer = type -> bufferSource.getBuffer(translucentType);

			getRenderer().reRender(bakedModel, poseStack, singleBuffer, animatable, translucentType, singleBuffer.getBuffer(translucentType), partialTick, packedLight, packedOverlay,
								   fadeAlpha(getRenderer().getRenderColor(animatable, partialTick, packedLight).argbInt(), fade));
		}
		catch (RuntimeException ex) {
			// Never take the game down over a cosmetic overlay: log it once and stop drawing it
			failed = true;

			PackFx.LOGGER.error("The translucency layer failed and has been disabled until the game is restarted", ex);
		}
	}

	private static int fadeAlpha(int argb, float fade) {
		return fade >= 1f ? argb : Math.round((argb >>> 24) * fade) << 24 | (argb & 0xFFFFFF);
	}
}
