package com.assetsadditions.core.compat;

import com.assetsadditions.core.PackFx;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Optional compatibility with Female Gender Mod (modid {@code wildfire_gender}), read through reflection so the mod is never required, nothing of it is bundled,
 * and a different version of it simply switches this off (with a message in the log) instead of crashing
 */
public final class FgmCompat {
	private static final String MODID = "wildfire_gender";

	private static boolean lastHas = true;
	private static boolean initialized;
	private static boolean available;

	private static Method getGender, canHaveBreasts, getBustSize;
	private static Method getEntity, getBreasts, getLeftPhysics, getRightPhysics, hasPhysics, armorPhysicsOverride, canBreathe, showInArmor;
	private static Method xOffset, yOffset, zOffset, cleavage, uniboob;
	private static Method breastSize, prePosX, prePosY, posX, posY, preBounce, bounce;
	private static Method armorConfig, coversBreasts, armorResistance;
	private static Object clientConfig;
	private static Object disableRendering;
	private static Method configGet;

	private FgmCompat() {}

	/** What Female Gender Mod says about one breast: physics offsets, already interpolated for the frame */
	public record Breast(float size, float physX, float physY, float bounceRotation) {}

	/** Everything needed to pose the breast bones of one wearer for one frame, in the units and sign conventions of Female Gender Mod's own renderer */
	public record Data(Breast left, Breast right, float offsetX, float offsetY, float offsetZ, float cleavage, boolean uniboob, boolean physics, float resistance, boolean breathing) {}

	public static boolean isLoaded() {
		return ModList.get().isLoaded(MODID);
	}

	private static synchronized boolean init() {
		if (initialized)
			return available;

		initialized = true;

		if (!isLoaded())
			return false;

		try {
			final Class<?> entityConfig = Class.forName("com.wildfire.main.entitydata.EntityConfig");
			final Class<?> breasts = Class.forName("com.wildfire.main.entitydata.Breasts");
			final Class<?> physics = Class.forName("com.wildfire.physics.BreastPhysics");
			final Class<?> helper = Class.forName("com.wildfire.main.WildfireHelper");
			final Class<?> armor = Class.forName("com.wildfire.api.IGenderArmor");

			getEntity = entityConfig.getMethod("getEntity", LivingEntity.class);
			getGender = entityConfig.getMethod("getGender");
			getBustSize = entityConfig.getMethod("getBustSize");
			canHaveBreasts = Class.forName("com.wildfire.main.Gender").getMethod("canHaveBreasts");
			getBreasts = entityConfig.getMethod("getBreasts");
			getLeftPhysics = entityConfig.getMethod("getLeftBreastPhysics");
			getRightPhysics = entityConfig.getMethod("getRightBreastPhysics");
			hasPhysics = entityConfig.getMethod("hasBreastPhysics");
			armorPhysicsOverride = entityConfig.getMethod("getArmorPhysicsOverride");
			canBreathe = entityConfig.getMethod("canBreathe");
			showInArmor = entityConfig.getMethod("showBreastsInArmor");

			xOffset = breasts.getMethod("getXOffset");
			yOffset = breasts.getMethod("getYOffset");
			zOffset = breasts.getMethod("getZOffset");
			cleavage = breasts.getMethod("getCleavage");
			uniboob = breasts.getMethod("isUniboob");

			breastSize = physics.getMethod("getBreastSize", float.class);
			prePosX = physics.getMethod("getPrePositionX");
			prePosY = physics.getMethod("getPrePositionY");
			posX = physics.getMethod("getPositionX");
			posY = physics.getMethod("getPositionY");
			preBounce = physics.getMethod("getPreBounceRotation");
			bounce = physics.getMethod("getBounceRotation");

			armorConfig = helper.getMethod("getArmorConfig", ItemStack.class);
			coversBreasts = armor.getMethod("coversBreasts");
			armorResistance = armor.getMethod("physicsResistance");

			try {
				final Class<?> general = Class.forName("com.wildfire.main.config.GeneralClientConfig");
				final Field instance = general.getField("INSTANCE");
				final Field disable = general.getField("disableRendering");

				clientConfig = instance.get(null);
				disableRendering = disable.get(clientConfig);
				configGet = disableRendering.getClass().getMethod("get");
			}
			catch (ReflectiveOperationException | RuntimeException ex) {
				disableRendering = null;
			}

			available = true;

			PackFx.LOGGER.info("Female Gender Mod found: 'fgmbreast_l' / 'fgmbreast_r' armor bones are supported");
		}
		catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
			PackFx.LOGGER.warn("Female Gender Mod is installed, but its classes aren't what this addon expects, so the 'fgmbreast' bones are disabled", ex);
			available = false;
		}

