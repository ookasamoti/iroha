package com.ookasamoti.iroha.registry;

import com.mojang.serialization.Codec;
import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.blockbrush.item.BrushPalette;
import com.ookasamoti.iroha.blockpainter.item.PainterSettings;
import com.ookasamoti.iroha.compat.DataComponentType;
import net.minecraft.util.Unit;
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
		BRUSH_PALETTE = new DataComponentType<>(Iroha.MOD_ID + ":brush_palette", BrushPalette.CODEC);
		PAINTER_SETTINGS = new DataComponentType<>(Iroha.MOD_ID + ":painter_settings", PainterSettings.CODEC);
		GHOST_ENTRY = new DataComponentType<>(Iroha.MOD_ID + ":ghost_entry", Codec.unit(Unit.INSTANCE));
		PALETTE_STATE = new DataComponentType<>(Iroha.MOD_ID + ":palette_state", BlockState.CODEC);
	}
}
