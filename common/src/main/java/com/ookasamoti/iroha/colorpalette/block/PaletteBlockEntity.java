package com.ookasamoti.iroha.colorpalette.block;

import com.ookasamoti.iroha.colorpalette.network.ColorPaletteNetworking;
import com.ookasamoti.iroha.colorpalette.palette.PaletteFilter;
import com.ookasamoti.iroha.colorpalette.palette.PaletteGenerationService;
import com.ookasamoti.iroha.colorpalette.palette.PaletteSettings;
import com.ookasamoti.iroha.colorpalette.state.ColorPaletteSavedData;
import com.ookasamoti.iroha.colorpalette.state.PaletteInstance;
import com.ookasamoti.iroha.registry.IrohaBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Palette Blockの設定と、このブロックを原点とするパレットが生成済みかどうかを保持する。
 * 画面に現在の状態を出すため、ストラクチャーブロックと同様にクライアントへも同期する。
 */
public class PaletteBlockEntity extends BlockEntity {
	private PaletteSettings settings = PaletteSettings.DEFAULT;
	// 生成時にどのブロックを含めるか（ブロックエンティティ、クリエイティブブロック、全面同一テクスチャのみ）。
	private PaletteFilter filter = PaletteFilter.DEFAULT;
	// このブロックを原点とするパレットがワールドにあるか。サーバーがパレットを生成/削除するたびに更新する。
	private boolean hasPalette;

	public PaletteBlockEntity(final BlockPos pos, final BlockState state) {
		super(IrohaBlockEntities.PALETTE_BLOCK, pos, state);
	}

	public PaletteSettings getSettings() {
		return this.settings;
	}

	public PaletteFilter getFilter() {
		return this.filter;
	}

	public boolean hasPalette() {
		return this.hasPalette;
	}

	/**
	 * 画面から送られた設定を保存し、クライアントへ同期する。
	 */
	public void applySettings(final PaletteSettings settings, final PaletteFilter filter) {
		this.settings = settings.clampToSliders();
		this.filter = filter;
		this.markUpdated();
	}

	public void setHasPalette(final boolean hasPalette) {
		if (this.hasPalette != hasPalette) {
			this.hasPalette = hasPalette;
			this.markUpdated();
		}
	}

	private void markUpdated() {
		this.setChanged();
		if (this.level != null) {
			BlockState state = this.getBlockState();
			this.level.sendBlockUpdated(this.worldPosition, state, state, Block.UPDATE_ALL);
		}
	}

	/**
	 * ブロックが壊された(別のブロックに置き換えられた)ら、このブロックを原点とするパレットも削除する。サーバー側でのみ呼ばれる。
	 */
	@Override
	public void preRemoveSideEffects(final BlockPos pos, final BlockState state) {
		super.preRemoveSideEffects(pos, state);
		if (this.level instanceof ServerLevel level) {
			PaletteInstance palette = ColorPaletteSavedData.get(level).findByOrigin(pos);
			if (palette != null) {
				PaletteGenerationService.despawn(level, palette);
				ColorPaletteNetworking.broadcastHighlights(level);
			}
		}
	}

	@Override
	protected void saveAdditional(final ValueOutput output) {
		super.saveAdditional(output);
		output.putInt("saturation_scale", this.settings.saturationScale());
		output.putInt("lightness_scale", this.settings.lightnessScale());
		output.putBoolean("align", this.settings.align());
		output.putBoolean("include_block_entities", this.filter.includeBlockEntities());
		output.putBoolean("include_creative_blocks", this.filter.includeCreativeBlocks());
		output.putBoolean("uniform_texture_only", this.filter.uniformTextureOnly());
		output.putBoolean("has_palette", this.hasPalette);
	}

	@Override
	protected void loadAdditional(final ValueInput input) {
		super.loadAdditional(input);
		this.settings = new PaletteSettings(
			input.getIntOr("saturation_scale", PaletteSettings.DEFAULT_SATURATION_SCALE),
			input.getIntOr("lightness_scale", PaletteSettings.DEFAULT_LIGHTNESS_SCALE),
			input.getBooleanOr("align", true)
		).clampToSliders();
		this.filter = new PaletteFilter(
			input.getBooleanOr("include_block_entities", PaletteFilter.DEFAULT.includeBlockEntities()),
			input.getBooleanOr("include_creative_blocks", PaletteFilter.DEFAULT.includeCreativeBlocks()),
			input.getBooleanOr("uniform_texture_only", PaletteFilter.DEFAULT.uniformTextureOnly())
		);
		this.hasPalette = input.getBooleanOr("has_palette", false);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(final HolderLookup.Provider registries) {
		return this.saveCustomOnly(registries);
	}
}
