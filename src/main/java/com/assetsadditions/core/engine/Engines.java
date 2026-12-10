package com.assetsadditions.core.engine;

import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** The engines that are present in the game, in the order they were registered */
public final class Engines {
	private static final List<Engine> ENGINES = new CopyOnWriteArrayList<>();

	private Engines() {}

	/** Adds the engine and lets it hook itself in */
	public static void register(Engine engine, net.neoforged.bus.api.IEventBus modBus) {
		ENGINES.add(engine);
		engine.init(modBus);
	}

	public static List<Engine> all() {
		return ENGINES;
	}

	/** The engine names for the startup log and the check report, "none" when no engine is installed */
	public static String summary() {
		if (ENGINES.isEmpty())
			return "none";

		final StringBuilder names = new StringBuilder();

		for (Engine engine : ENGINES) {
			if (names.length() > 0)
				names.append(", ");

			names.append(engine.name());
		}

		return names.toString();
	}

	public static void onResourcesReloaded() {
		for (Engine engine : ENGINES)
			engine.onResourcesReloaded();
	}

	public static int recreateTextures() {
		int count = 0;

		for (Engine engine : ENGINES)
			count += engine.recreateTextures();

		return count;
	}

	/** Whether any engine has this model */
	public static boolean hasModel(ResourceLocation id) {
		for (Engine engine : ENGINES) {
			if (engine.hasModel(id))
				return true;
		}

		return false;
	}

	/** Whether any engine has this animation */
	public static boolean hasAnimation(ResourceLocation id) {
		for (Engine engine : ENGINES) {
			if (engine.hasAnimation(id))
				return true;
		}

		return false;
	}
}
