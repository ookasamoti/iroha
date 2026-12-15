package com.ookasamoti.iroha.platform;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.BiFunction;

/**
 * What common code needs from the mod loader.
 */
public interface IPlatformHelper {
	String getPlatformName();

	/**
	 * Sends a payload registered in {@link com.ookasamoti.iroha.network.IrohaPayloads} to the server. Client only.
	 */
	void sendToServer(CustomPacketPayload payload);

	/**
	 * Whether the server the client is connected to accepts this payload, that is, runs Iroha too. Client only.
	 */
	boolean canSendToServer(CustomPacketPayload.Type<?> type);

	void sendToPlayer(ServerPlayer player, CustomPacketPayload payload);

	/**
	 * A new block entity type, whose constructor vanilla keeps private in this version.
	 */
	<T extends BlockEntity> BlockEntityType<T> blockEntityType(BiFunction<BlockPos, BlockState, T> factory, Block block);
}
