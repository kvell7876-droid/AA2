package com.assetsadditions.core;

import net.minecraft.client.Minecraft;
import java.util.WeakHashMap;
import java.util.Collections;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.util.*;

/**
 * Optional per-chestplate settings that show or hide bones of the chestplate model depending on the helmet worn with it
 * ({@code assets/<mod>/assets_packfx/armor/<chestplate item>.json}), e.g. a hood that is up with a helmet of the same set and folded with any other one:
 * <pre>
 * {
 *   "set_helmets": ["mod:some_hood"],
 *   "when_set_helmet":   {"show": ["hood_up"],     "hide": ["hood_folded"]},
 *   "when_other_helmet": {"show": ["hood_folded"],  "hide": ["geohood"], "follow": "head"},
 *   "when_no_helmet":    {"show": ["hood_folded"],  "hide": ["geohood"], "follow": "head"}
 * }
 * </pre>
 * A helmet belongs to the set if it is listed in {@code set_helmets}; without that list, if it uses the same GeckoLib model as the chestplate (the usual case: a set on one model)
 */
public final class ArmorSets {
	private static final String FOLDER = "assets_packfx/armor";

	/** {@code follow}: {@code head}, {@code body}, {@code left_leg}, {@code right_leg}, {@code left_arm} or {@code right_arm}: the bone copies that bone's movement. Not needed for bones nested in it */
	public record Condition(List<String> show, List<String> hide, @Nullable String follow) {}

	public record Config(List<ResourceLocation> setHelmets, @Nullable Condition set, @Nullable Condition other, @Nullable Condition none, @Nullable ResourceLocation sound) {}

	private record Seen(ResourceLocation model, int tick) {}

	private static volatile Map<ResourceLocation, Config> configs = Map.of();
	private static final Map<Entity, Map<EquipmentSlot, Seen>> MODELS = new WeakHashMap<>();

	private ArmorSets() {}

	public static boolean any() {
		return !configs.isEmpty();
	}

	private static final Map<Entity, ResourceLocation> CHEST_MODELS = Collections.synchronizedMap(new WeakHashMap<>());

	@Nullable
	public static Config get(ItemStack chestplate) {
		return configs.isEmpty() || chestplate.isEmpty() ? null : configs.get(BuiltInRegistries.ITEM.getKey(chestplate.getItem()));
	}

	/** Remembers the model an armor piece was drawn with, to tell whether the helmet is of the chestplate's set (the chestplate is drawn first, so the helmet is seen a frame late) */
	public static void recordModel(@Nullable Entity entity, @Nullable EquipmentSlot slot, @Nullable ResourceLocation model) {
		if (configs.isEmpty() || entity == null || slot != EquipmentSlot.HEAD || model == null)
			return;

		MODELS.computeIfAbsent(entity, key -> new EnumMap<>(EquipmentSlot.class)).put(slot, new Seen(model, entity.tickCount));
	}

	/** 0: no helmet, 1: a helmet of the set, 2: any other helmet */
	private static int state(Config config, LivingEntity wearer, @Nullable ResourceLocation chestModel) {
		final ItemStack helmet = wearer.getItemBySlot(EquipmentSlot.HEAD);

		if (helmet.isEmpty())
			return 0;

		if (!config.setHelmets.isEmpty())
			return config.setHelmets.contains(BuiltInRegistries.ITEM.getKey(helmet.getItem())) ? 1 : 2;

		final Map<EquipmentSlot, Seen> seen = MODELS.get(wearer);
		final Seen head = seen == null ? null : seen.get(EquipmentSlot.HEAD);

		return head != null && wearer.tickCount - head.tick <= 1 && head.model.equals(chestModel) ? 1 : 2;
	}

	@Nullable
	public static Condition condition(Config config, LivingEntity wearer, @Nullable ResourceLocation chestModel) {
		if (chestModel != null)
			CHEST_MODELS.put(wearer, chestModel);

		int state = state(config, wearer, chestModel);

		// The hood key swaps "no helmet" and "helmet of the set". When those two look the same in the file (hood up in both), it shows the "other helmet" look (hood down) instead
		if (state != 2 && HoodToggle.flipped() && Minecraft.getInstance().player != null && wearer.getId() == Minecraft.getInstance().player.getId())
			state = java.util.Objects.equals(config.none, config.set) && config.other != null ? 2 : state == 0 ? 1 : 0;

		return state == 0 ? config.none : state == 1 ? config.set : config.other;
	}

	/** Whether the hood key can do something for this wearer: the chestplate has a file, and the helmet is missing or one of the set */
	/** The sound of the hood key for the worn chestplate: the one from its file ({@code "sound"}), if it names a sound that exists; otherwise null (the default leather sound) */
	@Nullable
	public static ResourceLocation sound(LivingEntity wearer) {
		final Config config = get(wearer.getItemBySlot(EquipmentSlot.CHEST));

		return config == null ? null : config.sound;
	}

	public static boolean complete(LivingEntity wearer) {
		final Config config = get(wearer.getItemBySlot(EquipmentSlot.CHEST));

		return config != null && (config.other != null || (config.set != null && config.none != null));
	}

	public static boolean canToggle(LivingEntity wearer) {
		final Config config = get(wearer.getItemBySlot(EquipmentSlot.CHEST));

		return config != null && state(config, wearer, CHEST_MODELS.get(wearer)) != 2;
	}

	private static volatile List<String> problems = List.of();

