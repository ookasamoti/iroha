package com.ookasamoti.iroha.mixin;

import com.ookasamoti.iroha.registry.IrohaDataComponents;
import com.ookasamoti.iroha.registry.IrohaItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.item.ItemColors;
import net.minecraft.util.FastColor.ARGB32;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The Block Painter's bucket takes its paint color, and a palette entry drawn with its block state's model (see LegacyItemModels) takes the block's colors, without a
 * world position, as its tints.
 */
@Mixin(ItemColors.class)
public abstract class ItemColorsMixin {
	/**
	 * The color the Block Painter's bucket is tinted with.
	 */
	private static final int PAINTER_TINT = -8401153;

	@Inject(method = "getColor", at = @At("HEAD"), cancellable = true)
	private void iroha$blockColor(final ItemStack stack, final int tintIndex, final CallbackInfoReturnable<Integer> cir) {
		if (stack.is(IrohaItems.BLOCK_PAINTER)) {
			cir.setReturnValue(tintIndex == 0 ? PAINTER_TINT : -1);
			return;
		}

		BlockState state = stack.get(IrohaDataComponents.PALETTE_STATE);
		if (state != null) {
			int color = Minecraft.getInstance().getBlockColors().getColor(state, null, null, tintIndex);
			cir.setReturnValue(color == -1 ? -1 : ARGB32.opaque(color));
		}
	}
}
