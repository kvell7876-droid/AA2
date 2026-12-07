package com.assetsadditions.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Looks into the loaded resource packs to answer questions about a texture, with caching:
 * <ul>
 *   <li>does a given texture file exist (used for the {@code _e} emissive companions)</li>
 *   <li>does a given texture contain semi-transparent pixels, and so needs a translucent render type</li>
 * </ul>
 * Caches are wiped on every resource reload by {@link PackFxReloadListener}
 */
public final class TextureInspector {
	/** Vanilla's cutout shader discards fragments below ~0.1 alpha (~26/255); anything from here up to fully opaque needs blending */
	private static final int MIN_BLEND_ALPHA = 26;
	private static final int MAX_BLEND_ALPHA = 254;

	private static final Map<ResourceLocation, Boolean> EXISTS = new ConcurrentHashMap<>();
	private static final Map<ResourceLocation, Boolean> TRANSLUCENT = new ConcurrentHashMap<>();
	private static final Map<ResourceLocation, Map<String, Optional<NearGlow.Rule>>> NEARS = new ConcurrentHashMap<>();
	private static final Map<ResourceLocation, Companions> COMPANIONS = new ConcurrentHashMap<>();
	private static final Map<ResourceLocation, Optional<Pulse>> PULSES = new ConcurrentHashMap<>();

	/**
	 * A pulsing glow: the strength of the {@code _e} glow of a texture swings between {@code min} and {@code max} (0 - 1) once every {@code period} ticks
	 */
	public record Pulse(float min, float max, float period) {
		/** The glow strength factor (min - max) at the given time in ticks; starts at min and follows a smooth wave */
		public float factor(double time) {
			return min + (max - min) * (float)(0.5d - 0.5d * Math.cos(Math.PI * 2d * time / period));
		}
	}

	/**
	 * Which companion files a texture has, and their ids, found once per texture (and once per resource reload): a layer asks about them for every piece of armor
	 * and every mob in every frame, so nothing is built from strings or looked up in the resource packs after the first time
	 */
	public record Companions(boolean emissive, boolean dynamicEmissive, boolean dynamicTexture, boolean translucentCompanion, ResourceLocation dynamicTextureId, ResourceLocation translucentId) {}

	public static Companions companions(ResourceLocation texture) {
		return COMPANIONS.computeIfAbsent(texture, key -> {
			final ResourceLocation translucentId = PackFx.translucentTexture(key);
			final ResourceLocation dynamicId = PackFx.withSuffix(key, PackFx.DYNAMIC_TEXTURE_SUFFIX);

			return new Companions(exists(PackFx.withSuffix(key, PackFx.EMISSIVE_SUFFIX)) || exists(PackFx.withSuffix(key, PackFx.GLOWMASK_SUFFIX)), exists(PackFx.withSuffix(key, PackFx.DYNAMIC_EMISSIVE_SUFFIX)),
					exists(dynamicId), exists(translucentId), dynamicId, translucentId);
		});
	}

	private TextureInspector() {}

	/**
	 * @return The pulse the texture asks for in its {@code .png.mcmeta}, or null:
	 * <pre>{ "assets_packfx": { "pulse": { "min": 0.2, "max": 1.0, "period": 40 } } }</pre>
	 * (all three are optional: 0.2, 1.0 and 40 ticks by default)
	 */
	/** The legacy {@code nearGlow} rule of a texture: {@code {"entities": ["minecraft:zombie", "#minecraft:undead"], "radius": 20, "min": 0.0}} */
	public static NearGlow.Rule nearGlow(ResourceLocation texture) {
		return readRule(texture, "nearGlow");
	}

	/**
	 * The rule of a dynamic layer of a texture: the {@code "iet"} or {@code "idt"} object of its {@code .png.mcmeta} (the {@code "iet"} layer falls back to the legacy
	 * {@code "nearGlow"} object)
	 */
	public static NearGlow.Rule rule(ResourceLocation texture, String layer) {
		final NearGlow.Rule rule = readRule(texture, layer);

		return rule == null && layer.equals("iet") ? nearGlow(texture) : rule;
	}

