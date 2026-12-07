package com.assetsadditions.geckolib.layer;

import com.assetsadditions.AssetsAdditions;
import com.assetsadditions.core.CapePhysics;

import com.assetsadditions.core.PackFx;
import com.assetsadditions.core.ElytraTextures;
import com.assetsadditions.core.ArmorSets;
import com.assetsadditions.core.BoneAnimations;
import com.assetsadditions.core.PackFxConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoArmorRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import java.util.*;

/**
 * Adds support for the universal {@code geobelt}, {@code geohood}, {@code geopants_l}/{@code geopants_r} and {@code geocape} bones to GeckoLib armor models.
 * <p>
 * {@code geocape}: a cape with vanilla cape physics, drawn only while the <i>chestplate</i> piece is rendered. See {@link CapePhysics}.
 * <p>
 * {@code geobelt}:
 * Works like vanilla's leggings belt: the bone follows the torso, and is only shown while the <i>leggings</i> piece is being rendered,
 * so it can be drawn on top of any chestplate.
 * <p>
 * This is a normal GeckoLib {@link GeoRenderLayer}, using its documented {@link #preRender} hook (the place GeckoLib designates for showing and hiding bones),
 * which runs right after GeckoLib has applied its own per-slot bone visibility.
 * <p>
 * The bone may be anywhere in the hierarchy: at the top level, in an unmanaged group (e.g. {@code bipedBody}) next to the torso bone, or inside the torso bone itself.
 * Models without a bone named {@code geobelt} are not affected in any way.
 */
public class PackBonesGeoLayer<T extends GeoAnimatable> extends GeoRenderLayer<T> {
	private static final String BELT_BONE = "geobelt";
	private static final String CAPE_BONE = "geocape";
	private static final String HOOD_BONE = "geohood";
	private static final String PANTS_LEFT_BONE = "geopants_l";
	private static final String PANTS_RIGHT_BONE = "geopants_r";
	/** State (hidden, childrenHidden, pivot x/y/z) of non-managed bones we changed, restored at the start of the next pass so shared models are never left modified */
	private static final Map<GeoBone, float[]> SAVED = new IdentityHashMap<>();
	private static final Set<String> LOGGED = new HashSet<>();

	public PackBonesGeoLayer(GeoRenderer<T> renderer) {
		super(renderer);
	}

