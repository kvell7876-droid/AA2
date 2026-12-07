package com.assetsadditions.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The texture side of {@code /assetsadditions check}: reads every {@code <texture>.png.mcmeta} with a {@code assets_additions} section (translucent, pulse, nearGlow, iet, idt)
 * and the companion files ({@code _e}, {@code _t}, {@code _iet}, {@code _idt}), and reports what would silently not work
 */
public final class TextureCheck {
	private static final Set<String> SECTION_KEYS = Set.of("translucent", "pulse", "nearGlow", "iet", "idt");
	private static final Set<String> RULE_KEYS = Set.of("rule", "entities", "radius", "min", "curve", "rate", "max_rate", "depth", "full", "from", "to");
	private static final String[] COMPANIONS = {"_e", "_t", "_iet", "_idt"};

	private TextureCheck() {}

	public static List<String> problems() {
		final List<String> found = new ArrayList<>();
		final ResourceManager manager = Minecraft.getInstance().getResourceManager();

		for (Map.Entry<ResourceLocation, Resource> entry : manager.listResources("textures", id -> id.getPath().endsWith(".png.mcmeta")).entrySet()) {
			final JsonObject section = section(entry.getValue());

			if (section != null)
				checkSection(manager, entry.getKey(), section, found);
		}

		// a settings file named foo.mcmeta instead of foo.png.mcmeta is never read by the game: the rule inside does nothing, and nothing says so
		for (Map.Entry<ResourceLocation, Resource> entry : manager.listResources("textures", id -> id.getPath().endsWith(".mcmeta") && !id.getPath().endsWith(".png.mcmeta")).entrySet()) {
			if (section(entry.getValue()) != null) {
				final String path = entry.getKey().getPath();
				final String right = path.substring(0, path.length() - ".mcmeta".length()) + ".png.mcmeta";

				found.add(entry.getKey() + ": this file is never read, its name must end with .png.mcmeta (" + right + ")");
			}
		}

		// companion files: one without a base texture is a typo, one of another size than its base is refused by GeckoLib or drawn wrong
		for (Map.Entry<ResourceLocation, Resource> entry : manager.listResources("textures", id -> id.getPath().endsWith("_iet.png") || id.getPath().endsWith("_idt.png")).entrySet()) {
			final String path = entry.getKey().getPath();
			final String suffix = path.endsWith("_iet.png") ? "_iet" : "_idt";
			final ResourceLocation base = ResourceLocation.fromNamespaceAndPath(entry.getKey().getNamespace(), path.substring(0, path.length() - suffix.length() - ".png".length()) + ".png");

			if (manager.getResource(base).isEmpty())
				found.add(entry.getKey() + ": there is no base texture " + base + " for this " + suffix + " file (the name must be <texture>" + suffix + ".png)");
		}

		for (Map.Entry<ResourceLocation, Resource> entry : manager.listResources("textures", id -> id.getPath().endsWith(".png")).entrySet()) {
			final String path = entry.getKey().getPath();

			for (String suffix : COMPANIONS) {
				if (!path.endsWith(suffix + ".png"))
					continue;

				final ResourceLocation base = ResourceLocation.fromNamespaceAndPath(entry.getKey().getNamespace(), path.substring(0, path.length() - suffix.length() - ".png".length()) + ".png");

				manager.getResource(base).ifPresent(resource -> compareSize(entry.getKey(), entry.getValue(), base, resource, found));
			}
		}

		return found;
	}

	private static void compareSize(ResourceLocation companion, Resource companionResource, ResourceLocation base, Resource baseResource, List<String> found) {
		final int[] a = size(companionResource);
		final int[] b = size(baseResource);

		if (a != null && b != null && (a[0] != b[0] || a[1] != b[1]))
			found.add(companion + ": size " + a[0] + "x" + a[1] + " differs from the base texture " + base + " (" + b[0] + "x" + b[1] + "), it must be the same");
	}

	/** Width and height from the PNG header */
	private static int[] size(Resource resource) {
		try (InputStream stream = resource.open()) {
			final byte[] header = stream.readNBytes(24);

			if (header.length < 24)
				return null;

			return new int[] {((header[16] & 255) << 24) | ((header[17] & 255) << 16) | ((header[18] & 255) << 8) | (header[19] & 255), ((header[20] & 255) << 24) | ((header[21] & 255) << 16) | ((header[22] & 255) << 8) | (header[23] & 255)};
		}
		catch (IOException ex) {
			return null;
		}
	}

	private static JsonObject section(Resource resource) {
		try (Reader reader = new java.io.InputStreamReader(resource.open(), StandardCharsets.UTF_8)) {
			final JsonElement root = JsonParser.parseReader(reader);

			return root.isJsonObject() && root.getAsJsonObject().has(PackFx.PACK) && root.getAsJsonObject().get(PackFx.PACK).isJsonObject() ? root.getAsJsonObject().getAsJsonObject(PackFx.PACK) : null;
		}
		catch (IOException | RuntimeException ex) {
			return null;
		}
	}

