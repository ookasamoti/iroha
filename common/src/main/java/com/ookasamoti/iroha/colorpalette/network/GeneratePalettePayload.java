package com.ookasamoti.iroha.colorpalette.network;

import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.colorpalette.palette.PaletteFilter;
import com.ookasamoti.iroha.colorpalette.palette.PaletteSettings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * クライアント -> サーバー：Palette Blockの画面からのカラーパレット生成リクエスト。
 * クライアントが実際のテクスチャ(現在のリソースパック反映)を解析した結果を送信し、
 * サーバー側で配置計算とblock_displayエンティティの生成を行う。
 * origin はPalette Blockの座標。settings と filter は画面の設定で、ブロックにも保存する。
 */
public record GeneratePalettePayload(
		BlockPos origin, PaletteSettings settings, PaletteFilter filter, List<PaletteColorEntry> entries
) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<GeneratePalettePayload> TYPE =
			new CustomPacketPayload.Type<>(Iroha.id("generate_palette"));

	public static final StreamCodec<RegistryFriendlyByteBuf, GeneratePalettePayload> STREAM_CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, GeneratePalettePayload::origin,
			PaletteSettings.STREAM_CODEC, GeneratePalettePayload::settings,
			PaletteFilter.STREAM_CODEC, GeneratePalettePayload::filter,
			PaletteColorEntry.STREAM_CODEC.apply(ByteBufCodecs.collection(ArrayList::new)), GeneratePalettePayload::entries,
			GeneratePalettePayload::new
	);

	@Override
	public CustomPacketPayload.Type<GeneratePalettePayload> type() {
		return TYPE;
	}
}
