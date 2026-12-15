package com.ookasamoti.iroha.neoforge;

import com.ookasamoti.iroha.platform.IPlatformHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;
import java.util.function.BiFunction;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.PacketDistributor;

public class NeoForgePlatformHelper implements IPlatformHelper {
	@Override
	public String getPlatformName() {
		return "NeoForge";
	}

	@Override
	public void sendToServer(final CustomPacketPayload payload) {
		ClientPacketDistributor.sendToServer(payload);
	}

	@Override
	public boolean canSendToServer(final CustomPacketPayload.Type<?> type) {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		return connection != null && connection.hasChannel(type);
	}

	@Override
	public void sendToPlayer(final ServerPlayer player, final CustomPacketPayload payload) {
		PacketDistributor.sendToPlayer(player, payload);
	}

	@Override
	public <T extends BlockEntity> BlockEntityType<T> blockEntityType(final BiFunction<BlockPos, BlockState, T> factory, final Block block) {
		return new BlockEntityType<>(factory::apply, Set.of(block));
	}
}
