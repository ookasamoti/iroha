package com.ookasamoti.iroha.mixin;

import com.ookasamoti.iroha.blockbrush.item.BlockBoxPlacer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Signs and hanging signs open their text editor as soon as they are placed (SignBlock#setPlacedBy). The Block Box
 * places them without it, so a row of signs can be put down in one go; they can still be edited by right clicking.
 * Block#setPlacedBy does nothing, so skipping the whole method only skips opening the editor.
 */
@Mixin(SignBlock.class)
public abstract class SignBlockMixin {
	@Inject(method = "setPlacedBy", at = @At("HEAD"), cancellable = true)
	private void iroha$skipEditorForBlockBox(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack itemStack, CallbackInfo ci) {
		if (BlockBoxPlacer.isPlacing()) {
			ci.cancel();
		}
	}
}
