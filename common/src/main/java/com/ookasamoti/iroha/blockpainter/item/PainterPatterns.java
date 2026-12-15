package com.ookasamoti.iroha.blockpainter.item;

import net.minecraft.util.Mth;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import com.ookasamoti.iroha.blockbrush.item.BlockBrushPainter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
	 * A row of the current pattern: its block and weight.
	 */
	private record Row(Block block, int weight) {
	}

	/**
	 * Returns the block for each target; positions left out stay as they are.
	 *
	 * @param distances each target with its distance to the painted path (the clicked block for a single click)
	 * @param current the block now at a target
	 */
	public static Map<BlockPos, Block> assign(
		final PainterSettings settings, final Map<BlockPos, Double> distances, final Function<BlockPos, Block> current, final RandomSource random
	) {
		// A fixed order, so the same random seed would give the same result
		List<BlockPos> targets = distances.keySet().stream().sorted().toList();
		return switch (settings.options().pattern()) {
			case GRADIENT -> gradient(settings, distances, targets, current, random);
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

	private static List<Row> gradientRows(final PainterSettings settings) {
		return rows(settings, settings.selectedSlot(), settings.gradientUp() ? -1 : 1);
	}

	/**
	 * The band {@code block} belongs to, or -1 when it is none of the gradient's blocks. Blocks go by material, so
	 * the stairs a band painted still count as that band.
	 */
	private static int bandOf(final List<Row> rows, final Block block) {
		Block material = BlockBrushPainter.findBase(block);
		for (int band = 0; band < rows.size(); band++) {
			Block row = rows.get(band).block();
			if (row == block || BlockBrushPainter.findBase(row) == material) {
				return band;
			}
		}

		return -1;
	}

	/**
	 * Bands around the painted path, from the selected row outwards through the rows after it (before it when the
	 * gradient runs up), each as thick as its share of the weights. Noise shifts each block's distance by up to that
	 * many blocks either way, so the bands fray into each other. With Blend on, a block already in one of the bands
	 * never moves to a band further out: the new gradient still starts from the selected row at full strength, but
	 * where an existing gradient is nearer its start, that stays as it is, so the two merge instead of the new one
	 * painting its outer bands over the old one.
	 * <p>
	 * Then the bands are tidied (see {@link #separate}, {@link #twist}, {@link #removeDots}): blocks two or more bands
	 * apart never share a face, straight stretches of a boundary now and then get a diagonal twist, and a lone block
	 * touching nothing of its band, not even at a corner, joins its surroundings.
	 */
	private static Map<BlockPos, Block> gradient(
		final PainterSettings settings, final Map<BlockPos, Double> distances, final List<BlockPos> targets,
		final Function<BlockPos, Block> current, final RandomSource random
	) {
		List<Row> rows = gradientRows(settings);
		Map<BlockPos, Block> result = new HashMap<>();
		if (rows.isEmpty()) {
			return result;
		}

		int total = rows.stream().mapToInt(Row::weight).sum();
		double radius = settings.options().radius() + 0.5;
		double noise = settings.options().noise();
		boolean blend = settings.options().blend();
		Map<Block, Integer> bandOfBlock = new HashMap<>();
		// Every target's band; ideals only for the blocks being painted (not those Blend keeps): their band without noise
		Map<BlockPos, Integer> bands = new HashMap<>();
		Map<BlockPos, Integer> ideals = new HashMap<>();
		for (BlockPos pos : targets) {
			double distance = distances.get(pos);
			int ideal = bandAt(rows, total, distance / radius);
			int band = noise == 0.0 ? ideal : bandAt(rows, total, (distance + (random.nextDouble() * 2.0 - 1.0) * noise) / radius);
			if (blend) {
				int existing = bandOfBlock.computeIfAbsent(current.apply(pos), block -> bandOf(rows, block));
				if (existing >= 0 && existing < band) {
					bands.put(pos, existing);
					continue;
				}
			}

			bands.put(pos, band);
			ideals.put(pos, ideal);
		}

		separate(bands, ideals);
		if (noise > 0.0) {
			twist(targets, bands, ideals, random, Math.min(TWIST_CHANCE_CAP, noise * TWIST_CHANCE_PER_NOISE));
		}

		removeDots(targets, bands, ideals);
		for (BlockPos pos : targets) {
			if (ideals.containsKey(pos)) {
				result.put(pos, rows.get(bands.get(pos)).block());
			}
		}

		return result;
	}

	/**
	 * Chance, per block of noise, that a straight stretch of a boundary is twisted, and the most it can be.
	 */
	private static final double TWIST_CHANCE_PER_NOISE = 0.1;
	private static final double TWIST_CHANCE_CAP = 0.25;

	/**
	 * The band reached {@code fraction} of the way out (0 at the path, 1 at the radius).
	 */
	private static int bandAt(final List<Row> rows, final int total, final double fraction) {
		double reached = Mth.clamp(fraction, 0.0, 1.0) * total;
		int sum = 0;
		for (int index = 0; index < rows.size(); index++) {
			sum += rows.get(index).weight();
			if (reached < sum) {
				return index;
			}
		}

		return rows.size() - 1;
	}

	/**
	 * Moves blocks until no two that share a face are two or more bands apart. First only towards their own band
	 * without noise, which undoes just the noise that caused it and must end, as every move takes one step of noise
	 * away; what is left (a band thinner than a block, or Blend keeping an old gradient next to the new one) is solved
	 * by moving the further-out block in, which ends too, as bands only go down.
	 */
	private static void separate(final Map<BlockPos, Integer> bands, final Map<BlockPos, Integer> ideals) {
		for (boolean towardsIdeal : new boolean[] {true, false}) {
			ArrayDeque<BlockPos> queue = new ArrayDeque<>(ideals.keySet());
			while (!queue.isEmpty()) {
				BlockPos pos = queue.poll();
				for (Direction direction : Direction.values()) {
					BlockPos neighbor = pos.relative(direction);
					Integer other = bands.get(neighbor);
					int band = bands.get(pos);
					if (other == null || Math.abs(band - other) < 2) {
						continue;
					}

					BlockPos outer = band > other ? pos : neighbor;
					BlockPos inner = band > other ? neighbor : pos;
					BlockPos moved;
					int step;
					if (towardsIdeal) {
						int outerNoise = ideals.containsKey(outer) ? bands.get(outer) - ideals.get(outer) : 0;
						int innerNoise = ideals.containsKey(inner) ? ideals.get(inner) - bands.get(inner) : 0;
						if (outerNoise <= 0 && innerNoise <= 0) {
							continue;
						}

						moved = outerNoise >= innerNoise ? outer : inner;
						step = moved == outer ? -1 : 1;
					} else {
						if (!ideals.containsKey(outer)) {
							continue;
						}

						moved = outer;
						step = -1;
					}

					bands.put(moved, bands.get(moved) + step);
					queue.add(pos);
					queue.add(neighbor);
					break;
				}
			}
		}
	}

	/**
	 * Now and then, where a boundary between two neighbouring bands runs straight (three blocks along it), pushes one
	 * block across it and dents the other side two blocks wide, so the pushed block touches its own band at one
	 * corner only:
	 * <pre>
	 * bbbbb      bbbbb
	 * bbbbb  ->  bbabb
	 * aaaaa      abbaa
	 * aaaaa      aaaaa
	 * </pre>
	 * so the boundary stops looking ruled. Never next to another twist, never where it would put two bands two apart
	 * face to face.
	 */
	private static void twist(
		final List<BlockPos> targets, final Map<BlockPos, Integer> bands, final Map<BlockPos, Integer> ideals,
		final RandomSource random, final double chance
	) {
		Set<BlockPos> used = new HashSet<>();
		for (BlockPos pos : targets) {
			if (!ideals.containsKey(pos) || used.contains(pos)) {
				continue;
			}

			int band = bands.get(pos);
			for (Direction direction : Direction.values()) {
				BlockPos across = pos.relative(direction);
				Integer other = bands.get(across);
				if (other == null || Math.abs(other - band) != 1 || !ideals.containsKey(across) || used.contains(across)) {
					continue;
				}

				Direction.@Nullable Axis along = straightAxis(bands, pos, across, direction, band, other);
				if (along == null || random.nextDouble() >= chance) {
					continue;
				}

				// The dent: pos and the block beside it go over to the other band, the block across comes to this one
				BlockPos beside = pos.relative(Direction.fromAxisAndDirection(along, random.nextBoolean() ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE));
				if (!ideals.containsKey(beside) || used.contains(beside) || !fits(bands, pos, across, other)
					|| !fits(bands, beside, pos, other) || !fits(bands, across, pos, band)) {
					continue;
				}

				bands.put(pos, other);
				bands.put(beside, other);
				bands.put(across, band);
				if (faceTouches(bands, across) != 0 || cornerTouches(bands, across) != 1) {
					bands.put(pos, band);
					bands.put(beside, band);
					bands.put(across, other);
					continue;
				}

				for (BlockPos twisted : List.of(pos, beside, across)) {
					used.add(twisted);
					for (Direction side : Direction.values()) {
						used.add(twisted.relative(side));
					}
				}

				break;
			}
		}
	}

	/**
	 * The axis along which the boundary between {@code pos} and {@code across} runs straight (the blocks on both
	 * sides of each are in the same band as it), or null.
	 */
	private static Direction.@Nullable Axis straightAxis(
		final Map<BlockPos, Integer> bands, final BlockPos pos, final BlockPos across, final Direction direction,
		final int band, final int other
	) {
		for (Direction.Axis axis : Direction.Axis.values()) {
			if (axis == direction.getAxis()) {
				continue;
			}

			boolean straight = true;
			for (Direction side : new Direction[] {Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE), Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE)}) {
				straight &= Integer.valueOf(band).equals(bands.get(pos.relative(side))) && Integer.valueOf(other).equals(bands.get(across.relative(side)));
			}

			if (straight) {
				return axis;
			}
		}

		return null;
	}

	/**
	 * How many blocks of its own band share a face with {@code pos}.
	 */
	private static int faceTouches(final Map<BlockPos, Integer> bands, final BlockPos pos) {
		int touches = 0;
		for (Direction direction : Direction.values()) {
			if (bands.get(pos).equals(bands.get(pos.relative(direction)))) {
				touches++;
			}
		}

		return touches;
	}

	/**
	 * How many blocks of its own band touch {@code pos} only at an edge or a corner.
	 */
	private static int cornerTouches(final Map<BlockPos, Integer> bands, final BlockPos pos) {
		int touches = 0;
		for (BlockPos neighbor : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
			if (neighbor.distManhattan(pos) >= 2 && bands.get(pos).equals(bands.get(neighbor))) {
				touches++;
			}
		}

		return touches;
	}

	/**
	 * Whether {@code pos} could take {@code band} with no face neighbour but {@code except} two or more bands away.
	 */
	private static boolean fits(final Map<BlockPos, Integer> bands, final BlockPos pos, final BlockPos except, final int band) {
		for (Direction direction : Direction.values()) {
			BlockPos neighbor = pos.relative(direction);
			Integer other = bands.get(neighbor);
			if (other != null && !neighbor.equals(except) && Math.abs(other - band) >= 2) {
				return false;
			}
		}

		return true;
	}

	/**
	 * A block sharing no face with its band either touches it at exactly one corner, as {@link #twist} leaves it, or
	 * takes the band most of its surroundings have (of those it fits): a block alone, or one hanging between two or
	 * more corners, looks like a stray. A few rounds, as a change can leave a neighbour stray.
	 */
	private static void removeDots(final List<BlockPos> targets, final Map<BlockPos, Integer> bands, final Map<BlockPos, Integer> ideals) {
		for (int round = 0; round < DOT_ROUNDS; round++) {
			boolean changed = false;
			for (BlockPos pos : targets) {
				if (!ideals.containsKey(pos) || faceTouches(bands, pos) > 0 || cornerTouches(bands, pos) == 1) {
					continue;
				}

				int band = bands.get(pos);
				Map<Integer, Integer> around = new HashMap<>();
				for (BlockPos neighbor : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
					Integer other = bands.get(neighbor);
					if (other != null && other != band) {
						around.merge(other, 1, Integer::sum);
					}
				}

				Optional<Integer> chosen = around.entrySet().stream()
					.filter(entry -> fits(bands, pos, pos, entry.getKey()))
					.max(Map.Entry.<Integer, Integer>comparingByValue().thenComparing(entry -> -Math.abs(entry.getKey() - ideals.get(pos))))
					.map(Map.Entry::getKey);
				if (chosen.isPresent()) {
					bands.put(pos, chosen.get());
					changed = true;
				}
			}

			if (!changed) {
				return;
			}
		}
	}

	private static final int DOT_ROUNDS = 3;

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
