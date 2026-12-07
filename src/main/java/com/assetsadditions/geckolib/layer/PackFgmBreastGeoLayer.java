package com.assetsadditions.geckolib.layer;

import com.assetsadditions.core.PackFx;
import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.compat.FgmArmorConfigs;
import com.assetsadditions.core.compat.FgmCompat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.state.BoneSnapshot;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoArmorRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Female Gender Mod compatibility for GeckoLib armor: the bones {@code fgmbreast_l} (the wearer's left side, +X in Blockbench) and {@code fgmbreast_r}
 * are posed from the wearer's breast settings and physics, with the same math as Female Gender Mod's own renderer, and drawn with the chestplate.
 * <p>
 * Model the breasts at the reference size (Female Gender Mod's default), pivot at the top centre of each breast, as children of the torso bone.
 * Everything here is optional: without Female Gender Mod (or without these bones) nothing happens, and the bones stay hidden
 */
public class PackFgmBreastGeoLayer<T extends GeoAnimatable> extends GeoRenderLayer<T> {
	private static final String LEFT_BONE = "fgmbreast_l";
	private static final String RIGHT_BONE = "fgmbreast_r";
	/** The size Female Gender Mod uses by default, which the model is assumed to be drawn for */
	private static final float REFERENCE_SIZE = 0.6f;
	private static final int REFERENCE_DEPTH = 3;

	/** The state of the bones hidden through {@code hide_bones}, restored at the start of the next pass so the shared model is never left modified */
	private static final Map<GeoBone, boolean[]> SAVED = new IdentityHashMap<>();

	private boolean logged;
	private boolean lastBreasts;

	public PackFgmBreastGeoLayer(GeoRenderer<T> renderer) {
		super(renderer);
	}

	@Override
	@SuppressWarnings({"rawtypes", "unchecked"})
	public void preRender(PoseStack poseStack, T animatable, BakedGeoModel bakedModel, @Nullable RenderType renderType, MultiBufferSource bufferSource,
						  @Nullable VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
		if (!(getRenderer() instanceof GeoArmorRenderer armor))
			return;

		GeoBone left = null;
		GeoBone right = null;

		for (GeoBone bone : (Iterable<GeoBone>)armor.getGeoModel().getAnimationProcessor().getRegisteredBones()) {
			if (LEFT_BONE.equalsIgnoreCase(bone.getName()))
				left = bone;
			else if (RIGHT_BONE.equalsIgnoreCase(bone.getName()))
				right = bone;
		}

		restore();

		final Entity wearer = armor.getCurrentEntity();
		final FgmCompat.Data data = PackFxConfig.fgmBreasts() && armor.getCurrentSlot() == EquipmentSlot.CHEST && wearer instanceof LivingEntity living
									? FgmCompat.read(living, armor.getCurrentStack(), partialTick) : null;

		if (wearer instanceof LivingEntity living && armor.getCurrentSlot() == EquipmentSlot.CHEST && (data != null) != lastBreasts) {
			lastBreasts = data != null;

			PackFx.LOGGER.info("Female Gender Mod breasts of the wearer are {} ({})", data != null ? "drawn" : "not drawn", FgmCompat.describe(living));
		}

		// Bones the pack wants gone while the breasts are drawn (e.g. a rivet that is replaced by one on each breast)
		if (data != null) {
			final List<String> hidden = FgmArmorConfigs.hiddenBones(armor.getCurrentStack());

			if (!hidden.isEmpty()) {
				for (GeoBone bone : (Iterable<GeoBone>)armor.getGeoModel().getAnimationProcessor().getRegisteredBones()) {
					if (hidden.contains(bone.getName().toLowerCase(Locale.ROOT))) {
						SAVED.putIfAbsent(bone, new boolean[] {bone.isHidden(), bone.isHidingChildren()});
						bone.setHidden(true);
						bone.setChildrenHidden(true);
					}
				}
			}
		}

		if (left == null && right == null)
			return;

		if (!logged) {
			logged = true;

			PackFx.LOGGER.info("Female Gender Mod bones found in {}: fgmbreast_l={}, fgmbreast_r={}, mod available={}", armor.getClass().getName(), left != null, right != null, FgmCompat.available());
		}

		final boolean swap = PackFxConfig.fgmSwapSides();
		final GeoBone plusX = swap ? right : left;
		final GeoBone minusX = swap ? left : right;

		if (data == null || wearer == null) {
			hide(plusX);
			hide(minusX);

			return;
		}

		// Female Gender Mod's "right" breast box sits at +X (the wearer's left) and its "left" one at -X: pose each bone with the data of the box on its side
		pose(plusX, data.right(), data, false, (LivingEntity)wearer);
		pose(minusX, data.left(), data, true, (LivingEntity)wearer);
	}

	/** Puts the bones hidden for the current armor render back, called when the render is over so the shared model is never left modified */
	public static void restore() {
		if (SAVED.isEmpty())
			return;

		for (Map.Entry<GeoBone, boolean[]> entry : SAVED.entrySet()) {
			entry.getKey().setHidden(entry.getValue()[0]);
			entry.getKey().setChildrenHidden(entry.getValue()[1]);
		}

		SAVED.clear();
	}

	private static void hide(@Nullable GeoBone bone) {
		if (bone != null) {
			// Children too: pieces parented to a breast bone (a rivet on it, say) would otherwise stay drawn
			bone.setHidden(true);
			bone.setChildrenHidden(true);
		}
	}

	private static void pose(@Nullable GeoBone bone, FgmCompat.Breast breast, FgmCompat.Data data, boolean fgmLeft, LivingEntity wearer) {
		if (bone == null)
			return;

		final BoneSnapshot initial = bone.getInitialSnapshot();

		if (initial == null)
			return;

		bone.setHidden(false);
		bone.setChildrenHidden(false);

		final float size = breast.size();
		final float offsetX = fgmLeft ? data.offsetX() : -data.offsetX();
		final float outward = Math.min(Math.round(data.cleavage() * 100f) / 100f * 100f, 10f) * Mth.DEG_TO_RAD * (fgmLeft ? 1 : -1);

		// The same sizing as Female Gender Mod: its "breastSize" is derived from the raw size, the depth of the box steps with the raw size
		final float adjusted = size + 0.5f * Math.abs(size - 0.7f) * 2f;
		int reducer = -1;

		if (size < 0.84f)
			reducer++;

		if (size < 0.72f)
			reducer++;

		final float depth = 4 - data.offsetZ() - reducer;
		final float zShift = (1 - size) - (1 - REFERENCE_SIZE);

		float rotation = adjusted;
		float vx = offsetX;
		float vy = data.offsetY();
		final float vz = data.offsetZ() + zShift;
		final boolean bounce = data.physics();

		if (bounce) {
			vx += breast.physX() * 0.5f;
			vy += breast.physY() * 0.5f - 0.56f * adjusted;
			rotation = -breast.physY() / 12f;
		}

		rotation = Math.min(rotation, adjusted + 0.2f);
		rotation = Math.min(rotation, 1f);

		final Quaternionf q = new Quaternionf();

		if (bounce)
			q.rotationY(breast.bounceRotation() * Mth.DEG_TO_RAD).rotateY(outward);
		else
			q.rotationY(outward);

		q.rotateX(-35f * rotation * Mth.DEG_TO_RAD);

		if (data.breathing()) {
			final float f = -Mth.cos(wearer.tickCount * 0.09f) * 0.45f + 0.45f;

			q.rotateX(f * Mth.DEG_TO_RAD);
		}

		// Vanilla model space (Y down) -> GeckoLib armor space, like the cape: x and y components of rotations flip, position is (x, -y, z)
		final Quaternionf converted = new Quaternionf(-q.x, -q.y, q.z, q.w);
		final Vector3f euler = new Vector3f();

		converted.getEulerAnglesZYX(euler);
		bone.updateRotation(initial.getRotX() + euler.x, initial.getRotY() + euler.y, initial.getRotZ() + euler.z);
		bone.updatePosition(initial.getOffsetX() + vx, initial.getOffsetY() - vy, initial.getOffsetZ() + vz);
		bone.updateScale(initial.getScaleX(), initial.getScaleY(), initial.getScaleZ() * Math.max(0.2f, depth / REFERENCE_DEPTH));
	}
}
