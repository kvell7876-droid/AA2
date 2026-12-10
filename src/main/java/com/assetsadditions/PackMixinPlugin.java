package com.assetsadditions;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** Applies the mixins of an engine only when that engine's mod is installed (both GeckoLib and AzureLib are optional) */
public final class PackMixinPlugin implements IMixinConfigPlugin {
	private static final String PREFIX = "com.assetsadditions.mixin.";

	@Override
	public void onLoad(String mixinPackage) {}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		if (mixinClassName.startsWith(PREFIX + "geckolib."))
			return loaded("geckolib");

		if (mixinClassName.startsWith(PREFIX + "azurelib."))
			return loaded("azurelib");

		return true;
	}

	private static boolean loaded(String modId) {
		try {
			return net.neoforged.fml.loading.LoadingModList.get().getModFileById(modId) != null;
		}
		catch (RuntimeException | LinkageError ex) {
			return false;
		}
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
