package com.ookasamoti.iroha.blockpainter.client;

import java.util.function.Consumer;
import com.ookasamoti.iroha.menu.GhostEntryMenu;
import com.ookasamoti.iroha.menu.GhostEntryScreens;
import com.ookasamoti.iroha.blockpainter.item.PainterPattern;
import com.ookasamoti.iroha.blockpainter.item.PainterSettings;
import com.ookasamoti.iroha.blockpainter.menu.BlockPainterMenu;
import com.ookasamoti.iroha.blockpainter.network.PainterPayloads;
import com.ookasamoti.iroha.network.IrohaPayloads;
import com.ookasamoti.iroha.registry.IrohaDataComponents;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The Block Painter's menu, laid out like the structure block's screen: widgets with gray labels on the darkened
 * game, no container background. On the left radius, pattern, the target list and the inventory; on the right the
 * rows, which every pattern shares, each with what the current pattern keeps for it (a weight in percent, empty for
 * automatic, or whether it is a base or a cluster block), and below them the pattern's own settings.
 *
 * <p>Widget changes go to the painter in hand at once, on the client too, and the whole set of them is sent to the
 * server (see {@link PainterPayloads.Options}); the blocks are slots, which the menu syncs.
 */
public class BlockPainterScreen extends AbstractContainerScreen<BlockPainterMenu> {
	/**
	 * A slot's frame, taken from the chest screen: there are no GUI sprites before Minecraft 1.20.2.
	 */
	private static final ResourceLocation SLOT_TEXTURE = new ResourceLocation("textures/gui/container/generic_54.png");
	private static final Component RADIUS_LABEL = Component.translatable("iroha.block_painter.radius");
	private static final Component PATTERN_LABEL = Component.translatable("iroha.block_painter.pattern");
	private static final Component BLOCK_LABEL = Component.translatable("iroha.block_painter.block");
	private static final Component WEIGHT_LABEL = Component.translatable("iroha.block_painter.weight");
	private static final Component WEIGHT_TOOLTIP = Component.translatable("iroha.block_painter.weight.tooltip");
	private static final Component AUTO_HINT = Component.translatable("iroha.block_painter.weight.auto");
	private static final Component PERCENT = Component.literal("%");
	private static final Component BAND_WIDTH_LABEL = Component.translatable("iroha.block_painter.band_width");
	private static final Component BAND_WIDTH_TOOLTIP = Component.translatable("iroha.block_painter.band_width.tooltip");
	private static final Component DISTORTION_LABEL = Component.translatable("iroha.block_painter.distortion");
	private static final Component DISTORTION_TOOLTIP = Component.translatable("iroha.block_painter.distortion.tooltip");
	private static final Component BLEND_LABEL = Component.translatable("iroha.block_painter.blend");
	private static final Component BLEND_TOOLTIP = Component.translatable("iroha.block_painter.blend.tooltip");
	private static final Component BASE_LABEL = Component.translatable("iroha.block_painter.base");
	private static final Component CLUSTER_LABEL = Component.translatable("iroha.block_painter.cluster");
	private static final Component CLUSTER_PERCENT_LABEL = Component.translatable("iroha.block_painter.cluster_percent");
	private static final Component CLUSTER_SIZE_LABEL = Component.translatable("iroha.block_painter.cluster_size");
	private static final Component MIN_LABEL = Component.translatable("iroha.block_painter.min");
	private static final Component MAX_LABEL = Component.translatable("iroha.block_painter.max");
	private static final Component TARGET_LIST_LABEL = Component.translatable("iroha.block_painter.target_list");
	private static final Component WHITE_LIST = Component.translatable("iroha.block_painter.white_list");
	private static final Component BLACK_LIST = Component.translatable("iroha.block_painter.black_list");
	private static final int LABEL_COLOR = 0xFFA0A0A0;
	private static final int SELECTION_COLOR = 0xFFFFD84A;
	private static final int WIDTH = 300;
	private static final int HEIGHT = 256;
	private static final int LEFT_WIDTH = 162;
	private static final int RIGHT_X = BlockPainterMenu.ROW_X - 1;
	private static final int RIGHT_WIDTH = WIDTH - RIGHT_X;
	/**
	 * How far apart the column headers keep at least, from the end of one to the start of the next.
	 */
	private static final int HEADER_GAP = 10;
	/**
	 * Where the weight (or base) column and the cluster column start: past the header before them, which is as long
	 * as the language makes it, and at least as far as the widgets in the column before them need.
	 */
	private int weightX = RIGHT_X + 22;
	private int clusterX = RIGHT_X + 56;
	private static final int HEADER_Y = 12;
	private static final int TARGET_LIST_Y = 62;
	/**
	 * Where the current pattern's own settings start, below the rows.
	 */
	private static final int SETTINGS_Y = BlockPainterMenu.ROW_Y - 1 + PainterSettings.ROWS * BlockPainterMenu.ROW_HEIGHT + 3;

