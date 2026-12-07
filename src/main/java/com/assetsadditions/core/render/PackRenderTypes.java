package com.assetsadditions.core.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Function;

/**
 * Render types used by the addon. Extends {@link RenderType} only to reach its protected render state constants
 */
public final class PackRenderTypes extends RenderType {
	/**
	 * Translucent overlay pass for {@code foo_t.png}: like {@code entityTranslucent}, but nudged slightly towards the camera (the same z-layering vanilla uses for decals),
	 * so it never z-fights with the identical geometry the main pass has already drawn
	 */
	private static final Function<ResourceLocation, RenderType> TRANSLUCENT_LAYER = Util.memoize(texture -> create(
			"assets_additions_translucent_layer", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, true,
			CompositeState.builder()
					.setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
					.setTextureState(new TextureStateShard(texture, false, false))
					.setTransparencyState(TRANSLUCENT_TRANSPARENCY)
					.setCullState(NO_CULL)
					.setLightmapState(LIGHTMAP)
					.setOverlayState(OVERLAY)
					.setLayeringState(VIEW_OFFSET_Z_LAYERING)
					.createCompositeState(true)));

	private PackRenderTypes() {
		super("assets_additions_unused", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
	}

	public static RenderType translucentLayer(ResourceLocation texture) {
		return TRANSLUCENT_LAYER.apply(texture);
	}

	/** The translucent render type to use for the texture */
	public static RenderType translucent(ResourceLocation texture) {
		return RenderType.entityTranslucent(texture);
	}
}
