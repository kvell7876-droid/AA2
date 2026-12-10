package com.assetsadditions;

import com.assetsadditions.core.HoodToggle;
import com.assetsadditions.core.PackFx;
import com.assetsadditions.core.PackFxCommand;
import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.PackFxReloadListener;
import com.assetsadditions.core.engine.Engines;
import com.assetsadditions.geckolib.GeckoLibEngine;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import com.assetsadditions.core.compat.FgmArmorConfigs;
import com.assetsadditions.core.compat.FgmCompat;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@Mod(value = PackFx.MODID, dist = Dist.CLIENT)
public final class AssetsAdditions {
	public AssetsAdditions(IEventBus modBus, ModContainer container) {
		// Optional engines: their classes are not touched when the mod is missing
		if (GeckoLibEngine.present())
			Engines.register(new GeckoLibEngine(), modBus);

		if (com.assetsadditions.azurelib.AzureLibEngine.present())
			Engines.register(new com.assetsadditions.azurelib.AzureLibEngine(), modBus);

		modBus.addListener(AssetsAdditions::registerReloadListeners);
		modBus.addListener(AssetsAdditions::registerIconModels);
		modBus.addListener(HoodToggle::register);
		net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(HoodToggle::tick);
		net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(PackFxCommand::register);

		// Female Gender Mod armor settings from resource packs (only if that mod is installed)
		if (FgmCompat.isLoaded())
			modBus.addListener(EventPriority.HIGHEST, (RegisterCapabilitiesEvent ev) -> FgmArmorConfigs.registerCapabilities(ev));

		PackFx.LOGGER.info("AssetsAdditions {} loaded, model engines: {}", container.getModInfo().getVersion(), Engines.summary());

		container.registerConfig(ModConfig.Type.CLIENT, PackFxConfig.SPEC);
		container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new com.assetsadditions.core.gui.PackFxConfigScreen(parent));
	}

	/** The icon models named by rename rules ({@code icon=}) are not used by any item, so they have to be asked for explicitly */
	private static void registerIconModels(final net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional ev) {
		for (net.minecraft.resources.ResourceLocation id : com.assetsadditions.core.cit.CitRules.scanIconModels(net.minecraft.client.Minecraft.getInstance().getResourceManager()))
			ev.register(net.minecraft.client.resources.model.ModelResourceLocation.standalone(id));
	}

	private static void registerReloadListeners(final RegisterClientReloadListenersEvent ev) {
		ev.registerReloadListener(new PackFxReloadListener());
	}
}
