package com.assetsadditions.core;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

/**
 * A key to put the hood of the worn chestplate up or down. It switches between the two looks of the chestplate file (see {@link ArmorSets}): without a helmet the
 * chestplate shows its {@code when_no_helmet} bones, with a helmet of the set its {@code when_set_helmet} ones, and the key swaps those two. It does nothing when the
 * chestplate has no such file or a helmet of another set is worn. Only the local player sees it, as the addon works on the client alone
 */
public final class HoodToggle {
	public static final KeyMapping KEY = new KeyMapping("key.assets_additions.toggle_hood", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.assets_additions");

	private static boolean flipped;
	private static String lastKey = "";

	private HoodToggle() {}

	public static void register(RegisterKeyMappingsEvent event) {
		event.register(KEY);
	}

	/** Whether the two looks are swapped right now (for the local player) */
	public static boolean flipped() {
		return flipped;
	}

	public static void tick(ClientTickEvent.Post event) {
		final LocalPlayer player = Minecraft.getInstance().player;

		if (player == null) {
			flipped = false;
			lastKey = "";

			return;
		}

		// A different chestplate or helmet starts from the normal look
		final String key = BuiltInRegistries.ITEM.getKey(player.getItemBySlot(EquipmentSlot.CHEST).getItem()) + "|" + BuiltInRegistries.ITEM.getKey(player.getItemBySlot(EquipmentSlot.HEAD).getItem());

		if (!key.equals(lastKey)) {
			lastKey = key;
			flipped = false;
		}

		while (KEY.consumeClick()) {
			if (!ArmorSets.canToggle(player)) {
				player.displayClientMessage(Component.translatable("assets_additions.hood.unavailable"), true);

				continue;
			}

			if (!ArmorSets.complete(player)) {
				player.displayClientMessage(Component.translatable("assets_additions.hood.incomplete"), true);

				continue;
			}

			flipped = !flipped;
			// "sound" in the chestplate file, if it names an existing sound; otherwise the leather armor sound
			final net.minecraft.resources.ResourceLocation id = ArmorSets.sound(player);
			final net.minecraft.sounds.SoundEvent sound = id != null && Minecraft.getInstance().getSoundManager().getSoundEvent(id) != null ? net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id) : SoundEvents.ARMOR_EQUIP_LEATHER.value();

			player.level().playLocalSound(player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 1f, 1f, false);
		}
	}
}
