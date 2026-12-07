package com.assetsadditions.core;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Client config: lets every part of the addon be switched off from the Mods screen (Mods -> AssetsAdditions -> Config).
 * <p>
 * Switching a part off restores plain GeckoLib behaviour for it. Bones for disabled armor features ({@code geobelt}, {@code geocape}) are simply not drawn
 */
public final class PackFxConfig {
	public static final ModConfigSpec SPEC;

	// Main
	public static final ModConfigSpec.BooleanValue TRANSLUCENCY;
	public static final ModConfigSpec.BooleanValue TRANSLUCENT_T;
	public static final ModConfigSpec.BooleanValue EMISSIVE;
	public static final ModConfigSpec.IntValue EMISSIVE_STRENGTH;
	public static final ModConfigSpec.BooleanValue BONE_ANIM;
	public static final ModConfigSpec.IntValue BONE_ANIM_SPEED;
	public static final ModConfigSpec.BooleanValue KEEP_BASE;
	public static final ModConfigSpec.BooleanValue LIMIT_DISTANCE;
	public static final ModConfigSpec.IntValue EFFECT_DISTANCE;
	// Armor
	public static final ModConfigSpec.BooleanValue ANIMATED_FIX;
	public static final ModConfigSpec.BooleanValue BELT;
	public static final ModConfigSpec.BooleanValue HOOD;
	public static final ModConfigSpec.BooleanValue PANTS;
	public static final ModConfigSpec.BooleanValue CAPE;
	// Cape and elytra
	public static final ModConfigSpec.IntValue CAPE_PRIORITY;
	public static final ModConfigSpec.IntValue CAPE_STRENGTH;
	public static final ModConfigSpec.IntValue CAPE_STRENGTH_FORWARD;
	public static final ModConfigSpec.IntValue CAPE_STRENGTH_SIDE;
	public static final ModConfigSpec.BooleanValue ELYTRA_CUSTOM;
	public static final ModConfigSpec.IntValue ELYTRA_PRIORITY;
	public static final ModConfigSpec.BooleanValue ELYTRA_T;
	public static final ModConfigSpec.BooleanValue ELYTRA_E;
	public static final ModConfigSpec.BooleanValue ELYTRA_PHYSICS;
	// CIT
	public static final ModConfigSpec.BooleanValue CIT;
	public static final ModConfigSpec.BooleanValue CIT_NAMES;
	public static final ModConfigSpec.BooleanValue CIT_DAMAGE;
	public static final ModConfigSpec.BooleanValue CIT_HEALTH;
	public static final ModConfigSpec.BooleanValue CIT_BIOMES;
	public static final ModConfigSpec.BooleanValue CIT_RANDOM;
	public static final ModConfigSpec.BooleanValue CIT_ICONS;
	public static final ModConfigSpec.BooleanValue CIT_ELYTRA;
	public static final ModConfigSpec.BooleanValue CIT_FOLDERS;
	public static final ModConfigSpec.BooleanValue CIT_ENTITIES;
	public static final ModConfigSpec.BooleanValue CIT_BLOCKS;
	public static final ModConfigSpec.BooleanValue CIT_ITEMS;
	public static final ModConfigSpec.IntValue BIOME_LIMIT;
	// Female Gender Mod
	public static final ModConfigSpec.BooleanValue FGM_BREASTS;
	public static final ModConfigSpec.BooleanValue FGM_SWAP;
	public static final ModConfigSpec.BooleanValue FGM_SKIN;
	// Authors
	public static final ModConfigSpec.BooleanValue VERBOSE_LOG;
	public static final ModConfigSpec.BooleanValue RULES_ON_STANDS;
	public static final ModConfigSpec.BooleanValue DEBUG_BONES;

