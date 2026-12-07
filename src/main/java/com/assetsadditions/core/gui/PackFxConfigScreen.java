package com.assetsadditions.core.gui;

import com.assetsadditions.core.PackFx;
import com.assetsadditions.core.PackFxConfig;
import com.assetsadditions.core.cit.CitRules;
import com.assetsadditions.core.compat.FgmCompat;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The settings screen of the addon: a category list on the left, one scrollable list of all sections on the right. Clicking a category scrolls to its section.
 * <p>
 * Everything is applied the moment it is changed. Only the sections have an icon: the icon of a section is an item of the game (see sectionItem), the logo in the header is textures/gui/config_logo_icon.png
 * (any size, square), so a resource pack can replace the logo by file name
 */
public class PackFxConfigScreen extends Screen {
	private static final int HEADER = 46;
	private static final int FOOTER = 32;
	private static final int SIDE = 132;
	private static final int ROW_HEIGHT = 36;
	private static final int SECTION_HEIGHT = 28;

	private static final int PANEL = 0x84171A20;
	private static final int ROW = 0x7D1E222A;
	private static final int ROW_HOVER = 0x86262B35;
	private static final int ACCENT = 0xFFE5484D;
	private static final int TEXT = 0xFFFFFFFF;
	private static final int MUTED = 0xFF9AA0AA;
	private static final int LOCKED = 0xFF5D626C;

	private static final ResourceLocation LOGO = ResourceLocation.fromNamespaceAndPath(PackFx.MODID, "textures/gui/config_logo_icon.png");
	private static final String[] SECTIONS = {"main", "armor", "cape", "cit", "fgm", "authors"};

	private final Screen parent;
	private final List<Row> rows = new ArrayList<>();
	private final Map<String, Integer> sectionTop = new HashMap<>();
	private int contentHeight;
	private double scroll;
	private Row activeSlider;
	private Row hovered;
	private Button resetButton;
	private Button doneButton;

	public PackFxConfigScreen(Screen parent) {
		super(Component.translatable(PackFx.MODID + ".gui.title"));

		this.parent = parent;

		buildRows();
	}

	private static String lang(String suffix) {
		return PackFx.MODID + ".gui." + suffix;
	}

	// ----------------------------------------------------------------------------------------------------------------------------------------------------------- rows

