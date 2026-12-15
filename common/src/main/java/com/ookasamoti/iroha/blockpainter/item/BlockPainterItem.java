package com.ookasamoti.iroha.blockpainter.item;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Paints every block in a sphere at once, spreading its blocks by a pattern (see BlockPainter). Like the Block
 * Brush, it is driven by the client (see BlockPainterClient); the item only keeps vanilla from breaking blocks with it.
 */
public class BlockPainterItem extends Item {
	public BlockPainterItem(final Item.Properties properties) {
		super(properties);
	}

	@Override
	public boolean canAttackBlock(final BlockState state, final Level level, final BlockPos pos, final Player user) {
		return false;
	}
}
