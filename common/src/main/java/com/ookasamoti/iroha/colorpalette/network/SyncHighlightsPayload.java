package com.ookasamoti.iroha.colorpalette.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.colorpalette.palette.HighlightMarker;

import java.util.ArrayList;
import java.util.List;

/**
 * サーバー -> クライアント：あるディメンション内の現在の全ハイライトマーカーを同期する。
 * generate/delete/resizeの後、およびプレイヤー参加時に送られ、クライアントはこれを丸ごと
 * 置き換えて保持し、Gizmo描画に使う。
 */
public record SyncHighlightsPayload(List<HighlightMarker> markers) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<SyncHighlightsPayload> TYPE =
			new CustomPacketPayload.Type<>(Iroha.id("sync_highlights"));

	public static final StreamCodec<RegistryFriendlyByteBuf, SyncHighlightsPayload> STREAM_CODEC = StreamCodec.composite(
			HighlightMarker.STREAM_CODEC.apply(ByteBufCodecs.collection(ArrayList::new)), SyncHighlightsPayload::markers,
			SyncHighlightsPayload::new
	);

	@Override
	public CustomPacketPayload.Type<SyncHighlightsPayload> type() {
		return TYPE;
	}
}
