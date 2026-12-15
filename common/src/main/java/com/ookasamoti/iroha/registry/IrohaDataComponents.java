package com.ookasamoti.iroha.registry;

import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.blockbrush.item.BrushPalette;
import com.ookasamoti.iroha.blockpainter.item.PainterSettings;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.Unit;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class IrohaDataComponents {
	public static DataComponentType<BrushPalette> BRUSH_PALETTE;

	/**
	 * Set on Block Box palette entries picked from the world: the block state to place, apart from orientation.
	 */
	public static DataComponentType<BlockState> PALETTE_STATE;

	public static DataComponentType<PainterSettings> PAINTER_SETTINGS;

	/**
	 * Marks a palette entry carried on the cursor in a ghost slot menu (see GhostEntryMenu), which must never become a
	 * real item.
	 */
	public static DataComponentType<Unit> GHOST_ENTRY;

	private IrohaDataComponents() {
	}

	static void register() {
		BRUSH_PALETTE = IrohaRegistration.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			Iroha.id("brush_palette"),
			DataComponentType.<BrushPalette>builder().persistent(BrushPalette.CODEC).networkSynchronized(BrushPalette.STREAM_CODEC).build()
		);
		PAINTER_SETTINGS = IrohaRegistration.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			Iroha.id("painter_settings"),
			DataComponentType.<PainterSettings>builder().persistent(PainterSettings.CODEC).networkSynchronized(PainterSettings.STREAM_CODEC).build()
		);
		GHOST_ENTRY = IrohaRegistration.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			Iroha.id("ghost_entry"),
			DataComponentType.<Unit>builder().persistent(com.mojang.serialization.Codec.unit(Unit.INSTANCE)).networkSynchronized(net.minecraft.network.codec.StreamCodec.unit(Unit.INSTANCE)).build()
		);
		PALETTE_STATE = IrohaRegistration.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			Iroha.id("palette_state"),
			DataComponentType.<BlockState>builder().persistent(BlockState.CODEC).networkSynchronized(ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY)).build()
		);
	}
}
