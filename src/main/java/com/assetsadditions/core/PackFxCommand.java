package com.assetsadditions.core;

import com.assetsadditions.AssetsAdditions;
import com.assetsadditions.core.engine.Engines;

import com.assetsadditions.core.cit.CitRules;
import com.assetsadditions.core.compat.FgmCompat;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@code /assetsadditions}, a client command that helps resource pack authors:
 * <ul>
 * <li>{@code info}: what the rename rules do with the mob you look at and the items it wears / the item in your hand, and why a rule does not apply</li>
 * <li>{@code check}: checks all loaded rules (spelling of ids, missing textures, models and animations) and writes the full report to {@code logs/assets_additions_report.txt}</li>
 * </ul>
 */
public final class PackFxCommand {
	private static final String REPORT = "logs/assets_additions_report.txt";

	/** Ids ({@code namespace:path}) and file names, which become clickable to copy them */
	private static final Pattern COPYABLE = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_/.-]+|[A-Za-z0-9_-]+(?:/[A-Za-z0-9_.-]+)*\\.(?:png|json|properties|mcmeta)");

	private PackFxCommand() {}

	public static void register(RegisterClientCommandsEvent event) {
		final CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

		dispatcher.register(Commands.literal("assetsadditions")
				.executes(PackFxCommand::help)
				.then(Commands.literal("help").executes(PackFxCommand::help))
				.then(Commands.literal("info").executes(PackFxCommand::info))
				.then(Commands.literal("check").executes(PackFxCommand::check))
				.then(Commands.literal("textures").executes(context -> {
					say(Component.translatable("assets_additions.cmd.textures", Engines.recreateTextures()).withStyle(ChatFormatting.GREEN));

					return 1;
				})));
	}

	private static void say(Component component) {
		final Minecraft mc = Minecraft.getInstance();

		if (mc.player != null)
			mc.player.sendSystemMessage(component);
	}

	private static void say(String text, ChatFormatting color) {
		say(Component.literal(text).withStyle(color));
	}

	/** A chat line in which every id, texture, model and file name copies itself to the clipboard when clicked */
	private static Component copyable(String line, ChatFormatting color) {
		final net.minecraft.network.chat.MutableComponent result = Component.empty();
		final Matcher matcher = COPYABLE.matcher(line);
		int last = 0;

		while (matcher.find()) {
			final String token = matcher.group();

			if (matcher.start() > last)
				result.append(Component.literal(line.substring(last, matcher.start())).withStyle(color));

			result.append(Component.literal(token).withStyle(style -> style.withColor(color).withUnderlined(true)
					.withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, token))
					.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("assets_additions.cmd.copy.hover")))));

			last = matcher.end();
		}

		if (last < line.length())
			result.append(Component.literal(line.substring(last)).withStyle(color));

		return result;
	}

	/** A chat line that opens the file when clicked */
	private static Component link(String text, Path file) {
		return Component.literal(text).withStyle(style -> style.withColor(ChatFormatting.AQUA).withUnderlined(true)
				.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, file.toAbsolutePath().toString()))
				.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(file.toAbsolutePath().toString()))));
	}

	private static int help(CommandContext<CommandSourceStack> context) {
		say(I18n.get("assets_additions.cmd.help.title"), ChatFormatting.GOLD);
		say(I18n.get("assets_additions.cmd.help.info"), ChatFormatting.GRAY);
		say(I18n.get("assets_additions.cmd.help.check", REPORT), ChatFormatting.GRAY);
		say(I18n.get("assets_additions.cmd.help.textures"), ChatFormatting.GRAY);
		say(I18n.get("assets_additions.cmd.help.copy"), ChatFormatting.GRAY);

		return 1;
	}

	private static int info(CommandContext<CommandSourceStack> context) {
		final Minecraft mc = Minecraft.getInstance();
		final Entity target = mc.crosshairPickEntity;
		final List<String> lines = new ArrayList<>();

		if (CitRules.ruleCount() == 0)
			lines.add(I18n.get("assets_additions.cmd.info.norules"));

		if (target != null) {
			lines.addAll(CitRules.explainEntity(target));

			if (target instanceof LivingEntity living) {
				for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
					final ItemStack stack = living.getItemBySlot(slot);

					if (!stack.isEmpty()) {
						lines.add("-- " + slot.getName() + " --");
						lines.addAll(CitRules.explainItem(stack));
					}
				}
			}
		}
		else if (mc.player != null) {
			final ItemStack held = mc.player.getMainHandItem();

			if (held.isEmpty())
				lines.add(I18n.get("assets_additions.cmd.info.nothing"));
			else
				lines.addAll(CitRules.explainItem(held));
		}

		for (String line : lines) {
			say(copyable(line, line.startsWith("[ok]") ? ChatFormatting.GREEN : line.startsWith("[no]") ? ChatFormatting.RED : line.startsWith("=>") ? ChatFormatting.AQUA : ChatFormatting.GRAY));
		}

		return 1;
	}

	private static int check(CommandContext<CommandSourceStack> context) {
		final List<String> problems = new ArrayList<>(CitRules.problems());

		problems.addAll(CitRules.validate());
		problems.addAll(com.assetsadditions.core.compat.FgmArmorConfigs.problems());
		problems.addAll(BoneAnimations.problems());
		problems.addAll(ArmorSets.problems());
		problems.addAll(TextureCheck.problems());

		// 4h: without an engine every model/animation rule reports a missing file; name the real cause
		if (Engines.all().isEmpty() && CitRules.ruleCount() > 0)
			problems.add("no model engine is installed (GeckoLib or AzureLib), rules that replace models, animations and engine textures cannot apply");

		final StringBuilder report = new StringBuilder();

		report.append("AssetsAdditions report, ").append(LocalDateTime.now()).append('\n');
		report.append("Mod version: ").append(ModList.get().getModContainerById(PackFx.MODID).map(mod -> mod.getModInfo().getVersion().toString()).orElse("?")).append('\n');
		report.append("Model engines: ").append(Engines.summary()).append('\n'); // 4h
		report.append("Rename rules loaded: ").append(CitRules.ruleCount()).append('\n');
		report.append("Female Gender Mod: ").append(FgmCompat.isLoaded() ? (FgmCompat.available() ? "found, supported" : "found, NOT supported") : "not installed").append("\n\n");

		if (problems.isEmpty())
			report.append("No problems found.\n");
		else {
			report.append(problems.size()).append(" problem(s):\n");

			for (String problem : problems)
				report.append(" - ").append(problem).append('\n');
		}

		final Path file = FMLPaths.GAMEDIR.get().resolve(REPORT);

		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, report.toString(), StandardCharsets.UTF_8);
		}
		catch (IOException ex) {
			say(I18n.get("assets_additions.cmd.check.failed", ex.getMessage()), ChatFormatting.RED);
		}

		say(I18n.get("assets_additions.cmd.check.summary", CitRules.ruleCount(), problems.size()), problems.isEmpty() ? ChatFormatting.GREEN : ChatFormatting.YELLOW);

		for (int i = 0; i < Math.min(5, problems.size()); i++)
			say(copyable(" - " + problems.get(i), ChatFormatting.GRAY));

		if (problems.size() > 5)
			say(I18n.get("assets_additions.cmd.check.more", problems.size() - 5), ChatFormatting.GRAY);

		say(link(I18n.get("assets_additions.cmd.check.report", REPORT), file));
		say(link(I18n.get("assets_additions.cmd.check.log"), FMLPaths.GAMEDIR.get().resolve("logs/latest.log")));

		return 1;
	}
}
