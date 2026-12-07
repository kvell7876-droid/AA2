package com.assetsadditions.core;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

import java.util.*;

/**
 * Glow that grows when certain mobs are near the holder ({@code nearGlow} in the texture's {@code .png.mcmeta}). The search for mobs is done a few times a second per holder
 * and only while a texture with such a rule is drawn; the strength between searches eases towards the last result
 */
public final class NearGlow {
	/** The most blocks a rule may look around, whatever a resource pack asks for */
	public static final float MAX_RADIUS = 64f;

	private static final int INTERVAL = 6;

	/** Equal rules (the same entities, radius and curve) of different textures become one object, so a holder is searched once for them and they pulse in step */
	private static final Map<Rule, Rule> INTERNED = new java.util.concurrent.ConcurrentHashMap<>();

	// what the rules cost, for the verbose log
	private static long calls;
	private static long searches;
	private static long searchNanos;
	private static long reportedAt;

	/** step: full glow at half the radius; linear: grows evenly up to the mob; smooth: the same with a soft start and end; ease_in: stays dim until the mob is close;
	 *  beat_faster: linear, pulsing faster the closer the mob is; heartbeat: linear, a double beat that speeds up; warn: linear, the pulsing starts only near the mob */
	private static final Set<String> CURVES = Set.of("step", "linear", "smooth", "ease_in", "ease_out", "threshold", "beat_faster", "beat_deeper", "beat_both", "heartbeat", "flicker", "warn");

	public static boolean knownCurve(String curve) {
		return CURVES.contains(curve.toLowerCase(java.util.Locale.ROOT));
	}

	public record Rule(Set<ResourceLocation> types, List<TagKey<EntityType<?>>> tags, float radius, float min, String curve, float rate, float maxRate, float depth, float full, boolean health, float from, float to) {
		boolean matches(Entity entity) {
			if (types.contains(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType())))
				return true;

			for (TagKey<EntityType<?>> tag : tags) {
				if (entity.getType().is(tag))
					return true;
			}

