package com.assetsadditions.core.cit;

import com.assetsadditions.core.engine.Engines;

import com.assetsadditions.core.PackFx;
import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.TextureInspector;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Rename-based resource pack rules for GeckoLib items and armor, in the format of OptiFine's Custom Item Textures ({@code .properties} files).
 * <p>
 * Rules are read from {@code assets/<namespace>/assets_packfx/cit/}, {@code optifine/cit/} and {@code mcpatcher/cit/}. Example:
 * <pre>
 * items=mymod:knight_helmet
 * nbt.display.Name=ipattern:*excalibur*
 * texture=textures/custom/excalibur.png
 * model=geo/custom/excalibur.geo.json
 * </pre>
 * When a GeckoLib item or armor piece is drawn, the first rule (highest {@code weight} first) matching its item and custom name replaces its texture, model and/or animation file
 */
public final class CitRules {
	private static final String[] ROOTS = {"assets_packfx/cit", "optifine/cit", "mcpatcher/cit"};
	private static final Set<String> NAME_KEYS = Set.of("nbt.display.Name", "nbt.CustomName", "components.custom_name", "name");
	private static final Set<String> ENTITY_KEYS = Set.of("type", "entities", "matchEntities", "nbt.display.Name", "nbt.CustomName", "components.custom_name", "name", "health", "biomes", "biome", "texture", "chances", "model", "animation", "textureFolder", "modelFolder", "animationFolder", "weight");
	private static final Set<String> BLOCK_KEYS = Set.of("type", "blocks", "matchBlocks", "biomes", "biome", "texture", "chances", "model", "animation", "textureFolder", "modelFolder", "animationFolder", "weight");
	private static final Set<String> GROUP_KEYS = Set.of("biomes", "biome", "texture", "chances", "model", "animation", "textureFolder", "modelFolder", "animationFolder", "health", "damage", "weight", "name", "icon", "iconContext");
	private static final int ITEM = 0, ENTITY = 1, BLOCK = 2, ELYTRA = 3;
	private static final Match NONE = new Match(null, null, null, null, null, null, null, null);
	private static final int MAX_CACHE = 16384;

	private static volatile List<Rule> rules = List.of();
	// Which kinds of range conditions the loaded rules use, so the cache key only carries the numbers that matter (keeps the cache small)
	private static volatile boolean usesIcons;
	private static volatile boolean usesDamageAbs, usesDamagePct, usesHealthAbs, usesHealthPct, usesBiomes, usesRandom;
	/** Mob types that some biome rule applies to */
	private static volatile Set<ResourceLocation> biomeEntities = Set.of();
	private static final Map<Key, Match> CACHE = new ConcurrentHashMap<>();
	private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

	/** Problems found while reading and applying the rules, for {@code /assetsadditions check}; also logged once as they happen */
	private static final List<String> PROBLEMS = new java.util.concurrent.CopyOnWriteArrayList<>();

	private CitRules() {}

	private static void note(String pattern, Object... args) {
		final String message = org.slf4j.helpers.MessageFormatter.arrayFormat(pattern, args).getMessage();

		PROBLEMS.add(message);
		PackFx.LOGGER.warn(message);
	}

	public static List<String> problems() {
		return List.copyOf(PROBLEMS);
	}

	public static int ruleCount() {
		return rules.size();
	}

	/** What a rule replaces. Every field is optional */
	public record Match(@Nullable ResourceLocation texture, @Nullable ResourceLocation model, @Nullable ResourceLocation animation,
						@Nullable String textureFolder, @Nullable String modelFolder, @Nullable String animationFolder,
						@Nullable ResourceLocation icon, @Nullable Set<String> iconContexts) {}

	private record Rule(String source, int kind, Set<ResourceLocation> items, @Nullable Pattern name, @Nullable List<Range> damage, @Nullable List<Range> health, @Nullable List<BiomeCondition> biomes, int weight,
						List<ResourceLocation> textures, int[] chances,
						@Nullable ResourceLocation model, @Nullable ResourceLocation animation, @Nullable String textureFolder, @Nullable String modelFolder,
						@Nullable String animationFolder, @Nullable ResourceLocation icon, @Nullable Set<String> iconContexts) {}

	/** {@code holder} is an {@code Item} or an {@code EntityType}, whichever the rule kind is */
	/** {@code percent}: the bounds are percentages (of max durability or max health), otherwise absolute values (durability points, health points) */
	private record Range(boolean percent, int min, int max) {
		boolean matches(int absolute, int percentage) {
			final int value = percent ? percentage : absolute;

			return value >= min && value <= max;
		}
	}

	/** {@code abs} and {@code pct} are the item's damage / the mob's health, only filled in when some rule looks at them */
	private record Key(Object holder, @Nullable String name, int kind, int abs, int pct, @Nullable Holder<Biome> biome, int roll) {}

	/** A biome id ({@code plains}, {@code modid:biome}) or a biome tag ({@code #minecraft:is_ocean}) */
	private record BiomeCondition(@Nullable ResourceKey<Biome> biome, @Nullable TagKey<Biome> tag) {
		boolean matches(Holder<Biome> holder) {
			return biome != null ? holder.is(biome) : tag != null && holder.is(tag);
		}
	}