	private void buildRows() {
		final Supplier<String> needCape = () -> PackFxConfig.cape() ? null : "needCape";
		final Supplier<String> needElytra = () -> !ModList.get().isLoaded("elytraslot") ? "needElytra" : needCape.get();
		final Supplier<String> needCit = () -> PackFxConfig.cit() ? null : "";
		final Supplier<String> needFgm = () -> FgmCompat.isLoaded() ? null : "needFgm";

		section("main");
		toggle("main", "translucency", PackFxConfig.TRANSLUCENCY, null);
		toggle("main", "translucentCompanion", PackFxConfig.TRANSLUCENT_T, null);
		toggle("main", "emissive", PackFxConfig.EMISSIVE, null);
		toggle("main", "rulesOnArmorStands", PackFxConfig.RULES_ON_STANDS, null);
		slider("main", "emissiveStrength", PackFxConfig.EMISSIVE_STRENGTH, 0, 200, 5, null);
		toggle("main", "limitDistance", PackFxConfig.LIMIT_DISTANCE, null);
		slider("main", "effectDistance", PackFxConfig.EFFECT_DISTANCE, 8, 256, 4, () -> PackFxConfig.on(PackFxConfig.LIMIT_DISTANCE) ? null : "");

		toggle("main", "boneAnimations", PackFxConfig.BONE_ANIM, null);
		slider("main", "boneAnimationSpeed", PackFxConfig.BONE_ANIM_SPEED, 10, 300, 10, () -> PackFxConfig.boneAnimations() ? null : "");

		section("armor");
		toggle("armor", "animatedFix", PackFxConfig.ANIMATED_FIX, null);
		toggle("armor", "belt", PackFxConfig.BELT, null);
		toggle("armor", "hood", PackFxConfig.HOOD, null);
		toggle("armor", "pants", PackFxConfig.PANTS, null);
		toggle("armor", "cape", PackFxConfig.CAPE, null);

		section("cape");
		slider("cape", "capePriority", PackFxConfig.CAPE_PRIORITY, 1, 4, 1, needCape);
		slider("cape", "capeStrength", PackFxConfig.CAPE_STRENGTH, 1, 10, 1, needCape);
		slider("cape", "capeStrengthForward", PackFxConfig.CAPE_STRENGTH_FORWARD, 1, 10, 1, needCape);
		slider("cape", "capeStrengthSide", PackFxConfig.CAPE_STRENGTH_SIDE, 1, 10, 1, needCape);
		slider("cape", "elytraPriority", PackFxConfig.ELYTRA_PRIORITY, 1, 3, 1, needElytra);
		toggle("cape", "elytraCustom", PackFxConfig.ELYTRA_CUSTOM, needElytra);
		toggle("cape", "elytraTranslucent", PackFxConfig.ELYTRA_T, needElytra);
		toggle("cape", "elytraEmissive", PackFxConfig.ELYTRA_E, needElytra);
		toggle("cape", "elytraPhysics", PackFxConfig.ELYTRA_PHYSICS, needCape);

		section("cit");
		toggle("cit", "cit", PackFxConfig.CIT, null);
		toggle("cit", "citNames", PackFxConfig.CIT_NAMES, needCit);
		toggle("cit", "citDamage", PackFxConfig.CIT_DAMAGE, needCit);
		toggle("cit", "citHealth", PackFxConfig.CIT_HEALTH, needCit);
		toggle("cit", "citBiomes", PackFxConfig.CIT_BIOMES, needCit);
		toggle("cit", "citRandom", PackFxConfig.CIT_RANDOM, needCit);
		toggle("cit", "citIcons", PackFxConfig.CIT_ICONS, needCit);
		toggle("cit", "citElytra", PackFxConfig.CIT_ELYTRA, needCit);
		toggle("cit", "citFolders", PackFxConfig.CIT_FOLDERS, needCit);
		toggle("cit", "citEntities", PackFxConfig.CIT_ENTITIES, needCit);
		toggle("cit", "citBlocks", PackFxConfig.CIT_BLOCKS, needCit);
		toggle("cit", "citItems", PackFxConfig.CIT_ITEMS, needCit);
		slider("cit", "biomeLimit", PackFxConfig.BIOME_LIMIT, 256, 16384, 256, needCit);

		final Row clearBiomes = new Row("cit", "clearBiomes");

		clearBiomes.button = true;
		clearBiomes.lock = needCit;
		rows.add(clearBiomes);

		section("fgm");
		toggle("fgm", "fgmBreasts", PackFxConfig.FGM_BREASTS, needFgm);
		toggle("fgm", "fgmSkinBreasts", PackFxConfig.FGM_SKIN, needFgm);
		toggle("fgm", "fgmSwapSides", PackFxConfig.FGM_SWAP, needFgm);

		section("authors");
		toggle("authors", "verboseLog", PackFxConfig.VERBOSE_LOG, null);
		toggle("authors", "debugBones", PackFxConfig.DEBUG_BONES, null);

		final Row report = new Row("authors", "openReport");

		report.button = true;
		rows.add(report);

		int y = 0;

		for (Row row : rows) {
			row.top = y;

			if (row.header)
				sectionTop.put(row.section, y);

			y += row.height();
		}

		contentHeight = y;
	}

	private void section(String id) {
		final Row row = new Row(id, null);

		row.header = true;
		rows.add(row);
	}

	private void toggle(String section, String key, ModConfigSpec.BooleanValue value, Supplier<String> lock) {
		final Row row = new Row(section, key);

		row.bool = value;
		row.lock = lock;
		rows.add(row);
	}

	private void slider(String section, String key, ModConfigSpec.IntValue value, int min, int max, int step, Supplier<String> lock) {
		final Row row = new Row(section, key);

		row.num = value;
		row.min = min;
		row.max = max;
		row.step = step;
		row.lock = lock;
		rows.add(row);
	}

