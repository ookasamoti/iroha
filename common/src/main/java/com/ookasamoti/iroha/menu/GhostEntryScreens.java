package com.ookasamoti.iroha.menu;

import com.ookasamoti.iroha.blockbrush.client.BlockBrushClient;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;

/**
 * Client only. Screen side of {@link GhostEntryMenu}: a click on a ghost slot with the palette hotkey held selects
 * the slot instead of picking its entry up. The selection goes to the server as a menu button, the way the
 * enchanting table sends its choice.
 */
public final class GhostEntryScreens {
	private GhostEntryScreens() {
	}

	/**
	 * Call from the screen's slotClicked; returns true when the click was taken as a selection.
	 */
	public static boolean selectWithHotkey(final Minecraft minecraft, final GhostEntryMenu menu, final @Nullable Slot slot, final ContainerInput containerInput) {
		if (slot == null || containerInput != ContainerInput.PICKUP || !menu.isGhostSlot(slot.index)
			|| !menu.getCarried().isEmpty() || !HeldKeys.isHeld(BlockBrushClient.PALETTE_KEY)) {
			return false;
		}

		if (menu.clickMenuButton(minecraft.player, slot.index)) {
			minecraft.gameMode.handleInventoryButtonClick(menu.containerId, slot.index);
		}

		return true;
	}
}
