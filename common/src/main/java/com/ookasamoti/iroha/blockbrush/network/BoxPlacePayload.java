package com.ookasamoti.iroha.blockbrush.network;

import com.ookasamoti.iroha.Iroha;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import com.ookasamoti.iroha.compat.ByteBufCodecs;
import com.ookasamoti.iroha.compat.StreamCodec;
import com.ookasamoti.iroha.compat.CustomPacketPayload;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Sent by the client when the Block Box should place its selected block against the clicked face.
 */
public record BoxPlacePayload(BlockHitResult hit) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<BoxPlacePayload> TYPE = new CustomPacketPayload.Type<>(Iroha.id("box_place"));
	private static final StreamCodec<FriendlyByteBuf, Vec3> VEC3_CODEC = StreamCodec.composite(
			ByteBufCodecs.DOUBLE, Vec3::x, ByteBufCodecs.DOUBLE, Vec3::y, ByteBufCodecs.DOUBLE, Vec3::z, Vec3::new
		);
	private static final StreamCodec<FriendlyByteBuf, BlockHitResult> HIT_CODEC = StreamCodec.composite(
		VEC3_CODEC, BlockHitResult::getLocation,
		ByteBufCodecs.DIRECTION, BlockHitResult::getDirection,
		ByteBufCodecs.BLOCK_POS, BlockHitResult::getBlockPos,
		ByteBufCodecs.BOOL, BlockHitResult::isInside,
		BlockHitResult::new
	);
	public static final StreamCodec<FriendlyByteBuf, BoxPlacePayload> STREAM_CODEC = HIT_CODEC.map(BoxPlacePayload::new, BoxPlacePayload::hit);

	@Override
	public CustomPacketPayload.Type<BoxPlacePayload> type() {
		return TYPE;
	}
}
