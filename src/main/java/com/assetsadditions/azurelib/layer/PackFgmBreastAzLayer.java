package com.assetsadditions.azurelib.layer;

import com.assetsadditions.core.PackFx;
import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.compat.FgmArmorConfigs;
import com.assetsadditions.core.compat.FgmCompat;

import mod.azure.azurelib.common.model.AzBone;
import mod.azure.azurelib.common.model.AzBoneSnapshot;
import mod.azure.azurelib.common.render.AzRendererPipelineContext;
import mod.azure.azurelib.common.render.armor.AzArmorRendererPipelineContext;
import mod.azure.azurelib.common.render.layer.AzRenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jetbrains.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Female Gender Mod compatibility for AzureLib armor, the same as {@code PackFgmBreastGeoLayer} for GeckoLib: the bones {@code fgmbreast_l} (the wearer's left side,
 * +X in Blockbench) and {@code fgmbreast_r} are posed from the wearer's breast settings and physics, with the same math as Female Gender Mod's own renderer
 * <p>
 * AzureLib runs the animation after the layers' {@code preRender}, which would undo a pose made there. So this layer only reads the data of the wearer
 * once per render ({@link #preRender}), and the bones are posed one by one just before each is drawn, by {@code AzArmorModelRendererMixin} calling {@link #before}
 */
public class PackFgmBreastAzLayer<K, T> implements AzRenderLayer<K, T> {
	private static final String LEFT_BONE = "fgmbreast_l";
	private static final String RIGHT_BONE = "fgmbreast_r";
	/** The size Female Gender Mod uses by default, which the model is assumed to be drawn for */
	private static final float REFERENCE_SIZE = 0.6f;
	private static final int REFERENCE_DEPTH = 3;

	/** The breast data of the armor piece being drawn (null: none, so the breast bones are hidden); only set during one render of a chestplate */
	private static FgmCompat.Data data;
	private static boolean active;
	private static LivingEntity wearer;
	private static List<String> hidden = List.of();
	/** The state of the bones hidden through {@code hide_bones}, restored when the bone has been drawn so the shared model is never left modified */
	private static final Map<AzBone, boolean[]> SAVED = new IdentityHashMap<>();

	private static boolean logged;
	private static boolean lastBreasts;

	@Override
	public void preRender(AzRendererPipelineContext<K, T> context) {
		active = false;
		data = null;
		wearer = null;
		hidden = List.of();

		if (!(context instanceof AzArmorRendererPipelineContext armor) || armor.currentSlot() != EquipmentSlot.CHEST)
			return;

		active = true;

		if (PackFxConfig.fgmBreasts() && armor.currentEntity() instanceof LivingEntity living) {
			wearer = living;
			data = FgmCompat.read(living, armor.currentStack(), armor.partialTick());

			if ((data != null) != lastBreasts) {
				lastBreasts = data != null;

				PackFx.LOGGER.info("Female Gender Mod breasts of the wearer are {} ({})", data != null ? "drawn" : "not drawn", FgmCompat.describe(living));
			}

			// Bones the pack wants gone while the breasts are drawn (e.g. a rivet that is replaced by one on each breast)
			if (data != null)
				hidden = FgmArmorConfigs.hiddenBones(armor.currentStack());
		}
	}

	/** The render of the armor is over: nothing is posed any more (a later render of another armor piece reads its own data) */
	@Override
	public void render(AzRendererPipelineContext<K, T> context) {
		active = false;
		data = null;
		wearer = null;
		hidden = List.of();
	}

	@Override
	public void renderForBone(AzRendererPipelineContext<K, T> context, AzBone bone) {}

	@Override
	public boolean sortsTranslucency() {
		return false;
	}

	/** Called just before a bone of an armor model is drawn (and its animation is done) */
	public static void before(AzBone bone) {
		if (!active)
			return;

		final String name = bone.getName();

		if (!hidden.isEmpty() && hidden.contains(name.toLowerCase(Locale.ROOT))) {
			SAVED.putIfAbsent(bone, new boolean[] {bone.isHidden(), bone.isHidingChildren()});
			bone.setHidden(true);
			bone.setChildrenHidden(true);
		}

		final boolean isLeft = LEFT_BONE.equalsIgnoreCase(name);

		if (!isLeft && !RIGHT_BONE.equalsIgnoreCase(name))
			return;

		if (!logged) {
			logged = true;

			PackFx.LOGGER.info("Female Gender Mod bone {} found in an AzureLib armor, mod available={}", name, FgmCompat.available());
		}

		if (data == null || wearer == null) {
			// Children too: pieces parented to a breast bone (a rivet on it, say) would otherwise stay drawn
			bone.setHidden(true);
			bone.setChildrenHidden(true);

			return;
		}

		// Female Gender Mod's "right" breast box sits at +X (the wearer's left) and its "left" one at -X: pose each bone with the data of the box on its side
		final boolean plusX = isLeft != PackFxConfig.fgmSwapSides();

		pose(bone, plusX ? data.right() : data.left(), data, !plusX, wearer);
	}

	/** Puts back what {@link #before} changed in a bone and its children, called when the bone has been drawn */
	public static void after(AzBone bone) {
		if (SAVED.isEmpty())
			return;

		final boolean[] saved = SAVED.remove(bone);

		if (saved != null) {
			bone.setHidden(saved[0]);
			bone.setChildrenHidden(saved[1]);
		}
	}

	private static void pose(AzBone bone, FgmCompat.Breast breast, FgmCompat.Data data, boolean fgmLeft, LivingEntity wearer) {
		final AzBoneSnapshot initial = bone.getInitialAzSnapshot();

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

		// Vanilla model space (Y down) -> armor model space, like the cape: x and y components of rotations flip, position is (x, -y, z)
		final Quaternionf converted = new Quaternionf(-q.x, -q.y, q.z, q.w);
		final Vector3f euler = new Vector3f();

		converted.getEulerAnglesZYX(euler);
		bone.setRotX(initial.getRotX() + euler.x);
		bone.setRotY(initial.getRotY() + euler.y);
		bone.setRotZ(initial.getRotZ() + euler.z);
		bone.setPosX(initial.getOffsetX() + vx);
		bone.setPosY(initial.getOffsetY() - vy);
		bone.setPosZ(initial.getOffsetZ() + vz);
		bone.setScaleX(initial.getScaleX());
		bone.setScaleY(initial.getScaleY());
		bone.setScaleZ(initial.getScaleZ() * Math.max(0.2f, depth / REFERENCE_DEPTH));
	}
}