	private PainterSettings.Options options;

	/**
	 * A widget shown only with some patterns.
	 */
	private record PatternWidget(AbstractWidget widget, Set<PainterPattern> patterns) {
	}

	private final List<PatternWidget> patternWidgets = new ArrayList<>();

	public BlockPainterScreen(final BlockPainterMenu menu, final Inventory inventory, final Component title) {
		super(menu, inventory, title);
		this.imageWidth = WIDTH;
		this.imageHeight = HEIGHT;
		this.options = menu.settings().options();
		this.inventoryLabelX = 0;
		this.inventoryLabelY = BlockPainterMenu.INVENTORY_Y - 11;
	}

	@Override
	protected void init() {
		super.init();
		this.patternWidgets.clear();
		this.weightX = RIGHT_X + Math.max(22, this.font.width(BLOCK_LABEL) + HEADER_GAP);
		this.clusterX = this.weightX + Math.max(34, this.font.width(BASE_LABEL) + HEADER_GAP);
		int left = this.leftPos;
		int top = this.topPos;

		this.addRenderableWidget(new IntSlider(
			left, top + 12, LEFT_WIDTH, RADIUS_LABEL, PainterSettings.Options.MIN_RADIUS, PainterSettings.Options.MAX_RADIUS,
			this.options.radius(), value -> this.apply(this.options.withRadius(value))
		));
		this.addRenderableWidget(
			CycleButton.<PainterPattern>builder(pattern -> Component.translatable(pattern.translationKey()))
				.withInitialValue(this.options.pattern())
				.withValues(PainterPattern.values())
				.create(left, top + 36, LEFT_WIDTH, 20, PATTERN_LABEL, (button, pattern) -> {
					this.apply(this.options.withPattern(pattern));
					this.showPatternWidgets();
				})
		);
		this.addRenderableWidget(
			CycleButton.booleanBuilder(WHITE_LIST, BLACK_LIST)
				.withInitialValue(this.options.whitelist())
				.displayOnlyValue()
				.create(left, top + TARGET_LIST_Y + 10, LEFT_WIDTH, 20, TARGET_LIST_LABEL, (button, whitelist) ->
					this.apply(this.options.withWhitelist(whitelist)))
		);

		for (int row = 0; row < PainterSettings.ROWS; row++) {
			int slot = row;
			int y = top + BlockPainterMenu.ROW_Y - 1 + row * BlockPainterMenu.ROW_HEIGHT;
			for (PainterPattern pattern : PainterPattern.values()) {
				if (pattern.weighted()) {
					// Empty for automatic (0), which the hint says
					int percent = this.options.weight(pattern, slot);
					EditBox weight = this.numberBox(
						left + this.weightX, y, 30, PainterSettings.Options.maxWeight(pattern),
						percent == PainterSettings.Options.AUTO_WEIGHT ? "" : Integer.toString(percent), WEIGHT_LABEL,
						value -> this.apply(this.options.withWeight(pattern, slot, value))
					);

					weight.setHint(AUTO_HINT);
					weight.setTooltip(Tooltip.create(WEIGHT_TOOLTIP));
					this.show(weight, pattern);
				}
			}

			this.show(this.addRenderableWidget(checkbox(
				left + this.weightX, y, this.options.isBase(slot), BASE_LABEL, base -> this.apply(this.options.withBase(slot, base))
			)), PainterPattern.CLUSTERED);
			this.show(this.addRenderableWidget(checkbox(
				left + this.clusterX, y, this.options.isCluster(slot), CLUSTER_LABEL, cluster -> this.apply(this.options.withCluster(slot, cluster))
			)), PainterPattern.CLUSTERED);
		}

		EditBox bandWidth = this.tenthsBox(
			left + WIDTH - 30, top + SETTINGS_Y, 30, PainterSettings.Options.MAX_BAND_TENTHS, this.options.bandTenths(), BAND_WIDTH_LABEL,
			value -> this.apply(this.options.withBandTenths(Math.max(PainterSettings.Options.MIN_BAND_TENTHS, value)))
		);
		bandWidth.setTooltip(Tooltip.create(BAND_WIDTH_TOOLTIP));
		this.show(bandWidth, PainterPattern.GRADIENT, PainterPattern.GROW);
		EditBox distortion = this.numberBox(
			left + WIDTH - 30, top + SETTINGS_Y + 20, 30, PainterSettings.Options.MAX_DISTORTION, this.options.distortion(), DISTORTION_LABEL,
			value -> this.apply(this.options.withDistortion(value))
		);
		distortion.setTooltip(Tooltip.create(DISTORTION_TOOLTIP));
		this.show(distortion, PainterPattern.GRADIENT);
		this.show(this.addRenderableWidget(
			CycleButton.onOffBuilder(this.options.blend())
				.withTooltip(value -> Tooltip.create(BLEND_TOOLTIP))
				.create(left + RIGHT_X, top + SETTINGS_Y + 40, RIGHT_WIDTH, 20, BLEND_LABEL, (button, blend) -> this.apply(this.options.withBlend(blend)))
		), PainterPattern.GRADIENT);

		this.show(this.numberBox(
			left + WIDTH - 30, top + SETTINGS_Y, 30, 100, this.options.clusterPercent(), CLUSTER_PERCENT_LABEL,
			value -> this.apply(this.options.withClusterPercent(value))
		), PainterPattern.CLUSTERED);
		int clusterSizeY = top + SETTINGS_Y + 30;
		this.show(this.numberBox(
			left + RIGHT_X + 24, clusterSizeY, 26, PainterSettings.Options.MAX_CLUSTER_SIZE, this.options.clusterMin(), MIN_LABEL,
			value -> this.apply(this.options.withClusterSize(Math.max(1, value), this.options.clusterMax()))
		), PainterPattern.CLUSTERED);
		this.show(this.numberBox(
			left + WIDTH - 26, clusterSizeY, 26, PainterSettings.Options.MAX_CLUSTER_SIZE, this.options.clusterMax(), MAX_LABEL,
			value -> this.apply(this.options.withClusterSize(this.options.clusterMin(), Math.max(1, value)))
		), PainterPattern.CLUSTERED);

		this.showPatternWidgets();
	}