	static {
		final ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

		TRANSLUCENCY = bool(builder, "translucency", true, "Render GeckoLib textures that contain semi-transparent pixels with a translucent render type");
		TRANSLUCENT_T = bool(builder, "translucentCompanion", true, "Use 'example_t.png' companion textures as a translucent overlay");
		EMISSIVE = bool(builder, "emissive", true, "Automatic emissive (glowing) layer from 'example_e.png' companion textures");
		KEEP_BASE = bool(builder, "keepBase", true, "Keep the base texture under glowing pixels (the glow is drawn over it) so a partly transparent glow or animation frame doesn't leave a see-through hole. Takes effect when textures are reloaded (F3+T)");
		EMISSIVE_STRENGTH = integer(builder, "emissiveStrength", 100, 0, 200, "Brightness of 'example_e.png' glow in percent. 100 is the normal glow, lower values dim it (handy with shaders)");
		LIMIT_DISTANCE = bool(builder, "limitDistance", false, "Only draw the extra effects (translucent and emissive layers, cape and elytra physics) for entities closer than 'effectDistance'");
		EFFECT_DISTANCE = integer(builder, "effectDistance", 48, 8, 256, "Distance in blocks for 'limitDistance'");

		BONE_ANIM = bool(builder, "boneAnimations", true, "Looping bone movements described in resource packs ('assets_packfx/bones/<armor item>.json'): spinning, swinging, pulsing and so on");
		BONE_ANIM_SPEED = integer(builder, "boneAnimationSpeed", 100, 10, 300, "Speed of the bone animations in percent (100 is the speed written in the files)");

		ANIMATED_FIX = bool(builder, "animatedFix", true, "Fix for animated (.mcmeta) GeckoLib textures falling back to a missing texture");
		BELT = bool(builder, "belt", true, "Support for the universal 'geobelt' armor bone (drawn with the leggings)");
		HOOD = bool(builder, "hood", true, "Support for the universal 'geohood' armor bone (follows the head, drawn with the chestplate)");
		PANTS = bool(builder, "pants", true, "Draw the 'geopants_l' / 'geopants_r' bones of a chestplate, which follow the legs");
		CAPE = bool(builder, "cape", true, "Support for the universal 'geocape' armor bone (cape with vanilla cape physics, drawn with the chestplate)");

		CAPE_PRIORITY = integer(builder, "capePriority", 1, 1, 4, "1: armor cape has priority (vanilla cape hidden), 2: vanilla cape has priority (armor cape hidden), 3: hide both, 4: show both");
		CAPE_STRENGTH = integer(builder, "capeStrength", 5, 1, 10, "Overall cape movement strength (5 = vanilla)");
		CAPE_STRENGTH_FORWARD = integer(builder, "capeStrengthForward", 5, 1, 10, "Cape movement strength forward / backward (5 = vanilla)");
		CAPE_STRENGTH_SIDE = integer(builder, "capeStrengthSide", 5, 1, 10, "Cape movement strength sideways (5 = vanilla)");
		ELYTRA_PRIORITY = integer(builder, "elytraPriority", 1, 1, 3, "1: elytra of the armor (default), 2: default elytra, 3: show both");
		ELYTRA_CUSTOM = bool(builder, "elytraCustom", true, "Draw custom elytra textures / models (needs Elytra Slot for the slot variant)");
		ELYTRA_T = bool(builder, "elytraTranslucent", true, "Translucent overlay for elytra textures");
		ELYTRA_E = bool(builder, "elytraEmissive", true, "Emissive glow for elytra textures");
		ELYTRA_PHYSICS = bool(builder, "elytraPhysics", true, "Elytra wings sway a little when walking and jumping (never while gliding)");

		CIT = bool(builder, "cit", true, "Rename-based resource pack rules (OptiFine CIT style .properties) for GeckoLib items and armor");
		CIT_NAMES = bool(builder, "citNames", true, "CIT: match by item name");
		CIT_DAMAGE = bool(builder, "citDamage", true, "CIT: match by durability");
		CIT_HEALTH = bool(builder, "citHealth", true, "CIT: match by entity health");
		CIT_BIOMES = bool(builder, "citBiomes", true, "CIT: match by biome");
		CIT_RANDOM = bool(builder, "citRandom", true, "CIT: random texture variants");
		CIT_ICONS = bool(builder, "citIcons", true, "CIT: custom item icons");
		CIT_ELYTRA = bool(builder, "citElytra", true, "CIT: elytra rules");
		CIT_FOLDERS = bool(builder, "citFolders", true, "CIT: mirror folders");
		CIT_ENTITIES = bool(builder, "citEntities", true, "CIT: apply rules to mobs");
		CIT_BLOCKS = bool(builder, "citBlocks", true, "CIT: apply rules to blocks");
		BIOME_LIMIT = integer(builder, "biomeLimit", 4096, 256, 16384, "How many mobs the remembered spawn biomes are kept for (the oldest are forgotten first)");
		CIT_ITEMS = bool(builder, "citItems", true, "CIT: apply rules to items and armor");

		FGM_BREASTS = bool(builder, "fgmBreasts", true, "Female Gender Mod compatibility: 'fgmbreast_l' / 'fgmbreast_r' armor bones follow the wearer's breast settings and physics");
		FGM_SKIN = bool(builder, "fgmSkinBreasts", true, "Female Gender Mod compatibility: chestplates whose file sets 'skin_breasts' get the breast drawn from the wearer's skin, a little smaller than the model's. Turn off to skip that extra drawing");
		FGM_SWAP = bool(builder, "fgmSwapSides", false, "Swap the 'fgmbreast_l' and 'fgmbreast_r' sides");

		RULES_ON_STANDS = bool(builder, "rulesOnArmorStands", true, "Dynamic textures (_iet glow and _idt blend, which follow rules like nearGlow or health) on armor stands. Turn off to skip them there for performance");
		VERBOSE_LOG = bool(builder, "verboseLog", false, "Write detailed information about what the addon does to the log");
		DEBUG_BONES = bool(builder, "debugBones", false, "Highlight special bones with colored axes and list them in chat");

		SPEC = builder.build();
	}