	@Override
	@SuppressWarnings({"rawtypes", "unchecked"})
	public void preRender(PoseStack poseStack, T animatable, BakedGeoModel bakedModel, @Nullable RenderType renderType, MultiBufferSource bufferSource,
						  @Nullable VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
		restoreBones();
		restoreAnimated(false);
		PENDING = null;

		// Held and displayed items: the same movements, for the item's id
		if (getRenderer() instanceof software.bernie.geckolib.renderer.GeoItemRenderer item) {
			final net.minecraft.client.player.LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
			final java.util.List<BoneAnimations.Bone> animated = player != null && PackFxConfig.boneAnimations() ? BoneAnimations.get(item.getCurrentItemStack()) : null;

			if (animated != null)
				PENDING = new Pending(item.getGeoModel(), animated, player, item.getGeoModel().getAnimationProcessor().getRegisteredBones(), Collections.newSetFromMap(new IdentityHashMap<>()), partialTick);

			return;
		}

		if (!(getRenderer() instanceof GeoArmorRenderer armor)) {
			preRenderOther(animatable, partialTick);

			return;
		}

		final Collection<GeoBone> allBones = armor.getGeoModel().getAnimationProcessor().getRegisteredBones();
		final List<GeoBone> belts = new ArrayList<>();
		final List<GeoBone> capes = new ArrayList<>();
		final List<GeoBone> hoods = new ArrayList<>();
		final List<GeoBone> pantsLeft = new ArrayList<>();
		final List<GeoBone> pantsRight = new ArrayList<>();

		for (GeoBone bone : allBones) {
			if (BELT_BONE.equalsIgnoreCase(bone.getName())) {
				belts.add(bone);
			}
			else if (CAPE_BONE.equalsIgnoreCase(bone.getName())) {
				capes.add(bone);
			}
			else if (HOOD_BONE.equalsIgnoreCase(bone.getName())) {
				hoods.add(bone);
			}
			else if (PANTS_LEFT_BONE.equalsIgnoreCase(bone.getName())) {
				pantsLeft.add(bone);
			}
			else if (PANTS_RIGHT_BONE.equalsIgnoreCase(bone.getName())) {
				pantsRight.add(bone);
			}
		}

		final EquipmentSlot slot = armor.getCurrentSlot();

		if (PackFxConfig.debugBones())
			debugReport(armor, slot, belts, capes, hoods, pantsLeft, pantsRight);

		logOnce(armor, slot, belts, capes, hoods, allBones);

		final ArmorSets.Config set = slot == EquipmentSlot.CHEST && armor.getCurrentEntity() instanceof LivingEntity ? ArmorSets.get(armor.getCurrentStack()) : null;

		final java.util.List<BoneAnimations.Bone> animated = PackFxConfig.boneAnimations() && armor.getCurrentEntity() instanceof LivingEntity ? BoneAnimations.get(armor.getCurrentStack()) : null;

		if (belts.isEmpty() && capes.isEmpty() && hoods.isEmpty() && pantsLeft.isEmpty() && pantsRight.isEmpty() && set == null && animated == null)
			return;

		// Bones GeckoLib manages itself: it re-applies their visibility every pass, so those never need restoring
		final Set<GeoBone> managed = Collections.newSetFromMap(new IdentityHashMap<>());
		final GeoBone bodyBone = armor.getBodyBone(armor.getGeoModel());

		managed.add(armor.getHeadBone(armor.getGeoModel()));
		managed.add(bodyBone);
		managed.add(armor.getRightArmBone(armor.getGeoModel()));
		managed.add(armor.getLeftArmBone(armor.getGeoModel()));
		managed.add(armor.getRightLegBone(armor.getGeoModel()));
		managed.add(armor.getLeftLegBone(armor.getGeoModel()));
		managed.add(armor.getRightBootBone(armor.getGeoModel()));
		managed.add(armor.getLeftBootBone(armor.getGeoModel()));

		// The belt hides everything but itself next to it while the leggings are drawn, which also hides a cape sitting next to it. The cape is never shown in that pass
		applyBelt(belts, bodyBone, managed, PackFxConfig.belt() && slot == EquipmentSlot.LEGS);
		applyHood(hoods, armor.getHeadBone(armor.getGeoModel()), managed, PackFxConfig.hood() && slot == EquipmentSlot.CHEST);
		// geopants_l / geopants_r: like the hood, but they follow the legs; drawn with the chestplate (skirts, tassels, loincloths of the chestplate model)
		applyHood(pantsLeft, armor.getLeftLegBone(armor.getGeoModel()), managed, PackFxConfig.pants() && slot == EquipmentSlot.CHEST);
		applyHood(pantsRight, armor.getRightLegBone(armor.getGeoModel()), managed, PackFxConfig.pants() && slot == EquipmentSlot.CHEST);
		applyCape(capes, bodyBone, managed, armor.getCurrentEntity(), PackFxConfig.cape() && slot == EquipmentSlot.CHEST, partialTick);

		if (set != null)
			applySet(set, armor, animatable, (LivingEntity)armor.getCurrentEntity(), allBones, managed);

		if (animated != null)
			PENDING = new Pending(armor.getGeoModel(), animated, (LivingEntity)armor.getCurrentEntity(), allBones, managed, partialTick);
	}

	/** Mobs (also vanilla ones with a GeckoLib model) and block entities: the bone animations of {@code bones/entity/<mob>.json} and {@code bones/block/<block>.json} */
	@SuppressWarnings({"rawtypes", "unchecked"})
	private void preRenderOther(T animatable, float partialTick) {
		if (!PackFxConfig.boneAnimations() || !BoneAnimations.any())
			return;

		final Object holder = animatable instanceof net.minecraft.world.entity.Entity || animatable instanceof net.minecraft.world.level.block.entity.BlockEntity ? animatable
				: getRenderer() instanceof software.bernie.geckolib.renderer.GeoReplacedEntityRenderer replaced ? replaced.getCurrentEntity() : null;

		if (holder == null)
			return;

		final java.util.List<BoneAnimations.Bone> animated = holder instanceof net.minecraft.world.entity.Entity entity ? BoneAnimations.get(entity) : BoneAnimations.get((net.minecraft.world.level.block.entity.BlockEntity)holder);

		if (animated == null)
			return;

		final software.bernie.geckolib.model.GeoModel model = getRenderer().getGeoModel();
		final Collection<GeoBone> allBones = model.getAnimationProcessor().getRegisteredBones();

		if (PackFxConfig.verbose())
			logAnimated(holder, animated, allBones);

		PENDING = new Pending(model, animated, holder, allBones, Collections.newSetFromMap(new IdentityHashMap<>()), partialTick);
	}

