package com.ookasamoti.iroha.menu;

import com.ookasamoti.iroha.registry.IrohaDataComponents;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * A menu whose first slots hold "ghost" entries: references to blocks, never real items. The Block Brush / Block
 * Box palette and the Block Painter's rows and target list are such slots.
 * <ul>
 *   <li>clicking a filled ghost slot picks its entry up on the cursor, like an item; clicking another ghost slot puts
 *   it there, swapping with what was there. Letting go of it outside the window deletes it</li>
 *   <li>clicking a ghost slot with a block from the inventory copies the block in, the inventory keeps it</li>
 *   <li>the hotkey + click selects a slot instead (see GhostEntryScreens); the drop key clears one</li>
 * </ul>
 * An entry on the cursor carries the {@code iroha:ghost_entry} marker. It is never let into the inventory: a click
 * on the inventory with it does nothing, and closing the menu puts it back where it came from.
 */
public abstract class GhostEntryMenu extends AbstractContainerMenu {
	/**
	 * The slot the entry on the cursor was picked up from, to put it back if the menu closes; -1 for none.
	 */
	private int pickedFrom = -1;

	protected GhostEntryMenu(final @Nullable MenuType<?> menuType, final int containerId) {
		super(menuType, containerId);
	}

	/**
	 * How many slots, from the first, are ghost slots.
	 */
	protected abstract int ghostSlots();

	/**
	 * Whether {@code stack}, a real item, can be copied into ghost slot {@code slot}.
	 */
	protected abstract boolean accepts(int slot, ItemStack stack);

	/**
	 * The entry a real item becomes when copied in (a single item without the parts the entry does not keep).
	 */
	protected abstract ItemStack entryOf(ItemStack stack);

	/**
	 * Selects ghost slot {@code slot} (hotkey + click, or pick block), if selecting means anything for it.
	 */
	protected abstract void select(int slot);

	/**
	 * How a selection may also set which way it runs: kept, up the list or down it (pick block dragged up or down;
	 * see GhostEntryScreens#select). A menu button carries it as a multiple of the slot count.
	 */
	public static final int KEEP_WAY = 0;
	public static final int WAY_UP = 1;
	public static final int WAY_DOWN = 2;

	/**
	 * {@link #select(int)}, also setting the way it runs, for the menus where it has one.
	 */
	protected void select(final int slot, final int way) {
		this.select(slot);
	}

	/**
	 * Shift click on an inventory slot holding {@code stack}.
	 */
	protected abstract void quickAdd(ItemStack stack);

	public boolean isGhostSlot(final int slotIndex) {
		return slotIndex >= 0 && slotIndex < this.ghostSlots();
	}

	public static boolean isGhost(final ItemStack stack) {
		return IrohaDataComponents.GHOST_ENTRY.has(stack);
	}

	@Override
	public void clicked(final int slotIndex, final int buttonNum, final ClickType containerInput, final Player player) {
		if (this.isGhostSlot(slotIndex)) {
			this.clickGhost(this.slots.get(slotIndex), buttonNum, containerInput, player);
			return;
		}

		if (isGhost(this.getCarried())) {
			// Outside the window deletes the entry; nowhere else takes it
			if (slotIndex == SLOT_CLICKED_OUTSIDE && containerInput == ClickType.PICKUP) {
				this.setCarried(ItemStack.EMPTY);
				this.pickedFrom = -1;
			}

			return;
		}

		if (this.isOwnToolSlot(slotIndex, player) || containerInput == ClickType.SWAP && buttonNum == player.getInventory().selected) {
			return;
		}

		if (containerInput == ClickType.QUICK_MOVE && slotIndex >= 0) {
			this.quickAdd(this.slots.get(slotIndex).getItem());
			return;
		}

		super.clicked(slotIndex, buttonNum, containerInput, player);
	}

