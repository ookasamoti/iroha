package com.ookasamoti.iroha.colorpalette.client;

import com.ookasamoti.iroha.colorpalette.block.PaletteBlockEntity;
import com.ookasamoti.iroha.colorpalette.network.PaletteBlockUpdatePayload;
import com.ookasamoti.iroha.colorpalette.palette.PaletteFilter;
import com.ookasamoti.iroha.colorpalette.palette.PaletteSettings;
import com.ookasamoti.iroha.network.IrohaPayloads;
import com.ookasamoti.iroha.registry.IrohaBlocks;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * Palette Blockの設定画面。カラーパレットの操作はすべてここから行う。
 * ストラクチャーブロックの画面(StructureBlockEditScreen)と同じ構成で、下部にDone/Cancel、中央に設定項目と操作ボタンを並べる。
 *
 * Done: 設定を保存し、既存のパレットがあれば新しいスケール/alignで並べ直す（旧 resize / align コマンド）。
 * Generate: 設定を保存し、このブロックを原点にパレットを生成する。既存のものは置き換える（旧 generate コマンド）。
 * Set Blocks: パレットのブロックディスプレイを実ブロックに置き換える（旧 setblock コマンド）。
 * Delete: パレットを削除する（旧 delete コマンド）。
 */
public class PaletteBlockScreen extends Screen {
	private static final Component SATURATION_LABEL = Component.translatable("iroha.palette_block.saturation_scale");
	private static final Component LIGHTNESS_LABEL = Component.translatable("iroha.palette_block.lightness_scale");
	private static final Component ALIGN_LABEL = Component.translatable("iroha.palette_block.align");
	private static final Component ALIGN_TOOLTIP = Component.translatable("iroha.palette_block.align.tooltip");
	private static final Component INCLUDE_BLOCK_ENTITIES_LABEL = Component.translatable("iroha.palette_block.include_block_entities");
	private static final Component INCLUDE_BLOCK_ENTITIES_TOOLTIP = Component.translatable("iroha.palette_block.include_block_entities.tooltip");
	private static final Component INCLUDE_CREATIVE_BLOCKS_LABEL = Component.translatable("iroha.palette_block.include_creative_blocks");
	private static final Component INCLUDE_CREATIVE_BLOCKS_TOOLTIP = Component.translatable("iroha.palette_block.include_creative_blocks.tooltip");
	private static final Component UNIFORM_TEXTURE_ONLY_LABEL = Component.translatable("iroha.palette_block.uniform_texture_only");
	private static final Component UNIFORM_TEXTURE_ONLY_TOOLTIP = Component.translatable("iroha.palette_block.uniform_texture_only.tooltip");
	private static final Component GENERATE_LABEL = Component.translatable("iroha.palette_block.generate");
	private static final Component REGENERATE_LABEL = Component.translatable("iroha.palette_block.regenerate");
	private static final Component GENERATE_TOOLTIP = Component.translatable("iroha.palette_block.generate.tooltip");
	private static final Component SET_BLOCKS_LABEL = Component.translatable("iroha.palette_block.set_blocks");
	private static final Component SET_BLOCKS_TOOLTIP = Component.translatable("iroha.palette_block.set_blocks.tooltip");
	private static final Component DELETE_LABEL = Component.translatable("iroha.palette_block.delete");
	private static final Component DONE_TOOLTIP = Component.translatable("iroha.palette_block.done.tooltip");
	private static final Component STATUS_GENERATED = Component.translatable("iroha.palette_block.status.generated");
	private static final Component STATUS_NONE = Component.translatable("iroha.palette_block.status.none");
	private static final int LABEL_COLOR = 0xFFA0A0A0;

	private final PaletteBlockEntity blockEntity;
	private int saturationScale;
	private int lightnessScale;
	private boolean align;
	private boolean includeBlockEntities;
	private boolean includeCreativeBlocks;
	private boolean uniformTextureOnly;

	public PaletteBlockScreen(final PaletteBlockEntity blockEntity) {
		super(Component.translatable(IrohaBlocks.PALETTE_BLOCK.getDescriptionId()));
		this.blockEntity = blockEntity;
		PaletteSettings settings = blockEntity.getSettings();
		this.saturationScale = settings.saturationScale();
		this.lightnessScale = settings.lightnessScale();
		this.align = settings.align();
		PaletteFilter filter = blockEntity.getFilter();
		this.includeBlockEntities = filter.includeBlockEntities();
		this.includeCreativeBlocks = filter.includeCreativeBlocks();
		this.uniformTextureOnly = filter.uniformTextureOnly();
	}

