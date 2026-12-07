package com.assetsadditions.geckolib.layer;

import com.assetsadditions.core.NearGlow;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.renderer.GeoArmorRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.GeoReplacedEntityRenderer;

/** Finds who a rule is about (the mob itself, the wearer of the armor, the player holding the item, the block) and asks the rule for its value */
final class RuleHolder {
	private RuleHolder() {}

	/** @return Whether the dynamic (rule driven) textures are not to be drawn for this: they are turned off for armor stands in the settings */
	static boolean skipDynamic(GeoAnimatable animatable, GeoRenderer<?> renderer) {
		return !com.assetsadditions.core.PackFxConfig.rulesOnStands() && renderer instanceof GeoArmorRenderer<?> armor && armor.getCurrentEntity() instanceof net.minecraft.world.entity.decoration.ArmorStand;
	}

	static float factor(NearGlow.Rule rule, GeoAnimatable animatable, GeoRenderer<?> renderer) {
		if (animatable instanceof BlockEntity block)
			return NearGlow.factor(rule, block, Vec3.atCenterOf(block.getBlockPos()), null);

		final Entity holder = animatable instanceof Entity entity ? entity
				: renderer instanceof GeoArmorRenderer<?> armor ? armor.getCurrentEntity()
				: renderer instanceof GeoReplacedEntityRenderer<?, ?> replaced ? replaced.getCurrentEntity()
				: Minecraft.getInstance().player;

		return holder == null ? 1f : NearGlow.factor(rule, holder);
	}
}
