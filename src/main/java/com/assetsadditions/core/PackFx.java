package com.assetsadditions.core;

import com.assetsadditions.AssetsAdditions;

import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared constants and naming helpers for the GeckoLib Pack FX addon
 */
public final class PackFx {
	public static final String MODID = "assets_additions";

	/** Name of the folder of the addon in a resource pack ({@code assets/<namespace>/assets_packfx/...}) and of its section in a {@code .png.mcmeta} */
	public static final String PACK = "assets_packfx";
	public static final Logger LOGGER = LoggerFactory.getLogger("AssetsAdditions");

	/** Suffix of the emissive texture companion file: {@code foo.png -> foo_e.png} */
	public static final String EMISSIVE_SUFFIX = "_e";
	/** The glow that is changed by a rule (nearGlow...), see PackEmissiveGeoLayer; the plain {@code _e} glow then always shines */
	public static final String DYNAMIC_EMISSIVE_SUFFIX = "_iet";
	/** The texture that is blended over the base texture by a rule (health, nearGlow...) */
	public static final String DYNAMIC_TEXTURE_SUFFIX = "_idt";
	/** While set, GeckoLib's emissive lookup uses this suffix instead of {@code _e} (see AutoGlowingTextureMixin) */
	public static final ThreadLocal<String> GLOW_SUFFIX = new ThreadLocal<>();
	/** Suffix of the translucency companion texture: {@code foo.png -> foo_t.png} */
	public static final String TRANSLUCENT_SUFFIX = "_t";
	/** GeckoLib's own emissive suffix, kept working as a fallback */
	public static final String GLOWMASK_SUFFIX = "_glowmask";

	private PackFx() {}

	/** Insert the given suffix before the {@code .png} extension of the texture path */
	public static ResourceLocation withSuffix(ResourceLocation texture, String suffix) {
		final String path = texture.getPath();
		final int dot = path.lastIndexOf('.');

		if (dot < 0)
			return texture;

		return ResourceLocation.fromNamespaceAndPath(texture.getNamespace(), path.substring(0, dot) + suffix + path.substring(dot));
	}

	/** {@code mod:textures/entity/foo.png -> mod:textures/entity/foo_e.png} */
	public static ResourceLocation emissiveTexture(ResourceLocation texture) {
		return withSuffix(texture, EMISSIVE_SUFFIX);
	}

	/** {@code mod:textures/entity/foo.png -> mod:textures/entity/foo_t.png} */
	public static ResourceLocation translucentTexture(ResourceLocation texture) {
		return withSuffix(texture, TRANSLUCENT_SUFFIX);
	}
}