	private static void checkSection(ResourceManager manager, ResourceLocation meta, JsonObject section, List<String> found) {
		final String file = meta.toString();
		final ResourceLocation base = ResourceLocation.fromNamespaceAndPath(meta.getNamespace(), meta.getPath().substring(0, meta.getPath().length() - ".mcmeta".length()));
		final boolean hasBase = manager.getResource(base).isPresent();

		if (!hasBase)
			found.add(file + ": there is no texture " + base + " for this file");

		for (String key : section.keySet()) {
			if (!SECTION_KEYS.contains(key))
				found.add(file + ": unknown key '" + key + "' in " + PackFx.PACK + " (known: " + String.join(", ", SECTION_KEYS) + ")");
		}

		if (section.has("translucent") && !(section.get("translucent").isJsonPrimitive() && section.get("translucent").getAsJsonPrimitive().isBoolean()))
			found.add(file + ": 'translucent' must be true or false");

		if (section.has("pulse"))
			checkPulse(file, section.get("pulse"), found);

		final boolean hasE = TextureInspector.hasEmissiveCompanion(base);
		final boolean hasIet = TextureInspector.hasDynamicCompanion(base);
		final boolean hasIdt = TextureInspector.hasDynamicTexture(base);

		if (hasBase && (hasIet || hasIdt))
			checkPixels(manager, base, hasIet, hasIdt, found);

		if (section.has("pulse") && !hasE && !hasIet)
			found.add(file + ": 'pulse' changes the glow, but there is no " + base.getPath().replace(".png", "_e.png") + " (or _iet) file");

		if (section.has("nearGlow")) {
			checkRule(file, "nearGlow", section.get("nearGlow"), found);

			if (!hasE && !hasIet)
				found.add(file + ": 'nearGlow' changes the glow, but there is no _e file for this texture");
			else if (hasIet)
				found.add(file + ": 'nearGlow' is ignored because this texture has an _iet file, put the rule under 'iet' instead");
		}

		if (section.has("iet")) {
			checkRule(file, "iet", section.get("iet"), found);

			if (!hasIet)
				found.add(file + ": the 'iet' rule has no file " + base.getPath().replace(".png", "_iet.png") + " to work on");
		}

		if (section.has("idt")) {
			checkRule(file, "idt", section.get("idt"), found);

			if (!hasIdt)
				found.add(file + ": the 'idt' rule has no file " + base.getPath().replace(".png", "_idt.png") + " to work on");
		}
	}

	private static NativeImage image(ResourceManager manager, ResourceLocation id) {
		final java.util.Optional<Resource> resource = manager.getResource(id);

		if (resource.isEmpty())
			return null;

		try (InputStream stream = resource.get().open()) {
			return NativeImage.read(stream);
		}
		catch (IOException | RuntimeException ex) {
			return null;
		}
	}

	/** What the pixels of the {@code _iet} and {@code _idt} files do (or do not) */
	private static void checkPixels(ResourceManager manager, ResourceLocation base, boolean hasIet, boolean hasIdt, List<String> found) {
		final NativeImage baseImage = image(manager, base);
		final NativeImage emissive = image(manager, PackFx.withSuffix(base, PackFx.EMISSIVE_SUFFIX));
		final NativeImage iet = hasIet ? image(manager, PackFx.withSuffix(base, PackFx.DYNAMIC_EMISSIVE_SUFFIX)) : null;
		final NativeImage idt = hasIdt ? image(manager, PackFx.withSuffix(base, PackFx.DYNAMIC_TEXTURE_SUFFIX)) : null;

		try {
			if (iet != null && baseImage != null && iet.getWidth() == baseImage.getWidth() && iet.getHeight() == baseImage.getHeight()) {
				int lit = 0;
				int alsoStatic = 0;
				int hiddenInIdt = 0;

				for (int y = 0; y < iet.getHeight(); y++) {
					for (int x = 0; x < iet.getWidth(); x++) {
						if ((iet.getPixelRGBA(x, y) >>> 24) == 0)
							continue;

						lit++;

						if (emissive != null && emissive.getWidth() == iet.getWidth() && emissive.getHeight() == iet.getHeight() && (emissive.getPixelRGBA(x, y) >>> 24) != 0)
							alsoStatic++;

						if (idt == null || idt.getWidth() != iet.getWidth() || idt.getHeight() != iet.getHeight() || (idt.getPixelRGBA(x, y) >>> 24) == 0)
							hiddenInIdt++;
					}
				}

				final String name = PackFx.withSuffix(base, PackFx.DYNAMIC_EMISSIVE_SUFFIX).toString();

				if (lit == 0)
					found.add(name + ": the file has no visible pixels, so it glows nothing");
				else {
					if (alsoStatic > 0)
						found.add(name + ": " + alsoStatic + " of its " + lit + " pixels are also in the _e file, so they glow all the time and the rule only adds to that");

					if (hiddenInIdt == lit)
						found.add(name + ": hint: its pixels are removed from the base texture, so where the rule is 0 they are not visible at all; to keep them visible put them, dim, in the _idt file or in _e");
				}
			}

			if (idt != null && baseImage != null && idt.getWidth() == baseImage.getWidth() && idt.getHeight() == baseImage.getHeight()) {
				boolean same = true;

				for (int y = 0; y < idt.getHeight() && same; y++) {
					for (int x = 0; x < idt.getWidth(); x++) {
						if (idt.getPixelRGBA(x, y) != baseImage.getPixelRGBA(x, y)) {
							same = false;

							break;
						}
					}
				}

				if (same)
					found.add(PackFx.withSuffix(base, PackFx.DYNAMIC_TEXTURE_SUFFIX) + ": the file is identical to the base texture, so blending it changes nothing you can see");
			}
		}
		finally {
			for (NativeImage image : new NativeImage[] {baseImage, emissive, iet, idt}) {
				if (image != null)
					image.close();
			}
		}
	}