	/**
	 * A checkbox without a label, as Checkbox.builder makes from Minecraft 1.20.3 on.
	 */
	private static Checkbox checkbox(final int x, final int y, final boolean selected, final Component tooltip, final Consumer<Boolean> onChange) {
		Checkbox checkbox = new Checkbox(x, y, 17, 17, Component.empty(), selected, false) {
			@Override
			public void onPress() {
				super.onPress();
				onChange.accept(this.selected());
			}
		};
		checkbox.setTooltip(Tooltip.create(tooltip));
		return checkbox;
	}

	private void show(final AbstractWidget widget, final PainterPattern... patterns) {
		this.patternWidgets.add(new PatternWidget(widget, EnumSet.of(patterns[0], patterns)));
	}

	/**
	 * A box for a whole number from 0 to {@code max}: anything else typed is dropped or capped.
	 */
	private EditBox numberBox(final int x, final int y, final int width, final int max, final int initial, final Component name, final IntConsumer onChange) {
		return this.numberBox(x, y, width, max, Integer.toString(initial), name, onChange);
	}

	/**
	 * A box for a whole number from 0 to {@code max} showing {@code initial} (empty counts as 0).
	 */
	private EditBox numberBox(final int x, final int y, final int width, final int max, final String initial, final Component name, final IntConsumer onChange) {
		EditBox box = new EditBox(this.font, x, y, width, 18, name);
		box.setMaxLength(Integer.toString(max).length());
		box.setValue(initial);
		box.setResponder(text -> {
			String digits = text.replaceAll("[^0-9]", "");
			if (!digits.equals(text)) {
				box.setValue(digits);
				return;
			}

			int value = digits.isEmpty() ? 0 : Integer.parseInt(digits);
			if (value > max) {
				box.setValue(Integer.toString(max));
				return;
			}

			onChange.accept(value);
		});
		return this.addRenderableWidget(box);
	}

