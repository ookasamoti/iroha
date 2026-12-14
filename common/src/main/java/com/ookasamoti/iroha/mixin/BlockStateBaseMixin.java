package com.ookasamoti.iroha.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.ookasamoti.iroha.blockbrush.item.BlockBoxPlacer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * During the Block Box's second placement attempt, lets a block be placed where it fails its placement check but
 * would still stay (see BlockBoxPlacer#survivesWithoutSupport).
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
	@ModifyReturnValue(method = "canSurvive", at = @At("RETURN"))
	private boolean iroha$surviveForBlockBox(final boolean survives, final LevelReader level, final BlockPos pos) {
		return survives || BlockBoxPlacer.survivesWithoutSupport((BlockState) (Object) this, level, pos);
	}
}