	private static void checkPulse(String file, JsonElement pulse, List<String> found) {
		if (pulse.isJsonPrimitive() && pulse.getAsJsonPrimitive().isBoolean())
			return;

		if (!pulse.isJsonObject()) {
			found.add(file + ": 'pulse' must be true or an object with min, max, period");

			return;
		}

		final JsonObject object = pulse.getAsJsonObject();
		final float min = number(object, "min", 0.2f);
		final float max = number(object, "max", 1f);

		if (min < 0f || min > 1f || max < 0f || max > 1f)
			found.add(file + ": pulse 'min' and 'max' are kept between 0 and 1");

		if (min > max)
			found.add(file + ": pulse 'min' " + min + " is higher than 'max' " + max);

		if (number(object, "period", 40f) < 2f)
			found.add(file + ": pulse 'period' is at least 2 ticks");
	}

	private static float number(JsonObject object, String key, float fallback) {
		try {
			return object.has(key) ? object.get(key).getAsFloat() : fallback;
		}
		catch (RuntimeException ex) {
			return fallback;
		}
	}

	private static void checkRule(String file, String key, JsonElement element, List<String> found) {
		if (!element.isJsonObject()) {
			found.add(file + ": '" + key + "' must be an object (rule, entities, radius, min, curve...)");

			return;
		}

		final JsonObject object = element.getAsJsonObject();
		final String where = file + " '" + key + "'";

		for (String name : object.keySet()) {
			if (!RULE_KEYS.contains(name))
				found.add(where + ": unknown setting '" + name + "' (known: " + String.join(", ", RULE_KEYS) + ")");
		}

		final String rule = object.has("rule") ? object.get("rule").getAsString().toLowerCase(java.util.Locale.ROOT) : "near";

		if (!rule.equals("near") && !rule.equals("health"))
			found.add(where + ": the rule '" + rule + "' is not known (near or health)");

		if (object.has("curve") && !NearGlow.knownCurve(object.get("curve").getAsString()))
			found.add(where + ": the curve '" + object.get("curve").getAsString() + "' is not known, 'step' is used");

		if (rule.equals("health")) {
			final float from = number(object, "from", 0.6f);
			final float to = number(object, "to", 0.1f);

			if (to >= from)
				found.add(where + ": 'to' (" + to + ") must be lower than 'from' (" + from + "): the rule grows as the health falls from 'from' down to 'to'");

			if (object.has("entities") || object.has("radius"))
				found.add(where + ": 'entities' and 'radius' are not used by the health rule");
		}
		else {
			if (!object.has("entities") || !object.get("entities").isJsonArray() || object.getAsJsonArray("entities").isEmpty())
				found.add(where + ": the near rule needs a non-empty 'entities' list, so the rule is not used");
			else {
				for (JsonElement entity : object.getAsJsonArray("entities")) {
					final String text = entity.isJsonPrimitive() ? entity.getAsString() : "";
					final ResourceLocation id = ResourceLocation.tryParse(text.startsWith("#") ? text.substring(1) : text);

					if (id == null)
						found.add(where + ": '" + entity + "' in 'entities' is not a valid id");
					else if (!text.startsWith("#") && !BuiltInRegistries.ENTITY_TYPE.containsKey(id))
						found.add(where + ": the mob '" + id + "' is not registered (is the mod installed, is the id spelled right?)");
				}
			}

			final float radius = number(object, "radius", 16f);

			if (radius < 1f || radius > NearGlow.MAX_RADIUS)
				found.add(where + ": 'radius' " + radius + " is kept between 1 and " + (int)NearGlow.MAX_RADIUS);

			if (object.has("full") && number(object, "full", 0f) > radius)
				found.add(where + ": 'full' is higher than 'radius', it is lowered to the radius");
		}

		final float min = number(object, "min", 0f);

		if (min < 0f || min > 1f)
			found.add(where + ": 'min' " + min + " is kept between 0 and 1");

		final float depth = number(object, "depth", 0.5f);

		if (depth < 0f || depth > 1f)
			found.add(where + ": 'depth' " + depth + " is kept between 0 and 1");

		if (number(object, "rate", 1f) < 0.05f || number(object, "rate", 1f) > 20f || number(object, "max_rate", 3f) < 0.05f || number(object, "max_rate", 3f) > 20f)
			found.add(where + ": 'rate' and 'max_rate' are kept between 0.05 and 20");
	}
}