	/** @return Whether the given base texture has an {@code _idt} companion (the texture that is blended in by a rule) */
	public static boolean hasDynamicTexture(ResourceLocation baseTexture) {
		return companions(baseTexture).dynamicTexture();
	}

	private static NearGlow.Rule readRule(ResourceLocation texture, String key) {
		return NEARS.computeIfAbsent(texture, t -> new ConcurrentHashMap<>()).computeIfAbsent(key, k -> readRuleFile(texture, key)).orElse(null);
	}

	private static Optional<NearGlow.Rule> readRuleFile(ResourceLocation texture, String key) {
		final ResourceLocation file = ResourceLocation.fromNamespaceAndPath(texture.getNamespace(), texture.getPath() + ".mcmeta");
		final Optional<Resource> meta = Minecraft.getInstance().getResourceManager().getResource(file);

		if (meta.isEmpty()) {
			if (PackFxConfig.verbose())
				PackFx.LOGGER.info("rule {}: there is no file {}", key, file);

			return Optional.empty();
		}

		try (InputStream stream = meta.get().open(); Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
			final JsonElement root = JsonParser.parseReader(reader);
			Optional<NearGlow.Rule> result = Optional.empty();

			if (root.isJsonObject() && root.getAsJsonObject().has(PackFx.PACK) && root.getAsJsonObject().get(PackFx.PACK).isJsonObject()) {
				final JsonElement rule = root.getAsJsonObject().getAsJsonObject(PackFx.PACK).get(key);

				if (rule != null && rule.isJsonObject())
					result = Optional.ofNullable(NearGlow.parse(rule.getAsJsonObject()));
			}

			if (PackFxConfig.verbose())
				PackFx.LOGGER.info("rule {}: read {} from pack {}: {}", key, file, meta.get().sourcePackId(), result.isPresent() ? "rule loaded" : "no usable rule in it");

			return result;
		}
		catch (IOException | RuntimeException ex) {
			PackFx.LOGGER.warn("Unable to read rule {} of texture {} ({})", key, texture, ex.toString());

			return Optional.empty();
		}
	}

	public static Pulse pulse(ResourceLocation texture) {
		return PULSES.computeIfAbsent(texture, TextureInspector::readPulse).orElse(null);
	}

	private static Optional<Pulse> readPulse(ResourceLocation texture) {
		final Optional<Resource> meta = Minecraft.getInstance().getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath(texture.getNamespace(), texture.getPath() + ".mcmeta"));

		if (meta.isEmpty())
			return Optional.empty();

