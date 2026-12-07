package com.assetsadditions.core;

import com.assetsadditions.core.engine.Engines;

import com.assetsadditions.core.cit.CitRules;
import com.assetsadditions.core.compat.FgmArmorConfigs;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

/**
 * Clears the {@link TextureInspector} caches and reloads the rename rules whenever resources are reloaded (F3+T, resource pack changes, etc.)
 */
public final class PackFxReloadListener implements ResourceManagerReloadListener {
	@Override
	public void onResourceManagerReload(ResourceManager resourceManager) {
		TextureInspector.clear();
		Engines.onResourcesReloaded();
		CitRules.reload(resourceManager);
		FgmArmorConfigs.reload(resourceManager);
		ArmorSets.reload(resourceManager);
		BoneAnimations.reload(resourceManager);
	}
}
