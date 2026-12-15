package com.ookasamoti.iroha.neoforge;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * An Iroha payload as NeoForge sends it: the bytes IrohaPayloads wrote, on the payload's own channel. They are
 * decoded by the handler registered for the channel (see IrohaNeoForge).
 */
record ChannelPayload(ResourceLocation id, FriendlyByteBuf data) implements CustomPacketPayload {
	/**
	 * Copies the bytes out, as the buffer they arrive in does not outlive the read.
	 */
	static ChannelPayload read(final ResourceLocation id, final FriendlyByteBuf buffer) {
		return new ChannelPayload(id, new FriendlyByteBuf(buffer.readBytes(buffer.readableBytes())));
	}

	@Override
	public void write(final FriendlyByteBuf buffer) {
		buffer.writeBytes(this.data, this.data.readerIndex(), this.data.readableBytes());
	}
}
