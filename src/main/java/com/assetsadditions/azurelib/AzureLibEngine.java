package com.assetsadditions.azurelib;

import com.assetsadditions.core.PackFx;
import com.assetsadditions.core.TextureReloadFix;
import com.assetsadditions.core.engine.Engine;
import mod.azure.azurelib.common.animation.cache.AzBakedAnimationCache;
import mod.azure.azurelib.common.model.cache.AzBakedModelCache;
import mod.azure.azurelib.common.cache.texture.AnimatableTexture;
import mod.azure.azurelib.common.cache.texture.AzAbstractTexture;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;

/** AzureLib (3.x) as a model engine of the addon. Only loaded when AzureLib is installed */
public final class AzureLibEngine implements Engine {
	public static final String MODID = "azurelib";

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
			return texture instanceof AzAbstractTexture || texture.getClass().getSimpleName().contains("Glow");
		}
	});

	public static boolean present() {
		return ModList.get().isLoaded(MODID);
	}

	@Override
	public String name() {
		return "AzureLib";
	}

	@Override
	public void init(IEventBus modBus) {
		NeoForge.EVENT_BUS.addListener(TEXTURES::tick);
		PackFx.LOGGER.info("AzureLib {} found, the {} glow, the rules, translucency, bones and rename rules are supported", ModList.get().getModContainerById(MODID).map(mod -> mod.getModInfo().getVersion().toString()).orElse("unknown"), PackFx.EMISSIVE_SUFFIX);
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
		return AzBakedModelCache.getInstance().getNullable(id) != null;
	}

	@Override
	public boolean hasAnimation(ResourceLocation id) {
		return AzBakedAnimationCache.getInstance().getNullable(id) != null;
	}
}