		try (InputStream stream = meta.get().open(); Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
			final JsonElement root = JsonParser.parseReader(reader);

			if (!root.isJsonObject() || !root.getAsJsonObject().has(PackFx.PACK) || !root.getAsJsonObject().get(PackFx.PACK).isJsonObject())
				return Optional.empty();

			final JsonElement pulse = root.getAsJsonObject().getAsJsonObject(PackFx.PACK).get("pulse");

			if (pulse == null || !(pulse.isJsonObject() || pulse.isJsonPrimitive() && pulse.getAsJsonPrimitive().isBoolean() && pulse.getAsBoolean()))
				return Optional.empty();

			final JsonObject object = pulse.isJsonObject() ? pulse.getAsJsonObject() : new JsonObject();
			final float min = Math.max(0f, Math.min(1f, number(object, "min", 0.2f)));
			final float max = Math.max(min, Math.min(1f, number(object, "max", 1f)));

			return Optional.of(new Pulse(min, max, Math.max(2f, number(object, "period", 40f))));
		}
		catch (IOException | RuntimeException ex) {
			PackFx.LOGGER.debug("Unable to read the pulse of texture {}", texture, ex);

			return Optional.empty();
		}
	}

	private static float number(JsonObject object, String key, float fallback) {
		final JsonElement value = object.get(key);

		return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber() ? value.getAsFloat() : fallback;
	}

	/** Wipe all cached results. Called on resource reload */
	public static void clear() {
		EXISTS.clear();
		TRANSLUCENT.clear();
		PULSES.clear();
		NEARS.clear();
		COMPANIONS.clear();
	}

	/** @return Whether a resource with the given id exists in any active resource pack */
	public static boolean exists(ResourceLocation id) {
		return EXISTS.computeIfAbsent(id, key -> Minecraft.getInstance().getResourceManager().getResource(key).isPresent());
	}

	/** @return Whether the given base texture has an {@code _iet} companion (the glow that follows a rule) */
	public static boolean hasDynamicCompanion(ResourceLocation baseTexture) {
		return companions(baseTexture).dynamicEmissive();
	}

	/** @return Whether the given base texture has an {@code _e} or {@code _glowmask} companion texture file */
	public static boolean hasEmissiveCompanion(ResourceLocation baseTexture) {
		return companions(baseTexture).emissive();
	}

	/**
	 * @return Whether the given texture should be rendered with a translucent (blending) render type
	 * <p>
	 * Decided by the texture's {@code .png.mcmeta} override if present, otherwise by scanning the pixels for partial alpha
	 */
	public static boolean isTranslucent(ResourceLocation id) {
		// A texture with a translucency companion (foo_t.png) is drawn opaque, the companion is blended on top by PackTranslucentGeoLayer
		if (companions(id).translucentCompanion())
			return false;

		return TRANSLUCENT.computeIfAbsent(id, TextureInspector::scan);
	}

	private static boolean scan(ResourceLocation id) {
		final ResourceManager resourceManager = Minecraft.getInstance().getResourceManager();
		final Optional<Resource> resource = resourceManager.getResource(id);

		if (resource.isEmpty())
			return false;

		final Boolean override = readOverride(resourceManager, id);

		if (override != null)
			return override;

		try (InputStream stream = resource.get().open(); NativeImage image = NativeImage.read(stream)) {
			for (int y = 0; y < image.getHeight(); y++) {
				for (int x = 0; x < image.getWidth(); x++) {
					// Packed ABGR - alpha is the top byte
					final int alpha = image.getPixelRGBA(x, y) >>> 24;

					if (alpha >= MIN_BLEND_ALPHA && alpha <= MAX_BLEND_ALPHA)
						return true;
				}
			}
		}
		catch (IOException | RuntimeException ex) {
			PackFx.LOGGER.debug("Unable to inspect texture {} for transparency", id, ex);
		}

		return false;
	}

	/**
	 * Reads the optional override from {@code <texture>.png.mcmeta}:
	 * <pre>{ "assets_packfx": { "translucent": true } }</pre>
	 */
	@Nullable
	private static Boolean readOverride(ResourceManager resourceManager, ResourceLocation texture) {
		final Optional<Resource> meta = resourceManager.getResource(ResourceLocation.fromNamespaceAndPath(texture.getNamespace(), texture.getPath() + ".mcmeta"));

		if (meta.isEmpty())
			return null;

		try (InputStream stream = meta.get().open(); Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
			final JsonElement root = JsonParser.parseReader(reader);

			if (!root.isJsonObject())
				return null;

			final JsonElement section = root.getAsJsonObject().get(PackFx.PACK);

			if (section == null || !section.isJsonObject())
				return null;

			final JsonObject sectionObject = section.getAsJsonObject();
			final JsonElement value = sectionObject.get("translucent");

			return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean() ? value.getAsBoolean() : null;
		}
		catch (IOException | RuntimeException ex) {
			PackFx.LOGGER.debug("Unable to read mcmeta override for texture {}", texture, ex);

			return null;
		}
	}
}
