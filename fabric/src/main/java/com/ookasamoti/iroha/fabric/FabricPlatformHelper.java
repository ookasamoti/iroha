package com.ookasamoti.iroha.fabric;

import com.ookasamoti.iroha.platform.IPlatformHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.BiFunction;

public class FabricPlatformHelper implements IPlatformHelper {
	@Override
	public String getPlatformName() {
		return "Fabric";
	}

	@Override
	public void sendToServer(final ResourceLocation channel, final FriendlyByteBuf data) {
		ClientPlayNetworking.send(channel, data);
	}

	@Override
	public boolean canSendToServer(final ResourceLocation channel) {
		return ClientPlayNetworking.canSend(channel);
	}

	@Override
	public void sendToPlayer(final ServerPlayer player, final ResourceLocation channel, final FriendlyByteBuf data) {
		ServerPlayNetworking.send(player, channel, data);
	}

	@Override
	public <T extends BlockEntity> BlockEntityType<T> blockEntityType(final BiFunction<BlockPos, BlockState, T> factory, final Block block) {
		return FabricBlockEntityTypeBuilder.<T>create(factory::apply, block).build();
	}
}