	/** The biome each mob was first seen in, which is where it spawned (the client can't know better); kept per entity object, so it is forgotten with the entity */
	private static final Map<Entity, Holder<Biome>> SPAWN_BIOMES = Collections.synchronizedMap(new WeakHashMap<>());

	public static void clear() {
		CACHE.clear();
		WARNED.clear();
		SPAWN_BIOMES.clear();
	}

	public static void reload(ResourceManager resourceManager) {
		clear();
		PROBLEMS.clear();

		final List<Rule> loaded = new ArrayList<>();

		for (String root : ROOTS) {
			for (Map.Entry<ResourceLocation, Resource> entry : resourceManager.listResources(root, id -> id.getPath().endsWith(".properties")).entrySet()) {
				loaded.addAll(parse(entry.getKey(), entry.getValue()));
			}
		}

		// Highest weight first, then by file path so the order is stable
		loaded.sort(Comparator.comparingInt((Rule rule) -> rule.weight).reversed().thenComparing(rule -> rule.source));

		rules = List.copyOf(loaded);
		usesDamageAbs = loaded.stream().anyMatch(rule -> rule.damage != null && rule.damage.stream().anyMatch(range -> !range.percent));
		usesDamagePct = loaded.stream().anyMatch(rule -> rule.damage != null && rule.damage.stream().anyMatch(Range::percent));
		usesHealthAbs = loaded.stream().anyMatch(rule -> rule.health != null && rule.health.stream().anyMatch(range -> !range.percent));
		usesIcons = loaded.stream().anyMatch(rule -> rule.icon != null);
		usesRandom = loaded.stream().anyMatch(rule -> rule.textures.size() > 1);
		usesBiomes = loaded.stream().anyMatch(rule -> rule.biomes != null);
		biomeEntities = loaded.stream().filter(rule -> rule.biomes != null && rule.kind == ENTITY).flatMap(rule -> rule.items.stream()).collect(java.util.stream.Collectors.toUnmodifiableSet());
		usesHealthPct = loaded.stream().anyMatch(rule -> rule.health != null && rule.health.stream().anyMatch(Range::percent));

		if (!loaded.isEmpty())
			PackFx.LOGGER.info("Loaded {} rename rule(s) for GeckoLib items and armor", loaded.size());
	}

	@Nullable
	public static Match match(@Nullable ItemStack stack) {
		if (stack == null || stack.isEmpty() || rules.isEmpty())
			return null;

		final Component customName = stack.get(DataComponents.CUSTOM_NAME);

		int abs = 0;
		int pct = 0;

		if (usesDamageAbs || usesDamagePct) {
			final int max = stack.getMaxDamage();

			abs = usesDamageAbs ? stack.getDamageValue() : 0;
			pct = usesDamagePct && max > 0 ? Math.min(100, stack.getDamageValue() * 100 / max) : 0;
		}

		return lookup(new Key(stack.getItem(), customName == null ? null : customName.getString(), ITEM, abs, pct, null, 0));
	}

	/** The biome this mob was first seen in during an earlier session or before it was unloaded, if it was stored */
	@Nullable
	private static Holder<Biome> rememberedBiome(Entity entity) {
		final String stored = SpawnBiomeStore.get(entity.getUUID());
		final ResourceLocation id = stored == null ? null : ResourceLocation.tryParse(stored);

		return id == null ? null : entity.level().registryAccess().registryOrThrow(Registries.BIOME).getHolder(ResourceKey.create(Registries.BIOME, id)).orElse(null);
	}

	@Nullable
	public static Match matchEntity(@Nullable Entity entity) {
		if (entity == null || rules.isEmpty())
			return null;

		final Component customName = entity.getCustomName();

		int abs = 0;
		int pct = 0;

		if ((usesHealthAbs || usesHealthPct) && entity instanceof LivingEntity living) {
			final float max = living.getMaxHealth();

			abs = usesHealthAbs ? (int)Math.floor(living.getHealth()) : 0;
			pct = usesHealthPct && max > 0 ? Mth.clamp((int)Math.floor(living.getHealth() * 100f / max), 0, 100) : 0;
		}

		Holder<Biome> biome = null;

		if (usesBiomes && biomeEntities.contains(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()))) {
			biome = SPAWN_BIOMES.get(entity);

			if (biome == null) {
				biome = rememberedBiome(entity);

				if (biome == null) {
					biome = entity.level().getBiome(entity.blockPosition());

					biome.unwrapKey().ifPresent(key -> SpawnBiomeStore.put(entity.getUUID(), key.location().toString()));
				}

				SPAWN_BIOMES.put(entity, biome);
			}
		}

