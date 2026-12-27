package com.ookasamoti.iroha.mixin;

import com.ookasamoti.iroha.blockpainter.client.BlockPainterScreen;
import com.ookasamoti.iroha.blockpainter.client.GuiItemTint;
import com.ookasamoti.iroha.blockpainter.client.PainterIcon;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Around each slot drawn:
 * <ul>
 *   <li>lets the Block Painter screen tint its slots, as renderSlot cannot be overridden before Minecraft 1.20.3</li>
 *   <li>tells {@link PainterIcon} while a slot of the creative menu's item list is drawn, where the Block Painter is
 *   a fresh one to take rather than the player's own, so its radius is not shown. The player's own slots shown in
 *   the creative menu, the hotbar row and the inventory tab, hold the player's inventory and still show it.</li>
 * </ul>
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
	@Inject(method = "renderSlot", at = @At("HEAD"))
	private void iroha$tintSlot(final GuiGraphics graphics, final Slot slot, final CallbackInfo ci) {
		if ((Object) this instanceof BlockPainterScreen screen) {
			screen.tintSlot(slot);
		}

		PainterIcon.inCreativeList = (Object) this instanceof CreativeModeInventoryScreen && !(slot.container instanceof Inventory);
	}

	@Inject(method = "renderSlot", at = @At("RETURN"))
	private void iroha$resetTint(final GuiGraphics graphics, final Slot slot, final CallbackInfo ci) {
		if ((Object) this instanceof BlockPainterScreen) {
			GuiItemTint.set(GuiItemTint.NONE);
		}

		PainterIcon.inCreativeList = false;
	}
}
