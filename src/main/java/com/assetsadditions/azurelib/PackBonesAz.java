package com.assetsadditions.azurelib;

import com.assetsadditions.core.ArmorSets;
import com.assetsadditions.core.BoneAnimations;
import com.assetsadditions.core.CapePhysics;
import com.assetsadditions.core.ElytraTextures;
import com.assetsadditions.core.PackFx;
import com.assetsadditions.core.PackFxConfig;
import mod.azure.azurelib.common.model.AzBakedModel;
import mod.azure.azurelib.common.model.AzBone;
import mod.azure.azurelib.common.render.AzRendererPipelineContext;
import mod.azure.azurelib.common.render.armor.AzArmorRendererPipelineContext;
import mod.azure.azurelib.common.render.armor.bone.AzArmorBoneContext;
import mod.azure.azurelib.common.render.item.AzItemRendererPipelineContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * The bone features for AzureLib models, the same as {@code PackBonesGeoLayer} does for GeckoLib: the universal armor bones {@code geobelt}, {@code geohood},
 * {@code geopants_l}/{@code geopants_r} and {@code geocape}, the armor sets file ({@link ArmorSets}) and the bone animations of {@link BoneAnimations} for armor, held items,
 * mobs and blocks
 * <p>
 * AzureLib plays the animations of a model after the render layers' {@code preRender} (and re-applies the pose of the base model for every extra pass), so nothing done there
 * would last. Instead {@code AzModelRendererMixin} reports the start of every model pass ({@link #begin}) and calls {@link #beforeBones} when the first bone is about to be drawn,
 * which is the moment after the animation: the bones are changed then, once per pass (everything here can be done twice with the same result, which an extra pass, like the glow one,
 * makes necessary), and everything that was changed is put back by {@link #end}, called by {@code PackBonesAzLayer} after the last pass, so the shared model is never left modified
 */
public final class PackBonesAz {
	private static final String BELT_BONE = "geobelt";
	private static final String CAPE_BONE = "geocape";
	private static final String HOOD_BONE = "geohood";
	private static final String PANTS_LEFT_BONE = "geopants_l";
	private static final String PANTS_RIGHT_BONE = "geopants_r";
	/** State (hidden, childrenHidden, pivot x/y/z) of the bones changed, from before the first change */
	private static final Map<AzBone, float[]> SAVED = new IdentityHashMap<>();
	/** Pose of the animated bones before their movement was added: rotation, position, scale */
	private static final Map<AzBone, float[]> ANIMATED = new IdentityHashMap<>();
	private static final Set<String> LOGGED = new HashSet<>();
	private static final Set<String> DEBUG_REPORTED = new HashSet<>();
	/** The special bones of a model, found once */
	private static final Map<AzBakedModel, Special> SPECIAL = new WeakHashMap<>();

	private static final Map<EquipmentSlot, Long> TRACE_LOGGED = new EnumMap<>(EquipmentSlot.class);
	private static StringBuilder trace;
	private static EquipmentSlot traceSlot;
	private static final Map<EquipmentSlot, Long> CUBES_LOGGED = new EnumMap<>(EquipmentSlot.class);
	private static final Map<EquipmentSlot, Long> BELT_LOGGED = new EnumMap<>(EquipmentSlot.class);

	private static AzRendererPipelineContext<?, ?> pending;

	private record Special(List<AzBone> belts, List<AzBone> capes, List<AzBone> hoods, List<AzBone> pantsLeft, List<AzBone> pantsRight) {
		boolean any() {
			return !this.belts.isEmpty() || !this.capes.isEmpty() || !this.hoods.isEmpty() || !this.pantsLeft.isEmpty() || !this.pantsRight.isEmpty();
		}
	}

	private PackBonesAz() {}

	/** A pass of a model starts (the first one of a render, or an extra one with another render type) */
	public static void begin(AzRendererPipelineContext<?, ?> context, boolean isReRender) {
		if (!isReRender)
			end();

		pending = context;

		if (!isReRender && PackFxConfig.verbose() && context instanceof AzArmorRendererPipelineContext armor) {
			final long now = System.currentTimeMillis();
			final Long last = TRACE_LOGGED.get(armor.currentSlot());

			if (last == null || now - last >= 1500L) {
				TRACE_LOGGED.put(armor.currentSlot(), now);
				trace = new StringBuilder();
				traceSlot = armor.currentSlot();

				final var model = armor.bakedModel();
				final var base = armor.baseModel();
				final StringBuilder top = new StringBuilder();

				if (model != null)
					for (AzBone top1 : model.getTopLevelBones())
						top.append(top1.getName()).append(' ');

				trace.append("\n  piece=").append(armor.currentStack().getItem()).append(", model#").append(Integer.toHexString(System.identityHashCode(model)))
					 .append(", top-level bones=[").append(top).append("], part override=").append(armor.visiblePartOverride() != null)
					 .append(", base body visible=").append(base != null && base.body.visible).append(", legs visible=").append(base != null && base.leftLeg.visible)
					 .append(", entity=").append(armor.currentEntity() == null ? "null" : armor.currentEntity().getClass().getSimpleName())
					 .append(", body bone#").append(Integer.toHexString(System.identityHashCode(armor.boneContext().body)))
					 .append("\n  walk: ");
			}
		}
	}

	/** Verbose log: the children of a bone are about to be walked (or skipped when the bone hides them) */
	public static void children(AzBone bone) {
		if (trace == null)
			return;

		trace.append("<children of ").append(bone.getName()).append(bone.isHidingChildren() ? " SKIPPED" : "").append(':');

		for (AzBone child : bone.getChildBones())
			trace.append(' ').append(child.getName());

		trace.append("> ");
	}

	/** Verbose log: a bone is about to be drawn, in the order AzureLib walks the model (flushed at the end of the pass) */
	public static void visit(AzBone bone) {
		if (trace != null)
			trace.append(bone.getName()).append('#').append(Integer.toHexString(System.identityHashCode(bone))).append('(').append(bone.isHidden() ? 'H' : '-').append(bone.isHidingChildren() ? 'C' : '-').append(") ");
	}

	/** The first bone of a pass is about to be drawn: the animation is done */
	public static void beforeBones(AzRendererPipelineContext<?, ?> context) {
		if (pending != context)
			return;

		pending = null;

		final AzBakedModel model = context.bakedModel();

		if (model == null)
			return;

		current = model;

		try {
			if (context instanceof AzArmorRendererPipelineContext armor)
				applyArmor(armor, model);
			else
				applyOther(context, model);
		}
		catch (RuntimeException ex) {
			// a failure is reported once; the model is put back so nothing stays half changed
			if (LOGGED.add("failed"))
				PackFx.LOGGER.error("Bone support for AzureLib failed", ex);

			end();
		}
	}

	/** The model that is being drawn in this pass: its bones are the ones to change */
	private static AzBakedModel current;

	/**
	 * The ancestors of a bone, the nearest first, found through the child lists of the model that is drawn. {@code AzBone.getParent()} must not be used: it comes from the
	 * shared metadata of the bone and points into the original model, not into the copy a slot draws, so changes made to it never reach what is drawn
	 */
	private static List<AzBone> ancestors(AzBone target) {
		final List<AzBone> path = new ArrayList<>();

		if (current != null) {
			for (AzBone top : current.getTopLevelBones()) {
				if (findPath(top, target, path))
					break;
			}
		}

		return path;
	}

	private static boolean findPath(AzBone bone, AzBone target, List<AzBone> path) {
		if (bone == target)
			return true;

		for (AzBone child : bone.getChildBones()) {
			if (findPath(child, target, path)) {
				path.add(bone);

				return true;
			}
		}

		return false;
	}

	/** Everything that was changed is put back (called after the last pass of a render) */
	public static void end() {
		pending = null;
		current = null;

		if (trace != null) {
			PackFx.LOGGER.info("Bones drawn (AzureLib) slot={}, in order, H = hidden, C = children hidden: {}", traceSlot, trace);

			trace = null;
		}

		for (Map.Entry<AzBone, float[]> entry : SAVED.entrySet()) {
			final AzBone bone = entry.getKey();
			final float[] state = entry.getValue();

			bone.setHidden(state[0] != 0);
			bone.setChildrenHidden(state[1] != 0);
			bone.updatePivot(state[2], state[3], state[4]);
		}

		SAVED.clear();

		for (Map.Entry<AzBone, float[]> entry : ANIMATED.entrySet()) {
			final AzBone bone = entry.getKey();
			final float[] pose = entry.getValue();

			setRot(bone, pose[0], pose[1], pose[2]);
			setPos(bone, pose[3], pose[4], pose[5]);
			setScale(bone, pose[6], pose[7], pose[8]);
		}

		ANIMATED.clear();
	}

	private static Special special(AzBakedModel model) {
		return SPECIAL.computeIfAbsent(model, m -> {
			final List<AzBone> belts = new ArrayList<>();
			final List<AzBone> capes = new ArrayList<>();
			final List<AzBone> hoods = new ArrayList<>();
			final List<AzBone> pantsLeft = new ArrayList<>();
			final List<AzBone> pantsRight = new ArrayList<>();

			for (AzBone bone : m.getBonesByName().values()) {
				if (BELT_BONE.equalsIgnoreCase(bone.getName()))
					belts.add(bone);
				else if (CAPE_BONE.equalsIgnoreCase(bone.getName()))
					capes.add(bone);
				else if (HOOD_BONE.equalsIgnoreCase(bone.getName()))
					hoods.add(bone);
				else if (PANTS_LEFT_BONE.equalsIgnoreCase(bone.getName()))
					pantsLeft.add(bone);
				else if (PANTS_RIGHT_BONE.equalsIgnoreCase(bone.getName()))
					pantsRight.add(bone);
			}

			return new Special(belts, capes, hoods, pantsLeft, pantsRight);
		});
	}

	private static void applyArmor(AzArmorRendererPipelineContext armor, AzBakedModel model) {
		final Special special = special(model);
		final EquipmentSlot slot = armor.currentSlot();
		final Entity entity = armor.currentEntity();
		final Collection<AzBone> allBones = model.getBonesByName().values();

		if (PackFxConfig.debugBones())
			debugReport(armor, slot, special);

		logOnce(armor, slot, special, allBones);

		final ArmorSets.Config set = slot == EquipmentSlot.CHEST && entity instanceof LivingEntity ? ArmorSets.get(armor.currentStack()) : null;
		final List<BoneAnimations.Bone> animated = PackFxConfig.boneAnimations() && entity instanceof LivingEntity ? BoneAnimations.get(armor.currentStack()) : null;

		if (!special.any() && set == null && animated == null)
			return;

		final AzArmorBoneContext bones = armor.boneContext();
		// Bones AzureLib sets itself for the slot (visibility, the transform of the base model)
		final Set<AzBone> managed = Collections.newSetFromMap(new IdentityHashMap<>());

		for (AzBone bone : new AzBone[] {bones.head, bones.body, bones.rightArm, bones.leftArm, bones.rightLeg, bones.leftLeg, bones.rightBoot, bones.leftBoot}) {
			if (bone != null)
				managed.add(bone);
		}

		// The belt hides everything but itself next to it while the leggings are drawn, which also hides a cape sitting next to it. The cape is never shown in that pass
		applyBelt(special.belts(), bones.body, managed, PackFxConfig.belt() && slot == EquipmentSlot.LEGS);

		if (PackFxConfig.verbose())
			logBelt(special, slot, armor);
		applyHood(special.hoods(), bones.head, managed, PackFxConfig.hood() && slot == EquipmentSlot.CHEST);
		// geopants_l / geopants_r: like the hood, but they follow the legs; drawn with the chestplate (skirts, tassels, loincloths of the chestplate model)
		applyHood(special.pantsLeft(), bones.leftLeg, managed, PackFxConfig.pants() && slot == EquipmentSlot.CHEST);
		applyHood(special.pantsRight(), bones.rightLeg, managed, PackFxConfig.pants() && slot == EquipmentSlot.CHEST);
		applyCape(special.capes(), bones.body, managed, entity, PackFxConfig.cape() && slot == EquipmentSlot.CHEST, partial(armor.partialTick()));

		if (set != null)
			applySet(set, armor, bones, (LivingEntity)entity, allBones, managed);

		if (animated != null)
			applyAnimations(animated, entity, allBones, managed, partial(armor.partialTick()));
	}

	/** Held and displayed items, mobs and block entities: the bone animations of {@code bones/<item>.json}, {@code bones/entity/<mob>.json} and {@code bones/block/<block>.json} */
	private static void applyOther(AzRendererPipelineContext<?, ?> context, AzBakedModel model) {
		if (!PackFxConfig.boneAnimations() || !BoneAnimations.any())
			return;

		final Object animatable = context.animatable();
		final List<BoneAnimations.Bone> animated;
		final Object holder;

		if (context instanceof AzItemRendererPipelineContext && animatable instanceof net.minecraft.world.item.ItemStack stack) {
			holder = Minecraft.getInstance().player;
			animated = holder == null ? null : BoneAnimations.get(stack);
		}
		else if (animatable instanceof Entity entity) {
			holder = entity;
			animated = BoneAnimations.get(entity);
		}
		else if (animatable instanceof BlockEntity block) {
			holder = block;
			animated = BoneAnimations.get(block);
		}
		else
			return;

		if (animated == null)
			return;

		final Collection<AzBone> allBones = model.getBonesByName().values();

		if (PackFxConfig.verbose())
			logAnimated(holder, context, animated, allBones);

		applyAnimations(animated, holder, allBones, Collections.newSetFromMap(new IdentityHashMap<>()), partial(context.partialTick()));
	}

	/** Once per mob or block: which bones of its file were found in its model, and which were not (a typo in a bone name moves nothing) */
	private static void logAnimated(Object holder, AzRendererPipelineContext<?, ?> context, List<BoneAnimations.Bone> animated, Collection<AzBone> allBones) {
		final String id = holder instanceof Entity entity ? BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString()
				: holder instanceof BlockEntity block ? BuiltInRegistries.BLOCK.getKey(block.getBlockState().getBlock()).toString()
				: String.valueOf(context.animatable());

		if (!LOGGED.add("anim#" + id))
			return;

		final List<String> found = new ArrayList<>();
		final List<String> missing = new ArrayList<>();

		for (BoneAnimations.Bone config : animated) {
			boolean any = false;

			for (AzBone bone : allBones)
				any |= config.matches(bone.getName().toLowerCase(Locale.ROOT));

			(any ? found : missing).add(config.name() + (config.prefix() ? "*" : ""));
		}

		PackFx.LOGGER.info("Bone animations (AzureLib) of {} on {}: bones moved {}, bones of the file NOT found in the model {}", id, context.rendererPipeline().getClass().getSimpleName(), found, missing);
	}

	/** Bone animations ({@link BoneAnimations}): the movement of each animated bone is added on top of its pose, which is put back when the piece has been drawn */
	private static void applyAnimations(List<BoneAnimations.Bone> animated, Object wearer, Collection<AzBone> allBones, Set<AzBone> managed, float partialTick) {
		final float fade = wearer instanceof Entity entity ? PackFxConfig.fade(entity)
				: wearer instanceof BlockEntity block ? PackFxConfig.fadeAt(block.getBlockPos().getX() + 0.5d, block.getBlockPos().getY() + 0.5d, block.getBlockPos().getZ() + 0.5d) : 1f;

		if (fade <= 0f)
			return;

		for (AzBone bone : allBones) {
			final String name = bone.getName().toLowerCase(Locale.ROOT);

			for (BoneAnimations.Bone config : animated) {
				if (!config.matches(name))
					continue;

				final BoneAnimations.Delta delta = BoneAnimations.evaluate(config, wearer, partialTick, fade);

				if (delta == null)
					break;

				// The movement is added to the pose from before the first pass, so an extra pass does not add it twice
				float[] base = ANIMATED.get(bone);

				if (base == null) {
					base = new float[] {bone.getRotX(), bone.getRotY(), bone.getRotZ(), bone.getPosX(), bone.getPosY(), bone.getPosZ(), bone.getScaleX(), bone.getScaleY(), bone.getScaleZ()};

					ANIMATED.put(bone, base);
				}

				setRot(bone, base[0] + delta.rotX, base[1] + delta.rotY, base[2] + delta.rotZ);
				setPos(bone, base[3] + delta.posX, base[4] + delta.posY, base[5] + delta.posZ);
				setScale(bone, base[6] * delta.scaleX, base[7] * delta.scaleY, base[8] * delta.scaleZ);

				if (delta.hidden)
					hide(bone, managed);

				break;
			}
		}
	}

	/** Bones shown or hidden by the file of the worn chestplate, depending on the helmet (see {@link ArmorSets}) */
	private static void applySet(ArmorSets.Config set, AzArmorRendererPipelineContext armor, AzArmorBoneContext bones, LivingEntity wearer, Collection<AzBone> allBones, Set<AzBone> managed) {
		final ResourceLocation chestModel = armor.rendererPipeline().config().modelLocation(armor.currentEntity(), armor.animatable());
		final ArmorSets.Condition condition = ArmorSets.condition(set, wearer, chestModel);

		if (condition == null)
			return;

		for (AzBone bone : allBones) {
			if (condition.hide().contains(bone.getName().toLowerCase(Locale.ROOT))) {
				hide(bone, managed);
				bone.setChildrenHidden(true);
			}
		}

		final AzBone follow = switch (condition.follow() == null ? "" : condition.follow()) {
			case "head" -> bones.head;
			case "body" -> bones.body;
			case "left_leg" -> bones.leftLeg;
			case "right_leg" -> bones.rightLeg;
			case "left_arm" -> bones.leftArm;
			case "right_arm" -> bones.rightArm;
			default -> null;
		};

		for (AzBone bone : allBones) {
			if (condition.show().contains(bone.getName().toLowerCase(Locale.ROOT)))
				applyHood(List.of(bone), follow, managed, true);
		}
	}

	private static void applyBelt(List<AzBone> belts, @Nullable AzBone bodyBone, Set<AzBone> managed, boolean show) {
		if (belts.isEmpty())
			return;

		final AzBone belt = belts.get(0);

		for (AzBone candidate : belts) {
			// Duplicates beyond the first are never drawn
			if (candidate != belt || !show)
				hide(candidate, managed);
		}

		if (!show)
			return;

		final Set<AzBone> chain = Collections.newSetFromMap(new IdentityHashMap<>());
		boolean underBody = false;

		chain.add(belt);

		for (AzBone parent : ancestors(belt)) {
			chain.add(parent);

			if (parent == bodyBone)
				underBody = true;
		}

		touch(belt, managed);
		belt.setHidden(false);

		// Parents of the belt render only their transform, not their own cubes. Their other children are not drawn, so only the belt remains
		for (AzBone ancestor : chain) {
			if (ancestor == belt)
				continue;

			touch(ancestor, managed);
			ancestor.setHidden(true);
			ancestor.setChildrenHidden(false);

			for (AzBone child : ancestor.getChildBones()) {
				if (!chain.contains(child))
					hide(child, managed);
			}
		}

		// If the belt is nested under the torso bone it already inherits the torso transform. Otherwise, copy it from the torso bone
		if (!underBody && bodyBone != null) {
			belt.updatePivot(bodyBone.getPivotX(), bodyBone.getPivotY(), bodyBone.getPivotZ());
			setRot(belt, bodyBone.getRotX(), bodyBone.getRotY(), bodyBone.getRotZ());
			setPos(belt, bodyBone.getPosX(), bodyBone.getPosY(), bodyBone.getPosZ());
		}
	}

	/**
	 * The hood is the mirror image of the belt: it follows the <i>head</i> and is drawn together with the <i>chestplate</i> (hoods, scarves, collars).
	 * <p>
	 * It may sit anywhere in the hierarchy. Unlike the belt, nothing next to it is hidden unless GeckoLib itself hides it with a parent: the chestplate is being drawn
	 * in the same pass and must stay intact
	 */
	private static void applyHood(List<AzBone> hoods, @Nullable AzBone headBone, Set<AzBone> managed, boolean show) {
		if (hoods.isEmpty())
			return;

		final AzBone hood = hoods.get(0);

		for (AzBone candidate : hoods) {
			if (candidate != hood || !show)
				hide(candidate, managed);
		}

		if (!show)
			return;

		final Set<AzBone> chain = Collections.newSetFromMap(new IdentityHashMap<>());
		boolean underHead = false;

		chain.add(hood);

		for (AzBone parent : ancestors(hood)) {
			chain.add(parent);

			if (parent == headBone)
				underHead = true;
		}

		touch(hood, managed);
		hood.setHidden(false);

		for (AzBone ancestor : chain) {
			if (ancestor == hood)
				continue;

			if (managed.contains(ancestor)) {
				// GeckoLib hid this bone for the current slot (e.g. the head piece while the chestplate is drawn), and with it everything inside.
				// Keep its own cubes hidden, but let the hood through. Its other children belong to the hidden piece and stay hidden
				if (ancestor.isHidden()) {
					ancestor.setHidden(true);
					ancestor.setChildrenHidden(false);

					for (AzBone child : ancestor.getChildBones()) {
						if (!chain.contains(child))
							hide(child, managed);
					}
				}
			}
			else if (ancestor.isHidingChildren()) {
				touch(ancestor, managed);
				ancestor.setChildrenHidden(false);
			}
		}

		// Nested under the head bone, the hood follows the head by itself. Otherwise copy the head bone's transform, so it turns and nods with the head
		if (!underHead && headBone != null) {
			hood.updatePivot(headBone.getPivotX(), headBone.getPivotY(), headBone.getPivotZ());
			setRot(hood, headBone.getRotX(), headBone.getRotY(), headBone.getRotZ());
			setPos(hood, headBone.getPosX(), headBone.getPosY(), headBone.getPosZ());
		}
	}

	private static long partialLogged;

	/**
	 * The fraction of the current tick that has passed. The value AzureLib hands to the armor pipeline is not the render's one (it is the same for every frame of a tick),
	 * which made everything that moves with it (the cape physics, the bone animations) advance in steps once per tick. The game's own is used
	 */
	private static float partial(float given) {
		final float real = net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);

		if (PackFxConfig.verbose()) {
			final long now = System.currentTimeMillis();

			if (now - partialLogged > 2000L) {
				partialLogged = now;
				PackFx.LOGGER.info("Partial tick (AzureLib): the pipeline gives {}, the game's is {}, the game's is used", given, real);
			}
		}

		return real;
	}

	/** The cape pose, blended towards the resting pose over the last part of the effect distance (see {@link PackFxConfig#fade}) */
	private static CapePhysics.Pose fadedPose(LivingEntity entity, float partialTick) {
		final float fade = PackFxConfig.fade(entity);
		final Quaternionf rest = new Quaternionf().rotateX(6f * net.minecraft.util.Mth.DEG_TO_RAD);

		if (fade <= 0f)
			return new CapePhysics.Pose(rest, new Vector3f());

		final CapePhysics.Pose pose = CapePhysics.evaluate(entity, partialTick, false);

		if (fade >= 1f)
			return pose;

		return new CapePhysics.Pose(rest.slerp(pose.rotation(), fade), new Vector3f(pose.offset()).mul(fade));
	}

	/** Cape priority setting: modes 2 (vanilla cape wins) and 3 (hide both) can hide the armor cape */
	private static boolean capeAllowed(Entity entity) {
		final int mode = PackFxConfig.capePriority();

		if (mode == 3)
			return false;

		if (mode == 2 && entity instanceof net.minecraft.client.player.AbstractClientPlayer player)
			return player.getSkin().capeTexture() == null || !player.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.CAPE);

		return true;
	}

	/**
	 * The cape is drawn together with the chestplate, so unlike the belt it must not hide anything else.
	 * <p>
	 * It swings around its own pivot (put the pivot at the top of the cape, where it hangs from the shoulders/back). If the bone is nested in the torso bone
	 * it inherits the torso's movement (leaning when crouching) from there, otherwise the torso transform is combined into the bone here
	 */
	private static void applyCape(List<AzBone> capes, @Nullable AzBone bodyBone, Set<AzBone> managed, @Nullable Entity entity, boolean enabled, float partialTick) {
		if (capes.isEmpty())
			return;

		final AzBone cape = capes.get(0);
		final boolean show = enabled && entity instanceof LivingEntity && !ElytraTextures.elytraShown(entity) && capeAllowed(entity);

		for (AzBone candidate : capes) {
			if (candidate != cape || !show)
				hide(candidate, managed);
		}

		if (!show)
			return;

		touch(cape, managed);
		cape.setHidden(false);
		cape.setChildrenHidden(false);

		final CapePhysics.Pose pose = fadedPose((LivingEntity)entity, partialTick);

		CapePhysics.markArmorCape((LivingEntity)entity);
		final Vector3f offset = pose.offset();

		// Vanilla model space (Y down) -> GeckoLib armor space: GeckoLib armor is rendered mirrored on X and Y, which flips the sign of the x/y components of rotations.
		// Bone position is applied as (-x, y, z) in that space
		final Quaternionf rotation = new Quaternionf(-pose.rotation().x, -pose.rotation().y, pose.rotation().z, pose.rotation().w);
		final Vector3f euler = new Vector3f();

		boolean underBody = false;

		for (AzBone parent : ancestors(cape)) {
			if (parent == bodyBone) {
				underBody = true;
				break;
			}
		}

		if (underBody || bodyBone == null) {
			rotation.getEulerAnglesZYX(euler);
			setRot(cape, euler.x, euler.y, euler.z);
			setPos(cape, offset.x, -offset.y, offset.z);

			return;
		}

		// Not under the torso: transform = torso transform applied after the cape's own (rotation around the cape pivot, then translation)
		final Quaternionf bodyRotation = new Quaternionf().rotationZYX(bodyBone.getRotZ(), bodyBone.getRotY(), bodyBone.getRotX());
		final Vector3f bodyPivot = new Vector3f(bodyBone.getPivotX(), bodyBone.getPivotY(), bodyBone.getPivotZ());
		final Vector3f capePivot = new Vector3f(cape.getPivotX(), cape.getPivotY(), cape.getPivotZ());
		final Vector3f total = new Vector3f(-offset.x, -offset.y, offset.z).add(capePivot).sub(bodyPivot);

		bodyRotation.transform(total);
		total.add(bodyPivot).add(-bodyBone.getPosX(), bodyBone.getPosY(), bodyBone.getPosZ()).sub(capePivot);
		bodyRotation.mul(rotation).getEulerAnglesZYX(euler);
		setRot(cape, euler.x, euler.y, euler.z);
		setPos(cape, -total.x, total.y, total.z);
	}

	private static void hide(AzBone bone, Set<AzBone> managed) {
		touch(bone, managed);
		bone.setHidden(true);
	}

	/** Remembers the state of a bone before the first change. Unlike GeckoLib, AzureLib does not re-apply the visibility of every bone for every pass, so all of them are put back at the end */
	private static void touch(AzBone bone, Set<AzBone> managed) {
		SAVED.putIfAbsent(bone, new float[] {bone.isHidden() ? 1 : 0, bone.isHidingChildren() ? 1 : 0, bone.getPivotX(), bone.getPivotY(), bone.getPivotZ()});
	}

	private static void setRot(AzBone bone, float x, float y, float z) {
		bone.setRotX(x);
		bone.setRotY(y);
		bone.setRotZ(z);
	}

	private static void setPos(AzBone bone, float x, float y, float z) {
		bone.setPosX(x);
		bone.setPosY(y);
		bone.setPosZ(z);
	}

	private static void setScale(AzBone bone, float x, float y, float z) {
		bone.setScaleX(x);
		bone.setScaleY(y);
		bone.setScaleZ(z);
	}

	/** Verbose log, once a second per slot: the cubes of the belt are about to be drawn (which buffer, which render type, where the pose stack is) */
	public static void cubesDrawn(AzRendererPipelineContext<?, ?> context, AzBone bone) {
		if (trace != null)
			trace.append("[cubes ").append(bone.getName()).append(bone.isHidden() ? " skipped, hidden" : " drawn").append("] ");

		if (!PackFxConfig.verbose() || !BELT_BONE.equalsIgnoreCase(bone.getName()) || !(context instanceof AzArmorRendererPipelineContext armor))
			return;

		final long now = System.currentTimeMillis();
		final Long last = CUBES_LOGGED.get(armor.currentSlot());

		if (last != null && now - last < 1000L)
			return;

		CUBES_LOGGED.put(armor.currentSlot(), now);

		final var pose = armor.poseStack().last().pose();

		PackFx.LOGGER.info("Belt cubes (AzureLib) slot={}: bone hidden={}, cubes={}, render type={}, buffer={}, texture override={}, pose translation={}/{}/{}, color={}",
						   armor.currentSlot(), bone.isHidden(), bone.getCubes().size(), armor.renderType(), armor.vertexConsumer() == null ? "null" : armor.vertexConsumer().getClass().getSimpleName(),
						   armor.getTextureOverride(), pose.m30(), pose.m31(), pose.m32(), Integer.toHexString(armor.renderColor()));
	}

	/** Verbose log, once a second per slot: the state of the belt and of its parents after it was set up (what is about to be drawn) */
	private static void logBelt(Special special, @Nullable EquipmentSlot slot, AzArmorRendererPipelineContext armor) {
		if (special.belts().isEmpty())
			return;

		final long now = System.currentTimeMillis();
		final Long last = BELT_LOGGED.get(slot);

		if (last != null && now - last < 1000L)
			return;

		BELT_LOGGED.put(slot, now);

		final AzBone belt = special.belts().get(0);
		final StringBuilder parents = new StringBuilder();

		for (AzBone parent : ancestors(belt))
			parents.append(' ').append(parent.getName()).append("(hidden=").append(parent.isHidden()).append(", childrenHidden=").append(parent.isHidingChildren()).append(", scale=").append(parent.getScaleX()).append('/').append(parent.getScaleY()).append('/').append(parent.getScaleZ()).append(')');

		PackFx.LOGGER.info("Belt (AzureLib) slot={}, piece={}, drawn={}: belt hidden={}, childrenHidden={}, cubes={}, scale={}/{}/{}, parents:{}", slot, armor.currentStack().getItem(), PackFxConfig.belt() && slot == EquipmentSlot.LEGS, belt.isHidden(), belt.isHidingChildren(), belt.getCubes().size(), belt.getScaleX(), belt.getScaleY(), belt.getScaleZ(), parents);
	}

	/** Debug mode: lists the special bones of a worn armor piece in chat (once per piece and slot) */
	private static void debugReport(AzArmorRendererPipelineContext armor, EquipmentSlot slot, Special special) {
		final net.minecraft.client.player.LocalPlayer player = Minecraft.getInstance().player;

		if (player == null || armor.currentStack() == null)
			return;

		if (!DEBUG_REPORTED.add(armor.currentStack().getItem() + "|" + slot))
			return;

		final StringBuilder found = new StringBuilder();

		for (var entry : List.of(Map.entry(BELT_BONE, special.belts()), Map.entry(CAPE_BONE, special.capes()), Map.entry(HOOD_BONE, special.hoods()), Map.entry(PANTS_LEFT_BONE, special.pantsLeft()), Map.entry(PANTS_RIGHT_BONE, special.pantsRight()))) {
			if (!entry.getValue().isEmpty())
				found.append(found.length() > 0 ? ", " : "").append(entry.getKey());
		}

		player.sendSystemMessage(net.minecraft.network.chat.Component.literal("[AssetsAdditions] " + armor.currentStack().getItem() + " (" + slot.getName() + "): " + (found.length() > 0 ? found : "-")));
	}

	/** Logs once per renderer class and slot, so it is visible in latest.log that the bone support is running and what the model's bones are called */
	private static void logOnce(AzArmorRendererPipelineContext armor, @Nullable EquipmentSlot slot, Special special, Collection<AzBone> allBones) {
		if (!LOGGED.add(armor.rendererPipeline().getClass().getName() + ":" + slot + ":" + System.identityHashCode(armor.bakedModel())))
			return;

		final List<String> beltLike = new ArrayList<>();

		for (AzBone bone : allBones) {
			if (bone.getName().toLowerCase(Locale.ROOT).contains("belt"))
				beltLike.add(bone.getName());
		}

		final StringBuilder path = new StringBuilder();

		if (!special.belts().isEmpty()) {
			path.append(special.belts().get(0).getName());

			for (AzBone parent : ancestors(special.belts().get(0)))
				path.insert(0, parent.getName() + " > ");
		}

		PackFx.LOGGER.info("Armor bone support (AzureLib) is running: slot={}, geobelt found={}, geocape found={}, geohood found={}, geopants found={}, belt hierarchy=[{}], bones with 'belt' in the name={}",
						   slot, !special.belts().isEmpty(), !special.capes().isEmpty(), !special.hoods().isEmpty(), !special.pantsLeft().isEmpty() || !special.pantsRight().isEmpty(), path, beltLike);
	}
}