		return lookup(new Key(entity.getType(), customName == null ? null : customName.getString(), ENTITY, abs, pct, biome, usesRandom ? Math.floorMod(mix(entity.getUUID().getMostSignificantBits() ^ entity.getUUID().getLeastSignificantBits()), 1000) : 0));
	}

	/** The rule matching a GeckoLib block entity, by its block and the biome it stands in */
	@Nullable
	public static Match matchBlock(@Nullable BlockEntity block) {
		if (block == null || rules.isEmpty())
			return null;

		final Level level = block.getLevel();
		final Holder<Biome> biome = usesBiomes && level != null ? level.getBiome(block.getBlockPos()) : null;

		return lookup(new Key(block.getBlockState().getBlock(), null, BLOCK, 0, 0, biome, usesRandom ? Math.floorMod(mix(block.getBlockPos().asLong()), 1000) : 0));
	}

	/** Scrambles an id into a well spread number (SplitMix64), so neighbouring blocks and similar UUIDs don't pick the same variant */
	private static int mix(long value) {
		long z = value + 0x9E3779B97F4A7C15L;

		z = (z ^ z >>> 30) * 0xBF58476D1CE4E5B9L;
		z = (z ^ z >>> 27) * 0x94D049BB133111EBL;

		return (int)(z ^ z >>> 31) & Integer.MAX_VALUE;
	}

	@Nullable
	private static Match lookup(Key key) {
		Match match = CACHE.get(key);

		if (match == null) {
			if (CACHE.size() > MAX_CACHE)
				CACHE.clear();

			match = compute(key);

			CACHE.put(key, match);
		}

		return match == NONE ? null : match;
	}

	/** Forgets all remembered spawn biomes of mobs (the button in the config screen) */
	public static void clearBiomeMemory() {
		SpawnBiomeStore.clear();
		clear();
	}

	private static Match compute(Key key) {
		final ResourceLocation itemId = switch (key.kind) {
			case ENTITY -> BuiltInRegistries.ENTITY_TYPE.getKey((EntityType<?>)key.holder);
			case BLOCK -> BuiltInRegistries.BLOCK.getKey((net.minecraft.world.level.block.Block)key.holder);
			default -> BuiltInRegistries.ITEM.getKey((Item)key.holder);
		};

		for (Rule rule : rules) {
			if (rule.kind != key.kind || !rule.items.contains(itemId) || !PackFxConfig.citKind(key.kind))
				continue;

			// Rules that depend on a condition whose feature is switched off in the config are skipped completely
			if ((rule.name != null && !PackFxConfig.on(PackFxConfig.CIT_NAMES)) || (rule.biomes != null && !PackFxConfig.on(PackFxConfig.CIT_BIOMES))
					|| (key.kind == ENTITY ? rule.health != null && !PackFxConfig.on(PackFxConfig.CIT_HEALTH) : rule.damage != null && !PackFxConfig.on(PackFxConfig.CIT_DAMAGE)))
				continue;

			if (rule.name != null && (key.name == null || !rule.name.matcher(key.name).matches()))
				continue;

			if (rule.biomes != null && (key.biome == null || rule.biomes.stream().noneMatch(condition -> condition.matches(key.biome))))
				continue;

			final List<Range> condition = key.kind == ENTITY ? rule.health : rule.damage;

			if (condition != null && condition.stream().noneMatch(range -> range.matches(key.abs, key.pct)))
				continue;

			// Only keep what actually exists, so a typo in a pack can't turn a model into a missing texture or crash GeckoLib
			final ResourceLocation texture = pickTexture(rule, PackFxConfig.on(PackFxConfig.CIT_RANDOM) ? key.roll : 0);
			final ResourceLocation model = validated(rule, "model", rule.model, rule.model != null && Engines.hasModel(rule.model));
			final ResourceLocation animation = validated(rule, "animation", rule.animation, rule.animation != null && Engines.hasAnimation(rule.animation));

			if (texture != null || model != null || animation != null || rule.icon != null || rule.textureFolder != null || rule.modelFolder != null || rule.animationFolder != null) {
				if (PackFxConfig.verbose() && WARNED.add(rule.source + "|applied"))
					PackFx.LOGGER.info("Rename rule {} applies to {} '{}' named '{}': texture={}, model={}, animation={}, folders: texture={}, model={}, animation={}", rule.source, key.kind == ENTITY ? "mob" : key.kind == BLOCK ? "block" : "item", itemId, key.name, texture, model, animation,
									rule.textureFolder, rule.modelFolder, rule.animationFolder);

				final boolean folders = PackFxConfig.on(PackFxConfig.CIT_FOLDERS);
				final boolean icons = PackFxConfig.on(PackFxConfig.CIT_ICONS);

				return new Match(texture, model, animation, folders ? rule.textureFolder : null, folders ? rule.modelFolder : null, folders ? rule.animationFolder : null, icons ? rule.icon : null, rule.iconContexts);
			}
		}

		return NONE;
	}

	/** One of the rule's textures by chance. The roll (0-999) comes from the mob's UUID or the block's position, so the same mob or block always gets the same variant */
	@Nullable
	private static ResourceLocation pickTexture(Rule rule, int roll) {
		final List<ResourceLocation> available = new ArrayList<>();
		final List<Integer> weights = new ArrayList<>();
		long total = 0;

		for (int i = 0; i < rule.textures.size(); i++) {
			final ResourceLocation texture = rule.textures.get(i);

			if (validated(rule, "texture", texture, TextureInspector.exists(texture)) != null) {
				available.add(texture);
				weights.add(rule.chances[i]);
				total += rule.chances[i];
			}
		}

		if (available.isEmpty() || total <= 0)
			return null;

		final long target = roll * total / 1000;
		long sum = 0;

		for (int i = 0; i < available.size(); i++) {
			sum += weights.get(i);

			if (target < sum)
				return available.get(i);
		}

		return available.get(available.size() - 1);
	}

	@Nullable
	private static ResourceLocation validated(Rule rule, String what, @Nullable ResourceLocation value, boolean exists) {
		if (value == null)
			return null;

		if (!exists) {
			if (WARNED.add(rule.source + what))
				note("Rename rule {} points to a {} that doesn't exist: {}", rule.source, what, value);

			return null;
		}

		return value;
	}

	/** Reads a rule file. A file can hold several rules: keys with a numeric suffix ({@code texture.1}, {@code biomes.2}) form numbered groups, and keys without a suffix are shared by all of them */
	private static List<Rule> parse(ResourceLocation file, Resource resource) {
		final Properties properties = new Properties();

		try (InputStream stream = resource.open(); Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
			properties.load(reader);
		}
		catch (IOException | RuntimeException ex) {
			note("Unable to read rename rule {}: {}", file, ex);

			return List.of();
		}

		// "textures" is a natural slip for "texture" (the list of variants), so both spellings work
		for (String key : List.copyOf(properties.stringPropertyNames())) {
			if (key.equals("textures") || key.startsWith("textures.")) {
				final String fixed = "texture" + key.substring("textures".length());

				if (!properties.containsKey(fixed))
					properties.setProperty(fixed, properties.getProperty(key));

				properties.remove(key);
			}
		}

		final java.util.regex.Pattern numbered = java.util.regex.Pattern.compile("(.+)\\.(\\d+)");
		final java.util.TreeSet<Integer> groups = new java.util.TreeSet<>();

		for (String key : properties.stringPropertyNames()) {
			final java.util.regex.Matcher matcher = numbered.matcher(key);

			if (matcher.matches() && GROUP_KEYS.contains(matcher.group(1)))
				groups.add(Integer.parseInt(matcher.group(2)));
		}

		final List<Rule> result = new ArrayList<>();

		if (groups.isEmpty()) {
			final Rule rule = parseProperties(file, properties, file.toString());

			if (rule != null)
				result.add(rule);

			return result;
		}

		for (int group : groups) {
			final Properties merged = new Properties();

			for (String key : properties.stringPropertyNames()) {
				final java.util.regex.Matcher matcher = numbered.matcher(key);

				if (!matcher.matches() || !GROUP_KEYS.contains(matcher.group(1)))
					merged.setProperty(key, properties.getProperty(key));
			}

			for (String key : properties.stringPropertyNames()) {
				final java.util.regex.Matcher matcher = numbered.matcher(key);

				if (matcher.matches() && GROUP_KEYS.contains(matcher.group(1)) && Integer.parseInt(matcher.group(2)) == group)
					merged.setProperty(matcher.group(1), properties.getProperty(key));
			}

			final Rule rule = parseProperties(file, merged, file + "#" + group);

			if (rule != null)
				result.add(rule);
		}

		return result;
	}

	@Nullable
	private static Rule parseProperties(ResourceLocation file, Properties properties, String source) {
		final String type = properties.getProperty("type", "item").trim().toLowerCase(Locale.ROOT);

		// Other OptiFine rule types (enchantments, elytra, ...) are not ours
		final boolean entity = type.equals("entity");
		final boolean block = type.equals("block");
		final boolean elytra = type.equals("elytra");

		if (!entity && !block && !elytra && !type.equals("item") && !type.equals("armor"))
			return null;

		// A condition we can't evaluate would make the rule match far more than the author intended, so such rules are skipped entirely
		final List<String> unsupported = new ArrayList<>();

		for (String key : properties.stringPropertyNames()) {
			if (block) {
				// Block rules know the block and the biome it stands in
				if (!BLOCK_KEYS.contains(key))
					unsupported.add(key);
			}
			else if (entity) {
				// Mob rules only know about the entity type, its name tag, health and biome, anything else would make the rule match too much
				if (!ENTITY_KEYS.contains(key))
					unsupported.add(key);
			}
			else if (key.equals("health") || key.equals("damageMask") || key.equals("stackSize") || key.equals("hand") || key.startsWith("enchantment") || key.startsWith("nbt.") && !NAME_KEYS.contains(key)
					|| key.startsWith("components.") && !NAME_KEYS.contains(key))
				unsupported.add(key);
		}

		if (!unsupported.isEmpty()) {
			note("Rename rule {} skipped: unsupported condition(s) {}", source, unsupported);

			return null;
		}

		final Set<ResourceLocation> items = new HashSet<>();
		String itemList = block ? properties.getProperty("blocks", properties.getProperty("matchBlocks")) : entity ? properties.getProperty("entities", properties.getProperty("matchEntities")) : properties.getProperty("items", properties.getProperty("matchItems"));

		if (itemList == null) {
			// OptiFine derives the item from the file name when none is given
			final String path = file.getPath();

			itemList = path.substring(path.lastIndexOf('/') + 1, path.length() - ".properties".length());
		}

		for (String id : itemList.trim().split("\\s+")) {
			final ResourceLocation item = ResourceLocation.tryParse(id.contains(":") ? id : "minecraft:" + id);

			if (item != null)
				items.add(item);
		}

		if (items.isEmpty())
			return null;

		Pattern name = null;

		for (String key : NAME_KEYS) {
			final String value = properties.getProperty(key);

			if (value != null) {
				name = namePattern(value.trim());

				if (name == null) {
					note("Rename rule {} skipped: invalid name pattern '{}'", source, value);

					return null;
				}

				break;
			}
		}

		final List<Range> damage = ranges(properties.getProperty("damage"));
		final List<Range> health = ranges(properties.getProperty("health"));

		if (properties.containsKey("damage") && damage == null || properties.containsKey("health") && health == null) {
			note("Rename rule {} skipped: invalid damage/health range", source);

			return null;
		}

		List<BiomeCondition> biomes = null;
		final String biomeList = properties.getProperty("biomes", properties.getProperty("biome"));

		if (biomeList != null) {
			if (!entity && !block) {
				note("Rename rule {} skipped: biomes only work for type=entity and type=block rules", source);

				return null;
			}

			biomes = new ArrayList<>();

			for (String token : biomeList.trim().split("[\\s,]+")) {
				final boolean isTag = token.startsWith("#");
				final ResourceLocation id = ResourceLocation.tryParse((isTag ? token.substring(1) : token).contains(":") ? (isTag ? token.substring(1) : token) : "minecraft:" + (isTag ? token.substring(1) : token));

				if (id == null || token.isBlank()) {
					note("Rename rule {} skipped: invalid biome '{}'", source, token);

					return null;
				}

				biomes.add(isTag ? new BiomeCondition(null, TagKey.create(Registries.BIOME, id)) : new BiomeCondition(ResourceKey.create(Registries.BIOME, id), null));
			}

			if (biomes.isEmpty())
				return null;
		}

		int weight = 0;

		try {
			weight = Integer.parseInt(properties.getProperty("weight", "0").trim());
		}
		catch (NumberFormatException ignored) {}

		final List<ResourceLocation> textures = new ArrayList<>();
		final String textureList = properties.getProperty("texture");

		if (textureList != null) {
			for (String token : textureList.trim().split("\\s+")) {
				final ResourceLocation resolved = resolve(file, token, ".png");

				if (resolved != null)
					textures.add(resolved);
			}
		}

		int[] chances = new int[textures.size()];

		Arrays.fill(chances, 1);

		final String chanceList = properties.getProperty("chances");

		if (chanceList != null && textures.size() > 1) {
			final String[] parts = chanceList.trim().split("[\\s,]+");

			try {
				if (parts.length != textures.size())
					throw new NumberFormatException();

				for (int i = 0; i < parts.length; i++) {
					chances[i] = Integer.parseInt(parts[i]);

					if (chances[i] < 0)
						throw new NumberFormatException();
				}
			}
			catch (NumberFormatException ex) {
				note("Rename rule {} skipped: 'chances' must be {} non-negative whole numbers, one per texture", source, textures.size());

				return null;
			}
		}

		final ResourceLocation model = resolve(file, properties.getProperty("model"), ".geo.json");
		final ResourceLocation animation = resolve(file, properties.getProperty("animation"), ".animation.json");

		final ResourceLocation icon = entity || block ? null : iconModel(file, properties.getProperty("icon"));
		final Set<String> iconContexts = icon == null ? null : iconContexts(properties.getProperty("iconContext"));

		final String textureFolder = folder(properties.getProperty("textureFolder"));
		final String modelFolder = folder(properties.getProperty("modelFolder"));
		final String animationFolder = folder(properties.getProperty("animationFolder"));

		if (textures.isEmpty() && model == null && animation == null && icon == null && textureFolder == null && modelFolder == null && animationFolder == null)
			return null;

		return new Rule(source, block ? BLOCK : entity ? ENTITY : elytra ? ELYTRA : ITEM, items, name, entity || block ? null : damage, entity ? health : null, biomes, weight, List.copyOf(textures), chances, model, animation, textureFolder, modelFolder, animationFolder, icon, iconContexts);
	}

	/** {@code pattern:}/{@code ipattern:} are globs ({@code *}, {@code ?}), {@code regex:}/{@code iregex:} regular expressions, anything else must equal the name exactly */
	@Nullable
	private static Pattern namePattern(String value) {
		try {
			if (value.startsWith("pattern:"))
				return glob(value.substring("pattern:".length()), false);

			if (value.startsWith("ipattern:"))
				return glob(value.substring("ipattern:".length()), true);

			if (value.startsWith("regex:"))
				return Pattern.compile(value.substring("regex:".length()), Pattern.DOTALL);

			if (value.startsWith("iregex:"))
				return Pattern.compile(value.substring("iregex:".length()), Pattern.DOTALL | Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

			return Pattern.compile(Pattern.quote(value), Pattern.DOTALL);
		}
		catch (PatternSyntaxException ex) {
			return null;
		}
	}

	private static Pattern glob(String glob, boolean ignoreCase) {
		final StringBuilder regex = new StringBuilder();

		for (char c : glob.toCharArray()) {
			switch (c) {
				case '*' -> regex.append(".*");
				case '?' -> regex.append('.');
				default -> regex.append(Pattern.quote(String.valueOf(c)));
			}
		}

		return Pattern.compile(regex.toString(), ignoreCase ? Pattern.DOTALL | Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE : Pattern.DOTALL);
	}

	/**
	 * Resolves a path from a rule the way OptiFine does:
	 * <ul>
	 *   <li>{@code namespace:path/to/file} is used as written</li>
	 *   <li>{@code /path/to/file}, and paths starting with {@code textures/}, {@code geo/} or {@code animations/}, start at the root of the rule file's namespace</li>
	 *   <li>{@code ~/file} starts at that namespace's {@code optifine/} folder</li>
	 *   <li>anything else ({@code file}, {@code ./file}, {@code ../file}) is relative to the folder of the rule file</li>
	 * </ul>
	 * The extension is added when missing
	 */
	@Nullable
	private static ResourceLocation resolve(ResourceLocation ruleFile, @Nullable String value, String extension) {
		if (value == null || value.isBlank())
			return null;

		String path;
		String namespace = ruleFile.getNamespace();
		final String trimmed = value.trim();

		if (trimmed.contains(":")) {
			final ResourceLocation explicit = ResourceLocation.tryParse(trimmed);

			if (explicit == null)
				return null;

			namespace = explicit.getNamespace();
			path = explicit.getPath();
		}
		else if (trimmed.startsWith("/")) {
			path = trimmed.substring(1);
		}
		else if (trimmed.startsWith("~/")) {
			path = "optifine/" + trimmed.substring(2);
		}
		else if (trimmed.startsWith("textures/") || trimmed.startsWith("geo/") || trimmed.startsWith("animations/")) {
			// The standard resource folders are always taken from the namespace root, which is what pack authors expect to write
			path = trimmed;
		}
		else {
			final String base = ruleFile.getPath();

			path = normalize(base.substring(0, base.lastIndexOf('/') + 1) + trimmed);
		}

		// Models and animations accept any .json name, textures need .png
		if (extension.endsWith(".json") ? !path.endsWith(".json") : !path.endsWith(extension))
			path += extension;

		return ResourceLocation.tryBuild(namespace, path);
	}

	/** Ranges like {@code 50%-79%}, {@code 100-200}, {@code 80%-} or a single value, several separated by spaces. Null if invalid or missing */
	@Nullable
	private static List<Range> ranges(@Nullable String value) {
		if (value == null || value.isBlank())
			return null;

		final List<Range> result = new ArrayList<>();

		try {
			for (String token : value.trim().split("\\s+")) {
				final boolean percent = token.contains("%");
				final String[] parts = token.replace("%", "").split("-", -1);

				if (parts.length == 1) {
					final int exact = Integer.parseInt(parts[0]);

					result.add(new Range(percent, exact, exact));
				}
				else if (parts.length == 2) {
					result.add(new Range(percent, parts[0].isEmpty() ? 0 : Integer.parseInt(parts[0]), parts[1].isEmpty() ? Integer.MAX_VALUE : Integer.parseInt(parts[1])));
				}
				else {
					return null;
				}
			}
		}
		catch (NumberFormatException ex) {
			return null;
		}

		return result.isEmpty() ? null : result;
	}

	@Nullable
	private static String folder(@Nullable String value) {
		if (value == null)
			return null;

		final String trimmed = normalize(value.trim());

		return trimmed.isEmpty() ? null : trimmed;
	}

	/** The texture to use: the rule's own, else the mirrored one from {@code textureFolder} if the pack has it, else the one the mod picked */
	public static ResourceLocation texture(Match match, ResourceLocation original) {
		if (match.texture() != null)
			return match.texture();

		final ResourceLocation mirrored = mirror(original, "textures/", match.textureFolder());

		return mirrored != null && TextureInspector.exists(mirrored) ? mirrored : original;
	}

	public static ResourceLocation model(Match match, ResourceLocation original) {
		if (match.model() != null)
			return match.model();

		final ResourceLocation mirrored = mirror(original, "geo/", match.modelFolder());

		return mirrored != null && Engines.hasModel(mirrored) ? mirrored : original;
	}

	public static ResourceLocation animation(Match match, ResourceLocation original) {
		if (match.animation() != null)
			return match.animation();

		final ResourceLocation mirrored = mirror(original, "animations/", match.animationFolder());

		return mirrored != null && Engines.hasAnimation(mirrored) ? mirrored : original;
	}

	/** {@code ns:geo/full_hp/foo.geo.json} with folder {@code mutant} becomes {@code ns:geo/mutant/full_hp/foo.geo.json}: the same file in a mirrored folder of the same namespace */
	@Nullable
	private static ResourceLocation mirror(ResourceLocation original, String root, @Nullable String folder) {
		if (folder == null || !original.getPath().startsWith(root))
			return null;

		return ResourceLocation.tryBuild(original.getNamespace(), root + folder + "/" + original.getPath().substring(root.length()));
	}

	private static String normalize(String path) {
		final Deque<String> parts = new ArrayDeque<>();

		for (String part : path.split("/")) {
			if (part.isEmpty() || part.equals("."))
				continue;

			if (part.equals("..")) {
				if (!parts.isEmpty())
					parts.removeLast();

				continue;
			}

			parts.addLast(part);
		}

		return String.join("/", parts);
	}
	/** {@code mod:item/foo} (or {@code item/foo}, in the rule's own namespace): a model of the {@code models} folder, without extension */
	@Nullable
	private static ResourceLocation iconModel(ResourceLocation ruleFile, @Nullable String value) {
		if (value == null || value.isBlank())
			return null;

		String trimmed = value.trim();

		if (trimmed.endsWith(".json"))
			trimmed = trimmed.substring(0, trimmed.length() - 5);

		return trimmed.contains(":") ? ResourceLocation.tryParse(trimmed) : ResourceLocation.tryBuild(ruleFile.getNamespace(), trimmed);
	}

	private static final Set<String> ALL_CONTEXTS = Set.of("none", "thirdperson_lefthand", "thirdperson_righthand", "firstperson_lefthand", "firstperson_righthand", "head", "gui", "ground", "fixed");

	/** Where the icon replaces the item model: {@code gui}, {@code ground}, {@code fixed} (item frames), {@code hand}, {@code head} or {@code all}. Default: gui, ground and fixed */
	private static Set<String> iconContexts(@Nullable String value) {
		if (value == null || value.isBlank())
			return Set.of("gui", "ground", "fixed");

		final Set<String> result = new HashSet<>();

		for (String token : value.trim().toLowerCase(Locale.ROOT).split("[\\s,]+")) {
			switch (token) {
				case "all" -> result.addAll(ALL_CONTEXTS);
				case "hand" -> result.addAll(Set.of("thirdperson_lefthand", "thirdperson_righthand", "firstperson_lefthand", "firstperson_righthand"));
				default -> {
					if (ALL_CONTEXTS.contains(token))
						result.add(token);
					else
						note("Unknown iconContext '{}', use gui, ground, fixed, hand, head or all", token);
				}
			}
		}

		return result.isEmpty() ? Set.of("gui", "ground", "fixed") : result;
	}

	public static boolean hasIcons() {
		return usesIcons;
	}

	/** The icon model replacing the item's model for this display context ({@code gui}, {@code fixed}, ...), or null */
	@Nullable
	public static ResourceLocation iconFor(ItemStack stack, String context) {
		if (!usesIcons || stack.isEmpty())
			return null;

		final Match match = match(stack);

		return match != null && match.icon() != null && match.iconContexts() != null && match.iconContexts().contains(context) ? match.icon() : null;
	}

	/** The icon models used by the rules, read straight from the packs: they must be registered while the models are loaded, before the rules themselves are */
	public static Set<ResourceLocation> scanIconModels(ResourceManager manager) {
		final Set<ResourceLocation> result = new HashSet<>();

		for (String root : ROOTS) {
			for (Map.Entry<ResourceLocation, Resource> entry : manager.listResources(root, id -> id.getPath().endsWith(".properties")).entrySet()) {
				try (InputStream stream = entry.getValue().open(); Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
					final Properties properties = new Properties();

					properties.load(reader);

					for (String key : properties.stringPropertyNames()) {
						if (key.equals("icon") || key.matches("icon\\.\\d+")) {
							final ResourceLocation model = iconModel(entry.getKey(), properties.getProperty(key));

							if (model != null)
								result.add(model);
						}
					}
				}
				catch (IOException | RuntimeException ignored) {
					// reported when the rules are read
				}
			}
		}

		return result;
	}

	/** The rule for the elytra drawn with this chestplate: its texture replaces the elytra texture */
	@Nullable
	public static Match matchElytra(@Nullable ItemStack chestplate) {
		if (chestplate == null || chestplate.isEmpty() || rules.isEmpty())
			return null;

		final Component customName = chestplate.get(DataComponents.CUSTOM_NAME);
		int abs = 0;
		int pct = 0;

		if (usesDamageAbs || usesDamagePct) {
			final int max = chestplate.getMaxDamage();

			abs = usesDamageAbs ? chestplate.getDamageValue() : 0;
			pct = usesDamagePct && max > 0 ? Math.min(100, chestplate.getDamageValue() * 100 / max) : 0;
		}

		return lookup(new Key(chestplate.getItem(), customName == null ? null : customName.getString(), ELYTRA, abs, pct, null, usesRandom ? Math.floorMod(chestplate.getItem().hashCode(), 1000) : 0));
	}

	/** Checks everything the loaded rules point to; the result is a list of human readable problems (empty if all is well) */
	public static List<String> validate() {
		final List<String> issues = new ArrayList<>();

		for (Rule rule : rules) {
			for (ResourceLocation id : rule.items) {
				final boolean known = switch (rule.kind) {
					case ENTITY -> BuiltInRegistries.ENTITY_TYPE.containsKey(id);
					case BLOCK -> BuiltInRegistries.BLOCK.containsKey(id);
					default -> BuiltInRegistries.ITEM.containsKey(id);
				};

				if (!known)
					issues.add(rule.source + ": " + kindName(rule.kind) + " '" + id + "' is not registered (is the mod installed, is the id spelled right?)");
			}

			for (ResourceLocation texture : rule.textures) {
				if (!TextureInspector.exists(texture))
					issues.add(rule.source + ": texture '" + texture + "' does not exist");
			}

			if (rule.model != null && !Engines.hasModel(rule.model))
				issues.add(rule.source + ": model '" + rule.model + "' does not exist");

			if (rule.animation != null && !Engines.hasAnimation(rule.animation))
				issues.add(rule.source + ": animation '" + rule.animation + "' does not exist");
		}

		return issues;
	}

	private static String kindName(int kind) {
		return kind == ENTITY ? "mob" : kind == BLOCK ? "block" : "item";
	}

	/** What the rules do with this item stack: its values, and for every rule of that item whether it applies or which condition stops it */
	public static List<String> explainItem(ItemStack stack) {
		final Component customName = stack.get(DataComponents.CUSTOM_NAME);
		final int max = stack.getMaxDamage();
		final int abs = stack.getDamageValue();
		final int pct = max > 0 ? Math.min(100, abs * 100 / max) : 0;
		final ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
		final List<String> lines = new ArrayList<>();

		lines.add(I18n.get("assets_additions.cmd.explain.item", id, customName == null ? "-" : "'" + customName.getString() + "'", abs, pct));
		explain(lines, ITEM, id, customName == null ? null : customName.getString(), abs, pct, null, match(stack));

		return lines;
	}

	public static List<String> explainEntity(Entity entity) {
		final Component customName = entity.getCustomName();
		final ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
		int abs = 0;
		int pct = 0;

		if (entity instanceof LivingEntity living) {
			final float max = living.getMaxHealth();

			abs = (int)Math.floor(living.getHealth());
			pct = max > 0 ? Mth.clamp((int)Math.floor(living.getHealth() * 100f / max), 0, 100) : 0;
		}

		final Match match = matchEntity(entity);
		final Holder<Biome> biome = SPAWN_BIOMES.get(entity);
		final List<String> lines = new ArrayList<>();

		lines.add(I18n.get("assets_additions.cmd.explain.mob", id, customName == null ? "-" : "'" + customName.getString() + "'", abs, pct,
				biome == null ? I18n.get("assets_additions.cmd.explain.biome.untracked") : biome.unwrapKey().map(key -> key.location().toString()).orElse("?")));
		explain(lines, ENTITY, id, customName == null ? null : customName.getString(), abs, pct, biome, match);

		return lines;
	}

	private static void explain(List<String> lines, int kind, ResourceLocation id, @Nullable String name, int abs, int pct, @Nullable Holder<Biome> biome, @Nullable Match result) {
		boolean any = false;

		for (Rule rule : rules) {
			if (rule.kind != kind || !rule.items.contains(id))
				continue;

			any = true;

			final List<String> failed = new ArrayList<>();

			if (rule.name != null && (name == null || !rule.name.matcher(name).matches()))
				failed.add(I18n.get("assets_additions.cmd.explain.fail.name"));

			if (rule.biomes != null && (biome == null || rule.biomes.stream().noneMatch(condition -> condition.matches(biome))))
				failed.add(I18n.get("assets_additions.cmd.explain.fail.biome"));

			final List<Range> condition = kind == ENTITY ? rule.health : rule.damage;

			if (condition != null && condition.stream().noneMatch(range -> range.matches(abs, pct)))
				failed.add(I18n.get(kind == ENTITY ? "assets_additions.cmd.explain.fail.health" : "assets_additions.cmd.explain.fail.damage"));

			lines.add((failed.isEmpty() ? "[ok] " : "[no] ") + rule.source + (failed.isEmpty() ? "" : ": " + String.join(", ", failed)));
		}

		if (!any)
			lines.add(I18n.get("assets_additions.cmd.explain.norule", id));

		if (result == null)
			lines.add(I18n.get("assets_additions.cmd.explain.none"));
		else
			lines.add(I18n.get("assets_additions.cmd.explain.result", result.texture(), result.model(), result.animation(),
					result.textureFolder() != null || result.modelFolder() != null || result.animationFolder() != null ? I18n.get("assets_additions.cmd.explain.mirror") : ""));
	}
}
