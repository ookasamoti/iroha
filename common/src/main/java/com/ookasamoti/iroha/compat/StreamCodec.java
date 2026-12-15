package com.ookasamoti.iroha.compat;

import java.util.function.Function;

/**
 * Before Minecraft 1.20.5, which brings its own, a way to write a value to a buffer and read it back, shaped like the
 * later one so the payloads read the same on every version.
 */
public interface StreamCodec<B, V> {
	V decode(B buffer);

	void encode(B buffer, V value);

	static <B, V> StreamCodec<B, V> of(final Encoder<B, V> encoder, final Decoder<B, V> decoder) {
		return new StreamCodec<>() {
			@Override
			public V decode(final B buffer) {
				return decoder.decode(buffer);
			}

			@Override
			public void encode(final B buffer, final V value) {
				encoder.encode(buffer, value);
			}
		};
	}

	static <B, V> StreamCodec<B, V> unit(final V value) {
		return of((buffer, written) -> {
		}, buffer -> value);
	}

	default <O> StreamCodec<B, O> map(final Function<? super V, ? extends O> to, final Function<? super O, ? extends V> from) {
		StreamCodec<B, V> self = this;
		return of((buffer, value) -> self.encode(buffer, from.apply(value)), buffer -> to.apply(self.decode(buffer)));
	}

	default <O> StreamCodec<B, O> apply(final Operation<B, V, O> operation) {
		return operation.apply(this);
	}

	static <B, C, T1> StreamCodec<B, C> composite(
		final StreamCodec<? super B, T1> codec1, final Function<C, T1> getter1,
		final Function<T1, C> factory
	) {
		return of((buffer, value) -> codec1.encode(buffer, getter1.apply(value)), buffer -> factory.apply(codec1.decode(buffer)));
	}

	static <B, C, T1, T2> StreamCodec<B, C> composite(
		final StreamCodec<? super B, T1> codec1, final Function<C, T1> getter1,
		final StreamCodec<? super B, T2> codec2, final Function<C, T2> getter2,
		final Function2<T1, T2, C> factory
	) {
		return of((buffer, value) -> {
			codec1.encode(buffer, getter1.apply(value));
			codec2.encode(buffer, getter2.apply(value));
		}, buffer -> factory.apply(codec1.decode(buffer), codec2.decode(buffer)));
	}

	static <B, C, T1, T2, T3> StreamCodec<B, C> composite(
		final StreamCodec<? super B, T1> codec1, final Function<C, T1> getter1,
		final StreamCodec<? super B, T2> codec2, final Function<C, T2> getter2,
		final StreamCodec<? super B, T3> codec3, final Function<C, T3> getter3,
		final Function3<T1, T2, T3, C> factory
	) {
		return of((buffer, value) -> {
			codec1.encode(buffer, getter1.apply(value));
			codec2.encode(buffer, getter2.apply(value));
			codec3.encode(buffer, getter3.apply(value));
		}, buffer -> factory.apply(codec1.decode(buffer), codec2.decode(buffer), codec3.decode(buffer)));
	}

	static <B, C, T1, T2, T3, T4> StreamCodec<B, C> composite(
		final StreamCodec<? super B, T1> codec1, final Function<C, T1> getter1,
		final StreamCodec<? super B, T2> codec2, final Function<C, T2> getter2,
		final StreamCodec<? super B, T3> codec3, final Function<C, T3> getter3,
		final StreamCodec<? super B, T4> codec4, final Function<C, T4> getter4,
		final Function4<T1, T2, T3, T4, C> factory
	) {
		return of((buffer, value) -> {
			codec1.encode(buffer, getter1.apply(value));
			codec2.encode(buffer, getter2.apply(value));
			codec3.encode(buffer, getter3.apply(value));
			codec4.encode(buffer, getter4.apply(value));
		}, buffer -> factory.apply(codec1.decode(buffer), codec2.decode(buffer), codec3.decode(buffer), codec4.decode(buffer)));
	}

	static <B, C, T1, T2, T3, T4, T5> StreamCodec<B, C> composite(
		final StreamCodec<? super B, T1> codec1, final Function<C, T1> getter1,
		final StreamCodec<? super B, T2> codec2, final Function<C, T2> getter2,
		final StreamCodec<? super B, T3> codec3, final Function<C, T3> getter3,
		final StreamCodec<? super B, T4> codec4, final Function<C, T4> getter4,
		final StreamCodec<? super B, T5> codec5, final Function<C, T5> getter5,
		final Function5<T1, T2, T3, T4, T5, C> factory
	) {
		return of((buffer, value) -> {
			codec1.encode(buffer, getter1.apply(value));
			codec2.encode(buffer, getter2.apply(value));
			codec3.encode(buffer, getter3.apply(value));
			codec4.encode(buffer, getter4.apply(value));
			codec5.encode(buffer, getter5.apply(value));
		}, buffer -> factory.apply(codec1.decode(buffer), codec2.decode(buffer), codec3.decode(buffer), codec4.decode(buffer), codec5.decode(buffer)));
	}

	static <B, C, T1, T2, T3, T4, T5, T6> StreamCodec<B, C> composite(
		final StreamCodec<? super B, T1> codec1, final Function<C, T1> getter1,
		final StreamCodec<? super B, T2> codec2, final Function<C, T2> getter2,
		final StreamCodec<? super B, T3> codec3, final Function<C, T3> getter3,
		final StreamCodec<? super B, T4> codec4, final Function<C, T4> getter4,
		final StreamCodec<? super B, T5> codec5, final Function<C, T5> getter5,
		final StreamCodec<? super B, T6> codec6, final Function<C, T6> getter6,
		final Function6<T1, T2, T3, T4, T5, T6, C> factory
	) {
		return of((buffer, value) -> {
			codec1.encode(buffer, getter1.apply(value));
			codec2.encode(buffer, getter2.apply(value));
			codec3.encode(buffer, getter3.apply(value));
			codec4.encode(buffer, getter4.apply(value));
			codec5.encode(buffer, getter5.apply(value));
			codec6.encode(buffer, getter6.apply(value));
		}, buffer -> factory.apply(
			codec1.decode(buffer), codec2.decode(buffer), codec3.decode(buffer), codec4.decode(buffer), codec5.decode(buffer), codec6.decode(buffer)
		));
	}

	@FunctionalInterface
	interface Encoder<B, V> {
		void encode(B buffer, V value);
	}

	@FunctionalInterface
	interface Decoder<B, V> {
		V decode(B buffer);
	}

	/**
	 * Turns a codec into another, as {@link ByteBufCodecs#list} does.
	 */
	@FunctionalInterface
	interface Operation<B, S, T> {
		StreamCodec<B, T> apply(StreamCodec<B, S> codec);
	}

	@FunctionalInterface
	interface Function2<T1, T2, R> {
		R apply(T1 t1, T2 t2);
	}

	@FunctionalInterface
	interface Function3<T1, T2, T3, R> {
		R apply(T1 t1, T2 t2, T3 t3);
	}

	@FunctionalInterface
	interface Function4<T1, T2, T3, T4, R> {
		R apply(T1 t1, T2 t2, T3 t3, T4 t4);
	}

	@FunctionalInterface
	interface Function5<T1, T2, T3, T4, T5, R> {
		R apply(T1 t1, T2 t2, T3 t3, T4 t4, T5 t5);
	}

	@FunctionalInterface
	interface Function6<T1, T2, T3, T4, T5, T6, R> {
		R apply(T1 t1, T2 t2, T3 t3, T4 t4, T5 t5, T6 t6);
	}
}
