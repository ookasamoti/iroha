package com.ookasamoti.iroha.blockpainter.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.ookasamoti.iroha.registry.IrohaDataComponents;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.network.FriendlyByteBuf;
import com.ookasamoti.iroha.compat.ByteBufCodecs;
import com.ookasamoti.iroha.compat.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import com.ookasamoti.iroha.compat.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/**
 * Everything the Block Painter remembers. Blocks sit in {@link #SLOTS} slots: each pattern's rows (see
 * {@link PainterPattern#firstSlot}) and then the target list. Like the Block Brush's palette, a slot only refers to a
 * block; nothing is taken from the player.
 *
 * @param gradientSelected the selected Gradient row, where the gradient starts
 * @param randomSelected the selected Random row
 * @param gradientUp whether the gradient runs from the selected row up the list instead of down: the way the
 *                   selection was last moved
 */
public record PainterSettings(
	Options options, ItemContainerContents blocks, int gradientSelected, int randomSelected, boolean gradientUp
) {
	public static final int TARGET_SLOT = 16;
	public static final int TARGETS = 9;
	public static final int SLOTS = TARGET_SLOT + TARGETS;
	/**
	 * Slots that have a weight: every pattern row.
	 */
	public static final int WEIGHTED_SLOTS = TARGET_SLOT;

	public static final PainterSettings DEFAULT = new PainterSettings(Options.DEFAULT, ItemContainerContents.EMPTY, 0, 0, false);
	public static final Codec<PainterSettings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Options.CODEC.optionalFieldOf("options", Options.DEFAULT).forGetter(PainterSettings::options),
		ItemContainerContents.CODEC.optionalFieldOf("blocks", ItemContainerContents.EMPTY).forGetter(PainterSettings::blocks),
		Codec.intRange(0, PainterPattern.GRADIENT.rows() - 1).optionalFieldOf("gradient_selected", 0).forGetter(PainterSettings::gradientSelected),
		Codec.intRange(0, PainterPattern.RANDOM.rows() - 1).optionalFieldOf("random_selected", 0).forGetter(PainterSettings::randomSelected),
		Codec.BOOL.optionalFieldOf("gradient_up", false).forGetter(PainterSettings::gradientUp)
	).apply(instance, PainterSettings::new));
	public static final StreamCodec<FriendlyByteBuf, PainterSettings> STREAM_CODEC = StreamCodec.composite(
		Options.STREAM_CODEC, PainterSettings::options,
		ItemContainerContents.STREAM_CODEC, PainterSettings::blocks,
		ByteBufCodecs.VAR_INT, PainterSettings::gradientSelected,
		ByteBufCodecs.VAR_INT, PainterSettings::randomSelected,
		ByteBufCodecs.BOOL, PainterSettings::gradientUp,
		PainterSettings::new
	);

	public static PainterSettings of(final ItemStack painter) {
		return IrohaDataComponents.PAINTER_SETTINGS.getOrDefault(painter, DEFAULT);
	}

	/**
	 * Whether {@code stack} can be put in a block slot.
	 */
	public static boolean accepts(final ItemStack stack) {
		return stack.getItem() instanceof BlockItem && !(stack.getItem() instanceof BlockPainterItem);
	}

	public NonNullList<ItemStack> items() {
		NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
		this.blocks.copyInto(items);
		return items;
	}

	public static @Nullable Block blockOf(final ItemStack stack) {
		return stack.getItem() instanceof BlockItem blockItem ? blockItem.getBlock() : null;
	}

	public PainterSettings withOptions(final Options options) {
		return new PainterSettings(options, this.blocks, this.gradientSelected, this.randomSelected, this.gradientUp);
	}

	public PainterSettings withItems(final List<ItemStack> items) {
		return new PainterSettings(this.options, ItemContainerContents.fromItems(items), this.gradientSelected, this.randomSelected, this.gradientUp);
	}

	/**
	 * The selected slot of the current pattern, or -1 for a pattern without a selection.
	 */
	public int selectedSlot() {
		return switch (this.options.pattern()) {
			case GRADIENT -> PainterPattern.GRADIENT.firstSlot() + this.gradientSelected;
			case RANDOM -> PainterPattern.RANDOM.firstSlot() + this.randomSelected;
			case CLUSTERED -> -1;
		};
	}

	/**
	 * Selects {@code slot}, a row of the current pattern.
	 */
	public PainterSettings withSelectedSlot(final int slot, final boolean up) {
		PainterPattern pattern = this.options.pattern();
		if (!pattern.hasSelection() || !pattern.owns(slot)) {
			return this;
		}

		int row = slot - pattern.firstSlot();
		return pattern == PainterPattern.GRADIENT
			? new PainterSettings(this.options, this.blocks, row, this.randomSelected, up)
			: new PainterSettings(this.options, this.blocks, this.gradientSelected, row, this.gradientUp);
	}

	/**
	 * Moves the current pattern's selection to the next filled row in {@code direction} (+1 down, -1 up), wrapping
	 * around. In Gradient the direction also becomes the gradient's.
	 */
	public PainterSettings cycle(final int direction) {
		PainterPattern pattern = this.options.pattern();
		if (!pattern.hasSelection()) {
			return this;
		}

		NonNullList<ItemStack> items = this.items();
		int row = this.selectedSlot() - pattern.firstSlot();
		for (int step = 1; step <= pattern.rows(); step++) {
			int next = Math.floorMod(row + step * direction, pattern.rows());
			if (!items.get(pattern.firstSlot() + next).isEmpty()) {
				return this.withSelectedSlot(pattern.firstSlot() + next, direction < 0);
			}
		}

		return this;
	}

	/**
	 * The nearest filled row of the current pattern above ({@code direction} -1) or below (+1) the selected one,
	 * without wrapping around, or -1.
	 */
	public int neighbourSlot(final List<ItemStack> items, final int direction) {
		PainterPattern pattern = this.options.pattern();
		int slot = this.selectedSlot();
		if (slot < 0) {
			return -1;
		}

		for (int next = slot + direction; pattern.owns(next); next += direction) {
			if (!items.get(next).isEmpty()) {
				return next;
			}
		}

		return -1;
	}

	/**
	 * The settings changed by the menu's widgets, which the client sends back as a whole.
	 *
	 * @param weights the weight of each pattern row, 0 to 100
	 * @param noise how far, in blocks, Gradient shifts each block's distance at random. Fractions matter: distances
	 *              are fractional (a diagonal neighbour is 1.41 away), so a smaller noise frays only the blocks
	 *              nearer a band's edge
	 * @param whitelist whether the target list names the only blocks painted over, rather than blocks never painted over
	 * @param blend whether Gradient keeps the blocks of a gradient already there that are nearer its start than the
	 *              new one would make them, instead of painting over them
	 */
	public record Options(
		int radius, PainterPattern pattern, List<Integer> weights, double noise, int clusterMin, int clusterMax, boolean whitelist, boolean blend
	) {
		public static final int MIN_RADIUS = 1;
		public static final int MAX_RADIUS = 30;
		public static final int MAX_WEIGHT = 100;
		public static final double MAX_NOISE = 10.0;
		public static final int MAX_CLUSTER_SIZE = 64;
		public static final Options DEFAULT = new Options(6, PainterPattern.GRADIENT, defaultWeights(), 0.7, 1, 5, false, true);
		public static final Codec<Options> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.intRange(MIN_RADIUS, MAX_RADIUS).optionalFieldOf("radius", DEFAULT.radius).forGetter(Options::radius),
			PainterPattern.CODEC.optionalFieldOf("pattern", DEFAULT.pattern).forGetter(Options::pattern),
			Codec.intRange(0, MAX_WEIGHT).listOf().flatXmap(Options::checkWeights, Options::checkWeights).optionalFieldOf("weights", DEFAULT.weights).forGetter(Options::weights),
			Codec.doubleRange(0.0, MAX_NOISE).optionalFieldOf("noise", DEFAULT.noise).forGetter(Options::noise),
			Codec.intRange(1, MAX_CLUSTER_SIZE).optionalFieldOf("cluster_min", DEFAULT.clusterMin).forGetter(Options::clusterMin),
			Codec.intRange(1, MAX_CLUSTER_SIZE).optionalFieldOf("cluster_max", DEFAULT.clusterMax).forGetter(Options::clusterMax),
			Codec.BOOL.optionalFieldOf("whitelist", DEFAULT.whitelist).forGetter(Options::whitelist),
			Codec.BOOL.optionalFieldOf("blend", DEFAULT.blend).forGetter(Options::blend)
		).apply(instance, Options::new));
		private static final StreamCodec<ByteBuf, List<Integer>> WEIGHTS_CODEC = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(WEIGHTED_SLOTS));
		// Written out, as StreamCodec.composite takes at most six fields here
		public static final StreamCodec<FriendlyByteBuf, Options> STREAM_CODEC = StreamCodec.of(
			(buffer, options) -> {
				ByteBufCodecs.VAR_INT.encode(buffer, options.radius());
				PainterPattern.STREAM_CODEC.encode(buffer, options.pattern());
				WEIGHTS_CODEC.encode(buffer, options.weights());
				ByteBufCodecs.DOUBLE.encode(buffer, options.noise());
				ByteBufCodecs.VAR_INT.encode(buffer, options.clusterMin());
				ByteBufCodecs.VAR_INT.encode(buffer, options.clusterMax());
				ByteBufCodecs.BOOL.encode(buffer, options.whitelist());
				ByteBufCodecs.BOOL.encode(buffer, options.blend());
			},
			buffer -> new Options(
				ByteBufCodecs.VAR_INT.decode(buffer), PainterPattern.STREAM_CODEC.decode(buffer), WEIGHTS_CODEC.decode(buffer),
				ByteBufCodecs.DOUBLE.decode(buffer), ByteBufCodecs.VAR_INT.decode(buffer), ByteBufCodecs.VAR_INT.decode(buffer),
				ByteBufCodecs.BOOL.decode(buffer), ByteBufCodecs.BOOL.decode(buffer)
			)
		);

		private static DataResult<List<Integer>> checkWeights(final List<Integer> weights) {
			return weights.size() == WEIGHTED_SLOTS ? DataResult.success(weights) : DataResult.error(() -> "Expected " + WEIGHTED_SLOTS + " weights, got " + weights.size());
		}

		public Options {
			weights = List.copyOf(weights);
		}

		/**
		 * Every row 12, but Clustered's base 70 and cluster 30.
		 */
		private static List<Integer> defaultWeights() {
			List<Integer> weights = new ArrayList<>(java.util.Collections.nCopies(WEIGHTED_SLOTS, 12));
			weights.set(PainterPattern.CLUSTERED.firstSlot(), 70);
			weights.set(PainterPattern.CLUSTERED.firstSlot() + 1, 30);
			return weights;
		}

		/**
		 * Brings values a client sent into range.
		 */
		public Options sanitized() {
			List<Integer> clampedWeights = new ArrayList<>(WEIGHTED_SLOTS);
			for (int slot = 0; slot < WEIGHTED_SLOTS; slot++) {
				clampedWeights.add(slot < this.weights.size() ? Mth.clamp(this.weights.get(slot), 0, MAX_WEIGHT) : DEFAULT.weights.get(slot));
			}

			int min = Mth.clamp(this.clusterMin, 1, MAX_CLUSTER_SIZE);
			return new Options(
				Mth.clamp(this.radius, MIN_RADIUS, MAX_RADIUS), this.pattern, clampedWeights, Double.isFinite(this.noise) ? Mth.clamp(this.noise, 0.0, MAX_NOISE) : DEFAULT.noise,
				min, Mth.clamp(this.clusterMax, min, MAX_CLUSTER_SIZE), this.whitelist, this.blend
			);
		}

		public int weight(final int slot) {
			return this.weights.get(slot);
		}

		public Options withRadius(final int radius) {
			return new Options(radius, this.pattern, this.weights, this.noise, this.clusterMin, this.clusterMax, this.whitelist, this.blend).sanitized();
		}

		public Options withPattern(final PainterPattern pattern) {
			return new Options(this.radius, pattern, this.weights, this.noise, this.clusterMin, this.clusterMax, this.whitelist, this.blend);
		}

		public Options withWeight(final int slot, final int weight) {
			List<Integer> changed = new ArrayList<>(this.weights);
			changed.set(slot, weight);
			return new Options(this.radius, this.pattern, changed, this.noise, this.clusterMin, this.clusterMax, this.whitelist, this.blend);
		}

		public Options withNoise(final double noise) {
			return new Options(this.radius, this.pattern, this.weights, noise, this.clusterMin, this.clusterMax, this.whitelist, this.blend);
		}

		public Options withClusterSize(final int min, final int max) {
			return new Options(this.radius, this.pattern, this.weights, this.noise, min, max, this.whitelist, this.blend);
		}

		public Options withBlend(final boolean blend) {
			return new Options(this.radius, this.pattern, this.weights, this.noise, this.clusterMin, this.clusterMax, this.whitelist, blend);
		}

		public Options withWhitelist(final boolean whitelist) {
			return new Options(this.radius, this.pattern, this.weights, this.noise, this.clusterMin, this.clusterMax, whitelist, this.blend);
		}
	}
}
