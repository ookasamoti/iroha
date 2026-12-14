package com.ookasamoti.iroha.blockpainter.menu;

import com.ookasamoti.iroha.blockpainter.item.PainterPattern;
import com.ookasamoti.iroha.blockpainter.item.PainterSettings;
import com.ookasamoti.iroha.registry.IrohaDataComponents;
import com.ookasamoti.iroha.registry.IrohaMenus;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Edits a Block Painter's blocks: the rows of each pattern, of which only the current pattern's are shown, and the
 * target list. Like the Block Brush's palette they are ghost slots: clicking one with a block copies it in, clicking
 * a row with an empty cursor selects it and the drop key clears it. The widgets of the menu (radius, pattern,
 * weights, ...) are not slots; the screen sends them on its own (see BlockPainterScreen).
 */
public class BlockPainterMenu extends AbstractContainerMenu {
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
			this.addSlot(new GhostSlot(blocks, PainterSettings.TARGET_SLOT + target, TARGET_X + target * 18, TARGET_Y));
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
	public void clicked(final int slotIndex, final int buttonNum, final ContainerInput containerInput, final Player player) {
		if (slotIndex >= 0 && slotIndex < PainterSettings.SLOTS) {
			this.clickBlock(this.slots.get(slotIndex), buttonNum, containerInput, player);
			return;
		}

		if (this.isPainterSlot(slotIndex, player) || containerInput == ContainerInput.SWAP && buttonNum == player.getInventory().getSelectedSlot()) {
			return;
		}

		if (containerInput == ContainerInput.QUICK_MOVE && slotIndex >= 0) {
			this.addToRows(this.slots.get(slotIndex).getItem());
			return;
		}

		super.clicked(slotIndex, buttonNum, containerInput, player);
	}

	private void clickBlock(final Slot slot, final int buttonNum, final ContainerInput containerInput, final Player player) {
		if (!slot.isActive()) {
			return;
		}

		switch (containerInput) {
			case THROW -> slot.set(ItemStack.EMPTY);
			case PICKUP, QUICK_MOVE -> {
				ItemStack carried = this.getCarried();
				if (PainterSettings.accepts(carried)) {
					slot.set(new ItemStack(carried.getItem()));
				} else if (carried.isEmpty() && slot.hasItem()) {
					this.select(slot.getContainerSlot());
				}
			}
			// Number keys copy the block from that hotbar slot (or the off hand) into the hovered slot
			case SWAP -> {
				ItemStack source = player.getInventory().getItem(buttonNum);
				if (PainterSettings.accepts(source)) {
					slot.set(new ItemStack(source.getItem()));
				}
			}
			default -> {
			}
		}
	}

	/**
	 * Shift click in the inventory: copies the block into the first empty row of the current pattern.
	 */
	private void addToRows(final ItemStack stack) {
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

	private void select(final int slot) {
		if (this.painter != null) {
			// The gradient keeps its direction; only the wheel turns it
			PainterSettings settings = PainterSettings.of(this.painter);
			this.painter.set(IrohaDataComponents.PAINTER_SETTINGS, settings.withSelectedSlot(slot, settings.gradientUp()));
		}
	}

	private boolean isPainterSlot(final int slotIndex, final Player player) {
		if (slotIndex < 0 || slotIndex >= this.slots.size()) {
			return false;
		}

		Slot slot = this.slots.get(slotIndex);
		return slot.container == player.getInventory() && slot.getContainerSlot() == player.getInventory().getSelectedSlot();
	}

	@Override
	public boolean canTakeItemForPickAll(final ItemStack carried, final Slot target) {
		return !(target instanceof GhostSlot) && super.canTakeItemForPickAll(carried, target);
	}

	@Override
	public boolean canDragTo(final Slot slot) {
		return !(slot instanceof GhostSlot) && super.canDragTo(slot);
	}

	@Override
	public ItemStack quickMoveStack(final Player player, final int slotIndex) {
		// Shift clicks are handled in clicked(), nothing ever moves between the painter and the inventory
		return ItemStack.EMPTY;
	}

	@Override
	public boolean stillValid(final Player player) {
		return this.painter == null || player.getMainHandItem() == this.painter;
	}

	private class GhostSlot extends Slot {
		GhostSlot(final Container container, final int slot, final int x, final int y) {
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
	 * A pattern row, shown only while its pattern is the current one.
	 */
	private class RowSlot extends GhostSlot {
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
			super(PainterSettings.SLOTS);
			this.painter = painter;
			PainterSettings.of(painter).blocks().copyInto(this.getItems());
		}

		@Override
		public void setChanged() {
			super.setChanged();
			this.painter.set(IrohaDataComponents.PAINTER_SETTINGS, PainterSettings.of(this.painter).withItems(this.getItems()));
		}
	}
}
