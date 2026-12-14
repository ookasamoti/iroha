package com.ookasamoti.iroha.mixin;

import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The wall variant a standing-and-wall item places (the wall hanging sign of a hanging sign item). Protected in vanilla.
 */
@Mixin(StandingAndWallBlockItem.class)
public interface StandingAndWallBlockItemAccessor {
	@Accessor("wallBlock")
	Block iroha$getWallBlock();
}
