package com.ookasamoti.iroha.compat;

import net.minecraft.resources.ResourceLocation;

/**
 * Before Minecraft 1.20.5, an Iroha payload, sent on a channel of its own (see IrohaPayloads).
 */
public interface CustomPacketPayload {
	Type<? extends CustomPacketPayload> type();

	record Type<T extends CustomPacketPayload>(ResourceLocation id) {
	}
}
