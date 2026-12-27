package com.ookasamoti.iroha.blockpainter.item;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.function.IntFunction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;

/**
 * How the Block Painter spreads the blocks of its rows over the sphere it paints. Every pattern uses the same rows
 * (see {@link PainterSettings#ROWS}); the weighted ones keep a weight per row of their own.
 */
public enum PainterPattern implements StringRepresentable {
	/**
	 * From the clicked block outwards, from the selected row through the list and back, each band as thick as its
	 * weight; blocks of the rows already in the area are joined up.
	 */
	GRADIENT(0, "gradient", true),
	/**
	 * The shape of the selected row's blocks and those before it already in the area grown, layer by layer, with the
	 * rows after it in turn, each layer as thick as its weight; see {@link PainterGrow}.
	 */
	GROW(3, "grow", true),
	/**
	 * Each block drawn at random by weight.
	 */
	RANDOM(1, "random", true),
	/**
	 * The base rows sprinkled with small clusters of the cluster rows.
	 */
	CLUSTERED(2, "clustered", false);

	public static final Codec<PainterPattern> CODEC = StringRepresentable.fromEnum(PainterPattern::values);
	private static final IntFunction<PainterPattern> BY_ID = ByIdMap.continuous(PainterPattern::id, values(), ByIdMap.OutOfBoundsStrategy.ZERO);
	public static final StreamCodec<ByteBuf, PainterPattern> STREAM_CODEC = ByteBufCodecs.idMapper(BY_ID, PainterPattern::id);

	private final int id;
	private final String name;
	private final boolean weighted;

	PainterPattern(final int id, final String name, final boolean weighted) {
		this.id = id;
		this.name = name;
		this.weighted = weighted;
	}

	/**
	 * The pattern with {@code id}, the first one for an unknown id.
	 */
	public static PainterPattern byId(final int id) {
		return BY_ID.apply(id);
	}

	public int id() {
		return this.id;
	}

	/**
	 * Whether the rows have a weight in this pattern.
	 */
	public boolean weighted() {
		return this.weighted;
	}

	/**
	 * Whether a row is selected (and hotkey + wheel moves the selection): where Gradient starts.
	 */
	public boolean hasSelection() {
		return this == GRADIENT || this == GROW || this == RANDOM;
	}

	/**
	 * Whether the selection also has a way to run, the way it was last moved: the rows after it on that side are
	 * painted, those on the other side not.
	 */
	public boolean hasDirection() {
		return this == GRADIENT || this == GROW;
	}

	public PainterPattern next() {
		return values()[(this.ordinal() + 1) % values().length];
	}

	public String translationKey() {
		return "iroha.block_painter.pattern." + this.name;
	}

	@Override
	public String getSerializedName() {
		return this.name;
	}
}
