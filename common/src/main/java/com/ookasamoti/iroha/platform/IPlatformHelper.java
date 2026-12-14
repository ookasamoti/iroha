package com.ookasamoti.iroha.platform;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * What common code needs from the mod loader.
 */
public interface IPlatformHelper {
	String getPlatformName();

	/**
	 * Sends a payload registered in {@link com.ookasamoti.iroha.network.IrohaPayloads} to the server. Client only.
	 */
	void sendToServer(CustomPacketPayload payload);

	void sendToPlayer(ServerPlayer player, CustomPacketPayload payload);
}
