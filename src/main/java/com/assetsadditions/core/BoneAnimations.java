package com.assetsadditions.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.util.*;

/**
 * Simple looping movements of chosen bones of an armor piece, described in {@code assets/<mod>/assets_packfx/bones/<item>.json} (the item is the armor piece):
 * <pre>
 * { "bones": { "cube": [ {"type": "spin", "axis": "y", "degrees": 90}, {"type": "pulse", "min": 0.9, "max": 1.1, "period": 1.5} ] } }
 * </pre>
 * Every bone has one effect or a list of effects, which are added together. No GeckoLib animation file is involved: the movement is a formula of the time,
 * added to the bone's pose just before the piece is drawn (see {@link #apply}). A bone name may end with {@code *} to match every bone starting with it.
 * <p>
 * Parameters (all optional): {@code axis} ("x", "y", "z", "xy", "xyz"...), {@code amount} (degrees, pixels or scale, by type), {@code period} (seconds of one cycle),
 * {@code speed} (multiplier of the time), {@code phase} (0..1 of a cycle, to shift the start), {@code wave} (sine, triangle, saw, square, ease, bounce, noise),
 * {@code when} (a condition or a list of them, any of which is enough; a leading {@code !} negates: always, moving, standing, sprinting, sneaking, airborne, ground,
 * swimming, gliding, swinging, hurt, using)
 * <p>
 * Files in the folder {@code bones/entity/<mob>.json} move the bones of that mob, {@code bones/block/<block>.json} of that block entity. A block has no state, so for it
 * only {@code always}, {@code standing} and {@code ground} are true
 */
public final class BoneAnimations {
	private static final String FOLDER = "assets_packfx/bones";

	private static final Set<String> TYPES = Set.of("spin", "tumble", "swing", "sway", "pendulum", "wobble", "twist", "sweep", "bob", "hover", "float", "bounce", "slide",
			"orbit", "circle", "pulse", "breathe", "stretch", "squash", "shake", "jitter", "vibrate", "blink", "flicker");

	private static final Set<String> WAVES = Set.of("sine", "triangle", "saw", "square", "ease", "bounce", "noise");

	private static final Set<String> CONDITIONS = Set.of("always", "moving", "standing", "sprinting", "sneaking", "airborne", "ground", "swimming", "gliding", "swinging", "hurt", "using");

	public record Effect(String type, boolean[] axis, double amount, double min, double max, double period, double speed, double phase, String wave, List<String> when) {}

	public record Bone(String name, boolean prefix, List<Effect> effects) {
		public boolean matches(String bone) {
			return prefix ? bone.startsWith(name) : bone.equals(name);
		}
	}

	/** The movement added to a bone's pose */
	public static final class Delta {
		public float rotX, rotY, rotZ, posX, posY, posZ;
		public float scaleX = 1f, scaleY = 1f, scaleZ = 1f;
		public boolean hidden;
	}

	private static volatile Map<ResourceLocation, List<Bone>> configs = Map.of();
	private static volatile Map<ResourceLocation, List<Bone>> entityConfigs = Map.of();
	private static volatile Map<ResourceLocation, List<Bone>> blockConfigs = Map.of();
	private static volatile List<String> problems = List.of();

	private static final Map<Object, Map<Effect, Float>> WEIGHTS = Collections.synchronizedMap(new WeakHashMap<>());
	private static final Map<Object, Long> LAST = Collections.synchronizedMap(new WeakHashMap<>());

	private BoneAnimations() {}

	public static boolean any() {
		return !configs.isEmpty() || !entityConfigs.isEmpty() || !blockConfigs.isEmpty();
	}

	public static List<String> problems() {
		return problems;
	}

	@Nullable
	public static List<Bone> get(ItemStack stack) {
		return configs.isEmpty() || stack == null || stack.isEmpty() ? null : configs.get(BuiltInRegistries.ITEM.getKey(stack.getItem()));
	}