	private PackFxConfig() {}

	private static ModConfigSpec.BooleanValue bool(ModConfigSpec.Builder builder, String key, boolean def, String comment) {
		return builder.comment(comment).translation(PackFx.MODID + ".configuration." + key).define(key, def);
	}

	private static ModConfigSpec.IntValue integer(ModConfigSpec.Builder builder, String key, int def, int min, int max, String comment) {
		return builder.comment(comment).translation(PackFx.MODID + ".configuration." + key).defineInRange(key, def, min, max);
	}

	/** The config isn't readable before it has been loaded, so fall back to the defaults until then */
	public static boolean on(ModConfigSpec.BooleanValue value) {
		try {
			return value.get();
		}
		catch (IllegalStateException ex) {
			return value.getDefault();
		}
	}

	public static int num(ModConfigSpec.IntValue value) {
		try {
			return value.get();
		}
		catch (IllegalStateException ex) {
			return value.getDefault();
		}
	}

	/** Writes the settings file and says in the log what was written, so a settings file that disagrees with the screen can be traced */
	public static void save() {
		SPEC.save();
		PackFx.LOGGER.info("Settings saved (verboseLog {}, emissive {}, rulesOnArmorStands {})", on(VERBOSE_LOG), on(EMISSIVE), on(RULES_ON_STANDS));
	}

	public static void set(ModConfigSpec.BooleanValue value, boolean newValue) {
		value.set(newValue);
		save();
	}

	public static void set(ModConfigSpec.IntValue value, int newValue) {
		value.set(newValue);
		save();
	}

	public static void resetAll() {
		for (ModConfigSpec.ConfigValue<?> value : ALL())
			reset(value);

		save();
	}

	private static java.util.List<ModConfigSpec.ConfigValue<?>> ALL() {
		return java.util.List.of(TRANSLUCENCY, TRANSLUCENT_T, EMISSIVE, EMISSIVE_STRENGTH, KEEP_BASE, LIMIT_DISTANCE, EFFECT_DISTANCE, BONE_ANIM, BONE_ANIM_SPEED, ANIMATED_FIX, BELT, HOOD, PANTS, CAPE, CAPE_PRIORITY, CAPE_STRENGTH,
				CAPE_STRENGTH_FORWARD, CAPE_STRENGTH_SIDE, ELYTRA_CUSTOM, ELYTRA_PRIORITY, ELYTRA_T, ELYTRA_E, ELYTRA_PHYSICS, CIT, CIT_NAMES, CIT_DAMAGE, CIT_HEALTH, CIT_BIOMES, CIT_RANDOM, CIT_ICONS, CIT_ELYTRA,
				CIT_FOLDERS, CIT_ENTITIES, CIT_BLOCKS, CIT_ITEMS, BIOME_LIMIT, FGM_BREASTS, FGM_SWAP, FGM_SKIN, VERBOSE_LOG, DEBUG_BONES, RULES_ON_STANDS);
	}