	/** Once per mob or block: which bones of its file were found in its model, and which were not (a typo in a bone name moves nothing) */
	private void logAnimated(Object holder, java.util.List<BoneAnimations.Bone> animated, Collection<GeoBone> allBones) {
		final String id = holder instanceof net.minecraft.world.entity.Entity entity ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString()
				: net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(((net.minecraft.world.level.block.entity.BlockEntity)holder).getBlockState().getBlock()).toString();

		if (!LOGGED.add("anim#" + id))
			return;

		final java.util.List<String> found = new ArrayList<>();
		final java.util.List<String> missing = new ArrayList<>();

		for (BoneAnimations.Bone config : animated) {
			boolean any = false;

			for (GeoBone bone : allBones)
				any |= config.matches(bone.getName().toLowerCase(Locale.ROOT));

			(any ? found : missing).add(config.name() + (config.prefix() ? "*" : ""));
		}

		PackFx.LOGGER.info("Bone animations of {} on {}: bones moved {}, bones of the file NOT found in the model {}", id, getRenderer().getClass().getSimpleName(), found, missing);
	}

	/** Bone animations wait until GeckoLib has played the model's own animations (they would overwrite the pose), then are added right after */
	private record Pending(Object model, java.util.List<BoneAnimations.Bone> animated, Object wearer, Collection<GeoBone> allBones, Set<GeoBone> managed, float partialTick) {}

	private static Pending PENDING;

	/** Called by the model when its animations have been played (see GeoModelMixin) */
	public static void afterAnimations(Object model) {
		final Pending pending = PENDING;

		if (pending == null || pending.model != model)
			return;

		PENDING = null;
		applyAnimations(pending.animated, pending.wearer, pending.allBones, pending.managed, pending.partialTick);
	}

	/** Pose of the animated bones before their movement was added: rotation, position, scale, and whether GeckoLib sets the bone itself (1) */
	private static final Map<GeoBone, float[]> ANIMATED = new IdentityHashMap<>();

	/** Bone animations ({@link BoneAnimations}): the movement of each animated bone is added on top of its pose, which is put back when the piece has been drawn */
	private static void applyAnimations(java.util.List<BoneAnimations.Bone> animated, Object wearer, Collection<GeoBone> allBones, Set<GeoBone> managed, float partialTick) {
		final float fade = wearer instanceof net.minecraft.world.entity.Entity entity ? PackFxConfig.fade(entity)
				: PackFxConfig.fadeAt(((net.minecraft.world.level.block.entity.BlockEntity)wearer).getBlockPos().getX() + 0.5d, ((net.minecraft.world.level.block.entity.BlockEntity)wearer).getBlockPos().getY() + 0.5d, ((net.minecraft.world.level.block.entity.BlockEntity)wearer).getBlockPos().getZ() + 0.5d);

		if (fade <= 0f)
			return;

		for (GeoBone bone : allBones) {
			final String name = bone.getName().toLowerCase(Locale.ROOT);

			for (BoneAnimations.Bone config : animated) {
				if (!config.matches(name))
					continue;

				final BoneAnimations.Delta delta = BoneAnimations.evaluate(config, wearer, partialTick, fade);

				if (delta == null)
					break;

				ANIMATED.putIfAbsent(bone, new float[] {bone.getRotX(), bone.getRotY(), bone.getRotZ(), bone.getPosX(), bone.getPosY(), bone.getPosZ(),
						bone.getScaleX(), bone.getScaleY(), bone.getScaleZ(), managed.contains(bone) ? 1f : 0f});

				bone.updateRotation(bone.getRotX() + delta.rotX, bone.getRotY() + delta.rotY, bone.getRotZ() + delta.rotZ);
				bone.updatePosition(bone.getPosX() + delta.posX, bone.getPosY() + delta.posY, bone.getPosZ() + delta.posZ);
				bone.updateScale(bone.getScaleX() * delta.scaleX, bone.getScaleY() * delta.scaleY, bone.getScaleZ() * delta.scaleZ);

				if (delta.hidden)
					hide(bone, managed);

				break;
			}
		}
	}

