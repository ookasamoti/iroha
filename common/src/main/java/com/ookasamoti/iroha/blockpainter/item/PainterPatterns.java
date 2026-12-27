package com.ookasamoti.iroha.blockpainter.item;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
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
	 * Returns the block for each target; positions left out stay as they are.
	 *
	 * @param path the blocks the player clicked or traced
	 * @param distances each target with its distance to the painted path (the clicked block for a single click)
	 * @param current the block now at a target
	 * @param others the other blocks of the area, which are not targets and stay as they are
	 * @param hidden the targets no one can see, covered on every side: a Gradient is worked out on the others, the
	 * surface, and carried in from it (see {@link PainterGradient#gradientRows})
	 * @param colors each row's average color, 0 where it is unknown; automatic Gradient weights go by them
	 */
	public static Map<BlockPos, Block> assign(
		final PainterSettings settings, final List<BlockPos> path, final Map<BlockPos, Double> distances, final Function<BlockPos, Block> current,
		final Map<BlockPos, Block> others, final Set<BlockPos> hidden, final List<Integer> colors, final RandomSource random
	) {
		// A fixed order, so the same random seed would give the same result
		List<BlockPos> targets = distances.keySet().stream().sorted().toList();
		return switch (settings.options().pattern()) {
			case GRADIENT -> PainterGradient.gradient(settings, distances, targets, current, hidden, colors, random);
			case GROW -> PainterGrow.grow(settings, new HashSet<>(path), distances, targets, current, others, hidden, colors, random);
			case RANDOM -> random(settings, targets, random);
			case CLUSTERED -> clustered(settings, targets, random);
		};
	}

	/**
	 * Each block drawn at random, each row as likely as its weight in percent (an automatic weight counts as 100%).
	 */
	private static Map<BlockPos, Block> random(final PainterSettings settings, final List<BlockPos> targets, final RandomSource random) {
		List<ItemStack> items = settings.items();
		List<Block> blocks = new ArrayList<>();
		List<Integer> weights = new ArrayList<>();
		for (int slot = 0; slot < PainterSettings.ROWS; slot++) {
			Block block = PainterSettings.blockOf(items.get(slot));
			if (block != null) {
				int percent = settings.options().weight(PainterPattern.RANDOM, slot);
				blocks.add(block);
				weights.add(percent == PainterSettings.Options.AUTO_WEIGHT ? 100 : percent);
			}
		}

		Map<BlockPos, Block> result = new HashMap<>();
		if (blocks.isEmpty()) {
			return result;
		}

		int total = weights.stream().mapToInt(Integer::intValue).sum();
		for (BlockPos pos : targets) {
			int roll = random.nextInt(total);
			for (int row = 0; row < blocks.size(); row++) {
				roll -= weights.get(row);
				if (roll < 0) {
					result.put(pos, blocks.get(row));
					break;
				}
			}
		}

		return result;
	}

	/**
	 * The base rows with clusters of the cluster rows sprinkled over them, until the clusters cover Cluster % of the
	 * area. With several base rows each block is one of them at random, alike; with several cluster rows each cluster
	 * is one of them, so a cluster stays one block. A cluster is connected through faces, edges and corners alike,
	 * holds Cluster Size min to max blocks and never touches another one, even diagonally, so that two never merge
	 * into a bigger one. While a cluster grows it avoids closing a 2x2 square, which would make it look like a blob
	 * rather than a speck. Without base rows only the clusters are painted.
	 */
	private static Map<BlockPos, Block> clustered(final PainterSettings settings, final List<BlockPos> targets, final RandomSource random) {
		PainterSettings.Options options = settings.options();
		List<ItemStack> items = settings.items();
		List<Block> bases = new ArrayList<>();
		List<Block> clusters = new ArrayList<>();
		for (int row = 0; row < PainterSettings.ROWS; row++) {
			Block block = PainterSettings.blockOf(items.get(row));
			if (block != null && options.isBase(row)) {
				bases.add(block);
			}

			if (block != null && options.isCluster(row)) {
				clusters.add(block);
			}
		}

		Map<BlockPos, Block> result = new HashMap<>();
		if (bases.isEmpty() && clusters.isEmpty()) {
			return result;
		}

		int wanted = clusters.isEmpty() ? 0 : (int) Math.round(targets.size() * options.clusterPercent() / 100.0);
		List<Block> clusterBlocks = new ArrayList<>();
		Set<BlockPos> eligible = new HashSet<>(targets);
		Map<BlockPos, Integer> owner = new HashMap<>();
		List<BlockPos> seeds = new ArrayList<>(targets);
		for (int i = seeds.size(); i > 1; i--) {
			Collections.swap(seeds, i - 1, random.nextInt(i));
		}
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
			clusterBlocks.add(clusters.get(random.nextInt(clusters.size())));
			id++;
		}

		for (BlockPos pos : targets) {
			Integer cluster = owner.get(pos);
			if (cluster != null) {
				result.put(pos, clusterBlocks.get(cluster));
			} else if (!bases.isEmpty()) {
				result.put(pos, bases.get(random.nextInt(bases.size())));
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
