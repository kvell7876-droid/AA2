package com.assetsadditions.core.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Function;

/**
 * The render type of the glow of a held item in the first person view with an Iris shader pack.
 * <p>
 * Iris draws the hand through its own buffer and sorts the render types by their transparency group. The item's own pass (translucent for some items) would
 * then be drawn after the glow and cover it. Iris puts a type with the transparency of the enchantment glint into the "decal" group, which is drawn after
 * everything else, and its entity decal shader is one Iris knows for the hand. The glow is added over the item at exactly the same depth, so the geometry
 * needs no enlarging, and a weaker glow just adds less light instead of darkening the item.
 */
public final class HandGlowType extends RenderType {
	private static final Function<ResourceLocation, RenderType> TYPES = Util.memoize(texture -> RenderType.create("assets_additions_hand_glow", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true,
			RenderType.CompositeState.builder()
					.setShaderState(RENDERTYPE_ENTITY_DECAL_SHADER)
					.setTextureState(new net.minecraft.client.renderer.RenderStateShard.TextureStateShard(texture, false, false))
					.setTransparencyState(GLINT_TRANSPARENCY)
					.setCullState(NO_CULL)
					.setLightmapState(LIGHTMAP)
					.setOverlayState(OVERLAY)
					.setDepthTestState(LEQUAL_DEPTH_TEST)
					.setWriteMaskState(COLOR_WRITE)
					.createCompositeState(false)));

	private HandGlowType() {
		super("", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, false, () -> {}, () -> {});
	}

	public static RenderType of(ResourceLocation texture) {
		return TYPES.apply(texture);
	}
}
