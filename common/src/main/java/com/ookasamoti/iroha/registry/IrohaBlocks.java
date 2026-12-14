package com.ookasamoti.iroha.registry;

import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.colorpalette.block.PaletteBlock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

public final class IrohaBlocks {
	public static final ResourceKey<Block> PALETTE_BLOCK_KEY = ResourceKey.create(Registries.BLOCK, Iroha.id("palette_block"));

	/**
	 * Operator only, like the structure block: unbreakable outside creative and dropping nothing.
	 */
	public static Block PALETTE_BLOCK;

	private IrohaBlocks() {
	}

	static void register() {
		PALETTE_BLOCK = IrohaRegistration.register(
			BuiltInRegistries.BLOCK, PALETTE_BLOCK_KEY,
			new PaletteBlock(BlockBehaviour.Properties.of()
				.setId(PALETTE_BLOCK_KEY)
				.mapColor(MapColor.COLOR_LIGHT_GRAY)
				.requiresCorrectToolForDrops()
				.strength(-1.0F, 3600000.0F)
				.noLootTable())
		);
	}
}