	/**
	 * A box for a number from 0 to {@code max} tenths with at most one digit after the point, showing
	 * {@code initial} tenths (empty counts as 0); {@code onChange} gets the tenths.
	 */
	private EditBox tenthsBox(final int x, final int y, final int width, final int max, final int initial, final Component name, final IntConsumer onChange) {
		EditBox box = new EditBox(this.font, x, y, width, 18, name);
		String largest = tenthsText(max);
		box.setMaxLength(largest.length() + (largest.contains(".") ? 0 : 2));
		box.setValue(tenthsText(initial));
		box.setResponder(text -> {
			if (!text.matches("[0-9]*(\\.[0-9]?)?")) {
				box.setValue(text.replaceAll("[^0-9.]", "").replaceFirst("^([0-9]*\\.?[0-9]?).*$", "$1"));
				return;
			}

			int point = text.indexOf('.');
			String whole = point < 0 ? text : text.substring(0, point);
			String tenth = point < 0 ? "" : text.substring(point + 1);
			long value = (whole.isEmpty() ? 0L : Long.parseLong(whole)) * 10L + (tenth.isEmpty() ? 0 : tenth.charAt(0) - '0');
			if (value > max) {
				box.setValue(largest);
				return;
			}

			onChange.accept((int) value);
		});
		return this.addRenderableWidget(box);
	}

	/**
	 * {@code tenths} as a number of blocks: 2 for 20, 0.5 for 5.
	 */
	private static String tenthsText(final int tenths) {
		return tenths % 10 == 0 ? Integer.toString(tenths / 10) : tenths / 10 + "." + tenths % 10;
	}

	private void showPatternWidgets() {
		this.patternWidgets.forEach(shown -> shown.widget().visible = shown.patterns().contains(this.options.pattern()));
	}

	/**
	 * Stores {@code options} on the painter in hand and sends them to the server.
	 */
	private void apply(final PainterSettings.Options options) {
		this.options = options;
		ItemStack painter = this.minecraft.player.getMainHandItem();
		IrohaDataComponents.PAINTER_SETTINGS.set(painter, PainterSettings.of(painter).withOptions(options));
		IrohaPayloads.sendToServer(new PainterPayloads.Options(options));
	}

