package com.ookasamoti.iroha.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.ookasamoti.iroha.blockbrush.item.BlockBoxPlacer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A wall hanging sign is only placed next to something to hang from, a check of its own besides canSurvive. During
 * the Block Box's second placement attempt it is relaxed the same way (see BlockBoxPlacer#survivesWithoutSupport).
 */
@Mixin(WallHangingSignBlock.class)
public abstract class WallHangingSignBlockMixin {
	@ModifyReturnValue(method = "canPlace", at = @At("RETURN"))
	private boolean iroha$placeForBlockBox(final boolean canPlace, final BlockState state, final LevelReader level, final BlockPos pos) {
		return canPlace || BlockBoxPlacer.survivesWithoutSupport(state, level, pos);
	}
}