	private final class Row {
		final String section;
		final String key;
		boolean header;
		boolean button;
		ModConfigSpec.BooleanValue bool;
		ModConfigSpec.IntValue num;
		int min, max, step;
		Supplier<String> lock;
		int top;
		int sx, sy, sw;

		Row(String section, String key) {
			this.section = section;
			this.key = key;
		}

		int height() {
			return header ? SECTION_HEIGHT : ROW_HEIGHT;
		}

		/** Null when available, otherwise the lang suffix of the reason ("" for none) */
		String lockReason() {
			return lock == null ? null : lock.get();
		}

		int sliderLeft() {
			return sx + sw - 150;
		}

		int sliderRight() {
			return sx + sw - 14;
		}

		void setFromMouse(double mouseX) {
			final double t = Mth.clamp((mouseX - sliderLeft()) / (sliderRight() - sliderLeft()), 0d, 1d);
			final int value = Mth.clamp(Math.round((float)(min + t * (max - min)) / step) * step, min, max);

			if (value != PackFxConfig.num(num)) {
				num.set(value);
				changed(this);
			}
		}
	}

	private void changed(Row row) {
		if (row.section.equals("cit"))
			CitRules.clear();
	}

	// ------------------------------------------------------------------------------------------------------------------------------------------------------- layout

	private int listLeft() {
		return SIDE + 12;
	}

	private int listRight() {
		return this.width - 12;
	}

	private int listTop() {
		return HEADER + 8;
	}

	private int listBottom() {
		return this.height - FOOTER - 6;
	}

	private double maxScroll() {
		return Math.max(0, contentHeight - (listBottom() - listTop()));
	}

	private String pinned;
	private double pinnedScroll;

	private String currentSection() {
		// A section that is too short to scroll to the top (the last ones) stays selected after it was clicked, until the list is scrolled away from there
		if (pinned != null && Math.abs(scroll - pinnedScroll) < 1d)
			return pinned;

		pinned = null;

		String current = SECTIONS[0];

		for (String id : SECTIONS) {
			final Integer top = sectionTop.get(id);

			if (top != null && top <= scroll + 8)
				current = id;
		}

		if (scroll >= maxScroll() - 1)
			current = SECTIONS[SECTIONS.length - 1];

		return current;
	}

