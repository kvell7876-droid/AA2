package com.assetsadditions.geckolib.layer;

import com.assetsadditions.core.PackFx;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import java.util.HashSet;
import java.util.Set;

/**
 * Attached to every GeckoLib renderer. Remembers which textures GeckoLib draws, so {@link PackRenderTypes} only touches those, and logs once
 * which render type each renderer/texture pair actually uses (handy for finding out why a model renders the way it does)
 */
public class PackTrackerGeoLayer<T extends GeoAnimatable> extends GeoRenderLayer<T> {
	private static final Set<String> LOGGED = new HashSet<>();

	public PackTrackerGeoLayer(GeoRenderer<T> renderer) {
		super(renderer);
	}

	@Override
	public void preRender(PoseStack poseStack, T animatable, BakedGeoModel bakedModel, @Nullable RenderType renderType, MultiBufferSource bufferSource,
						  @Nullable VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
		if (!com.assetsadditions.core.PackFxConfig.verbose())
			return;

		final ResourceLocation texture = getTextureResource(animatable);

		if (LOGGED.add(getRenderer().getClass().getName() + "|" + texture)) {
			final String type = String.valueOf(renderType);

			PackFx.LOGGER.info("Render type of {} with texture {}: {}", getRenderer().getClass().getName(), texture, type.length() > 160 ? type.substring(0, 160) + "..." : type);
		}
	}
}
