package com.ookasamoti.iroha.mixin;

import com.ookasamoti.iroha.blockpainter.client.BlockPainterScreen;
import com.ookasamoti.iroha.blockpainter.client.GuiItemTint;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets the Block Painter screen tint its slots, as renderSlot cannot be overridden before Minecraft 1.20.3.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
	@Inject(method = "renderSlot", at = @At("HEAD"))
	private void iroha$tintSlot(final GuiGraphics graphics, final Slot slot, final CallbackInfo ci) {
		if ((Object) this instanceof BlockPainterScreen screen) {
			screen.tintSlot(slot);
		}
	}

	@Inject(method = "renderSlot", at = @At("RETURN"))
	private void iroha$resetTint(final GuiGraphics graphics, final Slot slot, final CallbackInfo ci) {
		if ((Object) this instanceof BlockPainterScreen) {
			GuiItemTint.set(GuiItemTint.NONE);
		}
	}
}
