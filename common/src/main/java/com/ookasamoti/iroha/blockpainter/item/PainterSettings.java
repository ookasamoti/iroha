package com.ookasamoti.iroha.blockpainter.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.ookasamoti.iroha.registry.IrohaDataComponents;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/**
 * Everything the Block Painter remembers. Blocks sit in {@link #SLOTS} slots: the {@link #ROWS} rows every pattern
 * paints with, then the target list. Like the Block Brush's palette, a slot only refers to a block; nothing is taken
 * from the player.
 *
 * @param selected the selected row, where Gradient starts
 * @param gradientUp whether the gradient runs from the selected row up the list instead of down: the way the
 *                   selection was last moved
 */
public record PainterSettings(Options options, ItemContainerContents blocks, int selected, boolean gradientUp) {
	public static final int ROWS = 9;
	public static final int TARGET_SLOT = ROWS;
	public static final int TARGETS = 9;
	public static final int SLOTS = TARGET_SLOT + TARGETS;

	public static final PainterSettings DEFAULT = new PainterSettings(Options.DEFAULT, ItemContainerContents.EMPTY, 0, false);
	public static final Codec<PainterSettings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Options.CODEC.optionalFieldOf("options", Options.DEFAULT).forGetter(PainterSettings::options),
		ItemContainerContents.CODEC.optionalFieldOf("rows").forGetter(settings -> Optional.of(settings.blocks())),
		Legacy.CODEC.forGetter(settings -> Legacy.NONE),
		Codec.intRange(0, ROWS - 1).optionalFieldOf("selected").forGetter(settings -> Optional.of(settings.selected())),
		Codec.BOOL.optionalFieldOf("gradient_up", false).forGetter(PainterSettings::gradientUp)
	).apply(instance, (options, rows, legacy, selected, gradientUp) -> new PainterSettings(
		options, rows.orElseGet(legacy::rows), selected.orElse(legacy.gradientSelected()), gradientUp
	)));
	public static final StreamCodec<RegistryFriendlyByteBuf, PainterSettings> STREAM_CODEC = StreamCodec.composite(
		Options.STREAM_CODEC, PainterSettings::options,
		ItemContainerContents.STREAM_CODEC, PainterSettings::blocks,
		ByteBufCodecs.VAR_INT, PainterSettings::selected,
		ByteBufCodecs.BOOL, PainterSettings::gradientUp,
		PainterSettings::new
	);

	/**
	 * What painters saved before the rows were shared kept instead: a range of slots for each pattern's rows (Gradient
	 * 0 to 5, Random 6 to 13, Clustered 14 and 15) and the target list from slot 16. They keep their Gradient rows and
	 * their target list. Only read, never written.
	 */
	private record Legacy(Optional<ItemContainerContents> blocks, int gradientSelected) {
		static final Legacy NONE = new Legacy(Optional.empty(), 0);
		static final int GRADIENT_ROWS = 6;
		static final int TARGET_SLOT = 16;
		static final int SLOTS = TARGET_SLOT + TARGETS;
		static final com.mojang.serialization.MapCodec<Legacy> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			ItemContainerContents.CODEC.optionalFieldOf("blocks").forGetter(Legacy::blocks),
			Codec.INT.optionalFieldOf("gradient_selected", 0).forGetter(Legacy::gradientSelected)
		).apply(instance, Legacy::new));

		ItemContainerContents rows() {
			if (this.blocks.isEmpty()) {
				return ItemContainerContents.EMPTY;
			}

			NonNullList<ItemStack> old = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
			this.blocks.get().copyInto(old);
			NonNullList<ItemStack> items = NonNullList.withSize(PainterSettings.SLOTS, ItemStack.EMPTY);
			for (int row = 0; row < GRADIENT_ROWS; row++) {
				items.set(row, old.get(row));
			}

			for (int target = 0; target < TARGETS; target++) {
				items.set(PainterSettings.TARGET_SLOT + target, old.get(TARGET_SLOT + target));
			}

			return ItemContainerContents.fromItems(items);
		}

		@Override
		public int gradientSelected() {
			return Math.clamp(this.gradientSelected, 0, GRADIENT_ROWS - 1);
		}
	}

	public static PainterSettings of(final ItemStack painter) {
		return painter.getOrDefault(IrohaDataComponents.PAINTER_SETTINGS, DEFAULT);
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
		return new PainterSettings(options, this.blocks, this.selected, this.gradientUp);
	}

	public PainterSettings withItems(final List<ItemStack> items) {
		return new PainterSettings(this.options, ItemContainerContents.fromItems(items), this.selected, this.gradientUp);
	}

	/**
	 * The selected row, or -1 for a pattern without a selection.
	 */
	public int selectedSlot() {
		return this.options.pattern().hasSelection() ? this.selected : -1;
	}

	/**
	 * Selects row {@code slot}.
	 */
	public PainterSettings withSelectedSlot(final int slot, final boolean up) {
		if (!this.options.pattern().hasSelection() || slot < 0 || slot >= ROWS) {
			return this;
		}

		return new PainterSettings(this.options, this.blocks, slot, this.options.pattern().hasDirection() ? up : this.gradientUp);
	}

	/**
	 * Moves the selection to the next filled row in {@code direction} (+1 down, -1 up), wrapping around. In Gradient
	 * and Grow the direction also becomes the gradient's.
	 */
	public PainterSettings cycle(final int direction) {
		if (!this.options.pattern().hasSelection()) {
			return this;
		}

		NonNullList<ItemStack> items = this.items();
		for (int step = 1; step <= ROWS; step++) {
			int next = Math.floorMod(this.selected + step * direction, ROWS);
			if (!items.get(next).isEmpty()) {
				return this.withSelectedSlot(next, direction < 0);
			}
		}

		return this;
	}

	/**
	 * The nearest filled row above ({@code direction} -1) or below (+1) the selected one, without wrapping around, or
	 * -1.
	 */
	public int neighbourSlot(final List<ItemStack> items, final int direction) {
		int slot = this.selectedSlot();
		if (slot < 0) {
			return -1;
		}

		for (int next = slot + direction; next >= 0 && next < ROWS; next += direction) {
			if (!items.get(next).isEmpty()) {
				return next;
			}
		}

		return -1;
	}

	/**
	 * The settings changed by the menu's widgets, which the client sends back as a whole.
	 *
	 * @param weights the weight of each row in each weighted pattern, in percent (see {@link #weight}): in Gradient of
	 *                the band width, in Random of an even share. 0 is automatic
	 * @param bandTenths how many tenths of a block thick a Gradient band at 100% is (see {@link #bandWidth})
	 * @param distortion how far Gradient strays from rings around the path, 0 to 100: higher also makes patches of the
	 *                   start and end rows away from it
	 * @param clusterPercent how much of the area Clustered covers with clusters, 0 to 100
	 * @param baseRows the rows Clustered paints its base with, one bit for each
	 * @param clusterRows the rows Clustered makes its clusters of, one bit for each
	 * @param whitelist whether the target list names the only blocks painted over, rather than blocks never painted over
	 * @param blend whether Gradient keeps the blocks of its rows already in the area and joins them up (see
	 *              {@link PainterPatterns}), instead of painting over them
	 */
	public record Options(
		int radius, PainterPattern pattern, List<Integer> weights, int bandTenths, int distortion, int clusterMin, int clusterMax,
		int clusterPercent, int baseRows, int clusterRows, boolean whitelist, boolean blend
	) {
		public static final int MIN_RADIUS = 1;
		public static final int MAX_RADIUS = 64;
		/**
		 * The highest weight of a row, in percent: Random's goes higher, so that one row can far outweigh the rest.
		 */
		public static final int MAX_WEIGHT = 400;
		public static final int MAX_RANDOM_WEIGHT = 9999;
		/**
		 * Automatic: Gradient works the weight out from the blocks' colors, Random gives every row the same share.
		 */
		public static final int AUTO_WEIGHT = 0;
		/**
		 * The band width's range, in tenths of a block.
		 */
		public static final int MIN_BAND_TENTHS = 1;
		public static final int MAX_BAND_TENTHS = 160;
		public static final int MAX_DISTORTION = 100;
		public static final int MAX_CLUSTER_SIZE = 64;
		public static final int WEIGHTS = PainterPattern.values().length * ROWS;
		private static final int ROW_MASK = (1 << ROWS) - 1;
		public static final Options DEFAULT = new Options(
			6, PainterPattern.GRADIENT, Collections.nCopies(WEIGHTS, AUTO_WEIGHT), 20, 50, 1, 5, 30, 1, 2, true, true
		);
		public static final Codec<Options> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.intRange(MIN_RADIUS, MAX_RADIUS).optionalFieldOf("radius", DEFAULT.radius).forGetter(Options::radius),
			PainterPattern.CODEC.optionalFieldOf("pattern", DEFAULT.pattern).forGetter(Options::pattern),
			Codec.intRange(0, MAX_RANDOM_WEIGHT).listOf().optionalFieldOf("row_percents").forGetter(options -> Optional.of(options.weights())),
			// Painters saved before the rows were shared: one weight for each pattern's own rows
			Codec.INT.listOf().optionalFieldOf("weights").forGetter(options -> Optional.empty()),
			Codec.intRange(MIN_BAND_TENTHS, MAX_BAND_TENTHS).optionalFieldOf("band_tenths", DEFAULT.bandTenths).forGetter(Options::bandTenths),
			Codec.intRange(0, MAX_DISTORTION).optionalFieldOf("distortion", DEFAULT.distortion).forGetter(Options::distortion),
			Codec.intRange(1, MAX_CLUSTER_SIZE).optionalFieldOf("cluster_min", DEFAULT.clusterMin).forGetter(Options::clusterMin),
			Codec.intRange(1, MAX_CLUSTER_SIZE).optionalFieldOf("cluster_max", DEFAULT.clusterMax).forGetter(Options::clusterMax),
			Codec.intRange(0, 100).optionalFieldOf("cluster_percent").forGetter(options -> Optional.of(options.clusterPercent())),
			Codec.INT.optionalFieldOf("base_rows", DEFAULT.baseRows).forGetter(Options::baseRows),
			Codec.INT.optionalFieldOf("cluster_rows", DEFAULT.clusterRows).forGetter(Options::clusterRows),
			Codec.BOOL.optionalFieldOf("whitelist", DEFAULT.whitelist).forGetter(Options::whitelist),
			Codec.BOOL.optionalFieldOf("blend", DEFAULT.blend).forGetter(Options::blend)
		).apply(instance, (radius, pattern, weights, legacyWeights, bandTenths, distortion, clusterMin, clusterMax, clusterPercent, baseRows, clusterRows, whitelist, blend) -> new Options(
			radius, pattern, weights.orElseGet(() -> legacyWeights.map(Options::fromLegacy).orElse(DEFAULT.weights)), bandTenths, distortion, clusterMin, clusterMax,
			clusterPercent.orElseGet(() -> legacyWeights.map(Options::legacyClusterPercent).orElse(DEFAULT.clusterPercent)), baseRows, clusterRows, whitelist, blend
		).sanitized()));
		private static final StreamCodec<ByteBuf, List<Integer>> WEIGHTS_CODEC = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(WEIGHTS));
		// Written out, as StreamCodec.composite takes fewer fields in older versions
		public static final StreamCodec<RegistryFriendlyByteBuf, Options> STREAM_CODEC = StreamCodec.of(
			(buffer, options) -> {
				ByteBufCodecs.VAR_INT.encode(buffer, options.radius());
				PainterPattern.STREAM_CODEC.encode(buffer, options.pattern());
				WEIGHTS_CODEC.encode(buffer, options.weights());
				ByteBufCodecs.VAR_INT.encode(buffer, options.bandTenths());
				ByteBufCodecs.VAR_INT.encode(buffer, options.distortion());
				ByteBufCodecs.VAR_INT.encode(buffer, options.clusterMin());
				ByteBufCodecs.VAR_INT.encode(buffer, options.clusterMax());
				ByteBufCodecs.VAR_INT.encode(buffer, options.clusterPercent());
				ByteBufCodecs.VAR_INT.encode(buffer, options.baseRows());
				ByteBufCodecs.VAR_INT.encode(buffer, options.clusterRows());
				ByteBufCodecs.BOOL.encode(buffer, options.whitelist());
				ByteBufCodecs.BOOL.encode(buffer, options.blend());
			},
			buffer -> new Options(
				ByteBufCodecs.VAR_INT.decode(buffer), PainterPattern.STREAM_CODEC.decode(buffer), WEIGHTS_CODEC.decode(buffer),
				ByteBufCodecs.VAR_INT.decode(buffer), ByteBufCodecs.VAR_INT.decode(buffer), ByteBufCodecs.VAR_INT.decode(buffer),
				ByteBufCodecs.VAR_INT.decode(buffer), ByteBufCodecs.VAR_INT.decode(buffer), ByteBufCodecs.VAR_INT.decode(buffer),
				ByteBufCodecs.VAR_INT.decode(buffer), ByteBufCodecs.BOOL.decode(buffer), ByteBufCodecs.BOOL.decode(buffer)
			)
		);

		public Options {
			weights = List.copyOf(weights);
		}

		/**
		 * The old weights were Gradient's 6 rows, Random's 8 and Clustered's base and cluster, one after the other, each
		 * against the others of its pattern. They become percentages of their pattern's average, or automatic where
		 * they were all alike.
		 */
		private static List<Integer> fromLegacy(final List<Integer> legacy) {
			List<Integer> weights = new ArrayList<>(DEFAULT.weights);
			legacyPercents(legacy, 0, 6, weights, PainterPattern.GRADIENT);
			legacyPercents(legacy, 6, 8, weights, PainterPattern.RANDOM);
			return weights;
		}

		private static void legacyPercents(final List<Integer> legacy, final int from, final int count, final List<Integer> weights, final PainterPattern pattern) {
			List<Integer> old = legacy.subList(Math.min(from, legacy.size()), Math.min(from + count, legacy.size()));
			double average = old.stream().filter(weight -> weight > 0).mapToInt(Integer::intValue).average().orElse(0.0);
			if (average <= 0.0 || old.stream().allMatch(weight -> weight.equals(old.get(0)))) {
				return;
			}

			for (int row = 0; row < old.size(); row++) {
				int percent = old.get(row) <= 0 ? AUTO_WEIGHT : (int) Math.round(100.0 * old.get(row) / average);
				weights.set(pattern.id() * ROWS + row, Math.clamp(percent, AUTO_WEIGHT, MAX_WEIGHT));
			}
		}

		private static int legacyClusterPercent(final List<Integer> legacy) {
			if (legacy.size() < 16 || legacy.get(14) + legacy.get(15) <= 0) {
				return DEFAULT.clusterPercent;
			}

			return (int) Math.round(100.0 * legacy.get(15) / (legacy.get(14) + legacy.get(15)));
		}

		/**
		 * Brings values a client sent, or a saved painter held, into range.
		 */
		public Options sanitized() {
			List<Integer> clampedWeights = new ArrayList<>(WEIGHTS);
			for (int index = 0; index < WEIGHTS; index++) {
				int max = maxWeight(PainterPattern.byId(index / ROWS));
				clampedWeights.add(index < this.weights.size() ? Math.clamp(this.weights.get(index), 0, max) : AUTO_WEIGHT);
			}

			int min = Math.clamp(this.clusterMin, 1, MAX_CLUSTER_SIZE);
			return new Options(
				Math.clamp(this.radius, MIN_RADIUS, MAX_RADIUS), this.pattern, clampedWeights,
				Math.clamp(this.bandTenths, MIN_BAND_TENTHS, MAX_BAND_TENTHS), Math.clamp(this.distortion, 0, MAX_DISTORTION), min, Math.clamp(this.clusterMax, min, MAX_CLUSTER_SIZE),
				Math.clamp(this.clusterPercent, 0, 100), this.baseRows & ROW_MASK, this.clusterRows & ROW_MASK, this.whitelist, this.blend
			);
		}

		/**
		 * The highest weight a row may have in {@code pattern}, in percent.
		 */
		public static int maxWeight(final PainterPattern pattern) {
			return pattern == PainterPattern.RANDOM ? MAX_RANDOM_WEIGHT : MAX_WEIGHT;
		}

		/**
		 * The weight of {@code row} in {@code pattern}, a weighted pattern, in percent; {@link #AUTO_WEIGHT} for automatic.
		 */
		public int weight(final PainterPattern pattern, final int row) {
			return this.weights.get(pattern.id() * ROWS + row);
		}

		public boolean isBase(final int row) {
			return (this.baseRows >> row & 1) != 0;
		}

		public boolean isCluster(final int row) {
			return (this.clusterRows >> row & 1) != 0;
		}

		public Options withRadius(final int radius) {
			return new Options(radius, this.pattern, this.weights, this.bandTenths, this.distortion, this.clusterMin, this.clusterMax, this.clusterPercent, this.baseRows, this.clusterRows, this.whitelist, this.blend).sanitized();
		}

		public Options withPattern(final PainterPattern pattern) {
			return new Options(this.radius, pattern, this.weights, this.bandTenths, this.distortion, this.clusterMin, this.clusterMax, this.clusterPercent, this.baseRows, this.clusterRows, this.whitelist, this.blend);
		}

		public Options withWeight(final PainterPattern pattern, final int row, final int weight) {
			List<Integer> changed = new ArrayList<>(this.weights);
			changed.set(pattern.id() * ROWS + row, weight);
			return new Options(this.radius, this.pattern, changed, this.bandTenths, this.distortion, this.clusterMin, this.clusterMax, this.clusterPercent, this.baseRows, this.clusterRows, this.whitelist, this.blend);
		}

		public Options withDistortion(final int distortion) {
			return new Options(this.radius, this.pattern, this.weights, this.bandTenths, distortion, this.clusterMin, this.clusterMax, this.clusterPercent, this.baseRows, this.clusterRows, this.whitelist, this.blend);
		}

		/**
		 * How many blocks thick a Gradient band at 100% is.
		 */
		public double bandWidth() {
			return this.bandTenths / 10.0;
		}

		public Options withBandTenths(final int bandTenths) {
			return new Options(this.radius, this.pattern, this.weights, bandTenths, this.distortion, this.clusterMin, this.clusterMax, this.clusterPercent, this.baseRows, this.clusterRows, this.whitelist, this.blend);
		}

		public Options withClusterSize(final int min, final int max) {
			return new Options(this.radius, this.pattern, this.weights, this.bandTenths, this.distortion, min, max, this.clusterPercent, this.baseRows, this.clusterRows, this.whitelist, this.blend);
		}

		public Options withClusterPercent(final int clusterPercent) {
			return new Options(this.radius, this.pattern, this.weights, this.bandTenths, this.distortion, this.clusterMin, this.clusterMax, clusterPercent, this.baseRows, this.clusterRows, this.whitelist, this.blend);
		}

		public Options withBase(final int row, final boolean base) {
			int rows = base ? this.baseRows | 1 << row : this.baseRows & ~(1 << row);
			return new Options(this.radius, this.pattern, this.weights, this.bandTenths, this.distortion, this.clusterMin, this.clusterMax, this.clusterPercent, rows, this.clusterRows, this.whitelist, this.blend);
		}

		public Options withCluster(final int row, final boolean cluster) {
			int rows = cluster ? this.clusterRows | 1 << row : this.clusterRows & ~(1 << row);
			return new Options(this.radius, this.pattern, this.weights, this.bandTenths, this.distortion, this.clusterMin, this.clusterMax, this.clusterPercent, this.baseRows, rows, this.whitelist, this.blend);
		}

		public Options withBlend(final boolean blend) {
			return new Options(this.radius, this.pattern, this.weights, this.bandTenths, this.distortion, this.clusterMin, this.clusterMax, this.clusterPercent, this.baseRows, this.clusterRows, this.whitelist, blend);
		}


		public Options withWhitelist(final boolean whitelist) {
			return new Options(this.radius, this.pattern, this.weights, this.bandTenths, this.distortion, this.clusterMin, this.clusterMax, this.clusterPercent, this.baseRows, this.clusterRows, whitelist, this.blend);
		}
	}
}
