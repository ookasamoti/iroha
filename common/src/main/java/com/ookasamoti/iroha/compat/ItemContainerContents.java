package com.ookasamoti.iroha.compat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

/**
 * Before Minecraft 1.20.5, which brings its own, the items of a container kept on an item, slot by slot.
 */
public final class ItemContainerContents {
	public static final ItemContainerContents EMPTY = new ItemContainerContents(List.of());

	private record Slot(int slot, ItemStack item) {
		static final Codec<Slot> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.intRange(0, 255).fieldOf("slot").forGetter(Slot::slot),
			ItemStack.CODEC.fieldOf("item").forGetter(Slot::item)
		).apply(instance, Slot::new));
	}

	public static final Codec<ItemContainerContents> CODEC = Slot.CODEC.listOf().xmap(ItemContainerContents::fromSlots, ItemContainerContents::asSlots);
	public static final StreamCodec<FriendlyByteBuf, ItemContainerContents> STREAM_CODEC = ByteBufCodecs.ITEM_STACK
		.apply(ByteBufCodecs.list(256))
		.map(ItemContainerContents::new, contents -> contents.items);

	/**
	 * Every slot up to the last filled one, empty ones included.
	 */
	private final List<ItemStack> items;

	private ItemContainerContents(final List<ItemStack> items) {
		int size = items.size();
		while (size > 0 && items.get(size - 1).isEmpty()) {
			size--;
		}

		List<ItemStack> copies = new ArrayList<>(size);
		for (int i = 0; i < size; i++) {
			copies.add(items.get(i).copy());
		}

		this.items = copies;
	}

	public static ItemContainerContents fromItems(final List<ItemStack> items) {
		return new ItemContainerContents(items);
	}

	private static ItemContainerContents fromSlots(final List<Slot> slots) {
		int size = 0;
		for (Slot slot : slots) {
			size = Math.max(size, slot.slot() + 1);
		}

		List<ItemStack> items = new ArrayList<>(NonNullList.withSize(size, ItemStack.EMPTY));
		for (Slot slot : slots) {
			items.set(slot.slot(), slot.item());
		}

		return new ItemContainerContents(items);
	}

	private List<Slot> asSlots() {
		List<Slot> slots = new ArrayList<>();
		for (int i = 0; i < this.items.size(); i++) {
			if (!this.items.get(i).isEmpty()) {
				slots.add(new Slot(i, this.items.get(i)));
			}
		}

		return slots;
	}

	/**
	 * Copies the items into {@code target}, slot by slot, as far as it reaches; its other slots are emptied.
	 */
	public void copyInto(final NonNullList<ItemStack> target) {
		for (int i = 0; i < target.size(); i++) {
			target.set(i, i < this.items.size() ? this.items.get(i).copy() : ItemStack.EMPTY);
		}
	}

	@Override
	public boolean equals(final Object other) {
		if (this == other) {
			return true;
		}

		if (!(other instanceof ItemContainerContents contents) || contents.items.size() != this.items.size()) {
			return false;
		}

		for (int i = 0; i < this.items.size(); i++) {
			if (!ItemStack.matches(this.items.get(i), contents.items.get(i))) {
				return false;
			}
		}

		return true;
	}

	@Override
	public int hashCode() {
		int hash = 0;
		for (ItemStack item : this.items) {
			hash = hash * 31 + (item.isEmpty() ? 0 : 31 * item.getItem().hashCode() + item.getCount());
		}

		return hash;
	}
}