	/** Puts the animated bones back to the pose they had. Bones GeckoLib sets itself are only put back once the piece has been drawn */
	private static void restoreAnimated(boolean all) {
		final java.util.Iterator<Map.Entry<GeoBone, float[]>> iterator = ANIMATED.entrySet().iterator();

		while (iterator.hasNext()) {
			final Map.Entry<GeoBone, float[]> entry = iterator.next();
			final float[] pose = entry.getValue();

			if (!all && pose[9] != 0f)
				continue;

			final GeoBone bone = entry.getKey();

			bone.updateRotation(pose[0], pose[1], pose[2]);
			bone.updatePosition(pose[3], pose[4], pose[5]);
			bone.updateScale(pose[6], pose[7], pose[8]);
			iterator.remove();
		}
	}

	/** Debug mode: the axes of the special bones of the armor piece being drawn (see {@link DebugGizmos}) */
	@Override
	@SuppressWarnings({"rawtypes", "unchecked"})
	public void render(PoseStack poseStack, T animatable, BakedGeoModel bakedModel, @Nullable RenderType renderType, MultiBufferSource bufferSource,
					   @Nullable VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
		if (!PackFxConfig.debugBones() || !(getRenderer() instanceof GeoArmorRenderer armor))
			return;

		final Collection<GeoBone> allBones = armor.getGeoModel().getAnimationProcessor().getRegisteredBones();

		for (GeoBone bone : allBones) {
			final String name = bone.getName();

			if ((BELT_BONE.equalsIgnoreCase(name) || CAPE_BONE.equalsIgnoreCase(name) || HOOD_BONE.equalsIgnoreCase(name) || PANTS_LEFT_BONE.equalsIgnoreCase(name)
				 || PANTS_RIGHT_BONE.equalsIgnoreCase(name) || "fgmbreast_l".equalsIgnoreCase(name) || "fgmbreast_r".equalsIgnoreCase(name)) && DebugGizmos.visible(bone))
				DebugGizmos.draw(poseStack, bufferSource, bone);
		}
	}

	/** Bones shown or hidden by the file of the worn chestplate, depending on the helmet (see {@link ArmorSets}) */
	@SuppressWarnings({"rawtypes", "unchecked"})
	private static void applySet(ArmorSets.Config set, GeoArmorRenderer armor, GeoAnimatable animatable, LivingEntity wearer, Collection<GeoBone> allBones, Set<GeoBone> managed) {
		final ResourceLocation chestModel = armor.getGeoModel().getModelResource(animatable, armor);
		final ArmorSets.Condition condition = ArmorSets.condition(set, wearer, chestModel);

		if (condition == null)
			return;

		for (GeoBone bone : allBones) {
			if (condition.hide().contains(bone.getName().toLowerCase(Locale.ROOT))) {
				hide(bone, managed);
				bone.setChildrenHidden(true);
			}
		}

		final GeoModel model = armor.getGeoModel();
		final GeoBone follow = switch (condition.follow() == null ? "" : condition.follow()) {
			case "head" -> armor.getHeadBone(model);
			case "body" -> armor.getBodyBone(model);
			case "left_leg" -> armor.getLeftLegBone(model);
			case "right_leg" -> armor.getRightLegBone(model);
			case "left_arm" -> armor.getLeftArmBone(model);
			case "right_arm" -> armor.getRightArmBone(model);
			default -> null;
		};

		for (GeoBone bone : allBones) {
			if (condition.show().contains(bone.getName().toLowerCase(Locale.ROOT)))
				applyHood(List.of(bone), follow, managed, true);
		}
	}

