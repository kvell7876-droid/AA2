package com.assetsadditions.core;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Vanilla cape physics ({@code CapeLayer}) for any living entity, not just players.
 * <p>
 * Vanilla tracks a lagging "cloak" position that follows the entity with a delay, and derives the cape's swing from the difference between the two,
 * plus walking bobbing and the crouch offset. This class tracks the same state per entity and produces the same rotation.
 * <p>
 * Everything here is in vanilla model space (Y pointing down), and expresses the cape's rotation relative to a cape hanging straight down from its pivot
 */
public final class CapePhysics {
	private static final Map<LivingEntity, State> STATES = new WeakHashMap<>();

	private CapePhysics() {}

	private static final class State {
		double xCloakO, yCloakO, zCloakO, xCloak, yCloak, zCloak;
		float bob, oBob;
		int lastTick = Integer.MIN_VALUE;
	}

	/** Result of one evaluation: the rotation around the cape's pivot, and the translation applied after it (crouching shifts the cape) in pixels */
	public record Pose(Quaternionf rotation, Vector3f offset) {}

	/** Frame bookkeeping: the entities whose armor draws a geocape this tick, so the vanilla cape can be hidden */
	private static final Map<LivingEntity, Integer> ARMOR_CAPES = new WeakHashMap<>();

	public static void markArmorCape(LivingEntity entity) {
		ARMOR_CAPES.put(entity, entity.tickCount);
	}

	public static boolean hasArmorCape(LivingEntity entity) {
		final Integer tick = ARMOR_CAPES.get(entity);

		return tick != null && tick == entity.tickCount;
	}

	public static Pose evaluate(LivingEntity entity, float partialTick) {
		return evaluate(entity, partialTick, true);
	}

	/**
	 * @param crouch whether to include vanilla's crouch lift and shift. Armor capes sit on the torso bone, which already leans when crouching,
	 *               so adding it again swung the cape far out
	 */
	public static Pose evaluate(LivingEntity entity, float partialTick, boolean crouch) {
		State state = STATES.get(entity);

		if (state == null || entity.tickCount < state.lastTick) {
			state = new State();
			state.xCloak = state.xCloakO = entity.getX();
			state.yCloak = state.yCloakO = entity.getY();
			state.zCloak = state.zCloakO = entity.getZ();
			STATES.put(entity, state);
		}

		// Advance the simulation once per game tick, no matter how many times (or for how many armor slots) the entity is drawn
		if (state.lastTick != entity.tickCount) {
			state.lastTick = entity.tickCount;

			tick(entity, state);
		}

		final double dx = Mth.lerp((double)partialTick, state.xCloakO, state.xCloak) - Mth.lerp((double)partialTick, entity.xo, entity.getX());
		final double dy = Mth.lerp((double)partialTick, state.yCloakO, state.yCloak) - Mth.lerp((double)partialTick, entity.yo, entity.getY());
		final double dz = Mth.lerp((double)partialTick, state.zCloakO, state.zCloak) - Mth.lerp((double)partialTick, entity.zo, entity.getZ());
		final float bodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
		final double sin = Mth.sin(bodyYaw * ((float)Math.PI / 180f));
		final double cos = -Mth.cos(bodyYaw * ((float)Math.PI / 180f));

		float lift = Mth.clamp((float)dy * 10f, -6f, 32f) * com.assetsadditions.core.PackFxConfig.capeForward();
		float sway = Mth.clamp((float)(dx * sin + dz * cos) * 100f, 0f, 150f) * com.assetsadditions.core.PackFxConfig.capeForward();
		float side = Mth.clamp((float)(dx * cos - dz * sin) * 100f, -20f, 20f) * com.assetsadditions.core.PackFxConfig.capeSide();

		lift += Mth.sin(Mth.lerp(partialTick, entity.walkDistO, entity.walkDist) * 6f) * 32f * Mth.lerp(partialTick, state.oBob, state.bob);

		final boolean crouching = crouch && entity.isCrouching();

		if (crouching)
			lift += 25f;

		// Vanilla: XP(6 + sway / 2 + lift), ZP(side / 2), YP(180 - side / 2). The YP(180) only turns the vanilla cape model around, so it is dropped here
		final Quaternionf rotation = new Quaternionf()
				.rotateX((6f + sway / 2f + lift) * Mth.DEG_TO_RAD)
				.rotateZ(side / 2f * Mth.DEG_TO_RAD)
				.rotateY(-side / 2f * Mth.DEG_TO_RAD);
		final Vector3f offset = new Vector3f();

		if (crouching) {
			// Vanilla moves the cape model part by (0, 1.85, 1.4) after the rotation, in its own (turned around) frame
			rotation.transform(0f, 1.85f, -1.4f, offset);
		}

		return new Pose(rotation, offset);
	}

	private static void tick(LivingEntity entity, State state) {
		state.oBob = state.bob;

		final float target = entity.onGround() && !entity.isDeadOrDying() ? (float)Math.min(0.1d, entity.getDeltaMovement().horizontalDistance()) : 0f;

		state.bob += (target - state.bob) * 0.4f;
		state.xCloakO = state.xCloak;
		state.yCloakO = state.yCloak;
		state.zCloakO = state.zCloak;

		final double dx = entity.getX() - state.xCloak;
		final double dy = entity.getY() - state.yCloak;
		final double dz = entity.getZ() - state.zCloak;

		// Teleported too far: snap instead of swinging wildly
		if (dx > 10d || dx < -10d) {
			state.xCloak = entity.getX();
			state.xCloakO = state.xCloak;
		}

		if (dz > 10d || dz < -10d) {
			state.zCloak = entity.getZ();
			state.zCloakO = state.zCloak;
		}

		if (dy > 10d || dy < -10d) {
			state.yCloak = entity.getY();
			state.yCloakO = state.yCloak;
		}

		state.xCloak += dx * 0.25d;
		state.zCloak += dz * 0.25d;
		state.yCloak += dy * 0.25d;
	}
}
