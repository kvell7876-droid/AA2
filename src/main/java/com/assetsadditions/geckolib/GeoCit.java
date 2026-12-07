package com.assetsadditions.geckolib;

import com.assetsadditions.core.cit.CitRules;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.renderer.GeoArmorRenderer;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.GeoReplacedEntityRenderer;

/** What a GeckoLib renderer is drawing, handed to the rename rules of the core, which know only entities, blocks and item stacks */
public final class GeoCit {
	private GeoCit() {}

	/** The stack a GeckoLib item or armor renderer is drawing right now, if any */
	@Nullable
	public static ItemStack currentStack(@Nullable GeoRenderer<?> renderer) {
		if (renderer instanceof GeoItemRenderer<?> itemRenderer)
			return itemRenderer.getCurrentItemStack();

		if (renderer instanceof GeoArmorRenderer<?> armorRenderer)
			return armorRenderer.getCurrentStack();

		return null;
	}

	/** The entity a GeckoLib entity renderer is drawing: the animatable itself, or the replaced entity for replaced-entity renderers */
	@Nullable
	public static Entity entityOf(@Nullable Object animatable, @Nullable GeoRenderer<?> renderer) {
		if (animatable instanceof Entity entity)
			return entity;

		if (renderer instanceof GeoReplacedEntityRenderer<?, ?> replaced)
			return replaced.getCurrentEntity();

		return null;
	}

	/** The rule matching what the given renderer is drawing right now (a mob by its name tag, or an item/armor piece by its custom name), or null */
	@Nullable
	public static CitRules.Match matchFor(@Nullable GeoAnimatable animatable, @Nullable GeoRenderer<?> renderer) {
		if (animatable instanceof BlockEntity block)
			return CitRules.matchBlock(block);

		final Entity entity = entityOf(animatable, renderer);

		if (entity != null)
			return CitRules.matchEntity(entity);

		return CitRules.match(currentStack(renderer));
	}
}
