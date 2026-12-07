package com.assetsadditions.core.compat;

import com.assetsadditions.AssetsAdditions;

import com.assetsadditions.core.PackFxConfig;

import com.assetsadditions.core.PackFx;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.ICapabilityProvider;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lets a resource pack tell Female Gender Mod how an armor piece should be treated, even in versions of it (such as the public 3.x) that cannot read such settings
 * from resource packs: the file {@code assets/<namespace>/assets_packfx/fgm/<item path>.json} configures the item {@code <namespace>:<item path>}:
 * <pre>
 * {
 *   "hide_breasts": true,      // Female Gender Mod draws nothing of its own with this armor (the model draws the breasts), default true
 *   "covers_breasts": true,    // default true
 *   "resistance": 0.5,         // physics resistance 0..1, default 0.5
 *   "tightness": 0.0,          // 0..1, default 0
 *   "skin_breasts": 0.94,      // draw the skin breast a bit smaller than the model's (0.5 - 1), instead of hiding it. Default off
 *   "hide_bones": ["rivet"]    // bones (with everything in them) not drawn while the wearer's breasts are drawn, default none
 * }
 * </pre>
 * Done through Female Gender Mod's public API (an item capability), found by reflection, so nothing of it is needed to run, and nothing happens without it
 */
public final class FgmArmorConfigs {
	private static final String FOLDER = "assets_packfx/fgm";

	private record Config(boolean hideBreasts, boolean coversBreasts, float resistance, float tightness, float skinScale) {}

	private static volatile Map<ResourceLocation, List<String>> hiddenBones = Map.of();

	private static volatile Map<ResourceLocation, Object> proxies = Map.of();
	private static volatile List<String> problems = List.of();
	private static volatile Map<ResourceLocation, Float> skinScales = Map.of();
	private static Class<?> armorInterface;

	private FgmArmorConfigs() {}

