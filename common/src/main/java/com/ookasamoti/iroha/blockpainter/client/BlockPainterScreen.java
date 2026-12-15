package com.ookasamoti.iroha.blockpainter.client;

import com.ookasamoti.iroha.menu.GhostEntryScreens;
import com.ookasamoti.iroha.blockpainter.item.PainterPattern;
import com.ookasamoti.iroha.blockpainter.item.PainterSettings;
import com.ookasamoti.iroha.blockpainter.menu.BlockPainterMenu;
import com.ookasamoti.iroha.blockpainter.network.PainterPayloads;
import com.ookasamoti.iroha.network.IrohaPayloads;
import com.ookasamoti.iroha.registry.IrohaDataComponents;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.math.BigDecimal;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;
import net.minecraft.world.item.ItemStack;

/**
 * The Block Painter's menu, laid out like the structure block's screen: widgets with gray labels on the darkened
 * game, no container background. Radius and pattern across the top; below them on the left the current pattern's
 * workspace (Block - Weight rows and the pattern's own settings), on the right the target list and the inventory.
 *
 * <p>Widget changes go to the painter in hand at once, on the client too, and the whole set of them is sent to the
 * server (see {@link PainterPayloads.Options}); the blocks are slots, which the menu syncs.
 */
public class BlockPainterScreen extends AbstractContainerScreen<BlockPainterMenu> {
	private static final Identifier SLOT_SPRITE = Identifier.withDefaultNamespace("container/slot");
	private static final Component RADIUS_LABEL = Component.translatable("iroha.block_painter.radius");
	private static final Component PATTERN_LABEL = Component.translatable("iroha.block_painter.pattern");
	private static final Component BLOCK_LABEL = Component.translatable("iroha.block_painter.block");
	private static final Component WEIGHT_LABEL = Component.translatable("iroha.block_painter.weight");
	private static final Component NOISE_LABEL = Component.translatable("iroha.block_painter.noise");
	private static final Component BLEND_LABEL = Component.translatable("iroha.block_painter.blend");
	private static final Component BLEND_TOOLTIP = Component.translatable("iroha.block_painter.blend.tooltip");
	private static final Component BASE_LABEL = Component.translatable("iroha.block_painter.base");
	private static final Component CLUSTER_LABEL = Component.translatable("iroha.block_painter.cluster");
	private static final Component CLUSTER_SIZE_LABEL = Component.translatable("iroha.block_painter.cluster_size");
	private static final Component MIN_LABEL = Component.translatable("iroha.block_painter.min");
	private static final Component MAX_LABEL = Component.translatable("iroha.block_painter.max");
	private static final Component TARGET_LIST_LABEL = Component.translatable("iroha.block_painter.target_list");
	private static final Component WHITE_LIST = Component.translatable("iroha.block_painter.white_list");
	private static final Component BLACK_LIST = Component.translatable("iroha.block_painter.black_list");
	private static final int LABEL_COLOR = 0xFFA0A0A0;
	private static final int SELECTION_COLOR = 0xFFFFD84A;
	private static final int WIDTH = 280;
	private static final int HEIGHT = 236;
	private static final int LEFT_WIDTH = 106;
	private static final int RIGHT_X = BlockPainterMenu.TARGET_X - 1;
	private static final int WEIGHT_X = 30;
	private static final int COLUMN_Y = 62;

	private PainterSettings.Options options;
	/**
	 * The widgets shown only with each pattern.
	 */
	private final Map<PainterPattern, List<AbstractWidget>> patternWidgets = new EnumMap<>(PainterPattern.class);

	public BlockPainterScreen(final BlockPainterMenu menu, final Inventory inventory, final Component title) {
		super(menu, inventory, title, WIDTH, HEIGHT);
		this.options = menu.settings().options();
		this.inventoryLabelX = RIGHT_X;
		this.inventoryLabelY = BlockPainterMenu.INVENTORY_Y - 11;
	}

