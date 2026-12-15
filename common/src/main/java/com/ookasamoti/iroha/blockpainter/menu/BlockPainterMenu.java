package com.ookasamoti.iroha.blockpainter.menu;

import com.ookasamoti.iroha.blockpainter.item.PainterPattern;
import com.ookasamoti.iroha.blockpainter.item.PainterSettings;
import com.ookasamoti.iroha.menu.GhostEntryMenu;
import com.ookasamoti.iroha.registry.IrohaDataComponents;
import com.ookasamoti.iroha.registry.IrohaMenus;
import net.minecraft.world.Container;
import net.minecraft.core.NonNullList;
import com.ookasamoti.iroha.compat.ItemContainerContents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Edits a Block Painter's blocks: the rows of each pattern, of which only the current pattern's are shown, and the
 * target list. Like the Block Brush's palette they are ghost slots (see {@link GhostEntryMenu}): entries move
 * between them like items, a block from the inventory is copied in, hotkey + click selects a row and the drop key
 * clears a slot. The widgets of the menu (radius, pattern,
 * weights, ...) are not slots; the screen sends them on its own (see BlockPainterScreen).
 */
public class BlockPainterMenu extends GhostEntryMenu {
	/**
	 * Where the rows start, and how far apart they are, in the screen's coordinates.
	 */
	public static final int ROW_X = 1;
	public static final int ROW_Y = 73;
	public static final int ROW_HEIGHT = 20;
	public static final int TARGET_X = 119;
	public static final int TARGET_Y = 97;
	public static final int INVENTORY_X = 119;
	public static final int INVENTORY_Y = 131;

	private final Container blocks;
	private final Player player;
	/**
	 * The painter being edited; only known on the server, the client just mirrors the slots.
	 */
	private final @Nullable ItemStack painter;

	public BlockPainterMenu(final int containerId, final Inventory inventory) {
		this(containerId, inventory, new SimpleContainer(PainterSettings.SLOTS), null);
	}

	public BlockPainterMenu(final int containerId, final Inventory inventory, final ItemStack painter) {
		this(containerId, inventory, new BlocksContainer(painter), painter);
	}

	private BlockPainterMenu(final int containerId, final Inventory inventory, final Container blocks, final @Nullable ItemStack painter) {
		super(IrohaMenus.BLOCK_PAINTER, containerId);
		checkContainerSize(blocks, PainterSettings.SLOTS);
		this.blocks = blocks;
		this.player = inventory.player;
		this.painter = painter;

		for (PainterPattern pattern : PainterPattern.values()) {
			for (int row = 0; row < pattern.rows(); row++) {
				this.addSlot(new RowSlot(blocks, pattern.firstSlot() + row, ROW_X, ROW_Y + row * ROW_HEIGHT, pattern));
			}
		}

		for (int target = 0; target < PainterSettings.TARGETS; target++) {
			this.addSlot(new GhostEntryMenu.GhostSlot(blocks, PainterSettings.TARGET_SLOT + target, TARGET_X + target * 18, TARGET_Y));
		}

		this.addStandardInventorySlots(inventory, INVENTORY_X, INVENTORY_Y);
	}

	/**
	 * The settings of the painter in the player's hand. On the client the screen applies its changes there right
	 * away, so switching the pattern shows the new rows without waiting for the server.
	 */
	public PainterSettings settings() {
		return PainterSettings.of(this.player.getMainHandItem());
	}

	@Override
	protected int ghostSlots() {
		return PainterSettings.SLOTS;
	}

	@Override
	protected boolean accepts(final int slot, final ItemStack stack) {
		return PainterSettings.accepts(stack);
	}

	@Override
	protected ItemStack entryOf(final ItemStack stack) {
		return new ItemStack(stack.getItem());
	}

	/**
	 * Shift click in the inventory: copies the block into the first empty row of the current pattern.
	 */
	@Override
	protected void quickAdd(final ItemStack stack) {
		if (!PainterSettings.accepts(stack)) {
			return;
		}

		PainterPattern pattern = this.settings().options().pattern();
		for (int slot = pattern.firstSlot(); slot < pattern.firstSlot() + pattern.rows(); slot++) {
			if (this.blocks.getItem(slot).isEmpty()) {
				this.blocks.setItem(slot, new ItemStack(stack.getItem()));
				return;
			}
		}
	}

	@Override
	protected void select(final int slot) {
		if (this.painter != null) {
			// The gradient keeps its direction; only the wheel turns it
			PainterSettings settings = PainterSettings.of(this.painter);
			IrohaDataComponents.PAINTER_SETTINGS.set(this.painter, settings.withSelectedSlot(slot, settings.gradientUp()));
		}
	}

	@Override
	public boolean stillValid(final Player player) {
		return this.painter == null || player.getMainHandItem() == this.painter;
	}

	/**
	 * A pattern row, shown only while its pattern is the current one.
	 */
	private class RowSlot extends GhostEntryMenu.GhostSlot {
		private final PainterPattern pattern;

		RowSlot(final Container container, final int slot, final int x, final int y, final PainterPattern pattern) {
			super(container, slot, x, y);
			this.pattern = pattern;
		}

		@Override
		public boolean isActive() {
			return BlockPainterMenu.this.settings().options().pattern() == this.pattern;
		}
	}

	/**
	 * Server side storage that writes every change straight back to the painter.
	 */
	private static class BlocksContainer extends SimpleContainer {
		private final ItemStack painter;

		BlocksContainer(final ItemStack painter) {
			super(initial(PainterSettings.of(painter).blocks(), PainterSettings.SLOTS));
			this.painter = painter;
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
			IrohaDataComponents.PAINTER_SETTINGS.set(this.painter, PainterSettings.of(this.painter).withItems(this.contents()));
		}
	}
}
