package com.ookasamoti.iroha.registry;

import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.colorpalette.block.PaletteBlockEntity;
import com.ookasamoti.iroha.platform.Services;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class IrohaBlockEntities {
	public static BlockEntityType<PaletteBlockEntity> PALETTE_BLOCK;

	private IrohaBlockEntities() {
	}

	static void register() {
		PALETTE_BLOCK = IrohaRegistration.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE, Iroha.id("palette_block"),
			Services.PLATFORM.blockEntityType(PaletteBlockEntity::new, IrohaBlocks.PALETTE_BLOCK)
		);
	}
}
