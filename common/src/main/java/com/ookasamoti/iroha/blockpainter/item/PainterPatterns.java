package com.ookasamoti.iroha.blockpainter.item;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/**
 * Picks the block each position of a Block Painter sphere gets, by pattern. Pure logic: nothing here touches the world.
 */
public final class PainterPatterns {
	private PainterPatterns() {
	}

	/**
	 * A row of the current pattern: its block and weight.
	 */
	private record Row(Block block, int weight) {
	}

	/**
	 * Returns the block for each target; positions left out stay as they are.
	 *
	 * @param distances each target with its distance to the painted path (the clicked block for a single click)
	 */
	public static Map<BlockPos, Block> assign(final PainterSettings settings, final Map<BlockPos, Double> distances, final RandomSource random) {
		// A fixed order, so the same random seed would give the same result
		List<BlockPos> targets = distances.keySet().stream().sorted().toList();
		return switch (settings.options().pattern()) {
			case GRADIENT -> gradient(settings, distances, targets, random);
			case RANDOM -> random(settings, targets, random);
			case CLUSTERED -> clustered(settings, targets, random);
		};
	}

	/**
	 * The pattern's rows with a block and a weight above 0, from {@code from} on, in {@code direction}.
	 */
	private static List<Row> rows(final PainterSettings settings, final int from, final int direction) {
		PainterPattern pattern = settings.options().pattern();
		List<ItemStack> items = settings.items();
		List<Row> rows = new ArrayList<>();
		for (int slot = from; pattern.owns(slot); slot += direction) {
			Block block = PainterSettings.blockOf(items.get(slot));
			int weight = settings.options().weight(slot);
			if (block != null && weight > 0) {
				rows.add(new Row(block, weight));
			}
		}

		return rows;
	}

	/**
	 * Bands around the painted path, from the selected row outwards through the rows after it (before it when the
	 * gradient runs up), each as thick as its share of the weights. Noise shifts each block's distance by up to that
	 * many blocks either way, so the bands fray into each other.
	 */
	private static Map<BlockPos, Block> gradient(
		final PainterSettings settings, final Map<BlockPos, Double> distances, final List<BlockPos> targets, final RandomSource random
	) {
		List<Row> rows = rows(settings, settings.selectedSlot(), settings.gradientUp() ? -1 : 1);
		Map<BlockPos, Block> result = new HashMap<>();
		if (rows.isEmpty()) {
			return result;
		}

		int total = rows.stream().mapToInt(Row::weight).sum();
		double radius = settings.options().radius() + 0.5;
		int noise = settings.options().noise();
		for (BlockPos pos : targets) {
			double distance = distances.get(pos) + (noise == 0 ? 0.0 : (random.nextDouble() * 2.0 - 1.0) * noise);
			double reached = Math.clamp(distance / radius, 0.0, 1.0) * total;
			int sum = 0;
			Block block = rows.getLast().block();
			for (Row row : rows) {
				sum += row.weight();
				if (reached < sum) {
					block = row.block();
					break;
				}
			}

			result.put(pos, block);
		}

		return result;
	}

	private static Map<BlockPos, Block> random(final PainterSettings settings, final List<BlockPos> targets, final RandomSource random) {
		List<Row> rows = rows(settings, PainterPattern.RANDOM.firstSlot(), 1);
		Map<BlockPos, Block> result = new HashMap<>();
		if (rows.isEmpty()) {
			return result;
		}

		int total = rows.stream().mapToInt(Row::weight).sum();
		for (BlockPos pos : targets) {
			int roll = random.nextInt(total);
			for (Row row : rows) {
				roll -= row.weight();
				if (roll < 0) {
					result.put(pos, row.block());
					break;
				}
			}
		}

		return result;
	}

