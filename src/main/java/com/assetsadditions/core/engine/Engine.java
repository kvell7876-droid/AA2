package com.assetsadditions.core.engine;

import net.minecraft.resources.ResourceLocation;

/**
 * A model engine the addon works with (GeckoLib now; AzureLib and plain Java models to come). The core, which holds the rules, the settings, the checks and the commands,
 * knows nothing of an engine except what is asked here, so an engine can be added without touching the core
 */
public interface Engine {
	/** Name for the log and the report */
	String name();

	/** The mod is loading: hook the engine's own events and log whether the engine library is usable */
	void init(net.neoforged.bus.api.IEventBus modBus);

	/** The resource packs were (re)loaded: forget what was learned from the old ones */
	void onResourcesReloaded();

	/** Rebuild the textures the engine keeps (the command {@code /assetsadditions textures}), returns how many */
	int recreateTextures();

	/** Whether the engine has a model of this id loaded (a rename rule may name one) */
	boolean hasModel(ResourceLocation id);

	/** Whether the engine has an animation file of this id loaded */
	boolean hasAnimation(ResourceLocation id);
}
