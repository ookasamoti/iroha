package com.ookasamoti.iroha.colorpalette.network;

import com.ookasamoti.iroha.compat.Reach;
import com.ookasamoti.iroha.network.IrohaPayloads;
import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.colorpalette.block.PaletteBlockEntity;
import com.ookasamoti.iroha.colorpalette.palette.PaletteGenerationService;
import com.ookasamoti.iroha.colorpalette.palette.PaletteSettings;
import com.ookasamoti.iroha.colorpalette.state.ColorPaletteSavedData;
import com.ookasamoti.iroha.colorpalette.state.PaletteInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * Palette Blockの画面から届くパケットのサーバー側処理と、ハイライトの同期。
 * カラーパレットの操作はすべてPalette Block経由で行う。
 */
public final class ColorPaletteNetworking {
	private ColorPaletteNetworking() {
	}

	/**
	 * Generate: クライアントのテクスチャ解析結果から、Palette Blockを原点にパレットを生成する（既存のものは置き換える）。
	 */
	public static void handleGenerate(final ServerPlayer player, final GeneratePalettePayload payload) {
		PaletteBlockEntity blockEntity = paletteBlock(player, payload.origin());
		if (blockEntity == null) {
			return;
		}

		blockEntity.applySettings(payload.settings(), payload.filter());
		ServerLevel level = player.serverLevel();
		try {
			PaletteInstance palette = PaletteGenerationService.generate(level, payload.origin(), blockEntity.getSettings(), payload.entries());
			broadcastHighlights(level);
			player.displayClientMessage(Component.translatable("iroha.palette_block.generate.success", palette.displayIds().size()), true);
		} catch (Exception e) {
			Iroha.LOGGER.error("Failed to generate color palette at {}", payload.origin(), e);
		}
	}

	/**
	 * Done / Set Blocks / Delete。いずれも先に画面の設定をブロックへ保存する。
	 */
	public static void handlePaletteBlockUpdate(final ServerPlayer player, final PaletteBlockUpdatePayload payload) {
		PaletteBlockEntity blockEntity = paletteBlock(player, payload.pos());
		if (blockEntity == null) {
			return;
		}

		blockEntity.applySettings(payload.settings(), payload.filter());
		ServerLevel level = player.serverLevel();
		PaletteInstance palette = ColorPaletteSavedData.get(level).findByOrigin(payload.pos());
		if (palette == null) {
			return;
		}

		PaletteSettings settings = blockEntity.getSettings();
		switch (payload.action()) {
			case SAVE -> {
				// 旧 resize / align コマンド：生成時の色データを使って、新しいスケールと配置方針で並べ直す
				if (!palette.settings().equals(settings)) {
					PaletteGenerationService.regenerate(level, palette, settings);
					broadcastHighlights(level);
				}
			}
			case SET_BLOCKS -> {
				// 旧 setblock コマンド：グリッドに揃えた位置へ実ブロックを設置し、ブロックディスプレイは片付ける
				int count = PaletteGenerationService.placeRealBlocks(level, palette);
				PaletteGenerationService.despawn(level, palette);
				broadcastHighlights(level);
				player.displayClientMessage(Component.translatable("iroha.palette_block.set_blocks.success", count), true);
			}
			case DELETE -> {
				PaletteGenerationService.despawn(level, palette);
				broadcastHighlights(level);
				player.displayClientMessage(Component.translatable("iroha.palette_block.delete.success"), true);
			}
		}
	}

	/**
	 * パケットが指すPalette Blockを返す。ストラクチャーブロックと同じく、クリエイティブかつゲームマスター権限を
	 * 持つプレイヤーが、手の届く範囲のブロックを操作する場合だけ受け付ける（クライアントは任意のパケットを送れるため）。
	 */
	private static @Nullable PaletteBlockEntity paletteBlock(final ServerPlayer player, final BlockPos pos) {
		ServerLevel level = player.serverLevel();
		if (!player.canUseGameMasterBlocks() || !level.isLoaded(pos) || !Reach.canInteractWithBlock(player, pos, 4.0)) {
			return null;
		}

		return level.getBlockEntity(pos) instanceof PaletteBlockEntity blockEntity ? blockEntity : null;
	}

	public static void broadcastHighlights(final ServerLevel level) {
		SyncHighlightsPayload payload = new SyncHighlightsPayload(ColorPaletteSavedData.get(level).allHighlights());
		for (ServerPlayer player : level.players()) {
			IrohaPayloads.sendToPlayer(player, payload);
		}
	}

	public static void sendHighlights(final ServerPlayer player) {
		IrohaPayloads.sendToPlayer(player, new SyncHighlightsPayload(ColorPaletteSavedData.get(player.serverLevel()).allHighlights()));
	}
}