	@Override
	protected void init() {
		final int buttonY = this.height - FOOTER + 5;

		resetButton = addRenderableWidget(Button.builder(Component.translatable(lang("reset")), button -> {
			PackFxConfig.resetAll();
			CitRules.clear();
		}).bounds(12, buttonY, 120, 20).build());
		doneButton = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).bounds(this.width - 112, buttonY, 100, 20).build());

		scroll = Mth.clamp(scroll, 0, maxScroll());
	}

	@Override
	public void onClose() {
		PackFxConfig.save();
		this.minecraft.setScreen(parent);
	}

	// ----------------------------------------------------------------------------------------------------------------------------------------------------- rendering

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		// In a world the game stays visible behind the screen (no picture, no blur, no darkening); on the title screen the normal background is kept
		if (this.minecraft.level == null)
			super.renderBackground(graphics, mouseX, mouseY, partialTick);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		hovered = null;

		// The background goes first and only once: the buttons are drawn here, not by Screen.render, which would draw the (blurred) background again over everything
		renderBackground(graphics, mouseX, mouseY, partialTick);
		renderHeader(graphics);
		renderSide(graphics, mouseX, mouseY);
		renderList(graphics, mouseX, mouseY);

		graphics.fill(0, this.height - FOOTER, this.width, this.height, PANEL);
		graphics.drawCenteredString(this.font, Component.translatable(lang("applied")), this.width / 2, this.height - FOOTER + 11, MUTED);

		resetButton.render(graphics, mouseX, mouseY, partialTick);
		doneButton.render(graphics, mouseX, mouseY, partialTick);

		if (hovered != null) {
			final List<net.minecraft.util.FormattedCharSequence> lines = new ArrayList<>();

			lines.addAll(this.font.split(Component.translatable(lang("row." + hovered.key)).withStyle(net.minecraft.ChatFormatting.WHITE), 220));
			lines.addAll(this.font.split(Component.translatable(lang("row." + hovered.key + ".desc")).withStyle(net.minecraft.ChatFormatting.GRAY), 220));
			graphics.renderTooltip(this.font, lines, mouseX, mouseY);
		}
	}

	private void renderHeader(GuiGraphics graphics) {
		graphics.fill(0, 0, this.width, HEADER, PANEL);
		graphics.fill(0, HEADER - 1, this.width, HEADER, ACCENT);
		graphics.blit(LOGO, 12, 7, 32, 32, 0f, 0f, 64, 64, 64, 64);

		final String version = ModList.get().getModContainerById(PackFx.MODID).map(mod -> mod.getModInfo().getVersion().toString()).orElse("?");

		graphics.drawString(this.font, this.title, 52, 10, TEXT, false);
		graphics.drawString(this.font, Component.translatable(lang("version")).getString() + " " + version, 52, 24, MUTED, false);
	}

	private void renderSide(GuiGraphics graphics, int mouseX, int mouseY) {
		graphics.fill(0, HEADER, SIDE, this.height - FOOTER, PANEL);

		final String current = currentSection();
		int y = HEADER + 10;

		for (String id : SECTIONS) {
			final boolean hover = mouseX >= 6 && mouseX < SIDE - 6 && mouseY >= y && mouseY < y + 26;

			if (id.equals(current))
				graphics.fill(6, y, SIDE - 6, y + 26, ROW_HOVER);
			else if (hover)
				graphics.fill(6, y, SIDE - 6, y + 26, ROW);

			if (id.equals(current))
				graphics.fill(6, y, 8, y + 26, ACCENT);

			drawSectionIcon(graphics, id, 12, y + 5);
			graphics.drawString(this.font, this.font.plainSubstrByWidth(Component.translatable(lang("section." + id)).getString(), SIDE - 48), 34, y + 9, id.equals(current) ? TEXT : MUTED, false);

			y += 30;
		}
	}

	private void renderList(GuiGraphics graphics, int mouseX, int mouseY) {
		final int left = listLeft();
		final int right = listRight();
		final int top = listTop();
		final int bottom = listBottom();

		graphics.enableScissor(left, top, right, bottom);

		for (Row row : rows) {
			final int y = top + row.top - (int)scroll;

			row.sx = left;
			row.sy = y;
			row.sw = right - left - 8;

			if (y + row.height() < top || y > bottom)
				continue;

			if (row.header)
				renderHeaderRow(graphics, row, y, mouseX, mouseY);
			else
				renderRow(graphics, row, y, mouseX, mouseY);
		}

		graphics.disableScissor();

		// scroll bar
		final double max = maxScroll();

		if (max > 0) {
			final int barHeight = Math.max(20, (int)((bottom - top) * (bottom - top) / (double)contentHeight));
			final int barY = top + (int)((bottom - top - barHeight) * (scroll / max));

			graphics.fill(right - 4, top, right, bottom, ROW);
			graphics.fill(right - 4, barY, right, barY + barHeight, ACCENT);
		}
	}

	/** The clickable area of "reset section" in a section header: {left, top, right, bottom} */
	private int[] resetBounds(Row row, int y) {
		final int width = this.font.width(Component.translatable(lang("resetSection")));

		return new int[] {row.sx + row.sw - 12 - width, y + 4, row.sx + row.sw - 2, y + SECTION_HEIGHT - 5};
	}

	private void renderHeaderRow(GuiGraphics graphics, Row row, int y, int mouseX, int mouseY) {
		drawSectionIcon(graphics, row.section, row.sx, y + 6);
		graphics.drawString(this.font, Component.translatable(lang("section." + row.section)), row.sx + 22, y + 10, TEXT, false);
		graphics.fill(row.sx, y + SECTION_HEIGHT - 3, row.sx + row.sw, y + SECTION_HEIGHT - 2, ACCENT);

		final Component reset = Component.translatable(lang("resetSection"));

		final int[] bounds = resetBounds(row, y);
		final boolean hover = mouseY >= listTop() && mouseY < listBottom() && mouseX >= bounds[0] && mouseX < bounds[2] && mouseY >= bounds[1] && mouseY < bounds[3];

		if (hover)
			graphics.fill(bounds[0], bounds[1], bounds[2], bounds[3], ROW_HOVER);

		graphics.drawString(this.font, reset, row.sx + row.sw - 7 - this.font.width(reset), y + 10, hover ? TEXT : MUTED, false);
	}

	private void renderRow(GuiGraphics graphics, Row row, int y, int mouseX, int mouseY) {
		final String reason = row.lockReason();
		final boolean locked = reason != null;
		final boolean inList = mouseY >= listTop() && mouseY < listBottom();
		final boolean hover = !locked && inList && mouseX >= row.sx && mouseX < row.sx + row.sw && mouseY >= y && mouseY < y + ROW_HEIGHT - 2;

		if (hover)
			hovered = row;

		graphics.fill(row.sx, y, row.sx + row.sw, y + ROW_HEIGHT - 2, hover ? ROW_HOVER : ROW);

		final int controlWidth = row.num != null ? 150 : row.button ? 80 : 44;
		final int textWidth = row.sw - 16 - controlWidth;

		graphics.drawString(this.font, this.font.plainSubstrByWidth(Component.translatable(lang("row." + row.key)).getString(), textWidth), row.sx + 10, y + 7, locked ? LOCKED : TEXT, false);
		graphics.drawString(this.font, this.font.plainSubstrByWidth(Component.translatable(lang("row." + row.key + ".desc")).getString(), textWidth), row.sx + 10, y + 19, locked ? LOCKED : MUTED, false);

		final int midY = y + (ROW_HEIGHT - 2) / 2;

		if (row.bool != null) {
			final boolean on = PackFxConfig.on(row.bool);
			final int x = row.sx + row.sw - 36;

			graphics.fill(x, midY - 7, x + 28, midY + 7, locked ? 0xFF2A2E36 : on ? ACCENT : 0xFF3A3F4A);
			graphics.fill(on ? x + 15 : x + 2, midY - 5, on ? x + 26 : x + 13, midY + 5, locked ? LOCKED : 0xFFFFFFFF);
		}
		else if (row.num != null) {
			final int value = PackFxConfig.num(row.num);
			final int l = row.sliderLeft();
			final int r = row.sliderRight();
			final double t = (value - row.min) / (double)(row.max - row.min);

			graphics.fill(l, midY - 2, r, midY + 2, 0xFF3A3F4A);
			graphics.fill(l, midY - 2, l + (int)((r - l) * t), midY + 2, locked ? LOCKED : ACCENT);

			final int knob = l + (int)((r - l) * t);

			graphics.fill(knob - 3, midY - 6, knob + 3, midY + 6, locked ? LOCKED : 0xFFFFFFFF);

			final Component text = valueText(row, value);
			int color = locked ? LOCKED : TEXT;

			if (row.key.equals("elytraPriority") && !locked)
				color = value == 3 ? 0xFFFF5555 : TEXT;

			if (row.key.equals("capePriority") && !locked)
				color = value == 3 ? 0xFFFFFF55 : value == 4 ? 0xFFFF5555 : TEXT;

			graphics.drawString(this.font, text, r - this.font.width(text), y + 3, color, false);
		}
		else if (row.button) {
			final int x = row.sx + row.sw - 76;

			graphics.fill(x, midY - 9, x + 68, midY + 9, hover ? ACCENT : 0xFF3A3F4A);
			graphics.drawCenteredString(this.font, Component.translatable(lang("button." + row.key)), x + 34, midY - 4, TEXT);
		}

		if (locked && !reason.isEmpty())
			graphics.drawString(this.font, Component.translatable(lang(reason)), row.sx + row.sw - 14 - this.font.width(Component.translatable(lang(reason))), y + ROW_HEIGHT - 12, 0xFFC9A227, false);
	}

	private Component valueText(Row row, int value) {
		return switch (row.key) {
			case "capePriority" -> Component.translatable(lang("cp" + value));
			case "elytraPriority" -> Component.translatable(lang("ep" + value));
			case "emissiveStrength" -> Component.literal(value + "%");
			case "biomeLimit" -> Component.literal(Integer.toString(value));
			case "effectDistance" -> Component.literal(value + " " + Component.translatable(lang("blocks")).getString());
			default -> Component.literal(Integer.toString(value));
		};
	}

	/** The items of the game that stand for the sections: nothing of them is in the addon's own assets */
	private static net.minecraft.world.item.ItemStack sectionItem(String id) {
		return switch (id) {
			case "main" -> new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GRASS_BLOCK);
			case "armor" -> new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE);
			case "cape" -> new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ELYTRA);
			case "cit" -> new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE);
			case "fgm" -> new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.POPPY);
			case "authors" -> new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WRITABLE_BOOK);
			default -> net.minecraft.world.item.ItemStack.EMPTY;
		};
	}

	private void drawSectionIcon(GuiGraphics graphics, String id, int x, int y) {
		final net.minecraft.world.item.ItemStack stack = sectionItem(id);

		if (stack.isEmpty())
			graphics.blit(LOGO, x, y, 16, 16, 0f, 0f, 64, 64, 64, 64);
		else
			graphics.renderItem(stack, x, y);
	}

	// ------------------------------------------------------------------------------------------------------------------------------------------------------- input

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (super.mouseClicked(mouseX, mouseY, button))
			return true;

		if (button != 0)
			return false;

		// categories
		if (mouseX >= 6 && mouseX < SIDE - 6) {
			int y = HEADER + 10;

			for (String id : SECTIONS) {
				if (mouseY >= y && mouseY < y + 26) {
					click();
					scroll = Mth.clamp(sectionTop.getOrDefault(id, 0), 0, maxScroll());
					pinned = id;
					pinnedScroll = scroll;

					return true;
				}

				y += 30;
			}
		}

		if (mouseY < listTop() || mouseY >= listBottom() || mouseX < listLeft() || mouseX >= listRight())
			return false;

		for (Row row : rows) {
			if (row.header) {
				final int[] bounds = resetBounds(row, row.sy);

				if (mouseX >= bounds[0] && mouseX < bounds[2] && mouseY >= bounds[1] && mouseY < bounds[3]) {
					click();
					resetSection(row.section);

					return true;
				}

				continue;
			}

			if (mouseY < row.sy || mouseY >= row.sy + ROW_HEIGHT - 2 || mouseX < row.sx || mouseX >= row.sx + row.sw)
				continue;

			if (row.lockReason() != null)
				return true;

			click();

			if (row.bool != null) {
				PackFxConfig.set(row.bool, !PackFxConfig.on(row.bool));
				changed(row);
			}
			else if (row.num != null) {
				activeSlider = row;
				row.setFromMouse(mouseX);
			}
			else if (row.button) {
				if (row.key.equals("clearBiomes"))
					CitRules.clearBiomeMemory();
				else
					openReport();
			}

			return true;
		}

		return false;
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
		if (activeSlider != null) {
			activeSlider.setFromMouse(mouseX);

			return true;
		}

		return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		if (activeSlider != null) {
			activeSlider = null;
			PackFxConfig.save();
		}

		return super.mouseReleased(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		scroll = Mth.clamp(scroll - scrollY * 24, 0, maxScroll());

		return true;
	}

	private void click() {
		this.minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
	}

	private void resetSection(String section) {
		for (Row row : rows) {
			if (!row.section.equals(section))
				continue;

			if (row.bool != null)
				row.bool.set(row.bool.getDefault());
			else if (row.num != null)
				row.num.set(row.num.getDefault());
		}

		PackFxConfig.save();

		if (section.equals("cit"))
			CitRules.clear();
	}

	private void openReport() {
		final File report = FMLPaths.GAMEDIR.get().resolve("logs/assets_additions_report.txt").toFile();

		Util.getPlatform().openFile(report.exists() ? report : report.getParentFile());
	}
}
