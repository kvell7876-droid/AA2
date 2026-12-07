package com.assetsadditions.core.cit;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The stack whose animations are being processed right now. Animation lookups only receive the animatable (the item), so the stack, which carries the custom name,
 * is remembered here for the duration of {@code GeoModel#handleAnimations}. Rendering is single threaded
 */
public final class CitContext {
	@Nullable
	public static ItemStack stack;
	/** The entity being animated, for GeckoLib's replaced-entity renderers whose animatable isn't the entity itself */
	@Nullable
	public static Entity entity;

	private CitContext() {}
}
