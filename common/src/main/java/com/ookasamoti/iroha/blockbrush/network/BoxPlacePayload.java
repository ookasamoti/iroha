package com.ookasamoti.iroha.blockbrush.network;

import com.ookasamoti.iroha.Iroha;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Sent by the client when the Block Box should place its selected block against the clicked face.
 */
public record BoxPlacePayload(BlockHitResult hit) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<BoxPlacePayload> TYPE = new CustomPacketPayload.Type<>(Iroha.id("box_place"));
	private static final StreamCodec<RegistryFriendlyByteBuf, Vec3> VEC3_CODEC = StreamCodec.composite(
			ByteBufCodecs.DOUBLE, Vec3::x, ByteBufCodecs.DOUBLE, Vec3::y, ByteBufCodecs.DOUBLE, Vec3::z, Vec3::new
		);
	private static final StreamCodec<RegistryFriendlyByteBuf, BlockHitResult> HIT_CODEC = StreamCodec.composite(
		VEC3_CODEC, BlockHitResult::getLocation,
		Direction.STREAM_CODEC, BlockHitResult::getDirection,
		BlockPos.STREAM_CODEC, BlockHitResult::getBlockPos,
		ByteBufCodecs.BOOL, BlockHitResult::isInside,
		BlockHitResult::new
	);
	public static final StreamCodec<RegistryFriendlyByteBuf, BoxPlacePayload> STREAM_CODEC = HIT_CODEC.map(BoxPlacePayload::new, BoxPlacePayload::hit);

	@Override
	public CustomPacketPayload.Type<BoxPlacePayload> type() {
		return TYPE;
	}
}