	private void clickGhost(final Slot slot, final int buttonNum, final ClickType containerInput, final Player player) {
		if (!slot.isActive()) {
			return;
		}

		int index = slot.getContainerSlot();
		ItemStack carried = this.getCarried();
		switch (containerInput) {
			case THROW -> {
				if (carried.isEmpty()) {
					slot.set(ItemStack.EMPTY);
				}
			}
			case PICKUP, QUICK_MOVE -> {
				if (isGhost(carried)) {
					// Put the entry down, picking up what was there
					ItemStack entry = carried.copy();
					IrohaDataComponents.GHOST_ENTRY.remove(entry);
					ItemStack previous = slot.getItem();
					slot.set(entry);
					this.setCarried(previous.isEmpty() ? ItemStack.EMPTY : asGhost(previous));
					this.pickedFrom = previous.isEmpty() ? -1 : index;
				} else if (!carried.isEmpty()) {
					if (this.accepts(index, carried)) {
						slot.set(this.entryOf(carried));
					}
				} else if (slot.hasItem()) {
					this.setCarried(asGhost(slot.getItem()));
					slot.set(ItemStack.EMPTY);
					this.pickedFrom = index;
				}
			}
			// Number keys copy the block from that hotbar slot (or the off hand) into the hovered slot
			case SWAP -> {
				ItemStack source = player.getInventory().getItem(buttonNum);
				if (carried.isEmpty() && this.accepts(index, source)) {
					slot.set(this.entryOf(source));
				}
			}
			default -> {
			}
		}
	}

	private static ItemStack asGhost(final ItemStack entry) {
		ItemStack ghost = entry.copyWithCount(1);
		IrohaDataComponents.GHOST_ENTRY.set(ghost, Unit.INSTANCE);
		return ghost;
	}

	/**
	 * Hotkey + click or pick block on a ghost slot, sent by the screen as a menu button (see GhostEntryScreens): the
	 * slot's index, plus the way the selection runs (see {@link #KEEP_WAY}) times the slot count.
	 */
	@Override
	public boolean clickMenuButton(final Player player, final int buttonId) {
		int index = buttonId % this.slots.size();
		int way = buttonId / this.slots.size();
		if (buttonId >= 0 && way <= WAY_DOWN && this.isGhostSlot(index) && this.slots.get(index).isActive() && this.slots.get(index).hasItem()) {
			this.select(this.slots.get(index).getContainerSlot(), way);
			return true;
		}

		return false;
	}

	/**
	 * Whether {@code slotIndex} is the inventory slot holding the tool being edited, which must not move.
	 */
	private boolean isOwnToolSlot(final int slotIndex, final Player player) {
		if (slotIndex < 0 || slotIndex >= this.slots.size()) {
			return false;
		}

		Slot slot = this.slots.get(slotIndex);
		return slot.container == player.getInventory() && slot.getContainerSlot() == player.getInventory().selected;
	}

	@Override
	public void removed(final Player player) {
		ItemStack carried = this.getCarried();
		if (isGhost(carried)) {
			// Back where it came from, or the first free ghost slot; never into the inventory
			this.setCarried(ItemStack.EMPTY);
			ItemStack entry = carried.copy();
			IrohaDataComponents.GHOST_ENTRY.remove(entry);
			if (this.pickedFrom >= 0 && !this.slots.get(this.pickedFrom).hasItem()) {
				this.slots.get(this.pickedFrom).set(entry);
			} else {
				for (int slot = 0; slot < this.ghostSlots(); slot++) {
					if (this.slots.get(slot).isActive() && !this.slots.get(slot).hasItem()) {
						this.slots.get(slot).set(entry);
						break;
					}
				}
			}
		}

		super.removed(player);
	}

	@Override
	public boolean canTakeItemForPickAll(final ItemStack carried, final Slot target) {
		return !isGhost(carried) && !this.isGhostSlot(target.index) && super.canTakeItemForPickAll(carried, target);
	}

	@Override
	public boolean canDragTo(final Slot slot) {
		return !isGhost(this.getCarried()) && !this.isGhostSlot(slot.index) && super.canDragTo(slot);
	}

	@Override
	public ItemStack quickMoveStack(final Player player, final int slotIndex) {
		// Shift clicks are handled in clicked(), nothing ever moves between the ghost slots and the inventory
		return ItemStack.EMPTY;
	}

	/**
	 * A ghost slot: nothing can be put in or taken out the vanilla way, the menu handles every click on it.
	 */
	public static class GhostSlot extends Slot {
		public GhostSlot(final net.minecraft.world.Container container, final int slot, final int x, final int y) {
			super(container, slot, x, y);
		}

		@Override
		public boolean mayPlace(final ItemStack itemStack) {
			return false;
		}

		@Override
		public boolean mayPickup(final Player player) {
			return false;
		}
	}

	/**
	 * The player's inventory, three rows from (x, y), and the hotbar below them.
	 */
	protected void addStandardInventorySlots(final Inventory inventory, final int x, final int y) {
		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 9; column++) {
				this.addSlot(new Slot(inventory, column + row * 9 + 9, x + column * 18, y + row * 18));
			}
		}

		for (int column = 0; column < 9; column++) {
			this.addSlot(new Slot(inventory, column, x + column * 18, y + 58));
		}
	}
}