	@Override
	protected void init() {
		super.init();
		this.patternWidgets.clear();
		int left = this.leftPos;
		int top = this.topPos;

		this.addRenderableWidget(new IntSlider(
			left, top + 12, WIDTH, RADIUS_LABEL, PainterSettings.Options.MIN_RADIUS, PainterSettings.Options.MAX_RADIUS,
			this.options.radius(), value -> this.apply(this.options.withRadius(value))
		));
		this.addRenderableWidget(
			CycleButton.<PainterPattern>builder(pattern -> Component.translatable(pattern.translationKey()), this.options.pattern())
				.withValues(PainterPattern.values())
				.create(left, top + 36, WIDTH, 20, PATTERN_LABEL, (button, pattern) -> {
					this.apply(this.options.withPattern(pattern));
					this.showPatternWidgets();
				})
		);

		for (PainterPattern pattern : PainterPattern.values()) {
			List<AbstractWidget> widgets = new ArrayList<>();
			for (int row = 0; row < pattern.rows(); row++) {
				int slot = pattern.firstSlot() + row;
				widgets.add(this.numberBox(
					left + WEIGHT_X, top + BlockPainterMenu.ROW_Y - 1 + row * BlockPainterMenu.ROW_HEIGHT, 40, PainterSettings.Options.MAX_WEIGHT,
					this.options.weight(slot), WEIGHT_LABEL, value -> this.apply(this.options.withWeight(slot, value))
				));
			}

			this.patternWidgets.put(pattern, widgets);
		}

		int belowGradient = top + BlockPainterMenu.ROW_Y - 1 + PainterPattern.GRADIENT.rows() * BlockPainterMenu.ROW_HEIGHT;
		this.patternWidgets.get(PainterPattern.GRADIENT).add(this.decimalBox(
			left + WEIGHT_X, belowGradient + 1, 40, PainterSettings.Options.MAX_NOISE, this.options.noise(), NOISE_LABEL,
			value -> this.apply(this.options.withNoise(value))
		));
		this.patternWidgets.get(PainterPattern.GRADIENT).add(this.addRenderableWidget(
			CycleButton.onOffBuilder(this.options.blend())
				.withTooltip(value -> Tooltip.create(BLEND_TOOLTIP))
				.create(left, belowGradient + 24, LEFT_WIDTH, 20, BLEND_LABEL, (button, blend) -> this.apply(this.options.withBlend(blend)))
		));

		int clusterSizeY = this.clusterSizeY() + 12;
		this.patternWidgets.get(PainterPattern.CLUSTERED).add(this.numberBox(
			left + WEIGHT_X, top + clusterSizeY, 26, PainterSettings.Options.MAX_CLUSTER_SIZE, this.options.clusterMin(), MIN_LABEL,
			value -> this.apply(this.options.withClusterSize(Math.max(1, value), this.options.clusterMax()))
		));
		this.patternWidgets.get(PainterPattern.CLUSTERED).add(this.numberBox(
			left + WEIGHT_X + 54, top + clusterSizeY, 26, PainterSettings.Options.MAX_CLUSTER_SIZE, this.options.clusterMax(), MAX_LABEL,
			value -> this.apply(this.options.withClusterSize(this.options.clusterMin(), Math.max(1, value)))
		));

		this.addRenderableWidget(
			CycleButton.booleanBuilder(WHITE_LIST, BLACK_LIST, this.options.whitelist())
				.displayOnlyValue()
				.create(left + RIGHT_X, top + COLUMN_Y + 10, PainterSettings.TARGETS * 18, 20, TARGET_LIST_LABEL, (button, whitelist) ->
					this.apply(this.options.withWhitelist(whitelist)))
		);

		this.showPatternWidgets();
		// A slot group takes every click inside the box around its slots, and the Target List button and the weight
		// boxes lie in that box. Making the groups again puts them after these widgets, which then get clicks first.
		this.updateSlotWidgets();
	}

	private int clusterSizeY() {
		return BlockPainterMenu.ROW_Y - 1 + PainterPattern.CLUSTERED.rows() * BlockPainterMenu.ROW_HEIGHT + 4;
	}