	@Override
	protected void init() {
		int left = this.width / 2 - 150;
		boolean hasPalette = this.blockEntity.hasPalette();

		this.addRenderableWidget(new IntSlider(
			left, 50, 300, SATURATION_LABEL, PaletteSettings.MIN_SCALE, PaletteSettings.MAX_SATURATION_SCALE,
			this.saturationScale, value -> this.saturationScale = value
		));
		this.addRenderableWidget(new IntSlider(
			left, 76, 300, LIGHTNESS_LABEL, PaletteSettings.MIN_SCALE, PaletteSettings.MAX_LIGHTNESS_SCALE,
			this.lightnessScale, value -> this.lightnessScale = value
		));
		this.addRenderableWidget(
			CycleButton.onOffBuilder(this.align)
				.withTooltip(value -> Tooltip.create(ALIGN_TOOLTIP))
				.create(left, 102, 146, 20, ALIGN_LABEL, (button, value) -> this.align = value)
		);
		this.addRenderableWidget(
			CycleButton.onOffBuilder(this.includeBlockEntities)
				.withTooltip(value -> Tooltip.create(INCLUDE_BLOCK_ENTITIES_TOOLTIP))
				.create(left + 154, 102, 146, 20, INCLUDE_BLOCK_ENTITIES_LABEL, (button, value) -> this.includeBlockEntities = value)
		);
		this.addRenderableWidget(
			CycleButton.onOffBuilder(this.includeCreativeBlocks)
				.withTooltip(value -> Tooltip.create(INCLUDE_CREATIVE_BLOCKS_TOOLTIP))
				.create(left, 126, 146, 20, INCLUDE_CREATIVE_BLOCKS_LABEL, (button, value) -> this.includeCreativeBlocks = value)
		);
		this.addRenderableWidget(
			CycleButton.onOffBuilder(this.uniformTextureOnly)
				.withTooltip(value -> Tooltip.create(UNIFORM_TEXTURE_ONLY_TOOLTIP))
				.create(left + 154, 126, 146, 20, UNIFORM_TEXTURE_ONLY_LABEL, (button, value) -> this.uniformTextureOnly = value)
		);

		this.addRenderableWidget(Button.builder(hasPalette ? REGENERATE_LABEL : GENERATE_LABEL, button -> this.onGenerate())
			.tooltip(Tooltip.create(GENERATE_TOOLTIP))
			.bounds(left, 158, 96, 20)
			.build());
		Button setBlocks = this.addRenderableWidget(Button.builder(SET_BLOCKS_LABEL, button -> this.onAction(PaletteBlockUpdatePayload.Action.SET_BLOCKS))
			.tooltip(Tooltip.create(SET_BLOCKS_TOOLTIP))
			.bounds(left + 102, 158, 96, 20)
			.build());
		Button delete = this.addRenderableWidget(Button.builder(DELETE_LABEL, button -> this.onAction(PaletteBlockUpdatePayload.Action.DELETE))
			.bounds(left + 204, 158, 96, 20)
			.build());
		// パレットが無ければ操作対象が無い
		setBlocks.active = hasPalette;
		delete.active = hasPalette;

		this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onAction(PaletteBlockUpdatePayload.Action.SAVE))
			.tooltip(Tooltip.create(DONE_TOOLTIP))
			.bounds(left, 196, 146, 20)
			.build());
		this.addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> this.onClose()).bounds(left + 154, 196, 146, 20).build());
	}

	private PaletteSettings settings() {
		return new PaletteSettings(this.saturationScale, this.lightnessScale, this.align);
	}

	private PaletteFilter filter() {
		return new PaletteFilter(this.includeBlockEntities, this.includeCreativeBlocks, this.uniformTextureOnly);
	}

	private void onAction(final PaletteBlockUpdatePayload.Action action) {
		IrohaPayloads.sendToServer(new PaletteBlockUpdatePayload(
			this.blockEntity.getBlockPos(), this.settings(), this.filter(), action
		));
		this.minecraft.setScreen(null);
	}

	private void onGenerate() {
		// テクスチャ解析はクライアントで行い、結果を設定と一緒に生成リクエストとして送る。設定の保存もサーバーがそこで行う。
		ClientPaletteGenerator.generate(this.blockEntity.getBlockPos(), this.filter(), this.settings());
		this.minecraft.setScreen(null);
	}

	@Override
	public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers) {
		if (super.keyPressed(keyCode, scanCode, modifiers)) {
			return true;
		} else if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
			this.onAction(PaletteBlockUpdatePayload.Action.SAVE);
			return true;
		} else {
			return false;
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/**
	 * ストラクチャーブロックと同じく、背景はぼかさず半透明の黒で暗くするだけにする。
	 */
	@Override
	public void renderBackground(final GuiGraphics graphics, final int mouseX, final int mouseY, final float a) {
		this.renderTransparentBackground(graphics);
	}

	@Override
	public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float a) {
		super.render(graphics, mouseX, mouseY, a);
		graphics.drawCenteredString(this.font, this.title, this.width / 2, 10, -1);
		graphics.drawCenteredString(this.font, this.blockEntity.hasPalette() ? STATUS_GENERATED : STATUS_NONE, this.width / 2, 26, LABEL_COLOR);
	}

	/**
	 * 整数値を選ぶスライダー。表示は「ラベル: 値」。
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
}