	/**
	 * The base block with clusters of the cluster block sprinkled over it, until the clusters cover about their share
	 * of the weights. A cluster is connected through faces, edges and corners alike, holds Cluster Size min to max
	 * blocks and never touches another one, even diagonally, so that two never merge into a bigger one. While a
	 * cluster grows it avoids closing a 2x2 square, which would make it look like a blob rather than a speck.
	 */
	private static Map<BlockPos, Block> clustered(final PainterSettings settings, final List<BlockPos> targets, final RandomSource random) {
		PainterSettings.Options options = settings.options();
		List<ItemStack> items = settings.items();
		int baseSlot = PainterPattern.CLUSTERED.firstSlot();
		Block base = PainterSettings.blockOf(items.get(baseSlot));
		Block cluster = PainterSettings.blockOf(items.get(baseSlot + 1));
		int baseWeight = base == null ? 0 : options.weight(baseSlot);
		int clusterWeight = cluster == null ? 0 : options.weight(baseSlot + 1);
		Map<BlockPos, Block> result = new HashMap<>();
		if (baseWeight + clusterWeight == 0) {
			return result;
		}

		int wanted = (int) Math.round((double) targets.size() * clusterWeight / (baseWeight + clusterWeight));
		Set<BlockPos> eligible = new HashSet<>(targets);
		Map<BlockPos, Integer> owner = new HashMap<>();
		List<BlockPos> seeds = new ArrayList<>(targets);
		Util.shuffle(seeds, random);
		int placed = 0;
		int id = 0;
		for (BlockPos seed : seeds) {
			if (placed >= wanted) {
				break;
			}

			if (owner.containsKey(seed) || touchesOther(seed, id, owner)) {
				continue;
			}

			int size = Math.min(options.clusterMin() + random.nextInt(options.clusterMax() - options.clusterMin() + 1), Math.max(1, wanted - placed));
			List<BlockPos> cells = new ArrayList<>(List.of(seed));
			owner.put(seed, id);
			while (cells.size() < size) {
				BlockPos next = growth(cells, id, eligible, owner, random);
				if (next == null) {
					break;
				}

				cells.add(next);
				owner.put(next, id);
			}

			placed += cells.size();
			id++;
		}

		for (BlockPos pos : targets) {
			Block block = owner.containsKey(pos) ? cluster : base;
			if (block != null) {
				result.put(pos, block);
			}
		}

		return result;
	}

	/**
	 * Picks where cluster {@code id} grows next: a free target touching it that touches no other cluster,
	 * preferably one that closes no 2x2 square. Returns null when it cannot grow.
	 */
	private static @Nullable BlockPos growth(
		final List<BlockPos> cells, final int id, final Set<BlockPos> eligible, final Map<BlockPos, Integer> owner, final RandomSource random
	) {
		Set<BlockPos> candidates = new HashSet<>();
		for (BlockPos cell : cells) {
			for (BlockPos neighbour : BlockPos.betweenClosed(cell.offset(-1, -1, -1), cell.offset(1, 1, 1))) {
				if (eligible.contains(neighbour) && !owner.containsKey(neighbour) && !candidates.contains(neighbour)) {
					BlockPos candidate = neighbour.immutable();
					if (!touchesOther(candidate, id, owner)) {
						candidates.add(candidate);
					}
				}
			}
		}

		if (candidates.isEmpty()) {
			return null;
		}

		List<BlockPos> loose = candidates.stream().filter(candidate -> !closesSquare(candidate, id, owner)).toList();
		List<BlockPos> pool = loose.isEmpty() ? List.copyOf(candidates) : loose;
		return pool.get(random.nextInt(pool.size()));
	}

	/**
	 * Whether {@code pos} touches, even diagonally, a block of a cluster other than {@code id}.
	 */
	private static boolean touchesOther(final BlockPos pos, final int id, final Map<BlockPos, Integer> owner) {
		for (BlockPos neighbour : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
			Integer other = owner.get(neighbour);
			if (other != null && other != id) {
				return true;
			}
		}

		return false;
	}

	/**
	 * Whether adding {@code pos} to cluster {@code id} would fill a 2x2 square in any of the three axis planes.
	 */
	private static boolean closesSquare(final BlockPos pos, final int id, final Map<BlockPos, Integer> owner) {
		int[][] planes = {{1, 0, 0, 0, 1, 0}, {1, 0, 0, 0, 0, 1}, {0, 1, 0, 0, 0, 1}};
		for (int[] plane : planes) {
			for (int a = -1; a <= 1; a += 2) {
				for (int b = -1; b <= 1; b += 2) {
					BlockPos alongA = pos.offset(plane[0] * a, plane[1] * a, plane[2] * a);
					BlockPos alongB = pos.offset(plane[3] * b, plane[4] * b, plane[5] * b);
					BlockPos corner = alongA.offset(plane[3] * b, plane[4] * b, plane[5] * b);
					if (isOf(alongA, id, owner) && isOf(alongB, id, owner) && isOf(corner, id, owner)) {
						return true;
					}
				}
			}
		}

		return false;
	}

	private static boolean isOf(final BlockPos pos, final int id, final Map<BlockPos, Integer> owner) {
		Integer other = owner.get(pos);
		return other != null && other == id;
	}
}
