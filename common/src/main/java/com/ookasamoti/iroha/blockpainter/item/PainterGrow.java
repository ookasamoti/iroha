package com.ookasamoti.iroha.blockpainter.item;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * Grow: the selected row painted along the path as a brush paints, and the shape it makes with the blocks of that
 * row already in the area grown outwards, a layer of each row after it in turn.
 * <p>
 * The core is every block of the area of the selected row or of a row before it, the way the selection runs (the
 * side darkened on the icon), targets or not: it stays as it is, but on the path. Around it come the rows after the
 * selected one, one layer each, as thick as the band width times the row's weight, measured straight from the nearest
 * block of the core; past the last layer the area stays as it is. Only those rows are painted, over whatever was
 * there, their own blocks included. The path itself is painted with the selected row first, over the core's other
 * rows too, and joins the core (see {@link #growRows}).
 * <p>
 * The edges between the layers, and the outer one, waver a little over a few blocks, the way a Gradient's do, but
 * keep to the core's shape: right against the core they do not waver at all, so the first layer always covers it.
 * Then they are tidied as a Gradient's bands are (see {@link PainterTidy#tidy}), on the surface alone.
 */
final class PainterGrow {
	/**
	 * How far, in blocks, the edges waver over a few blocks, and how many blocks one bend spans.
	 */
	private static final double WAVE = 0.6;
	private static final double WAVE_LENGTH = 5.0;
	/**
	 * How far, in blocks, each block's distance moves at random, for a layer a block thick or more.
	 */
	private static final double NOISE = 0.2;
	/**
	 * The 26 blocks around one.
	 */
	private static final int[][] AROUND = around();

	private PainterGrow() {
	}

	static Map<BlockPos, Block> grow(
		final PainterSettings settings, final Set<BlockPos> path, final Map<BlockPos, Double> distances, final List<BlockPos> targets,
		final Function<BlockPos, Block> current, final Map<BlockPos, Block> others, final Set<BlockPos> hidden,
		final List<Integer> colors, final RandomSource random
	) {
		PainterSettings.Options options = settings.options();
		List<ItemStack> items = settings.items();
		List<Block> blocks = new ArrayList<>();
		List<Integer> slots = new ArrayList<>();
		for (int slot = 0; slot < PainterSettings.ROWS; slot++) {
			Block block = PainterSettings.blockOf(items.get(slot));
			if (block != null) {
				blocks.add(block);
				slots.add(slot);
			}
		}

		Map<BlockPos, Block> result = new HashMap<>();
		if (blocks.isEmpty()) {
			return result;
		}

		int start = PainterGradient.startRow(settings, slots);
		boolean up = settings.gradientUp();
		// The rows painted, in the order their layers come out from the core
		List<Integer> layers = new ArrayList<>();
		for (int row = up ? start - 1 : start + 1; row >= 0 && row < blocks.size(); row += up ? -1 : 1) {
			layers.add(row);
		}

		double[] all = PainterGradient.bandWidths(options, PainterPattern.GROW, slots, colors);
		// Rows as tidying sees them: 0 the core, then each layer
		double[] widths = new double[layers.size() + 1];
		widths[0] = all[start];
		for (int layer = 0; layer < layers.size(); layer++) {
			widths[layer + 1] = all[layers.get(layer)];
		}

		Map<Block, Boolean> ofCore = new HashMap<>();
		Function<Block, Boolean> isCore = block -> ofCore.computeIfAbsent(block, key -> {
			int row = PainterGradient.rowOf(blocks, key);
			return row >= 0 && (row == start || up == row > start);
		});
		Set<BlockPos> core = new HashSet<>();
		for (BlockPos pos : targets) {
			if (isCore.apply(current.apply(pos))) {
				core.add(pos);
			}
		}

		others.forEach((pos, block) -> {
			if (isCore.apply(block)) {
				core.add(pos);
			}
		});

		growRows(widths, path, core, targets, others.keySet(), distances, hidden, random).forEach((pos, row) -> {
			Block block = blocks.get(row == 0 ? start : layers.get(row - 1));
			if (current.apply(pos) != block) {
				result.put(pos, block);
			}
		});
		return result;
	}

	/**
	 * {@link #grow} worked out on rows alone: what each target is painted with, 0 for the selected row and the layers
	 * from 1, those left out staying as they are.
	 *
	 * @param widths the selected row's band thickness, then each layer's
	 * @param path the blocks clicked or traced, each one: the line through them, as far as the area goes, may pass by
	 *             some
	 * @param core the blocks of the core, targets or not
	 * @param others the area's blocks that are no targets
	 */
	static Map<BlockPos, Integer> growRows(
		final double[] widths, final Set<BlockPos> path, final Set<BlockPos> core, final List<BlockPos> targets, final Set<BlockPos> others,
		final Map<BlockPos, Double> distances, final Set<BlockPos> hidden, final RandomSource random
	) {
		int count = widths.length - 1;
		// The blocks of the path alone are painted with the selected row, as a brush paints them, the core's included:
		// they grow the core, and the layers ring the two as one
		PainterNoise waves = new PainterNoise(random);
		Set<BlockPos> grown = new HashSet<>(core);
		Map<BlockPos, Integer> painted = new HashMap<>();
		for (BlockPos pos : targets) {
			if (path.contains(pos)) {
				painted.put(pos, 0);
				grown.add(pos);
			}
		}

		// No row comes after the selected one: the path alone is painted
		if (count == 0) {
			return painted;
		}

		Map<BlockPos, Double> fromCore = grown.isEmpty() ? null : coreDistances(grown, targets, others);
		// Where each layer ends, out from the core's blocks' middles: a layer a block thick covers the blocks next to
		// the core, at its corners too
		double[] ends = new double[count];
		double thickness = 0.0;
		for (int layer = 0; layer < count; layer++) {
			thickness += widths[layer + 1];
			ends[layer] = thickness + 0.5;
		}

		Map<BlockPos, Integer> rows = new HashMap<>();
		Map<BlockPos, Integer> ideals = new HashMap<>();
		for (BlockPos pos : targets) {
			if (grown.contains(pos)) {
				continue;
			}

			// Where none of it could be painted, the path stands in for its blocks' neighbours
			Double distance = fromCore == null ? Double.valueOf(distances.get(pos) + 1.0) : fromCore.get(pos);
			if (distance == null) {
				continue;
			}

			// Not at all against the core, fully a layer out
			double free = Math.clamp((distance - 1.0) / Math.max(widths[1], 1.0), 0.0, 1.0);
			double waved = distance + free * WAVE * PainterGradient.wave(waves, pos, WAVE_LENGTH);
			int ideal = layerAt(ends, waved);
			if (ideal < 0) {
				continue;
			}

			double jitter = free * NOISE * Math.min(widths[ideal], 1.0) * (random.nextDouble() * 2.0 - 1.0);
			int row = layerAt(ends, waved + jitter);
			rows.put(pos, row < 0 ? ideal : row);
			// The blocks against the core's faces stay the first layer: tidying would let a slant of the second touch it
			if (distance > 1.0) {
				ideals.put(pos, ideal);
			}
		}

		tidySurface(targets, grown, hidden, rows, ideals, widths, random);
		rows.putAll(painted);
		return rows;
	}
	/**
	 * Which layer, numbered from 1, the block {@code distance} out from the core falls in, or -1 past the last.
	 */
	private static int layerAt(final double[] ends, final double distance) {
		for (int layer = 0; layer < ends.length; layer++) {
			if (distance <= ends[layer]) {
				return layer + 1;
			}
		}

		return -1;
	}

	/**
	 * Tidies the layers where they can be seen, the core and the blocks not in {@code ideals} staying as they are,
	 * then has the layers keep off the core: a block tidying moved into the core's row goes back to the first layer.
	 */
	private static void tidySurface(
		final List<BlockPos> targets, final Set<BlockPos> core, final Set<BlockPos> hidden, final Map<BlockPos, Integer> rows,
		final Map<BlockPos, Integer> ideals, final double[] widths, final RandomSource random
	) {
		Map<BlockPos, Integer> surface = new HashMap<>();
		Map<BlockPos, Integer> surfaceIdeals = new HashMap<>();
		List<BlockPos> painted = new ArrayList<>();
		for (BlockPos pos : core) {
			if (!hidden.contains(pos)) {
				surface.put(pos, 0);
			}
		}

		for (BlockPos pos : targets) {
			Integer row = rows.get(pos);
			if (row != null && !hidden.contains(pos)) {
				surface.put(pos, row);
				Integer ideal = ideals.get(pos);
				if (ideal != null) {
					surfaceIdeals.put(pos, ideal);
				}

				painted.add(pos);
			}
		}

		PainterTidy.tidy(painted, surface, surfaceIdeals, PainterSpacing.of(widths), random);
		for (BlockPos pos : painted) {
			rows.put(pos, Math.max(surface.get(pos), 1));
		}
	}

	/**
	 * How far each target is from the nearest block of {@code core}, middle to middle, reached through the area's
	 * blocks: each block takes the nearest core block of the blocks around it, so the distances are straight ones.
	 */
	private static Map<BlockPos, Double> coreDistances(final Set<BlockPos> core, final List<BlockPos> targets, final Set<BlockPos> others) {
		Set<BlockPos> area = new HashSet<>(targets);
		area.addAll(others);
		Map<BlockPos, Double> reach = new HashMap<>();
		Map<BlockPos, BlockPos> nearest = new HashMap<>();
		PriorityQueue<Step> queue = new PriorityQueue<>();
		for (BlockPos pos : core) {
			reach.put(pos, 0.0);
			nearest.put(pos, pos);
			queue.add(new Step(pos, 0.0));
		}

		BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
		while (!queue.isEmpty()) {
			Step step = queue.poll();
			if (step.distance() > reach.get(step.pos())) {
				continue;
			}

			BlockPos from = nearest.get(step.pos());
			for (int[] offset : AROUND) {
				next.setWithOffset(step.pos(), offset[0], offset[1], offset[2]);
				if (!area.contains(next)) {
					continue;
				}

				double distance = Math.sqrt(from.distSqr(next));
				Double known = reach.get(next);
				if (known == null || distance < known) {
					BlockPos pos = next.immutable();
					reach.put(pos, distance);
					nearest.put(pos, from);
					queue.add(new Step(pos, distance));
				}
			}
		}

		return reach;
	}

	private record Step(BlockPos pos, double distance) implements Comparable<Step> {
		@Override
		public int compareTo(final Step other) {
			return Double.compare(this.distance, other.distance);
		}
	}

	private static int[][] around() {
		List<int[]> offsets = new ArrayList<>();
		for (int x = -1; x <= 1; x++) {
			for (int y = -1; y <= 1; y++) {
				for (int z = -1; z <= 1; z++) {
					if (x != 0 || y != 0 || z != 0) {
						offsets.add(new int[] {x, y, z});
					}
				}
			}
		}

		return offsets.toArray(new int[0][]);
	}
}