	/**
	 * A box for a whole number from 0 to {@code max}: anything else typed is dropped or capped.
	 */
	private EditBox numberBox(final int x, final int y, final int width, final int max, final int initial, final Component name, final IntConsumer onChange) {
		EditBox box = new EditBox(this.font, x, y, width, 18, name);
		box.setMaxLength(Integer.toString(max).length());
		box.setValue(Integer.toString(initial));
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
	 * A box for a number from 0 to {@code max} with a fraction ("0.7"): other characters and a second point are
	 * dropped, anything above {@code max} is capped. An empty box or a lone point counts as 0.
	 */
	private EditBox decimalBox(final int x, final int y, final int width, final double max, final double initial, final Component name, final DoubleConsumer onChange) {
		EditBox box = new EditBox(this.font, x, y, width, 18, name);
		box.setMaxLength(5);
		box.setValue(formatDecimal(initial));
		box.setResponder(text -> {
			String cleaned = text.replaceAll("[^0-9.]", "");
			int point = cleaned.indexOf('.');
			if (point >= 0) {
				cleaned = cleaned.substring(0, point + 1) + cleaned.substring(point + 1).replace(".", "");
			}

			if (!cleaned.equals(text)) {
				box.setValue(cleaned);
				return;
			}

			double value = cleaned.isEmpty() || cleaned.equals(".") ? 0.0 : Double.parseDouble(cleaned);
			if (value > max) {
				box.setValue(formatDecimal(max));
				return;
			}

			onChange.accept(value);
		});
		return this.addRenderableWidget(box);
	}

	/**
	 * "0.7", "2": no trailing zeros, no exponent.
	 */
	private static String formatDecimal(final double value) {
		return new BigDecimal(Double.toString(value)).stripTrailingZeros().toPlainString();
	}

	private void showPatternWidgets() {
		this.patternWidgets.forEach((pattern, widgets) -> widgets.forEach(widget -> widget.setVisible(pattern == this.options.pattern())));
	}

	/**
	 * Stores {@code options} on the painter in hand and sends them to the server.
	 */
	private void apply(final PainterSettings.Options options) {
		this.options = options;
		ItemStack painter = this.minecraft.player.getMainHandItem();
		painter.set(IrohaDataComponents.PAINTER_SETTINGS, PainterSettings.of(painter).withOptions(options));
		IrohaPayloads.sendToServer(new PainterPayloads.Options(options));
	}

	@Override
	public boolean keyPressed(final KeyEvent event) {
		// Typing in a box must not reach the inventory key or the number keys of the slots
		if (!event.isEscape() && this.getFocused() instanceof EditBox box && box.isVisible()) {
			if (box.keyPressed(event) || box.canConsumeInput()) {
				return true;
			}
		}

		return super.keyPressed(event);
	}

	@Override
	public void extractBackground(final GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		for (Slot slot : this.menu.slots) {
			if (slot.isActive()) {
				graphics.blitSprite(GuiPipeline.TEXTURED, SLOT_SPRITE, this.leftPos + slot.x - 1, this.topPos + slot.y - 1, 18, 18);
			}
		}

		PainterSettings settings = this.menu.settings();
		int selected = settings.selectedSlot();
		if (selected >= 0) {
			Slot slot = this.menu.slots.get(selected);
			graphics.outline(this.leftPos + slot.x - 1, this.topPos + slot.y - 1, 18, 18, SELECTION_COLOR);
		}
	}

	/**
	 * Rows the gradient does not reach are drawn dark, as on the icon.
	 */
	@Override
	protected void updateSlotWidgets() {
		List<SlotWidget> widgets = new ArrayList<>();
		for (Slot slot : this.menu.slots) {
			widgets.add(new SlotWidget(slot, this.minecraft, this.imageWidth, this.leftPos, this.topPos, SlotWidget.defaultTooltip(this.minecraft)) {
				@Override
				protected void extractWidgetRenderState(final GuiGraphicsExtractor graphics) {
					GuiItemTint.color = BlockPainterScreen.this.isUnusedGradientRow(slot.index) ? GuiItemTint.DARK : GuiItemTint.NONE;
					try {
						super.extractWidgetRenderState(graphics);
					} finally {
						GuiItemTint.color = GuiItemTint.NONE;
					}
				}
			});
		}

		this.setSlotWidgets(widgets);
	}

	private boolean isUnusedGradientRow(final int slotIndex) {
		PainterSettings settings = this.menu.settings();
		if (settings.options().pattern() != PainterPattern.GRADIENT || !PainterPattern.GRADIENT.owns(slotIndex)) {
			return false;
		}

		int selected = settings.selectedSlot();
		return settings.gradientUp() ? slotIndex > selected : slotIndex < selected;
	}

	@Override
	protected void extractLabels(final GuiGraphicsExtractor graphics) {
		graphics.centeredText(this.font, this.title, WIDTH / 2, 0, -1);
		graphics.text(this.font, BLOCK_LABEL, 0, COLUMN_Y, LABEL_COLOR, false);
		graphics.text(this.font, WEIGHT_LABEL, WEIGHT_X, COLUMN_Y, LABEL_COLOR, false);
		graphics.text(this.font, TARGET_LIST_LABEL, RIGHT_X, COLUMN_Y, LABEL_COLOR, false);
		graphics.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, LABEL_COLOR, false);
		if (this.options.pattern() == PainterPattern.GRADIENT) {
			int noiseY = BlockPainterMenu.ROW_Y + PainterPattern.GRADIENT.rows() * BlockPainterMenu.ROW_HEIGHT + 4;
			graphics.text(this.font, NOISE_LABEL, 0, noiseY, LABEL_COLOR, false);
		}

		if (this.options.pattern() == PainterPattern.CLUSTERED) {
			int rowTextY = BlockPainterMenu.ROW_Y + 4;
			graphics.text(this.font, BASE_LABEL, WEIGHT_X + 44, rowTextY, LABEL_COLOR, false);
			graphics.text(this.font, CLUSTER_LABEL, WEIGHT_X + 44, rowTextY + BlockPainterMenu.ROW_HEIGHT, LABEL_COLOR, false);
			int clusterSizeY = this.clusterSizeY();
			graphics.text(this.font, CLUSTER_SIZE_LABEL, 0, clusterSizeY, LABEL_COLOR, false);
			graphics.text(this.font, MIN_LABEL, 0, clusterSizeY + 17, LABEL_COLOR, false);
			graphics.text(this.font, MAX_LABEL, WEIGHT_X + 30, clusterSizeY + 17, LABEL_COLOR, false);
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
			super(x, y, width, 20, Component.empty(), (double) (Math.clamp(initial, min, max) - min) / (max - min));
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
	protected void slotClicked(final @Nullable SlotWidget slotWidget, final int slotId, final int buttonNum, final ContainerInput containerInput) {
		if (!GhostEntryScreens.selectWithHotkey(this.minecraft, this.menu, slotWidget == null ? null : slotWidget.slot(), containerInput)) {
			super.slotClicked(slotWidget, slotId, buttonNum, containerInput);
		}
	}
}