	/** What is wrong in the armor set files, for {@code /assetsadditions check} */
	public static List<String> problems() {
		return problems;
	}

	private static void checkIds(String file, JsonObject object, String key, List<String> found) {
		if (!object.has(key))
			return;

		if (!object.get(key).isJsonArray()) {
			found.add(file + ": '" + key + "' must be a list of item ids");

			return;
		}

		for (JsonElement element : object.getAsJsonArray(key)) {
			final ResourceLocation id = element.isJsonPrimitive() ? ResourceLocation.tryParse(element.getAsString()) : null;

			if (id == null)
				found.add(file + ": '" + element + "' in '" + key + "' is not a valid item id");
			else if (!BuiltInRegistries.ITEM.containsKey(id))
				found.add(file + ": the item " + id + " in '" + key + "' is not registered (is the mod installed, is the id spelled right?)");
		}
	}

	private static void checkCondition(String file, JsonObject object, String key, List<String> found) {
		if (!object.has(key))
			return;

		if (!object.get(key).isJsonObject()) {
			found.add(file + ": '" + key + "' must be an object with 'show', 'hide' and 'follow'");

			return;
		}

		final JsonObject condition = object.getAsJsonObject(key);

		if (!condition.has("show") && !condition.has("hide") && !condition.has("follow"))
			found.add(file + ": '" + key + "' has none of 'show', 'hide', 'follow', so it changes nothing");

		if (condition.has("follow")) {
			final String follow = condition.get("follow").getAsString().toLowerCase(Locale.ROOT);

			if (!java.util.Set.of("head", "body", "left_leg", "right_leg", "left_arm", "right_arm").contains(follow))
				found.add(file + ": '" + key + "' follows '" + follow + "', which is not one of head, body, left_leg, right_leg, left_arm, right_arm");
		}
	}

	public static void reload(ResourceManager manager) {
		final Map<ResourceLocation, Config> loaded = new HashMap<>();
		final List<String> found = new ArrayList<>();

		for (Map.Entry<ResourceLocation, Resource> entry : manager.listResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
			final ResourceLocation file = entry.getKey();
			final String path = file.getPath().substring(FOLDER.length() + 1, file.getPath().length() - ".json".length());
			final ResourceLocation item = ResourceLocation.fromNamespaceAndPath(file.getNamespace(), path);

			if (!BuiltInRegistries.ITEM.containsKey(item)) {
				PackFx.LOGGER.warn("Armor set file {} is for an item that doesn't exist: {}", file, item);
				found.add(file + ": the item " + item + " doesn't exist (the file is named after the chestplate)");

				continue;
			}

			try (Reader reader = entry.getValue().openAsReader()) {
				final JsonObject object = JsonParser.parseReader(reader).getAsJsonObject();
				final List<ResourceLocation> helmets = new ArrayList<>();

				checkIds(file.toString(), object, "set_helmets", found);
				checkCondition(file.toString(), object, "when_set_helmet", found);
				checkCondition(file.toString(), object, "when_other_helmet", found);
				checkCondition(file.toString(), object, "when_no_helmet", found);

				if (object.has("sound") && (!object.get("sound").isJsonPrimitive() || ResourceLocation.tryParse(object.get("sound").getAsString()) == null || !BuiltInRegistries.SOUND_EVENT.containsKey(ResourceLocation.tryParse(object.get("sound").getAsString()))))
					found.add(file + ": the sound " + object.get("sound") + " is not a registered sound event");

				if (object.has("set_helmets")) {
					for (JsonElement helmet : object.getAsJsonArray("set_helmets")) {
						final ResourceLocation id = ResourceLocation.tryParse(helmet.getAsString());

						if (id != null)
							helmets.add(id);
					}
				}

				loaded.put(item, new Config(List.copyOf(helmets), condition(object, "when_set_helmet"), condition(object, "when_other_helmet"), condition(object, "when_no_helmet"),
					object.has("sound") && object.get("sound").isJsonPrimitive() ? ResourceLocation.tryParse(object.get("sound").getAsString()) : null));
			}
			catch (IOException | RuntimeException ex) {
				PackFx.LOGGER.warn("Unable to read armor set file {}", file, ex);
				found.add(file + ": unable to read (" + ex.getMessage() + ")");
			}
		}

		configs = Map.copyOf(loaded);
		problems = List.copyOf(found);
		MODELS.clear();

		if (!loaded.isEmpty())
			PackFx.LOGGER.info("Loaded helmet-dependent bone settings for {} chestplate(s)", loaded.size());
	}

	@Nullable
	private static Condition condition(JsonObject object, String key) {
		if (!object.has(key) || !object.get(key).isJsonObject())
			return null;

		final JsonObject condition = object.getAsJsonObject(key);
		final String follow = condition.has("follow") ? condition.get("follow").getAsString().toLowerCase(Locale.ROOT) : null;

		return new Condition(names(condition, "show"), names(condition, "hide"), follow);
	}

	private static List<String> names(JsonObject object, String key) {
		final List<String> names = new ArrayList<>();

		if (object.has(key)) {
			final JsonArray array = object.get(key).isJsonArray() ? object.getAsJsonArray(key) : new JsonArray();

			for (JsonElement name : array)
				names.add(name.getAsString().toLowerCase(Locale.ROOT));

			if (!object.get(key).isJsonArray())
				names.add(object.get(key).getAsString().toLowerCase(Locale.ROOT));
		}

		return List.copyOf(names);
	}
}
