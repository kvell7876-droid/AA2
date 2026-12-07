package com.assetsadditions.core.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Function;

/**
 * The render type of the glow of armor.
 * <p>
 * The vanilla armor render type ({@code armor_cutout_no_cull}) draws the model with a small depth offset towards the camera. GeckoLib's glow type has none, so the
 * glow, which lies exactly on the surface of the model, ended up behind it and was never seen (armors that are drawn with {@code entity_translucent} have no such
 * offset, so their glow was fine). This is the glow type of GeckoLib with the same offset as the armor has.
 */
public final class ArmorGlowType extends RenderType {
	private static final Function<ResourceLocation, RenderType> TYPES = Util.memoize(texture -> RenderType.create("assets_additions_armor_glow", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true,
			RenderType.CompositeState.builder()
					.setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
					.setTextureState(new net.minecraft.client.renderer.RenderStateShard.TextureStateShard(texture, false, false))
					.setTransparencyState(TRANSLUCENT_TRANSPARENCY)
					.setOverlayState(OVERLAY)
					.setWriteMaskState(COLOR_DEPTH_WRITE)
					.setLayeringState(VIEW_OFFSET_Z_LAYERING)
					.createCompositeState(false)));

	private ArmorGlowType() {
		super("", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, false, () -> {}, () -> {});
	}

	public static RenderType of(ResourceLocation texture) {
		return TYPES.apply(texture);
	}
}