	@SuppressWarnings("unchecked")
	private static <T> void reset(ModConfigSpec.ConfigValue<T> value) {
		((ModConfigSpec.ConfigValue<T>)value).set(((ModConfigSpec.ConfigValue<T>)value).getDefault());
	}

	public static boolean translucency() { return on(TRANSLUCENCY); }
	public static boolean translucentCompanion() { return on(TRANSLUCENT_T); }
	public static boolean emissive() { return on(EMISSIVE); }
	public static float emissiveStrength() { return num(EMISSIVE_STRENGTH) / 100f; }
	public static boolean boneAnimations() { return on(BONE_ANIM); }
	public static float boneAnimationSpeed() { return num(BONE_ANIM_SPEED) / 100f; }
	public static boolean animatedFix() { return on(ANIMATED_FIX); }
	public static boolean cit() { return on(CIT); }
	public static boolean belt() { return on(BELT); }
	public static boolean hood() { return on(HOOD); }
	public static boolean cape() { return on(CAPE); }
	public static boolean pants() { return on(PANTS); }
	public static boolean elytraPhysics() { return on(ELYTRA_PHYSICS); }
	public static int elytraPriority() { return num(ELYTRA_PRIORITY); }
	public static boolean elytraCustom() { return on(ELYTRA_CUSTOM); }
	public static boolean elytraTranslucent() { return on(ELYTRA_T); }
	public static boolean elytraEmissive() { return on(ELYTRA_E); }
	public static boolean fgmBreasts() { return on(FGM_BREASTS); }
	public static boolean fgmSwapSides() { return on(FGM_SWAP); }
	public static boolean rulesOnStands() { return on(RULES_ON_STANDS); }
	public static boolean verbose() { return on(VERBOSE_LOG); }
	public static boolean debugBones() { return on(DEBUG_BONES); }

	/** 1 = armor cape priority, 2 = vanilla cape priority, 3 = hide both, 4 = show both */
	public static int capePriority() { return num(CAPE_PRIORITY); }
	public static float capeForward() { return num(CAPE_STRENGTH) * num(CAPE_STRENGTH_FORWARD) / 25f; }
	public static float capeSide() { return num(CAPE_STRENGTH) * num(CAPE_STRENGTH_SIDE) / 25f; }

	/**
	 * How much of the distance-limited effects an entity gets: 1 up close, fading out linearly over the last 25% before the limit, 0 beyond it.
	 * Always 1 when the limit is switched off
	 */
	public static float fade(net.minecraft.world.entity.Entity entity) {
		return fadeAt(entity.getX(), entity.getY(), entity.getZ());
	}

	public static float fadeAt(double x, double y, double z) {
		if (!on(LIMIT_DISTANCE))
			return 1f;

		final net.minecraft.client.Camera camera = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera();
		final double limit = num(EFFECT_DISTANCE);
		final double distance = Math.sqrt(camera.getPosition().distanceToSqr(x, y, z));

		return (float)Math.max(0d, Math.min(1d, (limit - distance) / (limit * 0.25d)));
	}

	/** Whether CIT rules of the given kind (0 item, 1 entity, 2 block, 3 elytra) may be used */
	public static boolean citKind(int kind) {
		if (!cit())
			return false;

		return switch (kind) {
			case 1 -> on(CIT_ENTITIES);
			case 2 -> on(CIT_BLOCKS);
			case 3 -> on(CIT_ELYTRA);
			default -> on(CIT_ITEMS);
		};
	}
}
