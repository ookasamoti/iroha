package com.ookasamoti.iroha.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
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
	 * Sends a payload written by {@link com.ookasamoti.iroha.network.IrohaPayloads} to the server on its channel.
	 * Client only.
	 */
	void sendToServer(ResourceLocation channel, FriendlyByteBuf data);

	/**
	 * Whether the server the client is connected to listens on this channel, that is, runs Iroha too. Client only.
	 */
	boolean canSendToServer(ResourceLocation channel);

	void sendToPlayer(ServerPlayer player, ResourceLocation channel, FriendlyByteBuf data);

	/**
	 * A new block entity type, whose constructor vanilla keeps private in this version.
	 */
	<T extends BlockEntity> BlockEntityType<T> blockEntityType(BiFunction<BlockPos, BlockState, T> factory, Block block);
}
