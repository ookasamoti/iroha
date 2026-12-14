package com.ookasamoti.iroha.colorpalette.network;

import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.colorpalette.palette.PaletteFilter;
import com.ookasamoti.iroha.colorpalette.palette.PaletteSettings;
import io.netty.buffer.ByteBuf;
import java.util.function.IntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.ByIdMap;

/**
 * クライアント -> サーバー：Palette Blockの画面での操作（ストラクチャーブロックのServerboundSetStructureBlockPacketに相当）。
 * どの操作でも、まず画面の設定をブロックに保存する。
 * SAVE: 既存のパレットがあれば新しい設定で再配置する（旧 resize / align コマンド）。
 * SET_BLOCKS: パレットのブロックディスプレイを実ブロックに置き換える（旧 setblock コマンド）。
 * DELETE: パレットを削除する（旧 delete コマンド）。
 * 生成(Generate)はテクスチャ解析が必要なため、クライアントがGeneratePalettePayloadを送る。
 */
public record PaletteBlockUpdatePayload(BlockPos pos, PaletteSettings settings, PaletteFilter filter, Action action) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<PaletteBlockUpdatePayload> TYPE =
			new CustomPacketPayload.Type<>(Iroha.id("palette_block_update"));

	public static final StreamCodec<RegistryFriendlyByteBuf, PaletteBlockUpdatePayload> STREAM_CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, PaletteBlockUpdatePayload::pos,
			PaletteSettings.STREAM_CODEC, PaletteBlockUpdatePayload::settings,
			PaletteFilter.STREAM_CODEC, PaletteBlockUpdatePayload::filter,
			Action.STREAM_CODEC, PaletteBlockUpdatePayload::action,
			PaletteBlockUpdatePayload::new
	);

	@Override
	public CustomPacketPayload.Type<PaletteBlockUpdatePayload> type() {
		return TYPE;
	}

	public enum Action {
		SAVE,
		SET_BLOCKS,
		DELETE;

		private static final IntFunction<Action> BY_ID = ByIdMap.continuous(Action::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO);
		public static final StreamCodec<ByteBuf, Action> STREAM_CODEC = ByteBufCodecs.idMapper(BY_ID, Action::ordinal);
	}
}
