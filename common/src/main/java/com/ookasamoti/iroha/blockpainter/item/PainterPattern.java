package com.ookasamoti.iroha.blockpainter.item;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.function.IntFunction;
import com.ookasamoti.iroha.compat.ByteBufCodecs;
import com.ookasamoti.iroha.compat.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;

/**
 * How the Block Painter spreads its blocks over the sphere it paints. Each pattern has a workspace of its own: a
 * range of the painter's block slots ({@link #firstSlot} to {@link #firstSlot} + {@link #rows}).
 */
public enum PainterPattern implements StringRepresentable {
	/**
	 * From the clicked block outwards, through the rows from the selected one on.
	 */
	GRADIENT(0, "gradient", 0, 6),
	/**
	 * Each block drawn at random by weight.
	 */
	RANDOM(1, "random", 6, 8),
	/**
	 * A base block sprinkled with small clusters of another.
	 */
	CLUSTERED(2, "clustered", 14, 2);

	public static final Codec<PainterPattern> CODEC = StringRepresentable.fromEnum(PainterPattern::values);
	private static final IntFunction<PainterPattern> BY_ID = ByIdMap.continuous(PainterPattern::id, values(), ByIdMap.OutOfBoundsStrategy.ZERO);
	public static final StreamCodec<ByteBuf, PainterPattern> STREAM_CODEC = ByteBufCodecs.idMapper(BY_ID, PainterPattern::id);

	private final int id;
	private final String name;
	private final int firstSlot;
	private final int rows;

	PainterPattern(final int id, final String name, final int firstSlot, final int rows) {
		this.id = id;
		this.name = name;
		this.firstSlot = firstSlot;
		this.rows = rows;
	}

	public int id() {
		return this.id;
	}

	public int firstSlot() {
		return this.firstSlot;
	}

	public int rows() {
		return this.rows;
	}

	/**
	 * Whether the painter's block slot {@code slot} belongs to this pattern's workspace.
	 */
	public boolean owns(final int slot) {
		return slot >= this.firstSlot && slot < this.firstSlot + this.rows;
	}

	/**
	 * Whether hotkey + wheel moves a selection through the rows.
	 */
	public boolean hasSelection() {
		return this != CLUSTERED;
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
