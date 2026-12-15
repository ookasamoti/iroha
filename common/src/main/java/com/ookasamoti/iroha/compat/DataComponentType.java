package com.ookasamoti.iroha.compat;

import com.mojang.serialization.Codec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Before Minecraft 1.20.5, which has item data components, a value Iroha keeps on an item, stored in its tag under
 * {@link #key}.
 */
public final class DataComponentType<T> {
	private final String key;
	private final Codec<T> codec;

	public DataComponentType(final String key, final Codec<T> codec) {
		this.key = key;
		this.codec = codec;
	}

	public @Nullable T get(final ItemStack stack) {
		CompoundTag tag = stack.getTag();
		if (tag == null || !tag.contains(this.key)) {
			return null;
		}

		return this.codec.parse(NbtOps.INSTANCE, tag.get(this.key)).result().orElse(null);
	}

	public T getOrDefault(final ItemStack stack, final T fallback) {
		T value = this.get(stack);
		return value == null ? fallback : value;
	}

	public boolean has(final ItemStack stack) {
		CompoundTag tag = stack.getTag();
		return tag != null && tag.contains(this.key);
	}

	public void set(final ItemStack stack, final T value) {
		Tag encoded = this.codec.encodeStart(NbtOps.INSTANCE, value).result().orElse(null);
		if (encoded != null) {
			stack.getOrCreateTag().put(this.key, encoded);
		}
	}

	public void remove(final ItemStack stack) {
		CompoundTag tag = stack.getTag();
		if (tag != null) {
			tag.remove(this.key);
			if (tag.isEmpty()) {
				stack.setTag(null);
			}
		}
	}
}
