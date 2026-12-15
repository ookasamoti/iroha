package com.ookasamoti.iroha.forge;

import com.ookasamoti.iroha.platform.IPlatformHelper;
import java.util.function.BiFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ServerboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.network.event.EventNetworkChannel;

public class ForgePlatformHelper implements IPlatformHelper {
	@Override
	public String getPlatformName() {
		return "Forge";
	}

	@Override
	public void sendToServer(final ResourceLocation channel, final FriendlyByteBuf data) {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		if (connection != null) {
			connection.send(new ServerboundCustomPayloadPacket(channel, data));
		}
	}

	@Override
	public boolean canSendToServer(final ResourceLocation channel) {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		EventNetworkChannel registered = IrohaForge.CHANNELS.get(channel);
		return connection != null && registered != null && registered.isRemotePresent(connection.getConnection());
	}

	@Override
	public void sendToPlayer(final ServerPlayer player, final ResourceLocation channel, final FriendlyByteBuf data) {
		player.connection.send(new ClientboundCustomPayloadPacket(channel, data));
	}

	@Override
	public <T extends BlockEntity> BlockEntityType<T> blockEntityType(final BiFunction<BlockPos, BlockState, T> factory, final Block block) {
		return BlockEntityType.Builder.<T>of(factory::apply, block).build(null);
	}
}