			return false;
		}
	}

	private static final class State {
		boolean searched;
		long tick;
		float target = 1f;
		float current = 1f;
		float closeTarget;
		float close;
		float distance = Float.MAX_VALUE;
		double phase;
		long nanos;
	}

	private static final Map<Object, Map<Rule, State>> STATES = Collections.synchronizedMap(new WeakHashMap<>());

	private NearGlow() {}

	public static Rule parse(com.google.gson.JsonObject object) {
		final Set<ResourceLocation> types = new HashSet<>();
		final List<TagKey<EntityType<?>>> tags = new ArrayList<>();

		if (object.has("entities") && object.get("entities").isJsonArray()) {
			for (com.google.gson.JsonElement element : object.getAsJsonArray("entities")) {
				final String text = element.getAsString();
				final ResourceLocation id = ResourceLocation.tryParse(text.startsWith("#") ? text.substring(1) : text);

				if (id == null)
					continue;

				if (text.startsWith("#"))
					tags.add(TagKey.create(Registries.ENTITY_TYPE, id));
				else
					types.add(id);
			}
		}

		final boolean health = object.has("rule") && object.get("rule").getAsString().equalsIgnoreCase("health");
		final float radius = health ? 10f : Math.max(1f, Math.min(MAX_RADIUS, object.has("radius") ? object.get("radius").getAsFloat() : 16f));
		final float from = Math.max(0.02f, Math.min(1f, object.has("from") ? object.get("from").getAsFloat() : 0.6f));
		final float to = Math.max(0f, Math.min(from - 0.01f, object.has("to") ? object.get("to").getAsFloat() : 0.1f));
		final float min = Math.max(0f, Math.min(1f, object.has("min") ? object.get("min").getAsFloat() : 0f));

		final String requested = object.has("curve") ? object.get("curve").getAsString().toLowerCase(java.util.Locale.ROOT) : "step";
		final String curve = CURVES.contains(requested) ? requested : "step";
		final float rate = Math.max(0.05f, Math.min(20f, object.has("rate") ? object.get("rate").getAsFloat() : 1f));
		final float maxRate = Math.max(0.05f, Math.min(20f, object.has("max_rate") ? object.get("max_rate").getAsFloat() : Math.max(rate, 3f)));
		final float depth = Math.max(0f, Math.min(1f, object.has("depth") ? object.get("depth").getAsFloat() : 0.5f));
		final float full = Math.max(0.5f, Math.min(radius, object.has("full") ? object.get("full").getAsFloat() : radius * 0.4f));

		return !health && types.isEmpty() && tags.isEmpty() ? null : INTERNED.computeIfAbsent(new Rule(Set.copyOf(types), List.copyOf(tags), radius, min, curve, rate, maxRate, depth, full, health, from, to), rule -> rule);
	}

	/** The glow factor (min - 1) around the holder: full at half the radius or closer, down to min at the radius or farther */
	/** For a mob, a worn armor or a held item: the search is done around the entity */
	public static float factor(Rule rule, Entity holder) {
		return factor(rule, holder, holder.position(), holder);
	}

	/**
	 * @param key who owns the state of the glow (an entity, a block entity)
	 * @param centre where the search is done around
	 * @param self the entity that is not counted as a match for itself, or null for a block
	 */
	public static float factor(Rule rule, Object key, net.minecraft.world.phys.Vec3 centre, @org.jetbrains.annotations.Nullable Entity self) {
		final Minecraft mc = Minecraft.getInstance();

		if (mc.level == null)
			return 1f;

		calls++;

		final State state = STATES.computeIfAbsent(key, k -> new IdentityHashMap<>()).computeIfAbsent(rule, k -> new State());
		final long tick = mc.level.getGameTime();

		if (!state.searched || tick - state.tick >= INTERVAL || tick < state.tick) {
			final boolean first = !state.searched;

			state.searched = true;
			state.tick = tick;

			final long searchStart = System.nanoTime();
			double nearest = Double.MAX_VALUE;

			if (rule.health) {
				// the health of the owner as a virtual distance: the lower it is, the "closer" the rule: full at 'to' (a part of the maximum), nothing above 'from'
				if (self instanceof LivingEntity living) {
					final float fraction = living.getHealth() / Math.max(1f, living.getMaxHealth());
					final float progress = Math.max(0f, Math.min(1f, (rule.from - fraction) / (rule.from - rule.to)));

					if (progress > 0f)
						nearest = (1f - progress) * rule.radius;
				}
			}
			else {
				for (LivingEntity other : mc.level.getEntitiesOfClass(LivingEntity.class, new AABB(net.minecraft.core.BlockPos.containing(centre)).inflate(rule.radius), entity -> entity != self && rule.matches(entity))) {
					nearest = Math.min(nearest, Math.sqrt(other.distanceToSqr(centre)));
				}
			}

			searches++;
			searchNanos += System.nanoTime() - searchStart;

			float t = 0f;
			float line = 0f;

			if (nearest != Double.MAX_VALUE) {
				line = (float)Math.max(0d, Math.min(1d, (rule.radius - nearest) / rule.radius));

				final double span = rule.curve.equals("step") ? Math.max(0d, Math.min(1d, (rule.radius - nearest) / (rule.radius * 0.5d))) : line;

				t = (float)switch (rule.curve) {
					case "smooth" -> span * span * (3d - 2d * span);
					case "ease_in" -> span * span * span;
					case "ease_out" -> 1d - Math.pow(1d - span, 3d);
					case "threshold" -> nearest <= rule.full ? 1d : 0d;
					default -> span;
				};
			}

			state.distance = nearest == Double.MAX_VALUE ? Float.MAX_VALUE : (float)nearest;
			state.closeTarget = line;
			state.target = rule.min + (1f - rule.min) * t;

			// the first result is taken at once, so a sword doesn't fade in from full glow when it is first drawn
			if (first)
				state.current = state.target;

			if (PackFxConfig.verbose())
				PackFx.LOGGER.info("nearGlow search around {}: nearest match {} blocks, glow factor {}", self != null ? self.getName().getString() : String.valueOf(key), nearest == Double.MAX_VALUE ? "none" : String.format("%.1f", nearest), state.target);
		}

		final long now = System.nanoTime();

		if (PackFxConfig.verbose() && now - reportedAt > 5_000_000_000L) {
			if (reportedAt != 0L)
				PackFx.LOGGER.info("nearGlow cost over the last {} s: {} rule lookups, {} searches ({} us in all, {} us each), {} holders with rules, {} different rules",
						Math.round((now - reportedAt) / 1.0e9d), calls, searches, searchNanos / 1000L, searches == 0L ? 0L : searchNanos / searches / 1000L, STATES.size(), INTERNED.size());

			reportedAt = now;
			calls = 0L;
			searches = 0L;
			searchNanos = 0L;
		}

		final float dt = state.nanos == 0L || now - state.nanos > 500_000_000L ? 1f : (now - state.nanos) / 1.0e9f;

		state.nanos = now;
		state.current += (state.target - state.current) * Math.min(1f, dt * 4f);
		state.close += (state.closeTarget - state.close) * Math.min(1f, dt * 4f);

		final float step = Math.min(dt, 0.1f);

		final float speed = rule.rate + (rule.maxRate - rule.rate) * state.close;

		return switch (rule.curve) {
			case "beat_faster" -> beat(rule, state, step, speed, rule.depth, 0);
			case "beat_deeper" -> beat(rule, state, step, rule.rate, rule.depth * state.close, 0);
			case "beat_both" -> beat(rule, state, step, speed, rule.depth * state.close, 0);
			case "heartbeat" -> beat(rule, state, step, speed, rule.depth, 1);
			case "flicker" -> beat(rule, state, step, speed, rule.depth * state.close, 2);
			case "warn" -> state.distance <= rule.full ? beat(rule, state, step, rule.rate + (rule.maxRate - rule.rate) * (1f - state.distance / rule.full), rule.depth, 0) : state.current;
			default -> state.current;
		};
	}

	/** The glow with a beat on top of it: the phase is counted up from the frequency, so a change of the frequency does not make the glow jump. Shapes: 0 - a smooth
	 *  wave, 1 - a double beat, 2 - an irregular flicker */
	private static float beat(Rule rule, State state, float step, float frequency, float depth, int shape) {
		state.phase = (state.phase + step * frequency) % 1000d;

		final double p = shape == 2 ? state.phase : state.phase % 1d;
		final double wave;

		if (shape == 1) {
			// two beats, the second a little weaker, then a pause
			wave = Math.max(bump(p, 0.0d, 0.14d), 0.65d * bump(p, 0.24d, 0.14d));
		} else if (shape == 2) {
			// a few waves that do not fit each other, so that it never repeats evenly
			final double noise = (Math.sin(p * Math.PI * 2d * 3.1d) + Math.sin(p * Math.PI * 2d * 5.7d + 1.3d) + Math.sin(p * Math.PI * 2d * 11.3d + 0.7d)) / 3d;

			wave = 0.5d + 0.5d * noise;
		} else {
			wave = 0.5d - 0.5d * Math.cos(p * Math.PI * 2d);
		}

		return state.current * (float)(1d - depth + depth * wave);
	}

	/** A soft bump of the given width (as a part of the period) around the centre */
	private static double bump(double p, double centre, double width) {
		final double d = Math.abs(p - centre);

		return d >= width ? 0d : 0.5d + 0.5d * Math.cos(d / width * Math.PI);
	}
}
