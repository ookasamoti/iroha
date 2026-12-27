package com.ookasamoti.iroha.mixin;

import com.ookasamoti.iroha.blockpainter.client.PainterIcon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells {@link PainterIcon} while a slot of the creative menu's item list is drawn, where the Block Painter is a
 * fresh one to take rather than the player's own, so its radius is not shown. The player's own slots shown in the
 * creative menu, the hotbar row and the inventory tab, hold the player's inventory and still show it.
 */
@Mixin(SlotWidget.class)
public abstract class SlotWidgetMixin {
	@Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
	private void iroha$markCreativeSlot(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		PainterIcon.inCreativeList = Minecraft.getInstance().gui.screen() instanceof CreativeModeInventoryScreen
			&& !(((SlotWidget) (Object) this).slot().container instanceof Inventory);
	}

	@Inject(method = "extractWidgetRenderState", at = @At("RETURN"))
	private void iroha$unmarkCreativeSlot(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		PainterIcon.inCreativeList = false;
	}
}
