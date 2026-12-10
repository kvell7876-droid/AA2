package com.assetsadditions.geckolib;

import com.assetsadditions.core.PackFx;
import com.assetsadditions.core.TextureReloadFix;
import com.assetsadditions.core.engine.Engine;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.texture.AnimatableTexture;
import software.bernie.geckolib.cache.texture.GeoAbstractTexture;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;

/** GeckoLib (4.x) as a model engine of the addon. Only loaded when GeckoLib is installed */
public final class GeckoLibEngine implements Engine {
	public static final String MODID = "geckolib";

	/** Animated textures after a resource reload (see {@link TextureReloadFix}) */
	public static final TextureReloadFix TEXTURES = new TextureReloadFix(new TextureReloadFix.Kinds() {
		@Override
		public boolean isAnimatable(AbstractTexture texture) {
			return texture instanceof AnimatableTexture;
		}

		@Override
		public boolean isAnimated(AbstractTexture texture) {
			return texture instanceof AnimatableTexture animatable && animatable.isAnimated();
		}

		@Override
		public boolean isGlow(AbstractTexture texture) {
			return texture instanceof GeoAbstractTexture;
		}
	});

	public static boolean present() {
		return ModList.get().isLoaded(MODID);
	}

	@Override
	public String name() {
		return "GeckoLib";
	}

	@Override
	public void init(IEventBus modBus) {
		NeoForge.EVENT_BUS.addListener(TEXTURES::tick);
		logSupport();
	}

	/** Rename rules need GeckoLib's renderer-aware GeoModel methods (GeckoLib 4.7.3+). Say in the log whether they are there */
	private static void logSupport() {
		try {
			final String version = ModList.get().getModContainerById(MODID).map(mod -> mod.getModInfo().getVersion().toString()).orElse("unknown");
			boolean renderAware;

			try {
				GeoModel.class.getMethod("getTextureResource", GeoAnimatable.class, GeoRenderer.class);

				renderAware = true;
			}
			catch (NoSuchMethodException ex) {
				renderAware = false;
			}

			if (renderAware)
				PackFx.LOGGER.info("GeckoLib {} found, rename rules are supported", version);
			else
				PackFx.LOGGER.warn("GeckoLib {} is too old for rename rules (4.7.3 or newer is needed), they will not work", version);
		}
		catch (RuntimeException | LinkageError ex) {
			PackFx.LOGGER.debug("Unable to check the GeckoLib version", ex);
		}
	}

	@Override
	public void onResourcesReloaded() {
		TEXTURES.reset();
	}

	@Override
	public int recreateTextures() {
		return TEXTURES.recreateAll();
	}

	@Override
	public boolean hasModel(ResourceLocation id) {
		return GeckoLibCache.getBakedModels().containsKey(id);
	}

	@Override
	public boolean hasAnimation(ResourceLocation id) {
		return GeckoLibCache.getBakedAnimations().containsKey(id);
	}
}