	private static void applyBelt(List<GeoBone> belts, @Nullable GeoBone bodyBone, Set<GeoBone> managed, boolean show) {
		if (belts.isEmpty())
			return;

		final GeoBone belt = belts.get(0);

		for (GeoBone candidate : belts) {
			// Duplicates beyond the first are never drawn
			if (candidate != belt || !show)
				hide(candidate, managed);
		}

		if (!show)
			return;

		final Set<GeoBone> chain = Collections.newSetFromMap(new IdentityHashMap<>());
		boolean underBody = false;

		chain.add(belt);

		for (GeoBone parent = belt.getParent(); parent != null; parent = parent.getParent()) {
			chain.add(parent);

			if (parent == bodyBone)
				underBody = true;
		}

		touch(belt, managed);
		belt.setHidden(false);

		// Parents of the belt render only their transform, not their own cubes. Their other children are not drawn, so only the belt remains
		for (GeoBone ancestor : chain) {
			if (ancestor == belt)
				continue;

			touch(ancestor, managed);
			ancestor.setHidden(true);
			ancestor.setChildrenHidden(false);

			for (GeoBone child : ancestor.getChildBones()) {
				if (!chain.contains(child))
					hide(child, managed);
			}
		}

		// If the belt is nested under the torso bone it already inherits the torso transform. Otherwise, copy it from the torso bone
		if (!underBody && bodyBone != null) {
			belt.updatePivot(bodyBone.getPivotX(), bodyBone.getPivotY(), bodyBone.getPivotZ());
			belt.updateRotation(bodyBone.getRotX(), bodyBone.getRotY(), bodyBone.getRotZ());
			belt.updatePosition(bodyBone.getPosX(), bodyBone.getPosY(), bodyBone.getPosZ());
		}
	}

