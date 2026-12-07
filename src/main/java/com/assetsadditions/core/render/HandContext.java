package com.assetsadditions.core.render;

import net.minecraft.world.item.ItemDisplayContext;

/** How the item that is being drawn right now is shown (set while {@code ItemRenderer.render} runs), for the engines whose renderer does not tell it */
public final class HandContext {
	private static ItemDisplayContext current;

	private HandContext() {}

	public static void set(ItemDisplayContext context) {
		current = context;
	}

	public static ItemDisplayContext get() {
		return current;
	}

	public static boolean firstPerson() {
		return current != null && current.firstPerson();
	}
}
