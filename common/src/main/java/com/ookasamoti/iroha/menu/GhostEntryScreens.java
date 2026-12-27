package com.ookasamoti.iroha.menu;

import com.ookasamoti.iroha.blockbrush.client.BlockBrushClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;

/**
 * Client only. Screen side of {@link GhostEntryMenu}: a click on a ghost slot with the palette hotkey held, or pick
 * block on it, selects the slot instead of picking its entry up. The selection goes to the server as a menu button, the way the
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

		return select(minecraft, menu, slot, GhostEntryMenu.KEEP_WAY);
	}

	/**
	 * Selects ghost slot {@code slot}, setting the way the selection runs ({@link GhostEntryMenu#KEEP_WAY} and the
	 * like) where the menu has one. Returns false where it is no ghost slot, or an entry is being carried.
	 */
	public static boolean select(final Minecraft minecraft, final GhostEntryMenu menu, final @Nullable Slot slot, final int way) {
		if (slot == null || !menu.isGhostSlot(slot.index) || !menu.getCarried().isEmpty()) {
			return false;
		}

		int button = slot.index + way * menu.slots.size();
		if (menu.clickMenuButton(minecraft.player, button)) {
			minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
		}

		return true;
	}

	/**
	 * Pick block (middle click by default) on a ghost slot selects it, in survival too, where vanilla only clones
	 * in creative. Call from the screen's mouseClicked; returns true when it was taken.
	 */
	public static boolean selectWithPick(final Minecraft minecraft, final GhostEntryMenu menu, final @Nullable Slot slot, final MouseButtonEvent event) {
		return minecraft.options.keyPickItem.matchesMouse(event) && select(minecraft, menu, slot, GhostEntryMenu.KEEP_WAY);
	}

	/**
	 * {@link #selectWithPick} for pick block bound to a key. Call from the screen's keyPressed.
	 */
	public static boolean selectWithPick(final Minecraft minecraft, final GhostEntryMenu menu, final @Nullable Slot slot, final KeyEvent event) {
		return minecraft.options.keyPickItem.matches(event) && select(minecraft, menu, slot, GhostEntryMenu.KEEP_WAY);
	}
}
