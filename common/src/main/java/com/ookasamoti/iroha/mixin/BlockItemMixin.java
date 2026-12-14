package com.ookasamoti.iroha.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.ookasamoti.iroha.blockbrush.item.BlockBoxPlacer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Lets a Block Box placement put its remembered state into the state BlockItem#place is about to set, so the block is
 * placed once in its final state (lit, three candles, ...) instead of placed and then changed.
 */
@Mixin(BlockItem.class)
public abstract class BlockItemMixin {
	@Shadow
	protected abstract boolean canPlace(BlockPlaceContext context, BlockState stateForPlacement);

	@ModifyExpressionValue(
		method = "place",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/BlockItem;getPlacementState(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/level/block/state/BlockState;")
	)
	private @Nullable BlockState iroha$restoreBlockBoxState(final @Nullable BlockState placementState, final BlockPlaceContext context) {
		if (placementState == null) {
			return null;
		}

		BlockState restored = BlockBoxPlacer.restore(placementState);
		// The remembered state may not fit where the plain one does (more candles, a lit campfire is fine)
		return restored == placementState || this.canPlace(context, restored) ? restored : null;
	}
}
