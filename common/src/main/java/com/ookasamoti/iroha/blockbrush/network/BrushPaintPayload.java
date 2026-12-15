package com.ookasamoti.iroha.blockbrush.network;

import com.ookasamoti.iroha.Iroha;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import com.ookasamoti.iroha.compat.ByteBufCodecs;
import com.ookasamoti.iroha.compat.StreamCodec;
import com.ookasamoti.iroha.compat.CustomPacketPayload;

/**
 * Sent by the client when the Block Brush should paint a block.
 *
 * @param restore false paints with the off hand block (right click), true paints with the remembered original block (left click)
 */
public record BrushPaintPayload(BlockPos pos, boolean restore) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<BrushPaintPayload> TYPE = new CustomPacketPayload.Type<>(Iroha.id("brush_paint"));
	public static final StreamCodec<FriendlyByteBuf, BrushPaintPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.BLOCK_POS, BrushPaintPayload::pos,
		ByteBufCodecs.BOOL, BrushPaintPayload::restore,
		BrushPaintPayload::new
	);

	@Override
	public CustomPacketPayload.Type<BrushPaintPayload> type() {
		return TYPE;
	}
}
