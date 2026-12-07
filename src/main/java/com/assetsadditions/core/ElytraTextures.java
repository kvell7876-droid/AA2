package com.assetsadditions.core;

import com.assetsadditions.core.render.PackRenderTypes;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import com.assetsadditions.core.cit.CitRules;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.ElytraModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Elytra textures that follow the worn GeckoLib chestplate: for the armor texture {@code foo.png} the elytra use {@code foo_glfxelytra.png} when a resource pack
 * provides it (the same naming idea as {@code _e} and {@code _t}), so a single texture file per armor color is enough.
 * <p>
 * The armor remembers the texture it was drawn with, and the elytra layers (vanilla's and Elytra Slot's) ask for it right after the armor in the same frame
 */
public final class ElytraTextures {
	public static final String SUFFIX = "_glfxelytra";

	private record Entry(ResourceLocation texture, ItemStack stack, int tick) {}

	private static final Map<Entity, Entry> CHEST_TEXTURES = new WeakHashMap<>();
	/** The entity whose elytra layer is being drawn, for code that only sees the texture (render thread only) */
	private static LivingEntity current;
	/** The pack elytra texture used by the pass being drawn, if any */
	private static ResourceLocation resolved;
	/** Entities that drew a pack elytra texture, with the tick it happened */
	private static final Map<Entity, Integer> SHOWN = new WeakHashMap<>();

	private ElytraTextures() {}

	public static void record(@Nullable Entity entity, @Nullable EquipmentSlot slot, ResourceLocation armorTexture, ItemStack stack) {
		if (entity != null && slot == EquipmentSlot.CHEST)
			CHEST_TEXTURES.put(entity, new Entry(armorTexture, stack, entity.tickCount));
	}

	public static void begin(LivingEntity entity) {
		current = entity;
		resolved = null;
	}

	public static void end() {
		current = null;
	}

	/** @return The elytra texture to draw instead of {@code original}, or {@code original} itself */
	public static ResourceLocation resolve(ResourceLocation original) {
		final LivingEntity entity = current;

		if (entity == null || !PackFxConfig.elytraCustom())
			return original;

		final Entry entry = CHEST_TEXTURES.get(entity);

		if (entry == null || entry.tick() != entity.tickCount)
			return original;

		// A rule (type=elytra) wins over the naming convention
		final CitRules.Match match = CitRules.matchElytra(entry.stack());
		final ResourceLocation candidate = match != null && match.texture() != null ? match.texture() : PackFx.withSuffix(entry.texture(), SUFFIX);

		if (!TextureInspector.exists(candidate))
			return original;

		// Elytra priority: 1 the elytra of the armor (default), 2 the default elytra, 3 both (the default one, with the armor's drawn over it)
		final int priority = PackFxConfig.elytraPriority();

		if (priority == 2)
			return original;

		SHOWN.put(entity, entity.tickCount);
		resolved = candidate;
		both = priority == 3;

		return priority == 3 ? original : candidate;
	}

	/** @return Whether the entity's elytra are drawn with the pack's chestplate-matching texture, in which case the armor's own cape would overlap them (lags one tick) */
	public static boolean elytraShown(Entity entity) {
		final Integer tick = SHOWN.get(entity);

		return tick != null && entity.tickCount - tick <= 1;
	}

	/** The model of an elytra layer ({@code elytraModel} field of vanilla's and Elytra Slot's layers), found by reflection so other versions don't break */
	@Nullable
	public static ElytraModel<?> modelOf(Object layer) {
		try {
			final java.lang.reflect.Field field = layer.getClass().getDeclaredField("elytraModel");

			field.setAccessible(true);

			return field.get(layer) instanceof ElytraModel<?> model ? model : null;
		}
		catch (ReflectiveOperationException | RuntimeException ex) {
			return null;
		}
	}

	/**
	 * After the main pass: the emissive ({@code _e}) and translucent ({@code _t}) companions of the pack elytra texture, drawn like they are for armor.
	 * The model still carries the pose of the main pass
	 */
	private static boolean both;

	public static void extraPasses(@Nullable ElytraModel<?> model, PoseStack poseStack, MultiBufferSource buffer, int light) {
		final ResourceLocation texture = resolved;
		final boolean drawBoth = both;

		resolved = null;
		both = false;

		if (model == null || texture == null)
			return;

		if (drawBoth) {
			// Both elytra at once: the armor's is drawn a little larger, so it doesn't flicker over the default one
			poseStack.pushPose();
			poseStack.translate(0.0, 0.0, 0.125);
			poseStack.scale(1.04f, 1.04f, 1.04f);
			model.renderToBuffer(poseStack, buffer.getBuffer(RenderType.armorCutoutNoCull(texture)), light, OverlayTexture.NO_OVERLAY, -1);
			poseStack.popPose();
		}

		final ResourceLocation translucent = PackFx.translucentTexture(texture);
		final ResourceLocation emissive = PackFx.emissiveTexture(texture);
		final boolean hasTranslucent = PackFxConfig.translucency() && PackFxConfig.translucentCompanion() && PackFxConfig.elytraTranslucent() && TextureInspector.exists(translucent);
		float strength = PackFxConfig.emissiveStrength();
		final TextureInspector.Pulse pulse = TextureInspector.pulse(texture);

		if (pulse != null) {
			final net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;

			strength *= pulse.factor((level == null ? 0L : level.getGameTime()) + net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
		}

		final boolean hasEmissive = PackFxConfig.emissive() && PackFxConfig.elytraEmissive() && strength > 0f && TextureInspector.exists(emissive);

		if (!hasTranslucent && !hasEmissive)
			return;

		poseStack.pushPose();
		poseStack.translate(0.0, 0.0, 0.125);

		if (hasTranslucent)
			model.renderToBuffer(poseStack, buffer.getBuffer(PackRenderTypes.translucentLayer(translucent)), light, OverlayTexture.NO_OVERLAY, -1);

		if (hasEmissive) {
			for (float left = strength; left > 0f; left -= 1f) {
				final int level = Math.round(255 * Math.min(1f, left));

				model.renderToBuffer(poseStack, buffer.getBuffer(RenderType.entityTranslucentEmissive(emissive)), 0xF000F0, OverlayTexture.NO_OVERLAY, level << 24 | 0xFFFFFF);
			}
		}

		poseStack.popPose();
	}
}
