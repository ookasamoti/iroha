package com.ookasamoti.iroha.blockbrush.menu;

import com.ookasamoti.iroha.blockbrush.item.BrushPalette;
import com.ookasamoti.iroha.menu.GhostEntryMenu;
import com.ookasamoti.iroha.registry.IrohaMenus;
import com.ookasamoti.iroha.registry.IrohaDataComponents;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.Container;
import net.minecraft.core.NonNullList;
import com.ookasamoti.iroha.compat.ItemContainerContents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Edits a Block Brush's (or Block Box's) palette. Palette slots are ghost slots (see {@link GhostEntryMenu}): entries
 * move between them like items, a block from the inventory is copied in, hotkey + click selects a slot and the drop
 * key clears it. The player's inventory below works as usual, except that the brush itself cannot be moved while
 * the menu is open.
 */
public class BrushPaletteMenu extends GhostEntryMenu {
	private static final int ROWS = BrushPalette.SIZE / 9;

	private final Container palette;
	/**
	 * The brush being edited; only known on the server, the client just mirrors the slots.
	 */
	private final @Nullable ItemStack brush;

	public BrushPaletteMenu(final int containerId, final Inventory inventory) {
		this(containerId, inventory, new SimpleContainer(BrushPalette.SIZE), null);
	}

	public BrushPaletteMenu(final int containerId, final Inventory inventory, final ItemStack brush) {
		this(containerId, inventory, new PaletteContainer(brush), brush);
	}

	private BrushPaletteMenu(final int containerId, final Inventory inventory, final Container palette, final @Nullable ItemStack brush) {
		super(IrohaMenus.BRUSH_PALETTE, containerId);
		checkContainerSize(palette, BrushPalette.SIZE);
		this.palette = palette;
		this.brush = brush;

		for (int y = 0; y < ROWS; y++) {
			for (int x = 0; x < 9; x++) {
				this.addSlot(new GhostSlot(palette, x + y * 9, 8 + x * 18, 18 + y * 18));
			}
		}

		this.addStandardInventorySlots(inventory, 8, 18 + ROWS * 18 + 13);
	}

	@Override
	protected int ghostSlots() {
		return BrushPalette.SIZE;
	}

	@Override
	protected boolean accepts(final int slot, final ItemStack stack) {
		return BrushPalette.accepts(stack);
	}

	@Override
	protected ItemStack entryOf(final ItemStack stack) {
		return BrushPalette.entry(stack.getItem());
	}

	/**
	 * Shift click in the inventory appends the block to the palette, unless it is there already.
	 */
	@Override
	protected void quickAdd(final ItemStack stack) {
		if (!BrushPalette.accepts(stack)) {
			return;
		}

		BrushPalette current = BrushPalette.EMPTY.withItems(this.paletteItems());
		ItemStack entry = BrushPalette.entry(stack.getItem());
		if (current.indexOf(entry) >= 0) {
			return;
		}

		int slot = current.appendSlot();
		if (slot >= 0) {
			this.palette.setItem(slot, entry);
		}
	}

	private List<ItemStack> paletteItems() {
		List<ItemStack> items = new ArrayList<>(BrushPalette.SIZE);
		for (int slot = 0; slot < BrushPalette.SIZE; slot++) {
			items.add(this.palette.getItem(slot));
		}

		return items;
	}

	@Override
	protected void select(final int slot) {
		if (this.brush != null) {
			IrohaDataComponents.BRUSH_PALETTE.set(this.brush, BrushPalette.of(this.brush).withSelected(slot));
		}
	}

	@Override
	public boolean stillValid(final Player player) {
		return this.brush == null || player.getMainHandItem() == this.brush;
	}

	/**
	 * Server side palette storage that writes every change straight back to the brush.
	 */
	private static class PaletteContainer extends SimpleContainer {
		private final ItemStack brush;

		PaletteContainer(final ItemStack brush) {
			super(initial(BrushPalette.of(brush).contents(), BrushPalette.SIZE));
			this.brush = brush;
		}

		/**
		 * The slots in order; SimpleContainer keeps its own list private here.
		 */
		private NonNullList<ItemStack> contents() {
			NonNullList<ItemStack> items = NonNullList.withSize(this.getContainerSize(), ItemStack.EMPTY);
			for (int slot = 0; slot < items.size(); slot++) {
				items.set(slot, this.getItem(slot));
			}

			return items;
		}

		private static ItemStack[] initial(final ItemContainerContents contents, final int size) {
			NonNullList<ItemStack> items = NonNullList.withSize(size, ItemStack.EMPTY);
			contents.copyInto(items);
			return items.toArray(new ItemStack[0]);
		}

		@Override
		public void setChanged() {
			super.setChanged();
			IrohaDataComponents.BRUSH_PALETTE.set(this.brush, BrushPalette.of(this.brush).withItems(this.contents()));
		}
	}
}