	/** Registered on the mod event bus, before Female Gender Mod's own listener so that the first answer is ours */
	@SuppressWarnings({"unchecked", "rawtypes"})
	public static void registerCapabilities(final RegisterCapabilitiesEvent event) {
		try {
			armorInterface = Class.forName("com.wildfire.api.IGenderArmor");

			final ItemCapability capability = (ItemCapability)Class.forName("com.wildfire.api.WildfireAPI").getField("GENDER_ARMOR_CAPABILITY").get(null);
			final List<Item> armor = new ArrayList<>();

			for (Item item : BuiltInRegistries.ITEM) {
				if (item instanceof ArmorItem)
					armor.add(item);
			}

			final ICapabilityProvider provider = (ICapabilityProvider<ItemStack, Void, Object>)(stack, ctx) -> lookup(stack.getItem());

			event.registerItem(capability, provider, armor.toArray(new Item[0]));
			PackFx.LOGGER.info("Female Gender Mod armor settings from resource packs are supported for {} armor items", armor.size());
		}
		catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
			PackFx.LOGGER.warn("Unable to hook into Female Gender Mod's armor settings, 'assets_packfx/fgm' files will be ignored", ex);
		}
	}

	@Nullable
	private static Object lookup(Item item) {
		final Map<ResourceLocation, Object> current = proxies;

		return current.isEmpty() ? null : current.get(BuiltInRegistries.ITEM.getKey(item));
	}

	/** Names (lower case) of the bones the armor's file says to hide while the wearer's breasts are drawn, empty if none */
	public static List<String> hiddenBones(ItemStack stack) {
		final List<String> names = hiddenBones.get(BuiltInRegistries.ITEM.getKey(stack.getItem()));

		return names == null ? List.of() : names;
	}

	/** Reads the files of the resource packs, called on every resource reload */
	public static void reload(ResourceManager manager) {
		if (armorInterface == null)
			return;

		final Map<ResourceLocation, Object> loaded = new HashMap<>();
		final Map<ResourceLocation, List<String>> bones = new HashMap<>();
		final List<String> found = new ArrayList<>();
		final Map<ResourceLocation, Float> skins = new HashMap<>();

		for (Map.Entry<ResourceLocation, Resource> entry : manager.listResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
			final ResourceLocation file = entry.getKey();
			final String path = file.getPath().substring(FOLDER.length() + 1, file.getPath().length() - ".json".length());
			final ResourceLocation item = ResourceLocation.fromNamespaceAndPath(file.getNamespace(), path);

			if (!BuiltInRegistries.ITEM.containsKey(item)) {
				PackFx.LOGGER.warn("Female Gender Mod armor file {} is for an item that doesn't exist: {}", file, item);
				found.add("fgm file " + file.getPath() + " is for an item that doesn't exist (" + item + ")" + suggest(item));

				continue;
			}

			try (Reader reader = entry.getValue().openAsReader()) {
				final JsonElement json = JsonParser.parseReader(reader);
				final JsonObject object = json.getAsJsonObject();
				final Config config = new Config(bool(object, "hide_breasts", true), bool(object, "covers_breasts", true),
												 clamp(object, "resistance", 0.5f), clamp(object, "tightness", 0f), skin(object));

				loaded.put(item, create(config));

				if (config.skinScale() > 0f)
					skins.put(item, config.skinScale());

				if (object.has("hide_bones")) {
					final List<String> names = new ArrayList<>();

					for (JsonElement name : object.getAsJsonArray("hide_bones"))
						names.add(name.getAsString().toLowerCase(java.util.Locale.ROOT));

					if (!names.isEmpty())
						bones.put(item, List.copyOf(names));
				}
			}
			catch (IOException | RuntimeException ex) {
				PackFx.LOGGER.warn("Unable to read Female Gender Mod armor file {}", file, ex);
			}
		}

		proxies = Map.copyOf(loaded);
		hiddenBones = Map.copyOf(bones);
		problems = List.copyOf(found);
		skinScales = Map.copyOf(skins);

		if (!loaded.isEmpty())
			PackFx.LOGGER.info("Loaded Female Gender Mod armor settings for {} item(s)", loaded.size());
	}

	/** Problems found while reading the files, for the report of {@code /assetsadditions check} */
	public static List<String> problems() {
		return problems;
	}

	/** Armor items of the same namespace with a similar name, to help with a misspelled or model-named file */
	private static String suggest(ResourceLocation missing) {
		final String name = missing.getPath();
		final String stem = name.contains("_") ? name.substring(0, name.indexOf('_')) : name;
		final List<String> similar = new ArrayList<>();

		for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
			if (id.getNamespace().equals(missing.getNamespace()) && id.getPath().contains(stem) && BuiltInRegistries.ITEM.get(id) instanceof ArmorItem)
				similar.add(id.toString());
		}

		return similar.isEmpty() ? "" : ". Armor items with a similar name: " + String.join(", ", similar);
	}

	/**
	 * The size, relative to the model's breasts, of the breast Female Gender Mod draws from the wearer's skin under this chestplate (0.5 - 1), 0 when the file doesn't
	 * ask for one. See {@code skin_breasts}
	 */
	public static float skinScale(ItemStack stack) {
		final Map<ResourceLocation, Float> current = skinScales;

		if (current.isEmpty() || stack.isEmpty())
			return 0f;

		final Float scale = current.get(BuiltInRegistries.ITEM.getKey(stack.getItem()));

		return scale == null || !PackFxConfig.on(PackFxConfig.FGM_SKIN) ? 0f : scale;
	}

	/** {@code "skin_breasts": 0.94}, or {@code true} for the default 0.95; absent or {@code false} for none */
	private static float skin(JsonObject object) {
		if (!object.has("skin_breasts"))
			return 0f;

		final com.google.gson.JsonPrimitive value = object.getAsJsonPrimitive("skin_breasts");

		if (value.isBoolean())
			return value.getAsBoolean() ? 0.95f : 0f;

		return Math.max(0.5f, Math.min(1f, value.getAsFloat()));
	}

	private static boolean bool(JsonObject object, String key, boolean fallback) {
		return object.has(key) ? object.get(key).getAsBoolean() : fallback;
	}

	private static float clamp(JsonObject object, String key, float fallback) {
		return object.has(key) ? Math.max(0, Math.min(1, object.get(key).getAsFloat())) : fallback;
	}

	/** An implementation of Female Gender Mod's armor interface, made at runtime so this addon never links against that mod. Methods it doesn't know keep their defaults */
	private static Object create(Config config) {
		final InvocationHandler handler = (proxy, method, args) -> {
			switch (method.getName()) {
				case "alwaysHidesBreasts":
					// "skin_breasts" asks for the mod to draw the skin breast, which wins over "hide_breasts"
					return config.hideBreasts() && (config.skinScale() <= 0f || !PackFxConfig.on(PackFxConfig.FGM_SKIN));
				case "coversBreasts":
					return config.coversBreasts();
				case "physicsResistance":
					return config.resistance();
				case "tightness":
					return config.tightness();
				case "armorStandsCopySettings":
					return false;
				case "toString":
					return "AssetsAdditions armor settings " + config;
				case "hashCode":
					return System.identityHashCode(proxy);
				case "equals":
					return proxy == args[0];
				default:
					return invokeDefault(proxy, method, args);
			}
		};

		return Proxy.newProxyInstance(armorInterface.getClassLoader(), new Class<?>[] {armorInterface}, handler);
	}

	private static Object invokeDefault(Object proxy, Method method, Object[] args) throws Throwable {
		if (method.isDefault())
			return InvocationHandler.invokeDefault(proxy, method, args);

		return null;
	}
}
