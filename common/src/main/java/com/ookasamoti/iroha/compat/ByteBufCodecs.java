package com.ookasamoti.iroha.compat;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.IdMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * The stream codecs Iroha's payloads are made of (see {@link StreamCodec}).
 */
public final class ByteBufCodecs {
	public static final StreamCodec<ByteBuf, Boolean> BOOL = StreamCodec.of(ByteBuf::writeBoolean, ByteBuf::readBoolean);
	public static final StreamCodec<ByteBuf, Integer> INT = StreamCodec.of(ByteBuf::writeInt, ByteBuf::readInt);
	public static final StreamCodec<ByteBuf, Double> DOUBLE = StreamCodec.of(ByteBuf::writeDouble, ByteBuf::readDouble);
	public static final StreamCodec<ByteBuf, Integer> VAR_INT = StreamCodec.of(
		(buffer, value) -> friendly(buffer).writeVarInt(value), buffer -> friendly(buffer).readVarInt()
	);
	public static final StreamCodec<ByteBuf, BlockPos> BLOCK_POS = StreamCodec.of(
		(buffer, value) -> friendly(buffer).writeBlockPos(value), buffer -> friendly(buffer).readBlockPos()
	);
	public static final StreamCodec<ByteBuf, Direction> DIRECTION = idMapper(Direction::from3DDataValue, Direction::get3DDataValue);
	public static final StreamCodec<ByteBuf, ResourceLocation> RESOURCE_LOCATION = StreamCodec.of(
		(buffer, value) -> friendly(buffer).writeResourceLocation(value), buffer -> friendly(buffer).readResourceLocation()
	);
	public static final StreamCodec<FriendlyByteBuf, ItemStack> ITEM_STACK = StreamCodec.of(FriendlyByteBuf::writeItem, FriendlyByteBuf::readItem);

	private ByteBufCodecs() {
	}

	private static FriendlyByteBuf friendly(final ByteBuf buffer) {
		return buffer instanceof FriendlyByteBuf friendly ? friendly : new FriendlyByteBuf(buffer);
	}

	public static <T> StreamCodec<ByteBuf, T> idMapper(final IntFunction<T> byId, final ToIntFunction<T> toId) {
		return StreamCodec.of((buffer, value) -> VAR_INT.encode(buffer, toId.applyAsInt(value)), buffer -> byId.apply(VAR_INT.decode(buffer)));
	}

	public static <T> StreamCodec<ByteBuf, T> idMapper(final IdMap<T> map) {
		return idMapper(map::byIdOrThrow, map::getId);
	}

	public static <B extends ByteBuf, V, C extends Collection<V>> StreamCodec.Operation<B, V, C> collection(final IntFunction<C> factory) {
		return codec -> StreamCodec.of((buffer, values) -> {
			VAR_INT.encode(buffer, values.size());
			for (V value : values) {
				codec.encode(buffer, value);
			}
		}, buffer -> {
			int size = VAR_INT.decode(buffer);
			C values = factory.apply(Math.min(size, 65536));
			for (int i = 0; i < size; i++) {
				values.add(codec.decode(buffer));
			}

			return values;
		});
	}

	/**
	 * A list of at most {@code maxSize} values; a longer one is refused when read.
	 */
	public static <B extends ByteBuf, V> StreamCodec.Operation<B, V, List<V>> list(final int maxSize) {
		return codec -> StreamCodec.of((buffer, values) -> {
			if (values.size() > maxSize) {
				throw new IllegalArgumentException("List too long: " + values.size() + " > " + maxSize);
			}

			VAR_INT.encode(buffer, values.size());
			for (V value : values) {
				codec.encode(buffer, value);
			}
		}, buffer -> {
			int size = VAR_INT.decode(buffer);
			if (size > maxSize) {
				throw new IllegalArgumentException("List too long: " + size + " > " + maxSize);
			}

			List<V> values = new ArrayList<>(size);
			for (int i = 0; i < size; i++) {
				values.add(codec.decode(buffer));
			}

			return values;
		});
	}
}
