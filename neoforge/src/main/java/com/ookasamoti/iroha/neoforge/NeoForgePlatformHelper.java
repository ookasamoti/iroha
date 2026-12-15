package com.ookasamoti.iroha.neoforge;

import com.ookasamoti.iroha.platform.IPlatformHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.BiFunction;

import net.neoforged.neoforge.network.PacketDistributor;

public class NeoForgePlatformHelper implements IPlatformHelper {
	@Override
	public String getPlatformName() {
		return "NeoForge";
	}

	@Override
	public void sendToServer(final ResourceLocation channel, final FriendlyByteBuf data) {
		PacketDistributor.SERVER.noArg().send(new ChannelPayload(channel, data));
	}

	@Override
	public boolean canSendToServer(final ResourceLocation channel) {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		return connection != null && NetworkRegistry.getInstance().isConnected(connection, channel);
	}

	@Override
	public void sendToPlayer(final ServerPlayer player, final ResourceLocation channel, final FriendlyByteBuf data) {
		PacketDistributor.PLAYER.with(player).send(new ChannelPayload(channel, data));
	}

	@Override
	public <T extends BlockEntity> BlockEntityType<T> blockEntityType(final BiFunction<BlockPos, BlockState, T> factory, final Block block) {
		return BlockEntityType.Builder.<T>of(factory::apply, block).build(null);
	}
}
