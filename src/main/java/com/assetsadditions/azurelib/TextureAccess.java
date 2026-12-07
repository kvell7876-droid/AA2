package com.assetsadditions.azurelib;

import mod.azure.azurelib.common.cache.texture.AzAbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;

import java.util.function.Consumer;

/** {@code generateTexture} of AzureLib is protected; reached through a subclass (a helper may not sit in the mixin package) */
public final class TextureAccess extends AzAbstractTexture {
	private TextureAccess() {
		super(null);
	}

	public static void generate(net.minecraft.resources.ResourceLocation path, Consumer<TextureManager> consumer) {
		generateTexture(path, consumer);
	}

	@Override
	protected com.mojang.blaze3d.pipeline.RenderCall loadTexture(net.minecraft.server.packs.resources.ResourceManager resourceManager, net.minecraft.client.Minecraft mc) {
		return null;
	}
}
