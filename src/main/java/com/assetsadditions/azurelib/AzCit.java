package com.assetsadditions.azurelib;

import com.assetsadditions.core.cit.CitRules;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Function;

/** What an AzureLib animatable is, handed to the rename rules of the core, which know only entities, blocks and item stacks */
public final class AzCit {
	private AzCit() {}

	/** The rule matching what is being drawn (a mob by its name tag, a block by its position, an item or armor piece by its custom name), or null */
	@Nullable
	public static CitRules.Match matchFor(@Nullable Object animatable) {
		if (animatable instanceof Entity entity)
			return CitRules.matchEntity(entity);

		if (animatable instanceof BlockEntity block)
			return CitRules.matchBlock(block);

		if (animatable instanceof ItemStack stack)
			return CitRules.match(stack);

		return null;
	}

	/** Set while the texture the pack did not touch is asked for (see {@link #retarget}): the rename rules must then leave the texture alone */
	public static boolean bypass;

	/** The render types AzureLib's configs build from one texture, which is all that is known about the texture of a render type that has been made already */
	private static final List<Function<ResourceLocation, RenderType>> FACTORIES = List.of(RenderType::entitySolid, RenderType::entityCutout, RenderType::entityCutoutNoCull,
			RenderType::entityCutoutNoCullZOffset, RenderType::entityTranslucent, RenderType::entityTranslucentCull, RenderType::itemEntityTranslucentCull, RenderType::entityNoOutline,
			RenderType::entitySmoothCutout, RenderType::armorCutoutNoCull);

	/**
	 * AzureLib builds the render type of a renderer from the texture of the config once, and every draw uses it, so a texture changed by a rename rule would be ignored when drawing.
	 * Makes the same kind of render type for the new texture; a render type of another kind is returned as it is
	 */
	public static RenderType retarget(RenderType renderType, ResourceLocation from, ResourceLocation to) {
		for (Function<ResourceLocation, RenderType> factory : FACTORIES) {
			if (renderType == factory.apply(from))
				return factory.apply(to);
		}

		return renderType;
	}

	/** Textures whose render type was made translucent, for the log */
	public static final java.util.Set<ResourceLocation> LOGGED_TRANSLUCENT = java.util.concurrent.ConcurrentHashMap.newKeySet();

	/** Whether the render type is a cutout one (of armor or of anything else) of the texture: the kinds that a translucent texture needs to replace */
	public static boolean isCutout(RenderType renderType, ResourceLocation texture) {
		return renderType == RenderType.entityCutoutNoCull(texture) || renderType == RenderType.entityCutout(texture) || renderType == RenderType.entityCutoutNoCullZOffset(texture)
				|| renderType == RenderType.armorCutoutNoCull(texture);
	}
}
