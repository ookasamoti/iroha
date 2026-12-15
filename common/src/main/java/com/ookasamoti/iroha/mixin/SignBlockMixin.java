package com.ookasamoti.iroha.mixin;

import com.ookasamoti.iroha.blockbrush.item.BlockBoxPlacer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.SignBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Signs and hanging signs open their text editor as soon as they are placed (SignItem asks SignBlock#openTextEdit).
 * The Block Box places them without it, so a row of signs can be put down in one go; they can still be edited by
 * right clicking, which also goes through openTextEdit but never while the Block Box is placing.
 */
@Mixin(SignBlock.class)
public abstract class SignBlockMixin {
	@Inject(method = "openTextEdit", at = @At("HEAD"), cancellable = true)
	private void iroha$skipEditorForBlockBox(Player player, SignBlockEntity sign, boolean isFrontText, CallbackInfo ci) {
		if (BlockBoxPlacer.isPlacing()) {
			ci.cancel();
		}
	}
}