	/**
	 * The hood is the mirror image of the belt: it follows the <i>head</i> and is drawn together with the <i>chestplate</i> (hoods, scarves, collars).
	 * <p>
	 * It may sit anywhere in the hierarchy. Unlike the belt, nothing next to it is hidden unless GeckoLib itself hides it with a parent: the chestplate is being drawn
	 * in the same pass and must stay intact
	 */
	private static void applyHood(List<GeoBone> hoods, @Nullable GeoBone headBone, Set<GeoBone> managed, boolean show) {
		if (hoods.isEmpty())
			return;

		final GeoBone hood = hoods.get(0);

		for (GeoBone candidate : hoods) {
			if (candidate != hood || !show)
				hide(candidate, managed);
		}

		if (!show)
			return;

		final Set<GeoBone> chain = Collections.newSetFromMap(new IdentityHashMap<>());
		boolean underHead = false;

		chain.add(hood);

		for (GeoBone parent = hood.getParent(); parent != null; parent = parent.getParent()) {
			chain.add(parent);

			if (parent == headBone)
				underHead = true;
		}

		touch(hood, managed);
		hood.setHidden(false);

		for (GeoBone ancestor : chain) {
			if (ancestor == hood)
				continue;

			if (managed.contains(ancestor)) {
				// GeckoLib hid this bone for the current slot (e.g. the head piece while the chestplate is drawn), and with it everything inside.
				// Keep its own cubes hidden, but let the hood through. Its other children belong to the hidden piece and stay hidden
				if (ancestor.isHidden()) {
					ancestor.setHidden(true);
					ancestor.setChildrenHidden(false);

					for (GeoBone child : ancestor.getChildBones()) {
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
			hood.updateRotation(headBone.getRotX(), headBone.getRotY(), headBone.getRotZ());
			hood.updatePosition(headBone.getPosX(), headBone.getPosY(), headBone.getPosZ());
		}
	}

	private static final Set<String> DEBUG_REPORTED = new java.util.HashSet<>();

	/** Debug mode: lists the special bones of a worn armor piece in chat (once per piece and slot) */
	private static void debugReport(GeoArmorRenderer<?> armor, EquipmentSlot slot, List<GeoBone> belts, List<GeoBone> capes, List<GeoBone> hoods, List<GeoBone> pantsLeft, List<GeoBone> pantsRight) {
		final net.minecraft.client.player.LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;

		if (player == null || armor.getCurrentStack() == null)
			return;

		final String key = armor.getCurrentStack().getItem() + "|" + slot;

		if (!DEBUG_REPORTED.add(key))
			return;

		final StringBuilder found = new StringBuilder();

		for (var entry : java.util.Map.of(BELT_BONE, belts, CAPE_BONE, capes, HOOD_BONE, hoods, PANTS_LEFT_BONE, pantsLeft, PANTS_RIGHT_BONE, pantsRight).entrySet()) {
			if (!entry.getValue().isEmpty())
				found.append(found.length() > 0 ? ", " : "").append(entry.getKey());
		}

		player.sendSystemMessage(net.minecraft.network.chat.Component.literal("[AssetsAdditions] " + armor.getCurrentStack().getItem() + " (" + slot.getName() + "): " + (found.length() > 0 ? found : "-")));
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
	private static void applyCape(List<GeoBone> capes, @Nullable GeoBone bodyBone, Set<GeoBone> managed, @Nullable Entity entity, boolean enabled, float partialTick) {
		if (capes.isEmpty())
			return;

		final GeoBone cape = capes.get(0);
		final boolean show = enabled && entity instanceof LivingEntity && !ElytraTextures.elytraShown(entity) && capeAllowed(entity);

		for (GeoBone candidate : capes) {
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

		for (GeoBone parent = cape.getParent(); parent != null; parent = parent.getParent()) {
			if (parent == bodyBone) {
				underBody = true;
				break;
			}
		}

		if (underBody || bodyBone == null) {
			rotation.getEulerAnglesZYX(euler);
			cape.updateRotation(euler.x, euler.y, euler.z);
			cape.updatePosition(offset.x, -offset.y, offset.z);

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
		cape.updateRotation(euler.x, euler.y, euler.z);
		cape.updatePosition(-total.x, total.y, total.z);
	}

	private static void hide(GeoBone bone, Set<GeoBone> managed) {
		touch(bone, managed);
		bone.setHidden(true);
	}

	private static void touch(GeoBone bone, Set<GeoBone> managed) {
		if (!managed.contains(bone))
			SAVED.putIfAbsent(bone, new float[] {bone.isHidden() ? 1 : 0, bone.isHidingChildren() ? 1 : 0, bone.getPivotX(), bone.getPivotY(), bone.getPivotZ()});
	}

	/** Called when an armor piece has been drawn, so the shared model is never left modified */
	public static void restore() {
		restoreBones();
		restoreAnimated(true);
		PENDING = null;
	}

	private static void restoreBones() {
		for (Map.Entry<GeoBone, float[]> entry : SAVED.entrySet()) {
			final GeoBone bone = entry.getKey();
			final float[] state = entry.getValue();

			bone.setHidden(state[0] != 0);
			bone.setChildrenHidden(state[1] != 0);
			bone.updatePivot(state[2], state[3], state[4]);
		}

		SAVED.clear();
	}

	/** Logs once per renderer class and slot, so it is visible in latest.log that the belt layer is running and what the model's bones are called */
	private static void logOnce(GeoArmorRenderer<?> armor, @Nullable EquipmentSlot slot, List<GeoBone> belts, List<GeoBone> capes, List<GeoBone> hoods, Collection<GeoBone> allBones) {
		if (!LOGGED.add(armor.getClass().getName() + ":" + slot))
			return;

		final List<String> beltLike = new ArrayList<>();

		for (GeoBone bone : allBones) {
			if (bone.getName().toLowerCase(Locale.ROOT).contains("belt"))
				beltLike.add(bone.getName());
		}

		final StringBuilder path = new StringBuilder();

		if (!belts.isEmpty()) {
			path.append(belts.get(0).getName());

			for (GeoBone parent = belts.get(0).getParent(); parent != null; parent = parent.getParent()) {
				path.insert(0, parent.getName() + " > ");
			}
		}

		PackFx.LOGGER.info("Armor bone layer is running: renderer={}, slot={}, geobelt found={}, geocape found={}, geohood found={}, belt hierarchy=[{}], bones with 'belt' in the name={}",
						   armor.getClass().getName(), slot, !belts.isEmpty(), !capes.isEmpty(), !hoods.isEmpty(), path, beltLike);
	}
}