		return available;
	}

	/** A short description of what Female Gender Mod says about the wearer, for the log */
	public static String describe(LivingEntity entity) {
		if (!available())
			return "not available";

		try {
			final Object config = getEntity.invoke(null, entity);

			return config == null ? "no config" : "gender=" + getGender.invoke(config) + ", canHaveBreasts=" + canHaveBreasts.invoke(getGender.invoke(config)) + ", size=" + getBustSize.invoke(config) + ", showInArmor=" + showInArmor.invoke(config);
		}
		catch (ReflectiveOperationException | RuntimeException ex) {
			return "unreadable: " + ex;
		}
	}

	/** True if Female Gender Mod is installed and understood. Cheap, safe to call every frame */
	public static boolean available() {
		return initialized ? available : init();
	}

	/**
	 * The breast data of the wearer for this frame, or {@code null} when nothing should be drawn: the mod's own rendering is switched off,
	 * the wearer has no breasts, or chose to hide them under armor. Never throws
	 */
	@Nullable
	public static Data read(LivingEntity entity, ItemStack chestplate, float partialTick) {
		if (!available())
			return null;

		try {
			if (disableRendering != null && Boolean.TRUE.equals(configGet.invoke(disableRendering)))
				return null;

			final Object config = getEntity.invoke(null, entity);

			if (config == null)
				return null;

			// No breasts for genders that can't have them, nor below the 2% of the size slider (what Female Gender Mod's own menu lets you set as the smallest visible size)
			final boolean canHave = (Boolean)canHaveBreasts.invoke(getGender.invoke(config));
			final float bust = (Float)getBustSize.invoke(config);
			// The menu shows the size as round(size * 125) percent, and Female Gender Mod draws nothing below the 2% shown there
			final boolean has = canHave && Math.round(bust * 125f) >= 2;

			if (entity == net.minecraft.client.Minecraft.getInstance().player && has != lastHas) {
				lastHas = has;

				PackFx.LOGGER.info("Female Gender Mod: your character {} breasts for the armor bones (gender can have breasts: {}, size: {}%)", has ? "has" : "has no", canHave, Math.round(bust * 125f));
			}

			if (!has)
				return null;

			final Object armor = armorConfig.invoke(null, chestplate);
			final boolean covers = (Boolean)coversBreasts.invoke(armor);

			if (covers && !(Boolean)showInArmor.invoke(config))
				return null;

			final Object breasts = getBreasts.invoke(config);
			final Object leftPhysics = getLeftPhysics.invoke(config);
			final boolean isUniboob = (Boolean)uniboob.invoke(breasts);
			final Object rightPhysics = isUniboob ? leftPhysics : getRightPhysics.invoke(config);

			final Breast left = breast(leftPhysics, partialTick);
			final Breast right = isUniboob ? left : breast(rightPhysics, partialTick);

			// Female Gender Mod draws nothing below this size
			if (left.size() * 1.5f < 0.02f && left.size() < 0.02f)
				return null;

			final boolean override = (Boolean)armorPhysicsOverride.invoke(config);
			final float resistance = override || !covers ? 0 : Math.max(0, Math.min(1, (Float)armorResistance.invoke(armor)));
			final boolean physics = (Boolean)hasPhysics.invoke(config) && resistance < 1;
			final boolean breathing = (Boolean)canBreathe.invoke(config) && resistance <= 0.5f && !entity.isUnderWater();

			return new Data(left, right, rounded((Float)xOffset.invoke(breasts)), -rounded((Float)yOffset.invoke(breasts)), -rounded((Float)zOffset.invoke(breasts)),
							(Float)cleavage.invoke(breasts), isUniboob, physics, resistance, breathing);
		}
		catch (ReflectiveOperationException | RuntimeException ex) {
			disable(ex);

			return null;
		}
	}

	private static Breast breast(Object physics, float partialTick) throws ReflectiveOperationException {
		return new Breast((Float)breastSize.invoke(physics, partialTick),
						  lerp(partialTick, (Float)prePosX.invoke(physics), (Float)posX.invoke(physics)),
						  lerp(partialTick, (Float)prePosY.invoke(physics), (Float)posY.invoke(physics)),
						  lerp(partialTick, (Float)preBounce.invoke(physics), (Float)bounce.invoke(physics)));
	}

	private static float lerp(float t, float a, float b) {
		return a + t * (b - a);
	}

	/** Female Gender Mod rounds its offsets to one decimal of a pixel before using them */
	private static float rounded(float value) {
		return Math.round(Math.round(value * 100f) / 100f * 10) / 10f;
	}

	private static synchronized void disable(Exception ex) {
		if (available) {
			available = false;

			PackFx.LOGGER.warn("Reading Female Gender Mod's data failed, the 'fgmbreast' bones are disabled for this session", ex);
		}
	}
}
