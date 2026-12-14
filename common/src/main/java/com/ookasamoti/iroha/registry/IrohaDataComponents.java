package com.ookasamoti.iroha.registry;

import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.blockbrush.item.BrushPalette;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class IrohaDataComponents {
	public static DataComponentType<BrushPalette> BRUSH_PALETTE;

	/**
	 * Set on Block Box palette entries picked from the world: the block state to place, apart from orientation.
	 */
	public static DataComponentType<BlockState> PALETTE_STATE;

	private IrohaDataComponents() {
	}

	static void register() {
		BRUSH_PALETTE = IrohaRegistration.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			Iroha.id("brush_palette"),
			DataComponentType.<BrushPalette>builder().persistent(BrushPalette.CODEC).networkSynchronized(BrushPalette.STREAM_CODEC).build()
		);
		PALETTE_STATE = IrohaRegistration.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			Iroha.id("palette_state"),
			DataComponentType.<BlockState>builder().persistent(BlockState.CODEC).networkSynchronized(ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY)).build()
		);
	}
}