	/** The movements of a mob (file {@code bones/entity/<mob>.json}) */
	@Nullable
	public static List<Bone> get(net.minecraft.world.entity.Entity entity) {
		return entityConfigs.isEmpty() ? null : entityConfigs.get(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
	}

	/** The movements of a block with a block entity (file {@code bones/block/<block>.json}) */
	@Nullable
	public static List<Bone> get(net.minecraft.world.level.block.entity.BlockEntity block) {
		return blockConfigs.isEmpty() ? null : blockConfigs.get(BuiltInRegistries.BLOCK.getKey(block.getBlockState().getBlock()));
	}

	public static void reload(ResourceManager manager) {
		final Map<ResourceLocation, List<Bone>> loaded = new HashMap<>();
		final Map<ResourceLocation, List<Bone>> loadedEntities = new HashMap<>();
		final Map<ResourceLocation, List<Bone>> loadedBlocks = new HashMap<>();
		final List<String> found = new ArrayList<>();

		for (Map.Entry<ResourceLocation, Resource> entry : manager.listResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
			final ResourceLocation file = entry.getKey();
			String path = file.getPath().substring(FOLDER.length() + 1, file.getPath().length() - ".json".length());
			final boolean forEntity = path.startsWith("entity/");
			final boolean forBlock = path.startsWith("block/");

			if (forEntity)
				path = path.substring("entity/".length());
			else if (forBlock)
				path = path.substring("block/".length());

			final ResourceLocation item = ResourceLocation.fromNamespaceAndPath(file.getNamespace(), path);

			if (forEntity ? !BuiltInRegistries.ENTITY_TYPE.containsKey(item) : forBlock ? !BuiltInRegistries.BLOCK.containsKey(item) : !BuiltInRegistries.ITEM.containsKey(item))
				found.add(file + ": the " + (forEntity ? "mob " : forBlock ? "block " : "item ") + item + " doesn't exist (the file is named after the " + (forEntity ? "mob, in the folder 'entity'" : forBlock ? "block, in the folder 'block'" : "armor piece or item") + ")");

			try (Reader reader = entry.getValue().openAsReader()) {
				final JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();

				if (!root.has("bones") || !root.get("bones").isJsonObject()) {
					found.add(file + ": there is no \"bones\" object");

					continue;
				}

				final List<Bone> bones = new ArrayList<>();

				for (Map.Entry<String, JsonElement> bone : root.getAsJsonObject("bones").entrySet()) {
					final List<Effect> effects = new ArrayList<>();
					final JsonElement value = bone.getValue();

					if (value.isJsonArray()) {
						for (JsonElement element : value.getAsJsonArray()) {
							if (element.isJsonObject())
								effects.add(effect(file, bone.getKey(), element.getAsJsonObject(), found));
						}
					}
					else if (value.isJsonObject()) {
						effects.add(effect(file, bone.getKey(), value.getAsJsonObject(), found));
					}

					effects.removeIf(Objects::isNull);

					final String name = bone.getKey().toLowerCase(Locale.ROOT);
					final boolean prefix = name.endsWith("*");

					if (!effects.isEmpty())
						bones.add(new Bone(prefix ? name.substring(0, name.length() - 1) : name, prefix, List.copyOf(effects)));
				}

				if (!bones.isEmpty())
					(forEntity ? loadedEntities : forBlock ? loadedBlocks : loaded).put(item, List.copyOf(bones));
			}
			catch (IOException | RuntimeException ex) {
				found.add(file + ": unable to read (" + ex.getMessage() + ")");
				PackFx.LOGGER.warn("Unable to read bone animation file {}", file, ex);
			}
		}

		configs = Map.copyOf(loaded);
		entityConfigs = Map.copyOf(loadedEntities);
		blockConfigs = Map.copyOf(loadedBlocks);
		problems = List.copyOf(found);
		WEIGHTS.clear();

		for (String problem : found)
			PackFx.LOGGER.warn("Bone animations: {}", problem);

		if (!loaded.isEmpty() || !loadedEntities.isEmpty() || !loadedBlocks.isEmpty())
			PackFx.LOGGER.info("Loaded bone animations for {} item(s) and armor piece(s), {} mob(s), {} block(s)", loaded.size(), loadedEntities.size(), loadedBlocks.size());
	}

	@Nullable
	private static Effect effect(ResourceLocation file, String bone, JsonObject object, List<String> found) {
		final String where = file + ", bone " + bone + ": ";
		final String type = string(object, "type", "").toLowerCase(Locale.ROOT);

		if (!TYPES.contains(type)) {
			found.add(where + "unknown type \"" + type + "\" (" + String.join(", ", new TreeSet<>(TYPES)) + ")");

			return null;
		}

		String wave = string(object, "wave", defaultWave(type)).toLowerCase(Locale.ROOT);

		if (!WAVES.contains(wave)) {
			found.add(where + "unknown wave \"" + wave + "\" (" + String.join(", ", new TreeSet<>(WAVES)) + ")");
			wave = defaultWave(type);
		}

		final boolean[] axis = axis(object.get("axis"), defaultAxis(type));
		final List<String> when = new ArrayList<>();

		if (object.has("when")) {
			final JsonElement element = object.get("when");

			if (element.isJsonArray()) {
				for (JsonElement entry : element.getAsJsonArray())
					when.add(entry.getAsString().toLowerCase(Locale.ROOT));
			}
			else {
				when.add(element.getAsString().toLowerCase(Locale.ROOT));
			}
		}

		for (String condition : when) {
			if (!CONDITIONS.contains(condition.startsWith("!") ? condition.substring(1) : condition))
				found.add(where + "unknown condition \"" + condition + "\" (" + String.join(", ", new TreeSet<>(CONDITIONS)) + ")");
		}

		final double period = Math.max(0.01d, number(object, "period", defaultPeriod(type)));

		return new Effect(type, axis, number(object, "amount", number(object, "degrees", number(object, "radius", defaultAmount(type)))), number(object, "min", defaultMin(type)),
				number(object, "max", defaultMax(type)), period, number(object, "speed", 1d), number(object, "phase", 0d), wave, List.copyOf(when));
	}

	private static String string(JsonObject object, String key, String def) {
		return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : def;
	}

	private static double number(JsonObject object, String key, double def) {
		try {
			return object.has(key) ? object.get(key).getAsDouble() : def;
		}
		catch (RuntimeException ex) {
			return def;
		}
	}

	private static boolean[] axis(@Nullable JsonElement element, boolean[] def) {
		if (element == null)
			return def;

		final StringBuilder letters = new StringBuilder();

		if (element.isJsonArray()) {
			for (JsonElement entry : (JsonArray)element)
				letters.append(entry.getAsString());
		}
		else {
			letters.append(element.getAsString());
		}

		final String text = letters.toString().toLowerCase(Locale.ROOT);

		if (text.equals("all"))
			return new boolean[] {true, true, true};

		final boolean[] result = {text.contains("x"), text.contains("y"), text.contains("z")};

		return result[0] || result[1] || result[2] ? result : def;
	}

	private static boolean[] axes(boolean x, boolean y, boolean z) {
		return new boolean[] {x, y, z};
	}

	private static boolean[] defaultAxis(String type) {
		return switch (type) {
			case "spin", "twist", "orbit", "circle" -> axes(false, true, false);
			case "tumble", "pulse", "breathe", "shake", "jitter", "vibrate" -> axes(true, true, true);
			case "wobble" -> axes(true, false, true);
			case "sway" -> axes(true, false, false);
			case "slide" -> axes(true, false, false);
			case "stretch", "squash" -> axes(false, true, false);
			case "bob", "hover", "float", "bounce" -> axes(false, true, false);
			default -> axes(false, false, true);
		};
	}

	private static String defaultWave(String type) {
		return switch (type) {
			case "pendulum", "sweep" -> "ease";
			case "slide" -> "triangle";
			case "bounce" -> "bounce";
			case "shake", "jitter", "vibrate", "flicker" -> "noise";
			default -> "sine";
		};
	}

	private static double defaultPeriod(String type) {
		return switch (type) {
			case "breathe" -> 4d;
			case "shake", "jitter", "vibrate", "flicker" -> 0.25d;
			case "bounce" -> 0.8d;
			default -> 2d;
		};
	}

	private static double defaultAmount(String type) {
		return switch (type) {
			case "spin", "tumble" -> 90d;
			case "swing", "sway", "pendulum", "wobble", "sweep" -> 15d;
			case "twist" -> 20d;
			case "bob", "hover", "float" -> 1.5d;
			case "bounce" -> 2d;
			case "slide" -> 2d;
			case "orbit", "circle" -> 4d;
			case "shake" -> 3d;
			case "jitter", "vibrate" -> 0.3d;
			case "blink" -> 0.5d;
			case "flicker" -> 0.2d;
			default -> 1d;
		};
	}

	private static double defaultMin(String type) {
		return type.equals("breathe") ? 0.97d : type.equals("stretch") || type.equals("squash") ? 0.85d : 0.9d;
	}

	private static double defaultMax(String type) {
		return type.equals("breathe") ? 1.03d : type.equals("stretch") || type.equals("squash") ? 1.15d : 1.1d;
	}

	/** A wave of the given phase (in cycles), from -1 to 1 */
	private static double wave(String wave, double phase) {
		final double fraction = phase - Math.floor(phase);

		return switch (wave) {
			case "triangle" -> 1d - 4d * Math.abs(((phase + 0.25d) - Math.floor(phase + 0.25d)) - 0.5d);
			case "saw" -> 2d * fraction - 1d;
			case "square" -> fraction < 0.5d ? 1d : -1d;
			case "ease" -> {
				final double t = (1d - 4d * Math.abs(((phase + 0.25d) - Math.floor(phase + 0.25d)) - 0.5d) + 1d) / 2d;

				yield (t * t * (3d - 2d * t)) * 2d - 1d;
			}
			case "bounce" -> Math.abs(Math.sin(Math.PI * phase)) * 2d - 1d;
			case "noise" -> Math.sin(2d * Math.PI * phase) * 0.6d + Math.sin(2d * Math.PI * phase * 2.3d + 1.3d) * 0.3d + Math.sin(2d * Math.PI * phase * 5.1d + 2.1d) * 0.1d;
			default -> Math.sin(2d * Math.PI * phase);
		};
	}

	private static boolean condition(String condition, Object holder) {
		final boolean negated = condition.startsWith("!");
		final String name = negated ? condition.substring(1) : condition;
		final net.minecraft.world.entity.Entity entity = holder instanceof net.minecraft.world.entity.Entity e ? e : null;
		final LivingEntity living = holder instanceof LivingEntity l ? l : null;
		final net.minecraft.world.phys.Vec3 motion = entity == null ? net.minecraft.world.phys.Vec3.ZERO : entity.getDeltaMovement();
		final boolean moving = motion.x * motion.x + motion.z * motion.z > 0.0004d;

		// a block has no state to ask about: it always stands on the ground, and every other condition is false
		final boolean value = switch (name) {
			case "moving" -> moving;
			case "standing" -> !moving;
			case "sprinting" -> living != null && living.isSprinting();
			case "sneaking" -> living != null && living.isCrouching();
			case "airborne" -> entity != null && !entity.onGround();
			case "ground" -> entity == null || entity.onGround();
			case "swimming" -> entity != null && (entity.isSwimming() || entity.isInWater());
			case "gliding" -> living != null && living.isFallFlying();
			case "swinging" -> living != null && living.swinging;
			case "hurt" -> living != null && living.hurtTime > 0;
			case "using" -> living != null && living.isUsingItem();
			default -> true;
		};

		return value != negated;
	}

	/** How much of the effect applies now: 0 or 1 for an effect without a condition, easing between them otherwise */
	private static float weight(Object entity, Effect effect, float delta) {
		if (effect.when.isEmpty())
			return 1f;

		boolean active = false;

		for (String condition : effect.when)
			active |= condition(condition, entity);

		final Map<Effect, Float> weights = WEIGHTS.computeIfAbsent(entity, key -> new IdentityHashMap<>());
		final float current = weights.getOrDefault(effect, active ? 1f : 0f);
		final float target = active ? 1f : 0f;
		final float next = current + (target - current) * Math.min(1f, delta * 8f);

		weights.put(effect, Math.abs(target - next) < 0.01f ? target : next);

		return next;
	}

	/**
	 * Adds up the effects of a bone for this moment. Returns null when nothing moves it. {@code fade} (see {@link PackFxConfig#fade}) shrinks the amplitude of
	 * entities far away
	 */
	@Nullable
	public static Delta evaluate(Bone bone, Object entity, float partialTick, float fade) {
		final net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
		final double ticks = entity instanceof net.minecraft.world.entity.Entity e ? e.tickCount : level == null ? 0L : level.getGameTime();
		final double time = (ticks + partialTick) / 20d * PackFxConfig.boneAnimationSpeed();
		final long now = System.nanoTime();
		final Long before = LAST.put(entity, now);
		final float delta = before == null || now - before > 500_000_000L ? 1f : (now - before) / 1.0e9f;
		final Delta result = new Delta();
		boolean any = false;

		for (Effect effect : bone.effects) {
			final float weight = weight(entity, effect, delta);

			if (weight <= 0f)
				continue;

			final double phase = time * effect.speed / effect.period + effect.phase;
			final double wave = wave(effect.wave, phase);
			final float amplitude = weight * fade;
			final boolean[] a = effect.axis;
			any = true;

			switch (effect.type) {
				case "spin" -> {
					// a continuous turn can't be eased: it is on or off
					final float angle = (float)Math.toRadians(effect.amount * time * effect.speed);

					rotate(result, a, angle, 1f);
				}
				case "tumble" -> {
					final float angle = (float)Math.toRadians(effect.amount * time * effect.speed);

					result.rotX += a[0] ? angle : 0f;
					result.rotY += a[1] ? angle * 0.7f : 0f;
					result.rotZ += a[2] ? angle * 0.4f : 0f;
				}
				case "swing", "sway", "pendulum", "sweep", "twist" -> rotate(result, a, (float)Math.toRadians(effect.amount * wave), amplitude);
				case "wobble" -> {
					final float x = (float)Math.toRadians(effect.amount * wave) * amplitude;
					final float z = (float)Math.toRadians(effect.amount * wave(effect.wave, phase + 0.25d)) * amplitude;

					result.rotX += a[0] ? x : 0f;
					result.rotZ += a[2] ? z : 0f;
					result.rotY += a[1] ? x : 0f;
				}
				case "bob", "hover", "float", "bounce", "slide" -> move(result, a, (float)(effect.amount * wave), amplitude);
				case "orbit", "circle" -> {
					final float c = (float)(effect.amount * Math.cos(2d * Math.PI * phase)) * amplitude;
					final float s = (float)(effect.amount * Math.sin(2d * Math.PI * phase)) * amplitude;

					// the axis is the one it turns around
					if (a[1] || (!a[0] && !a[2])) {
						result.posX += c;
						result.posZ += s;
					}
					else if (a[0]) {
						result.posY += c;
						result.posZ += s;
					}
					else {
						result.posX += c;
						result.posY += s;
					}
				}
				case "pulse", "breathe" -> {
					final float scale = 1f + ((float)(effect.min + (effect.max - effect.min) * (wave + 1d) / 2d) - 1f) * amplitude;

					result.scaleX *= a[0] ? scale : 1f;
					result.scaleY *= a[1] ? scale : 1f;
					result.scaleZ *= a[2] ? scale : 1f;
				}
				case "stretch", "squash" -> {
					final float scale = 1f + ((float)(effect.min + (effect.max - effect.min) * (wave + 1d) / 2d) - 1f) * amplitude;
					final float other = (float)(1d / Math.sqrt(Math.max(0.05d, scale)));
					final boolean squash = effect.type.equals("squash");

					// the chosen axis stretches, the other two keep the volume
					result.scaleX *= a[0] ? (squash ? other : scale) : (squash ? scale : other);
					result.scaleY *= a[1] ? (squash ? other : scale) : (squash ? scale : other);
					result.scaleZ *= a[2] ? (squash ? other : scale) : (squash ? scale : other);
				}
				case "shake" -> {
					final float x = (float)Math.toRadians(effect.amount * wave) * amplitude;
					final float y = (float)Math.toRadians(effect.amount * wave(effect.wave, phase + 0.37d)) * amplitude;
					final float z = (float)Math.toRadians(effect.amount * wave(effect.wave, phase + 0.71d)) * amplitude;

					result.rotX += a[0] ? x : 0f;
					result.rotY += a[1] ? y : 0f;
					result.rotZ += a[2] ? z : 0f;
				}
				case "jitter", "vibrate" -> {
					result.posX += a[0] ? (float)(effect.amount * wave) * amplitude : 0f;
					result.posY += a[1] ? (float)(effect.amount * wave(effect.wave, phase + 0.37d)) * amplitude : 0f;
					result.posZ += a[2] ? (float)(effect.amount * wave(effect.wave, phase + 0.71d)) * amplitude : 0f;
				}
				case "blink" -> {
					// "amount" is the part of the cycle the bone is shown
					if (((phase - Math.floor(phase)) >= effect.amount) && weight >= 0.5f)
						result.hidden = true;
				}
				case "flicker" -> {
					// "amount" is how rare the dark moments are (0.2: hidden a fifth of the time)
					if (wave > 1d - effect.amount * 2d && weight >= 0.5f)
						result.hidden = true;
				}
			}
		}

		return any ? result : null;
	}

	private static void rotate(Delta result, boolean[] axis, float angle, float amplitude) {
		result.rotX += axis[0] ? angle * amplitude : 0f;
		result.rotY += axis[1] ? angle * amplitude : 0f;
		result.rotZ += axis[2] ? angle * amplitude : 0f;
	}

	private static void move(Delta result, boolean[] axis, float distance, float amplitude) {
		result.posX += axis[0] ? distance * amplitude : 0f;
		result.posY += axis[1] ? distance * amplitude : 0f;
		result.posZ += axis[2] ? distance * amplitude : 0f;
	}
}
