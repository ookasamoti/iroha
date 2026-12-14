package com.ookasamoti.iroha.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.ookasamoti.iroha.blockbrush.client.BlockBrushClient;
import net.minecraft.client.MouseHandler;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Hotkey + wheel cycles the Block Brush / Block Box palette instead of the hotbar. Fabric API's hotbar scroll event
 * does the same, but this works on every loader.
 */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@WrapWithCondition(
		method = "onScroll",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;setSelectedSlot(I)V")
	)
	private boolean iroha$cyclePalette(final Inventory inventory, final int newSlot) {
		return BlockBrushClient.onHotbarScroll(inventory.getSelectedSlot(), newSlot);
	}
}