	@Override
	public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers) {
		// Typing in a box must not reach the inventory key or the number keys of the slots
		if (keyCode != InputConstants.KEY_ESCAPE && this.getFocused() instanceof EditBox box && box.isVisible()) {
			if (box.keyPressed(keyCode, scanCode, modifiers) || box.canConsumeInput()) {
				return true;
			}
		}

		return GhostEntryScreens.selectWithPickKey(this.minecraft, this.menu, this.hoveredSlot, keyCode, scanCode)
			|| super.keyPressed(keyCode, scanCode, modifiers);
	}

	/**
	 * Before Minecraft 1.20.2 a screen darkens the world behind it and shows the hovered slot's tooltip itself.
	 */
	@Override
	public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float a) {
		this.renderBackground(graphics);
		super.render(graphics, mouseX, mouseY, a);
		this.renderTooltip(graphics, mouseX, mouseY);
	}

	/**
	 * How far, in GUI pixels, pick block must be dragged up or down from where it was pressed to also set the way
	 * the gradient runs: half a slot.
	 */
	private static final double PICK_DRAG = 9.0;
	/**
	 * The slot pick block was pressed on, and where, until it is let go; null otherwise.
	 */
	private @Nullable Slot pickSlot;
	private double pickY;

	/**
	 * Pick block on a slot selects it once let go: dragged down half a slot or more, the gradient runs down the list
	 * from it (the rows above darkened), dragged up, up the list; otherwise it keeps its way.
	 */
	@Override
	public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
		if (this.minecraft.options.keyPickItem.matchesMouse(button) && this.hoveredSlot != null && this.menu.isGhostSlot(this.hoveredSlot.index)
			&& this.menu.getCarried().isEmpty()) {
			this.pickSlot = this.hoveredSlot;
			this.pickY = mouseY;
			return true;
		}

		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseReleased(final double mouseX, final double mouseY, final int button) {
		if (this.pickSlot != null && this.minecraft.options.keyPickItem.matchesMouse(button)) {
			double moved = mouseY - this.pickY;
			int way = moved >= PICK_DRAG ? GhostEntryMenu.WAY_DOWN : moved <= -PICK_DRAG ? GhostEntryMenu.WAY_UP : GhostEntryMenu.KEEP_WAY;
			GhostEntryScreens.select(this.minecraft, this.menu, this.pickSlot, way);
			this.pickSlot = null;
			return true;
		}

		return super.mouseReleased(mouseX, mouseY, button);
	}

	@Override
	protected void renderBg(final GuiGraphics graphics, final float a, final int mouseX, final int mouseY) {
		for (Slot slot : this.menu.slots) {
			if (slot.isActive()) {
				graphics.blit(SLOT_TEXTURE, this.leftPos + slot.x - 1, this.topPos + slot.y - 1, 7, 17, 18, 18);
			}
		}

		PainterSettings settings = this.menu.settings();
		int selected = settings.selectedSlot();
		if (selected >= 0) {
			Slot slot = this.menu.slots.get(selected);
			graphics.renderOutline(this.leftPos + slot.x - 1, this.topPos + slot.y - 1, 18, 18, SELECTION_COLOR);
		}
	}

	/**
	 * Called by AbstractContainerScreenMixin before each slot is drawn: rows the pattern does not use, or in Gradient
	 * and Grow those behind the selection, are drawn dark, as on the icon. The tint is reset once the slot is drawn.
	 */
	public void tintSlot(final Slot slot) {
		GuiItemTint.set(this.isUnusedRow(slot.index) ? GuiItemTint.DARK : GuiItemTint.NONE);
	}

	private boolean isUnusedRow(final int slotIndex) {
		PainterSettings settings = this.menu.settings();
		if (slotIndex >= PainterSettings.ROWS) {
			return false;
		}

		PainterSettings.Options options = settings.options();
		return switch (options.pattern()) {
			case CLUSTERED -> !options.isBase(slotIndex) && !options.isCluster(slotIndex);
			// The rows on the other side of the selection from the way it runs, as the icon darkens them
			case GRADIENT, GROW -> settings.gradientUp() ? slotIndex > settings.selectedSlot() : slotIndex < settings.selectedSlot();
			case RANDOM -> false;
		};
	}

	@Override
	protected void renderLabels(final GuiGraphics graphics, final int xm, final int ym) {
		graphics.drawCenteredString(this.font, this.title, WIDTH / 2, 0, -1);
		graphics.drawString(this.font, TARGET_LIST_LABEL, 0, TARGET_LIST_Y, LABEL_COLOR, false);
		graphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, LABEL_COLOR, false);
		graphics.drawString(this.font, BLOCK_LABEL, RIGHT_X, HEADER_Y, LABEL_COLOR, false);
		PainterPattern pattern = this.options.pattern();
		if (pattern.weighted()) {
			graphics.drawString(this.font, WEIGHT_LABEL, this.weightX, HEADER_Y, LABEL_COLOR, false);
			for (int row = 0; row < PainterSettings.ROWS; row++) {
				graphics.drawString(this.font, PERCENT, this.weightX + 33, BlockPainterMenu.ROW_Y - 1 + row * BlockPainterMenu.ROW_HEIGHT + 5, LABEL_COLOR, false);
			}
		}

		if (pattern == PainterPattern.GRADIENT || pattern == PainterPattern.GROW) {
			graphics.drawString(this.font, BAND_WIDTH_LABEL, RIGHT_X, SETTINGS_Y + 5, LABEL_COLOR, false);
		}

		if (pattern == PainterPattern.GRADIENT) {
			graphics.drawString(this.font, DISTORTION_LABEL, RIGHT_X, SETTINGS_Y + 25, LABEL_COLOR, false);
		}

		if (pattern == PainterPattern.CLUSTERED) {
			graphics.drawString(this.font, BASE_LABEL, this.weightX, HEADER_Y, LABEL_COLOR, false);
			graphics.drawString(this.font, CLUSTER_LABEL, this.clusterX, HEADER_Y, LABEL_COLOR, false);
			graphics.drawString(this.font, CLUSTER_PERCENT_LABEL, RIGHT_X, SETTINGS_Y + 5, LABEL_COLOR, false);
			graphics.drawString(this.font, CLUSTER_SIZE_LABEL, RIGHT_X, SETTINGS_Y + 20, LABEL_COLOR, false);
			graphics.drawString(this.font, MIN_LABEL, RIGHT_X, SETTINGS_Y + 35, LABEL_COLOR, false);
			graphics.drawString(this.font, MAX_LABEL, WIDTH - 26 - 4 - this.font.width(MAX_LABEL), SETTINGS_Y + 35, LABEL_COLOR, false);
		}
	}

	/**
	 * A slider for a whole number, showing "label: value".
	 */
	private static final class IntSlider extends AbstractSliderButton {
		private final Component label;
		private final int min;
		private final int max;
		private final IntConsumer onChange;

		IntSlider(final int x, final int y, final int width, final Component label, final int min, final int max, final int initial, final IntConsumer onChange) {
			super(x, y, width, 20, Component.empty(), (double) (Mth.clamp(initial, min, max) - min) / (max - min));
			this.label = label;
			this.min = min;
			this.max = max;
			this.onChange = onChange;
			this.updateMessage();
		}

		private int intValue() {
			return this.min + (int) Math.round(this.value * (this.max - this.min));
		}

		@Override
		protected void updateMessage() {
			this.setMessage(CommonComponents.optionNameValue(this.label, Component.literal(Integer.toString(this.intValue()))));
		}

		@Override
		protected void applyValue() {
			this.onChange.accept(this.intValue());
		}
	}

	/**
	 * Hotkey + click on a ghost slot selects it; any other click moves entries (see GhostEntryMenu).
	 */
	@Override
	protected void slotClicked(final Slot slot, final int slotId, final int buttonNum, final ClickType containerInput) {
		if (!GhostEntryScreens.selectWithHotkey(this.minecraft, this.menu, slot, containerInput)) {
			super.slotClicked(slot, slotId, buttonNum, containerInput);
		}
	}
}
