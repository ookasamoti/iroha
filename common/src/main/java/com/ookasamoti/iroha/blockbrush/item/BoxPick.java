package com.ookasamoti.iroha.blockbrush.item;

import com.ookasamoti.iroha.mixin.BlockDisplayAccessor;
import com.ookasamoti.iroha.registry.IrohaDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Pick block with anything but a palette tool or the Block Painter in the main hand: when a Block Box in the
 * inventory holds the picked block, switches to that box and selects the block in it, the way vanilla switches to
 * the slot of an item already in the inventory. This comes before vanilla's own pick block, so the box is taken
 * even when the block's item is in the inventory too. The client looks first and leaves pick block to vanilla when
 * no box holds the block; the server looks again and does the switch.
 */
public final class BoxPick {
	private BoxPick() {
	}

	/**
	 * A Block Box found holding the picked block: its inventory slot and the palette slot of the block.
	 */
	public record Found(int slot, int entry) {
	}

	/**
	 * Finds the first Block Box in the inventory, hotbar first as vanilla looks, holding the entry the Block Box would
	 * pick for {@code state}: one holding exactly that entry, or else one holding the same block in another remembered
	 * state (picking a lit campfire finds an unlit one). Returns null when there is none, or when the player may not
	 * use the Block Box.
	 */
	public static @Nullable Found find(final Player player, final LevelReader level, final BlockPos pos, final BlockState state, final boolean inWorld) {
		if (!player.canUseGameMasterBlocks()) {
			return null;
		}

		ItemStack entry = BlockBoxPlacer.entry(level, pos, state, inWorld);
		if (entry.isEmpty()) {
			return null;
		}

		NonNullList<ItemStack> items = player.getInventory().getNonEquipmentItems();
		for (boolean exact : new boolean[] {true, false}) {
			for (int slot = 0; slot < items.size(); slot++) {
				ItemStack box = items.get(slot);
				if (!(box.getItem() instanceof BlockBoxItem)) {
					continue;
				}

				NonNullList<ItemStack> held = BrushPalette.of(box).items();
				for (int index = 0; index < held.size(); index++) {
					ItemStack candidate = held.get(index);
					if (exact ? ItemStack.isSameItemSameComponents(candidate, entry) : !candidate.isEmpty() && candidate.is(entry.getItem())) {
						return new Found(slot, index);
					}
				}
			}
		}

		return null;
	}

	/**
	 * Server side of pick block on {@code pos}: switches to the Block Box holding the block there.
	 */
	public static void pick(final ServerPlayer player, final BlockPos pos) {
		if (BlockBrushPainter.canReach(player, pos)) {
			switchTo(player, find(player, player.level(), pos, player.level().getBlockState(pos), true));
		}
	}

	/**
	 * Server side of pick block on a block display, such as a color palette's: switches to the Block Box holding the
	 * block it shows.
	 */
	public static void pickDisplay(final ServerPlayer player, final int entityId) {
		if (player.level().getEntity(entityId) instanceof Display.BlockDisplay display && player.isWithinEntityInteractionRange(display, 1.0)) {
			BlockState state = ((BlockDisplayAccessor) display).iroha$getBlockState();
			switchTo(player, find(player, player.level(), display.blockPosition(), state, false));
		}
	}

	/**
	 * Selects the block in the box, then holds the box as vanilla does for a picked item: a hotbar slot is selected,
	 * any other is swapped into the hotbar.
	 */
	private static void switchTo(final ServerPlayer player, final @Nullable Found found) {
		if (found == null) {
			return;
		}

		Inventory inventory = player.getInventory();
		ItemStack box = inventory.getNonEquipmentItems().get(found.slot());
		BrushPalette palette = BrushPalette.of(box).withSelected(found.entry());
		box.set(IrohaDataComponents.BRUSH_PALETTE, palette);
		if (Inventory.isHotbarSlot(found.slot())) {
			inventory.setSelectedSlot(found.slot());
		} else {
			inventory.pickSlot(found.slot());
		}

		player.connection.send(new ClientboundSetHeldSlotPacket(inventory.getSelectedSlot()));
		player.inventoryMenu.broadcastChanges();
		ItemStack selected = palette.selectedItem();
		if (!selected.isEmpty()) {
			player.displayClientMessage(selected.getHoverName(), true);
		}
	}
}
