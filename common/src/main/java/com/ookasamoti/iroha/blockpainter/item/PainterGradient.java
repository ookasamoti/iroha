package com.ookasamoti.iroha.blockpainter.item;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Function;
import com.ookasamoti.iroha.blockbrush.item.BlockBrushPainter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/**
 * The Gradient pattern: lays the bands out over the area (see {@link #gradient}), then has them tidied
 * ({@link PainterTidy}). Pure logic: nothing here touches the world.
 */
final class PainterGradient {
	private PainterGradient() {
	}

	/**
	 * How far, in blocks, each block's place in the gradient moves at random, so that boundaries waver a little.
	 */
	private static final double NOISE = 0.2;
	/**
	 * How far, in blocks, the gradient sways over a few blocks, so that boundaries wind instead of running straight,
	 * and how many blocks one sway spans.
	 */
	private static final double WAVE = 0.7;
	private static final double WAVE_LENGTH = 5.0;

	/**
	 * A Gradient runs from the selected row through the list to its end, turns and runs back to the other end, and so
	 * on, for as far as the area reaches (a b c d e d c b a b ...), each band as thick as the band width times its
	 * row's weight. Each block's place along that run, its phase, comes from its distance to the painted path, so
	 * the bands ring the path, beyond a patch of the selected row around it; a band one block thick has the phase grow
	 * by one per block.
	 * <p>
	 * Distortion scatters seeds over the area, patches of the first or the last row, more of them the higher it is
	 * (see {@link #scatterSeeds}). The path, too, has a patch of the selected row, as big as a seed's; around each
	 * patch the bands ring it, and the rings of two patches meet halfway. So the gradient is a marble of rings around
	 * many starts and ends.
	 * <p>
	 * With Blend on, the blocks of the rows already in the area are stops, which stay as they are, and the gradient
	 * joins them up; what looks painted wrong is no stop and is painted over (see {@link #findPieces}). The path
	 * still starts the gradient, with the selected row, and it bridges from there to the stops; it ends at them, and
	 * what they close off from the path stays as it is (see {@link #unshielded}). Only a path on stops alone is none:
	 * there the gradient is whatever fits them best, or, where they are all of one row and cover most of the area,
	 * runs one way (see {@link #oneWayRow}). Each block goes
	 * by its nearest stop and the nearest one of another row, measured through the area (see
	 * {@link #nearestPieces}): between them its phase runs from the one to the other, the bands squeezed or
	 * stretched to fit, turning back and forth as many times as keeps them nearest their own thickness (see
	 * {@link #occurrences}); behind a stop the bands carry on the way they came, at their own thickness.
	 * <p>
	 * Where the ways from different stops meet, the phases are evened out so that no row is skipped there (see
	 * {@link #smoothPlaces}). The boundaries sway smoothly over a few blocks, so they wind instead of running
	 * straight; the end rows do not sway, and where the gradient turns at one they are shaped into clean patches and
	 * bands (see {@link #shapeTurns}). Then the bands are tidied (see {@link PainterTidy#tidy}).
	 * <p>
	 * All this is worked out on the surface alone, the targets that can be seen, and carried in beneath it (see
	 * {@link #gradientRows}).
	 */
	static Map<BlockPos, Block> gradient(
		final PainterSettings settings, final Map<BlockPos, Double> distances, final List<BlockPos> targets,
		final Function<BlockPos, Block> current, final Set<BlockPos> hidden, final List<Integer> colors, final RandomSource random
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

		Map<BlockPos, Integer> existing = new HashMap<>();
		if (options.blend()) {
			Map<Block, Integer> rowOfBlock = new HashMap<>();
			for (BlockPos pos : targets) {
				int row = rowOfBlock.computeIfAbsent(current.apply(pos), block -> rowOf(blocks, block));
				if (row >= 0) {
					existing.put(pos, row);
				}
			}
		}

		gradientRows(
			bandWidths(options, PainterPattern.GRADIENT, slots, colors), startRow(settings, slots), settings.gradientUp(), options.radius() + 0.5,
			options.distortion() / 100.0, distances, targets, existing, hidden, random
		).forEach((pos, row) -> result.put(pos, blocks.get(row)));
		return result;
	}

	/**
	 * {@link #gradient} worked out on rows alone: the row each target is painted with, those left out staying as they
	 * are (the stops, and blocks already of their row).
	 * <p>
	 * Only the surface shows, so the gradient is laid out on the targets that can be seen alone, as on a sheet: its
	 * bands ring the path across the surface, measured along it, and how they look side by side is all that is
	 * tidied. The hidden targets beneath then take the row of the nearest surface block, so that digging in shows
	 * the gradient carried on under it. Where nothing of the area shows, it is all worked out as one.
	 *
	 * @param widths each row's band thickness in blocks
	 * @param reach how far from the path the area reaches
	 * @param distortion how thickly seeds are scattered over the area, 0 to 1 (see {@link #scatterSeeds})
	 * @param existing the targets already of a row, with it: the stops, when Blend is on
	 * @param hidden the targets that cannot be seen
	 */
	static Map<BlockPos, Integer> gradientRows(
		final double[] widths, final int startRow, final boolean up, final double reach, final double distortion,
		final Map<BlockPos, Double> distances, final List<BlockPos> targets, final Map<BlockPos, Integer> existing,
		final Set<BlockPos> hidden, final RandomSource random
	) {
		List<BlockPos> surface = targets.stream().filter(pos -> !hidden.contains(pos)).toList();
		boolean layered = !surface.isEmpty() && surface.size() < targets.size();
		Map<BlockPos, Integer> rows;
		if (layered) {
			Map<BlockPos, Double> surfaceDistances = new HashMap<>();
			Map<BlockPos, Integer> surfaceExisting = new HashMap<>();
			for (BlockPos pos : surface) {
				surfaceDistances.put(pos, distances.get(pos));
				Integer row = existing.get(pos);
				if (row != null) {
					surfaceExisting.put(pos, row);
				}
			}

			rows = surfaceRows(widths, startRow, up, reach, distortion, surfaceDistances, surface, surfaceExisting, random);
			fillBeneath(rows, distances, targets);
		} else {
			rows = surfaceRows(widths, startRow, up, reach, distortion, distances, targets, existing, random);
		}

		rows.entrySet().removeIf(entry -> entry.getValue().equals(existing.get(entry.getKey())));
		return rows;
	}

	/**
	 * Gives each hidden target the row of the surface block nearest it through the area, face by face: a block
	 * beneath the surface takes the row of the one above it.
	 */
	private static void fillBeneath(final Map<BlockPos, Integer> rows, final Map<BlockPos, Double> distances, final List<BlockPos> targets) {
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		for (BlockPos pos : targets) {
			if (rows.containsKey(pos)) {
				queue.add(pos);
			}
		}

		while (!queue.isEmpty()) {
			BlockPos pos = queue.poll();
			int row = rows.get(pos);
			for (Direction direction : Direction.values()) {
				BlockPos next = pos.relative(direction);
				if (distances.containsKey(next) && !rows.containsKey(next)) {
					rows.put(next, row);
					queue.add(next);
				}
			}
		}
	}

	/**
	 * {@link #gradientRows} on the given targets as they are: the row of every target, the stops' included.
	 */
	private static Map<BlockPos, Integer> surfaceRows(
		final double[] widths, final int startRow, final boolean up, final double reach, final double distortion,
		final Map<BlockPos, Double> areaDistances, final List<BlockPos> areaTargets, final Map<BlockPos, Integer> existing,
		final RandomSource random
	) {
		PainterSpacing spacing = PainterSpacing.of(widths);
		PainterTape tape = PainterTape.of(widths, startRow);
		int startSegment = tape.startSegment(startRow, up);

		// The stops, in pieces that hang together; piece 0 is the path
		Map<BlockPos, Integer> pieceOf = new HashMap<>();
		List<Integer> pieceRows = new ArrayList<>(List.of(startRow));
		findPieces(areaTargets, existing, spacing, widths, reach, areaDistances, pieceOf, pieceRows);
		// The path counts unless it lies on stops alone, or so close to them that the bands between its row and theirs
		// would not fit: painted from outside them, the gradient starts at the path and runs up to them; painted from
		// on top of them, it is whatever fits them best
		Map<BlockPos, Nearest> nearStops = pieceRows.size() == 1 ? Map.of() : nearestPieces(areaDistances, pieceOf, pieceRows, null);
		boolean onStops = isOnStops(areaTargets, areaDistances, pieceOf, nearStops, pieceRows, spacing, startRow);
		int oneWay = onStops ? oneWayRow(pieceOf, pieceRows, areaTargets.size()) : -1;
		if (oneWay >= 0) {
			pieceOf.clear();
			pieceRows.subList(1, pieceRows.size()).clear();
		}

		boolean fromPath = pieceRows.size() == 1;
		boolean pathCounts = !onStops || fromPath;
		double patch = patchRadius(PATCH_RADIUS * widths[startRow]);
		// What lies behind the stops, seen from the path, stays as it is
		Set<BlockPos> open = pathCounts && !fromPath ? unshielded(areaTargets, areaDistances, pieceOf, patch) : null;
		final List<BlockPos> targets = open == null ? areaTargets : areaTargets.stream().filter(open::contains).toList();
		final Map<BlockPos, Double> distances = open == null ? areaDistances : new HashMap<>();
		if (open != null) {
			targets.forEach(pos -> distances.put(pos, areaDistances.get(pos)));
		}

		int realPieces = pieceRows.size();
		PainterNoise waves = new PainterNoise(random);
		// How far from the path its patch reaches at each block: swaying as the bands do, so that along a straight
		// path its edge winds too
		Map<BlockPos, Double> patchEdges = null;
		if (pathCounts && oneWay < 0) {
			// The patch keeps clear of the stops by as much as the bands between its row and theirs take, so that they
			// fit in between
			patchEdges = new HashMap<>();
			for (BlockPos pos : targets) {
				double edge = patch - Math.min(PATCH_WAVE, PATCH_SWAY * patch) * wave(waves, pos, WAVE_LENGTH);
				double distance = distances.get(pos);
				if (!hasRoom(nearStops.get(pos), pieceRows, spacing, startRow)) {
					// Measured from the patch where it is, not straight from the path
					patchEdges.put(pos, Double.NEGATIVE_INFINITY);
					continue;
				}

				patchEdges.put(pos, edge);
				// The path itself is always of the selected row, where it is no stop
				if ((distance < 0.5 || distance <= edge) && !pieceOf.containsKey(pos)) {
					pieceOf.put(pos, 0);
				}
			}
		}
		if (distortion > 0.0 && tape.turns() && oneWay < 0) {
			scatterSeeds(tape, widths, distortion, distances, targets, pieceOf, pieceRows, fromPath);
		}

		Map<BlockPos, Nearest> nearest = nearestPieces(distances, pieceOf, pieceRows, patchEdges);
		Map<Long, Double> gaps = new HashMap<>();
		for (Nearest near : nearest.values()) {
			if (near.second() >= 0) {
				gaps.merge(pairKey(near.first(), near.second()), near.firstDistance() + near.secondDistance(), Math::min);
			}
		}

		int[] occurrences = occurrences(tape, pieceRows, pieceOf, gaps, startSegment, pathCounts);
		int pathSegment = pathCounts ? startSegment : Integer.MIN_VALUE;
		// Each painted block's place in the list, from its phase; the stops keep their rows
		Map<BlockPos, Double> places = new HashMap<>();
		Map<BlockPos, Integer> rows = new HashMap<>();
		double farthest = 0.0;
		for (BlockPos pos : targets) {
			farthest = Math.max(farthest, distances.get(pos));
		}

		for (BlockPos pos : targets) {
			Integer piece = pieceOf.get(pos);
			if (piece != null) {
				rows.put(pos, pieceRows.get(piece));
				continue;
			}

			if (oneWay >= 0) {
				places.put(pos, oneWayPlace(spacing, widths, oneWay, distances.get(pos), farthest));
				continue;
			}

			Nearest near = nearest.get(pos);
			double phase;
			if (near == null) {
				double edge = patchEdges == null ? patch : Math.max(patchEdges.get(pos), 0.0);
				// Measured from the patch's edge as from its outermost blocks, half a block in, as the rings around a
				// seed are: the next row starts right outside it
				phase = rings(tape, startSegment, Math.max(0.0, distances.get(pos) - edge) + 0.5);
			} else if (near.second() < 0 || near.first() >= realPieces || near.first() == 0 && near.second() >= realPieces) {
				// Out from the nearest piece in rings, where it is the only row around, or a seed, or the path with a
				// seed beyond: those are patches of their own, the rings of two meeting halfway (see smoothPlaces).
				// Between the path and a stop, the gradient bridges them as it does two stops
				phase = rings(tape, occurrences[near.first()], near.firstDistance());
			} else {
				phase = phaseBetween(tape, occurrences, gaps, near);
			}

			places.put(pos, place(tape, phase, pathSegment));
		}

		if (oneWay < 0) {
			smoothPlaces(targets, distances, places, widths);
		}

		int last = widths.length - 1;
		// The row each painted block belongs to, and the one it gets once it sways
		Map<BlockPos, Integer> ideals = new HashMap<>();
		for (BlockPos pos : targets) {
			Double place = places.get(pos);
			if (place == null) {
				continue;
			}

			int ideal = rowAt(place, last);
			ideals.put(pos, ideal);
			// In rows: so far, in blocks, through bands of their own thickness. Bands thinner than a block are mixed
			// along their rings by the smooth wave alone; a jitter block by block would only scatter them
			double width = widths[ideal];
			double sway = (WAVE * wave(waves, pos, WAVE_LENGTH) + NOISE * Math.min(width, 1.0) * (random.nextDouble() * 2.0 - 1.0)) / width;
			int swayed = rowAt(place + sway, last);
			// The end rows do not sway: around the peak the gradient is flat, and the sway would scatter them
			boolean endRow = ideal == 0 || ideal == last || swayed == 0 || swayed == last;
			rows.put(pos, endRow && tape.turns() ? ideal : swayed);
		}

		if (tape.turns() && oneWay < 0) {
			shapeTurns(targets, places, rows, ideals, widths, pathCounts ? startRow : -1, distances, reach);
		}

		// The seeds' blocks are tidied too, kept within a row of their own: they are no stops, only starts
		pieceOf.forEach((pos, piece) -> {
			if (piece >= realPieces) {
				ideals.put(pos, pieceRows.get(piece));
			}
		});
		PainterTidy.tidy(targets, rows, ideals, spacing, random);
		return rows;
	}

	/**
	 * Where along the list a phase is, as a number: a row's band runs from half a row before it to half after
	 * (row 2 from 1.5 to 2.5), the way the run goes through it. In a turn the number goes in to the end row's middle
	 * and back, reaching past it by half a row, so a turn can be told from a band that only touches the end. The
	 * path's own segment is no turn: the run starts there.
	 */
	private static double place(final PainterTape tape, final double phase, final int pathSegment) {
		int segment = tape.segmentAt(phase);
		double start = tape.start(segment);
		double width = Math.max(tape.end(segment) - start, 1.0E-6);
		double along = (phase - start) / width;
		int row = tape.row(segment);
		if (tape.isTurn(segment) && segment != pathSegment) {
			double depth = 1.0 - Math.abs(2.0 * Math.clamp(along, 0.0, 1.0) - 1.0);
			return row == 0 ? 0.5 - depth : row - 0.5 + depth;
		}

		int direction = tape.direction(segment);
		return row - 0.5 * direction + along * direction;
	}

	/**
	 * A patch's radius, in whole blocks: a disc of a whole radius comes to a single block at each end, while one in
	 * between ends in a flat side, a 3x3 square under 2, which the rings around it would carry out as straight edges.
	 */
	private static double patchRadius(final double radius) {
		return Math.max(1.0, Math.round(radius));
	}

	/**
	 * The phase {@code distance} out from a piece whose row is that of {@code segment}, in rings around it. The
	 * distance runs from block middle to block middle, and the piece ends halfway to the next block: a block's phase
	 * is that of its own middle, not of its edge, which with bands thinner than a block would fall on their
	 * boundaries.
	 */
	private static double rings(final PainterTape tape, final int segment, final double distance) {
		return Math.max(tape.start(segment), tape.end(segment) + distance - 0.5);
	}

	private static int rowAt(final double place, final int last) {
		return Math.clamp(Mth.floor(place + 0.5), 0, last);
	}

	/**
	 * Rounds of {@link #smoothPlaces}.
	 */
	private static final int SMOOTH_ROUNDS = 8;

	/**
	 * How far apart, in blocks of band thickness, the places of two blocks sharing a face must be for
	 * {@link #smoothPlaces} to even them out.
	 */
	private static final double JUMP = 1.25;

	/**
	 * Whether a block of {@code row}, with {@code near} its nearest stops, would leave room for the bands between
	 * its row and theirs: it is further from each than those bands are thick all told.
	 */
	private static boolean hasRoom(final @Nullable Nearest near, final List<Integer> pieceRows, final PainterSpacing spacing, final int row) {
		if (near == null) {
			return true;
		}

		if (near.firstDistance() <= spacing.between(row, pieceRows.get(near.first()))) {
			return false;
		}

		return near.second() < 0 || near.secondDistance() > spacing.between(row, pieceRows.get(near.second()));
	}

	/**
	 * Whether the path lies on stops alone: every target on it (within half a block) is a stop, or has no room for
	 * the path's row (see {@link #hasRoom}).
	 */
	private static boolean isOnStops(
		final List<BlockPos> targets, final Map<BlockPos, Double> distances, final Map<BlockPos, Integer> pieceOf,
		final Map<BlockPos, Nearest> nearStops, final List<Integer> pieceRows, final PainterSpacing spacing, final int row
	) {
		boolean any = false;
		for (BlockPos pos : targets) {
			if (distances.get(pos) < 0.5) {
				if (!pieceOf.containsKey(pos) && hasRoom(nearStops.get(pos), pieceRows, spacing, row)) {
					return false;
				}

				any = true;
			}
		}

		return any;
	}

	/**
	 * The targets the path reaches without going through a stop, from its patch ({@code patch} out from it) block by
	 * block, even at a corner, along with the stops. What the stops close off, such as the far side of a painted
	 * area, is left out: the paint ends at them.
	 */
	private static Set<BlockPos> unshielded(
		final List<BlockPos> targets, final Map<BlockPos, Double> distances, final Map<BlockPos, Integer> pieceOf, final double patch
	) {
		Set<BlockPos> open = new HashSet<>(pieceOf.keySet());
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		for (BlockPos pos : targets) {
			if (distances.get(pos) <= Math.max(patch, 0.5)) {
				open.add(pos);
				queue.add(pos);
			}
		}

		while (!queue.isEmpty()) {
			BlockPos pos = queue.poll();
			for (BlockPos neighbor : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
				if (distances.containsKey(neighbor) && !open.contains(neighbor)) {
					BlockPos next = neighbor.immutable();
					open.add(next);
					queue.add(next);
				}
			}
		}

		return open;
	}

	/**
	 * Whether a block within a block of {@code pos} (counting faces, and steps on a slope; see {@link PainterTidy#across}) has
	 * a place over {@code jump} from one of its neighbours there.
	 */
	private static boolean jumps(
		final Map<BlockPos, Double> area, final Map<BlockPos, Double> places, final BlockPos pos, final double place, final double jump
	) {
		for (Direction direction : Direction.values()) {
			BlockPos neighbor = PainterTidy.across(area, pos, direction);
			Double other = neighbor == null ? null : places.get(neighbor);
			if (other == null) {
				continue;
			}

			if (Math.abs(other - place) > jump) {
				return true;
			}

			for (Direction further : Direction.values()) {
				BlockPos next = PainterTidy.across(area, neighbor, further);
				Double beyond = next == null ? null : places.get(next);
				if (beyond != null && Math.abs(beyond - other) > jump) {
					return true;
				}
			}
		}

		return false;
	}

	/**
	 * Evens out the places of the painted blocks where they jump: where the ways from different stops meet, the
	 * places on either side can be far apart, which would put rows far apart side by side. There, a few rounds
	 * over, each block moves halfway to the average of its painted neighbours, so the rows between run through.
	 * Elsewhere the gradient stays as it is: evened out all over, its middle and its turns would flatten away.
	 * It all goes by blocks of band thickness, not by rows, so that bands thinner than a block, whose rows change
	 * by more than one from block to block, are no jump.
	 */
	private static void smoothPlaces(
		final List<BlockPos> targets, final Map<BlockPos, Double> distances, final Map<BlockPos, Double> places, final double[] widths
	) {
		PainterSpacing spacing = PainterSpacing.of(widths);
		places.replaceAll((pos, place) -> spacing.thickness(place));
		smoothThickness(targets, distances, places);
		places.replaceAll((pos, thickness) -> spacing.place(thickness));
	}

	/**
	 * {@link #smoothPlaces} on places counted in blocks of band thickness.
	 */
	private static void smoothThickness(final List<BlockPos> targets, final Map<BlockPos, Double> distances, final Map<BlockPos, Double> places) {
		for (int round = 0; round < SMOOTH_ROUNDS; round++) {
			Map<BlockPos, Double> next = new HashMap<>();
			for (BlockPos pos : targets) {
				Double place = places.get(pos);
				if (place == null || !jumps(distances, places, pos, place, JUMP)) {
					continue;
				}

				double sum = 0.0;
				double weights = 0.0;
				for (BlockPos neighbor : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
					Double other = places.get(neighbor);
					int offsets = neighbor.distManhattan(pos);
					if (other != null && offsets > 0) {
						double weight = 1.0 / offsets;
						sum += other * weight;
						weights += weight;
					}
				}

				next.put(pos, weights == 0.0 ? place : (place + sum / weights) / 2.0);
			}

			places.putAll(next);
		}
	}

	/**
	 * Pieces smaller than this many blocks per block of band width are not stops, but painted over like the rest:
	 * strays, a turn's clusters. At the edge of the area every piece counts, as it goes on outside.
	 */
	private static final double MIN_PIECE_PER_WIDTH = 4.0;
	/**
	 * How far in from the edge of the area a piece counts as at the edge.
	 */
	private static final double EDGE = 1.5;

	/**
	 * At full distortion, how far apart the seeds are at least (see {@link #scatterSeeds}), against one lap of the
	 * run, and how much further at none.
	 */
	private static final double SEED_SPACING = 0.55;
	private static final double SEED_SPREAD = 0.9;

	/**
	 * How far the seeds keep from the path, against how far apart they are; and at least half a lap.
	 */
	private static final double SEED_CLEARANCE = 0.5;

	/**
	 * How big a seed's patch is: its radius against its row's band thickness.
	 */
	private static final double SEED_RADIUS = 1.0;

	/**
	 * How big the path's patch of the selected row is: how far it reaches from the path, against the row's band
	 * thickness. As big as a seed's, so the start and the seeds look alike.
	 */
	private static final double PATCH_RADIUS = SEED_RADIUS;

	/**
	 * How far, in blocks, the edge of the path's patch sways, the same way as the bands' boundaries (see
	 * {@link #WAVE}) but further: otherwise, along a straight path, the patch would be a straight strip, and the
	 * bands around it straight too.
	 */
	private static final double PATCH_WAVE = 3.5;

	/**
	 * How far the edge of the path's patch sways at the most against its radius, so that around a click it stays
	 * about as big as a seed's.
	 */
	private static final double PATCH_SWAY = 0.5;

	/**
	 * Seed of the seeds' places, the same everywhere and every time, as the flowers of a Flower Forest: a paint next
	 * to an earlier one has its seeds in the same places, so the two still fit.
	 */
	private static final long SEED_SALT = 0x1B0A_D157L;

	/**
	 * How likely a seed is of each row, by how far in it is from the end of the list it is near: the end row itself,
	 * the next in, the one after; further in, a third as likely each row on. Shares, not chances: those that fit the
	 * list are scaled to add up.
	 */
	private static final double[] SEED_ROW_SHARES = {70.0, 15.0, 5.0};

	/**
	 * How likely a seed is a line rather than a patch: a winding line of the seed's row, as thick as its band, which
	 * the bands around it follow, so that they run as winding lines too rather than only in rings. Seldom of the end
	 * rows, more often the further in, the most in the middle of the list.
	 */
	private static final double LINE_AT_END = 0.1;
	private static final double LINE_IN_MIDDLE = 0.8;

	/**
	 * How long a line seed is, against how far apart the seeds are; how much it bends at each block, and over how
	 * many blocks its bends run.
	 */
	private static final double LINE_LENGTH = 2.5;
	private static final double LINE_BEND = 0.5;
	private static final double LINE_BEND_LENGTH = 7.0;

	/**
	 * With distortion, scatters seeds over the area: patches of the first or the last row, which join the stops as
	 * pieces of their own, so the gradient runs between them, the path and the stops just as it runs between stops,
	 * in rings around each, as around the path. They are the further apart the lower the distortion, keep clear of
	 * the path and the stops, and sit where a hash of the block's place picks, so they do not move from one paint to
	 * the next. Each is near the end of the list further from the row nearest it, so that the ends take turns: mostly
	 * of the end row itself, at times of a row further in (see {@link #SEED_ROW_SHARES}). Some are winding lines
	 * rather than patches, the more the further in (see {@link #LINE_AT_END}).
	 */
	private static void scatterSeeds(
		final PainterTape tape, final double[] widths, final double distortion, final Map<BlockPos, Double> distances,
		final List<BlockPos> targets, final Map<BlockPos, Integer> pieceOf, final List<Integer> pieceRows, final boolean fromPath
	) {
		// Bands thinner than a block count as a block: packed tight, they would crowd the seeds together
		double lap = tape.lengthAtLeast(1.0);
		double spacing = lap * (SEED_SPACING + (1.0 - distortion) * SEED_SPREAD);
		double clearance = Math.max(SEED_CLEARANCE * spacing, lap / 2.0);
		// How far each block is from the path, or from the stops
		Map<BlockPos, Double> clear = new HashMap<>();
		Map<BlockPos, Integer> clearRow = new HashMap<>();
		if (fromPath) {
			clear.putAll(distances);
		} else {
			nearestPieces(distances, pieceOf, pieceRows, null).forEach((pos, near) -> {
				clear.put(pos, near.firstDistance());
				clearRow.put(pos, pieceRows.get(near.first()));
			});
		}

		List<BlockPos> candidates = new ArrayList<>();
		for (BlockPos pos : targets) {
			Double away = clear.get(pos);
			if (away != null && away >= clearance && !pieceOf.containsKey(pos)) {
				candidates.add(pos);
			}
		}

		candidates.sort(Comparator.comparingLong(PainterGradient::seedHash));
		List<BlockPos> seeds = new ArrayList<>();
		List<Integer> seedRows = new ArrayList<>();
		int last = widths.length - 1;
		PainterNoise[] bends = new PainterNoise[3];
		for (int axis = 0; axis < 3; axis++) {
			bends[axis] = new PainterNoise(RandomSource.create(SEED_SALT + axis));
		}

		for (BlockPos candidate : candidates) {
			boolean free = true;
			// The row nearest around, of the path, the stops or the seeds so far: the seed takes the end row further from it
			double nearestAway = clear.get(candidate);
			int nearestRow = fromPath ? pieceRows.get(0) : clearRow.get(candidate);
			for (int index = 0; index < seeds.size(); index++) {
				double away = Math.sqrt(seeds.get(index).distSqr(candidate));
				if (away < spacing) {
					free = false;
					break;
				}

				if (away < nearestAway) {
					nearestAway = away;
					nearestRow = seedRows.get(index);
				}
			}

			if (!free) {
				continue;
			}

			int end = nearestRow * 2 < last ? last : nearestRow * 2 > last ? 0 : (seedHash(candidate) & 1L << 20) == 0 ? 0 : last;
			int in = seedDepth(last, unit(candidate, 1));
			int row = end == 0 ? in : last - in;
			int piece = pieceRows.size();
			pieceRows.add(row);
			double lineChance = last / 2 == 0 ? LINE_AT_END : Mth.lerp((double) in / (last / 2), LINE_AT_END, LINE_IN_MIDDLE);
			List<BlockPos> spine = unit(candidate, 2) < lineChance
				? seedLine(candidate, spacing * LINE_LENGTH, clearance / 2.0, spacing / 3.0, seeds, clear, distances, pieceOf, bends)
				: List.of(candidate);
			// A patch as thick as a band all round; a line as thick as one across
			double radius = spine.size() > 1 ? Math.max(0.5, Math.round(widths[row]) / 2.0) : patchRadius(SEED_RADIUS * widths[row]);
			int reach = (int) Math.ceil(radius);
			for (BlockPos point : spine) {
				seeds.add(point);
				seedRows.add(row);
				for (BlockPos block : BlockPos.betweenClosed(point.offset(-reach, -reach, -reach), point.offset(reach, reach, reach))) {
					if (distances.containsKey(block) && !pieceOf.containsKey(block) && block.distSqr(point) <= radius * radius + 0.01) {
						pieceOf.put(block.immutable(), piece);
					}
				}
			}
		}
	}

	/**
	 * How far in from the end of the list a seed's row is, from {@code pick} between 0 and 1 (see
	 * {@link #SEED_ROW_SHARES}): at most halfway in.
	 */
	private static int seedDepth(final int last, final double pick) {
		int deepest = last / 2;
		double[] shares = new double[deepest + 1];
		double total = 0.0;
		for (int in = 0; in <= deepest; in++) {
			int known = SEED_ROW_SHARES.length - 1;
			shares[in] = in <= known ? SEED_ROW_SHARES[in] : SEED_ROW_SHARES[known] * Math.pow(1.0 / 3.0, in - known);
			total += shares[in];
		}

		double left = pick * total;
		for (int in = 0; in < deepest; in++) {
			left -= shares[in];
			if (left < 0.0) {
				return in;
			}
		}

		return deepest;
	}

	/**
	 * A number from 0 to 1 that a hash of {@code pos} picks, a different one for each {@code salt}.
	 */
	private static double unit(final BlockPos pos, final int salt) {
		return (seedHash(pos.offset(salt * 7919, salt * 104_729, salt * 1_299_709)) >>> 11) * 0x1.0p-53;
	}

	/**
	 * A line seed: from {@code start} one block at a time through the area, its way bending as smooth noise turns
	 * it, for {@code length} blocks, or until it comes within {@code clearance} of the path or the stops, within
	 * {@code apart} of another seed, or to the edge of the area. Its blocks, in order.
	 */
	private static List<BlockPos> seedLine(
		final BlockPos start, final double length, final double clearance, final double apart, final List<BlockPos> seeds,
		final Map<BlockPos, Double> clear, final Map<BlockPos, Double> distances, final Map<BlockPos, Integer> pieceOf,
		final PainterNoise[] bends
	) {
		double angle = unit(start, 3) * Math.PI * 2.0;
		double tilt = unit(start, 4) * 2.0 - 1.0;
		double[] way = normalize(new double[] {Math.cos(angle), tilt, Math.sin(angle)});
		List<BlockPos> line = new ArrayList<>(List.of(start));
		BlockPos at = start;
		for (int step = 1; step < length; step++) {
			for (int axis = 0; axis < 3; axis++) {
				way[axis] += LINE_BEND * wave(bends[axis], at, LINE_BEND_LENGTH);
			}

			way = normalize(way);
			// The next block of the area the way points to the most, ahead
			BlockPos next = null;
			double best = 0.3;
			for (BlockPos near : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
				int dx = near.getX() - at.getX();
				int dy = near.getY() - at.getY();
				int dz = near.getZ() - at.getZ();
				if (dx == 0 && dy == 0 && dz == 0 || !distances.containsKey(near) || pieceOf.containsKey(near) || line.contains(near)) {
					continue;
				}

				double along = (dx * way[0] + dy * way[1] + dz * way[2]) / Math.sqrt(dx * dx + dy * dy + dz * dz);
				if (along > best) {
					best = along;
					next = near.immutable();
				}
			}

			if (next == null || clear.getOrDefault(next, 0.0) < clearance) {
				break;
			}

			for (BlockPos seed : seeds) {
				if (seed.distSqr(next) < apart * apart) {
					return line;
				}
			}

			// Keeps along the surface: the step it took is the way on
			way = normalize(new double[] {next.getX() - at.getX(), next.getY() - at.getY(), next.getZ() - at.getZ()});
			for (int axis = 0; axis < 3; axis++) {
				way[axis] = 0.5 * way[axis];
			}

			line.add(next);
			at = next;
		}

		return line;
	}

	private static double[] normalize(final double[] vector) {
		double length = Math.sqrt(vector[0] * vector[0] + vector[1] * vector[1] + vector[2] * vector[2]);
		if (length < 1.0E-9) {
			return new double[] {1.0, 0.0, 0.0};
		}

		return new double[] {vector[0] / length, vector[1] / length, vector[2] / length};
	}

	private static long seedHash(final BlockPos pos) {
		long hash = SEED_SALT ^ pos.getX() * 0x9E3779B97F4A7C15L ^ pos.getY() * 0xC2B2AE3D27D4EB4FL ^ pos.getZ() * 0x165667B19E3779F9L;
		hash = (hash ^ hash >>> 31) * 0xBF58476D1CE4E5B9L;
		hash = (hash ^ hash >>> 29) * 0x94D049BB133111EBL;
		return hash ^ hash >>> 32;
	}

	/**
	 * Smooth noise from -1 to 1 about, its bends {@code length} blocks across.
	 */
	static double wave(final PainterNoise noise, final BlockPos pos, final double length) {
		return noise.get(pos.getX() / length, pos.getY() / length, pos.getZ() / length);
	}

	/**
	 * How much of the area the stops must cover, all of one row, for the area to be painted over with a gradient
	 * running one way (see {@link #oneWayRow}).
	 */
	private static final double ONE_WAY_COVER = 0.5;

	/**
	 * The row the area is painted over from, one way, or -1. That is so where the stops are all of one row and
	 * cover most of the area, such as a patch of one row painted over again: kept, they would fill it, and nothing
	 * would change. Instead the area becomes a gradient from that row at its edge, the furthest from the path, in
	 * through the other rows to the end row furthest from it, which fills the middle (see {@link #oneWayPlace}).
	 */
	private static int oneWayRow(final Map<BlockPos, Integer> pieceOf, final List<Integer> pieceRows, final int targets) {
		if (pieceRows.size() < 2 || pieceOf.size() < targets * ONE_WAY_COVER) {
			return -1;
		}

		int row = pieceRows.get(1);
		for (int piece = 2; piece < pieceRows.size(); piece++) {
			if (pieceRows.get(piece) != row) {
				return -1;
			}
		}

		return row;
	}

	/**
	 * A block's place in a gradient running one way, from {@code edgeRow} at {@code farthest} from the path in to
	 * the end row furthest from it, each band at its own thickness from the edge in; the end row fills what is
	 * left in the middle. Where the area is too small for all the bands, the end row's too, they are squeezed to
	 * fit.
	 */
	private static double oneWayPlace(
		final PainterSpacing spacing, final double[] widths, final int edgeRow, final double distance, final double farthest
	) {
		int last = widths.length - 1;
		int middleRow = edgeRow * 2 >= last ? 0 : last;
		// The thickness of the bands from the edge row's outer edge to the middle row's far one
		double span = edgeRow > middleRow ? spacing.before()[edgeRow + 1] : spacing.before()[last + 1] - spacing.before()[edgeRow];
		// How far in from the edge, block middle to block middle, stretched where the bands do not fit
		double in = (farthest - distance) * Math.max(1.0, span / Math.max(farthest, 1.0E-6));
		double thickness = edgeRow > middleRow ? spacing.before()[edgeRow + 1] - in : spacing.before()[edgeRow] + in;
		return spacing.place(Math.clamp(thickness, 0.0, spacing.before()[last + 1] - 1.0E-6));
	}

	/**
	 * Groups the targets that are already one of the rows' blocks into pieces, the stops: blocks of one row
	 * touching, even at a corner. What looks painted wrong is left out, so that painting there again puts it right:
	 * blocks sharing a face with a block of a row apart (see {@link PainterSpacing#apart}), along with everything touching
	 * them, and small pieces inside the area (see {@link #MIN_PIECE_PER_WIDTH}). Each piece's number goes in
	 * {@code pieceOf} for its blocks, its row at that index of {@code pieceRows}.
	 */
	private static void findPieces(
		final List<BlockPos> targets, final Map<BlockPos, Integer> existing, final PainterSpacing spacing, final double[] widths,
		final double reach, final Map<BlockPos, Double> distances, final Map<BlockPos, Integer> pieceOf, final List<Integer> pieceRows
	) {
		Map<BlockPos, Integer> stops = new HashMap<>(existing);
		double averageWidth = Arrays.stream(widths).average().orElse(1.0);
		int smallest = (int) Math.ceil(MIN_PIECE_PER_WIDTH * averageWidth);

		Set<BlockPos> wrong = new HashSet<>();
		stops.forEach((pos, row) -> {
			for (Direction direction : Direction.values()) {
				BlockPos next = PainterTidy.across(distances, pos, direction);
				Integer other = next == null ? null : stops.get(next);
				if (other != null && PainterTidy.clash(stops, spacing, pos, row, next, other, direction.getAxis())) {
					BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1)).forEach(near -> wrong.add(near.immutable()));
					break;
				}
			}
		});
		stops.keySet().removeAll(wrong);

		Set<BlockPos> grouped = new HashSet<>();
		for (BlockPos pos : targets) {
			if (!stops.containsKey(pos) || !grouped.add(pos)) {
				continue;
			}

			int row = stops.get(pos);
			List<BlockPos> found = new ArrayList<>(List.of(pos));
			for (int index = 0; index < found.size(); index++) {
				BlockPos block = found.get(index);
				for (BlockPos neighbor : BlockPos.betweenClosed(block.offset(-1, -1, -1), block.offset(1, 1, 1))) {
					Integer other = stops.get(neighbor);
					if (other != null && other == row && !grouped.contains(neighbor)) {
						BlockPos next = neighbor.immutable();
						grouped.add(next);
						found.add(next);
					}
				}
			}

			if (found.size() < smallest && found.stream().allMatch(block -> distances.get(block) < reach - EDGE)) {
				continue;
			}

			int piece = pieceRows.size();
			pieceRows.add(row);
			found.forEach(block -> pieceOf.put(block, piece));
		}
	}

	/**
	 * The row {@code block} belongs to, or -1 when it is none of the rows. Blocks go by material, so the stairs a row
	 * painted still count as that row.
	 */
	static int rowOf(final List<Block> blocks, final Block block) {
		Block material = BlockBrushPainter.findBase(block);
		for (int row = 0; row < blocks.size(); row++) {
			Block candidate = blocks.get(row);
			if (candidate == block || BlockBrushPainter.findBase(candidate) == material) {
				return row;
			}
		}

		return -1;
	}

	/**
	 * Where among the filled rows ({@code slots}) the gradient starts: the selected row, or the nearest filled one
	 * past it in the gradient's direction when it is empty.
	 */
	static int startRow(final PainterSettings settings, final List<Integer> slots) {
		int selected = settings.selectedSlot();
		if (settings.gradientUp()) {
			for (int row = slots.size() - 1; row >= 0; row--) {
				if (slots.get(row) <= selected) {
					return row;
				}
			}

			return 0;
		}

		for (int row = 0; row < slots.size(); row++) {
			if (slots.get(row) >= selected) {
				return row;
			}
		}

		return slots.size() - 1;
	}

	/**
	 * How many blocks thick the first and the last rows' bands at 100% are, when the band width is under a block; an
	 * automatic weight makes them no thinner. Thinner, they would not hold together as patches and bands.
	 */
	private static final double THIN_END_WIDTH = 1.5;

	/**
	 * TEMPORARY: whether {@link #THIN_END_WIDTH} applies; off for trying out end rows as thin as the rest.
	 */
	private static final boolean THIN_ENDS = false;

	/**
	 * Each filled row's band thickness in blocks: the band width times its weight in percent, or for an automatic
	 * weight, what {@link #autoPercents} works out. With a band width under a block, only the rows between the ends
	 * are squeezed: the first and the last stay patches and bands of their own (see {@link #THIN_END_WIDTH}), with
	 * the rest packed tight between them, as where Blend joins up stops a few blocks apart.
	 */
	static double[] bandWidths(final PainterSettings.Options options, final PainterPattern pattern, final List<Integer> slots, final List<Integer> colors) {
		double[] auto = autoPercents(slots, colors);
		double[] widths = new double[slots.size()];
		for (int row = 0; row < widths.length; row++) {
			int percent = options.weight(pattern, slots.get(row));
			boolean thinEnd = THIN_ENDS && (row == 0 || row == widths.length - 1) && options.bandWidth() < 1.0;
			double width = thinEnd ? THIN_END_WIDTH : options.bandWidth();
			double autoPercent = thinEnd ? Math.max(auto[row], 100.0) : auto[row];
			widths[row] = width * (percent == PainterSettings.Options.AUTO_WEIGHT ? autoPercent : percent) / 100.0;
		}

		return widths;
	}

	private static final double AUTO_MIN_PERCENT = 50.0;
	private static final double AUTO_MAX_PERCENT = 150.0;

	/**
	 * Automatic weights, so that the color changes evenly across the gradient: each row stands for the stretch of
	 * colors from halfway to the row before it to halfway to the row after it (an end row, as the gradient turns
	 * there, for the whole step to its one neighbour), and its band is as thick as that stretch is long against the
	 * other rows', within 50% to 150%. Color distances are measured in Oklab, where equal distances look about
	 * equally different. 100% for every row when there are fewer than three, or a color is missing.
	 */
	private static double[] autoPercents(final List<Integer> slots, final List<Integer> colors) {
		int count = slots.size();
		double[] percents = new double[count];
		Arrays.fill(percents, 100.0);
		if (count < 3 || colors.size() < PainterSettings.ROWS) {
			return percents;
		}

		double[][] labs = new double[count][];
		for (int row = 0; row < count; row++) {
			int color = colors.get(slots.get(row));
			if (color == 0) {
				return percents;
			}

			labs[row] = oklab(color);
		}

		double[] steps = new double[count - 1];
		for (int row = 0; row < count - 1; row++) {
			double l = labs[row][0] - labs[row + 1][0];
			double a = labs[row][1] - labs[row + 1][1];
			double b = labs[row][2] - labs[row + 1][2];
			steps[row] = Math.sqrt(l * l + a * a + b * b);
		}

		double[] stretches = new double[count];
		stretches[0] = steps[0];
		stretches[count - 1] = steps[count - 2];
		for (int row = 1; row < count - 1; row++) {
			stretches[row] = (steps[row - 1] + steps[row]) / 2.0;
		}

		double average = Arrays.stream(stretches).average().orElse(0.0);
		if (average <= 1.0E-6) {
			return percents;
		}

		for (int row = 0; row < count; row++) {
			percents[row] = Math.clamp(100.0 * stretches[row] / average, AUTO_MIN_PERCENT, AUTO_MAX_PERCENT);
		}

		return percents;
	}

	/**
	 * An sRGB color in Oklab (L, a, b).
	 */
	private static double[] oklab(final int argb) {
		double r = linear((argb >> 16 & 0xFF) / 255.0);
		double g = linear((argb >> 8 & 0xFF) / 255.0);
		double b = linear((argb & 0xFF) / 255.0);
		double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
		double m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
		double s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
		return new double[] {
			0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
			1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
			0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
		};
	}

	private static double linear(final double channel) {
		return channel <= 0.04045 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
	}

	/**
	 * A block's nearest piece of stops and the nearest piece of another row ({@code second} -1 when there is none),
	 * with their distances.
	 */
	private record Nearest(int first, double firstDistance, int second, double secondDistance) {
	}

	private static long pairKey(final int a, final int b) {
		return (long) Math.min(a, b) << 32 | Math.max(a, b);
	}

	/**
	 * For each target, its nearest piece of stops and its nearest piece of another row, measured along paths through
	 * the area, from block to block across faces, edges and corners (1, 1.41 and 1.73 apart). The path (piece 0),
	 * given {@code patchEdges}, starts at each target's distance past its patch's edge there, plus half a block, but for those whose
	 * edge is negative infinity, which it only reaches through the others. A Dijkstra search from all pieces at once, where
	 * each block is reached at most once for each row, and twice in all.
	 */
	private static Map<BlockPos, Nearest> nearestPieces(
		final Map<BlockPos, Double> distances, final Map<BlockPos, Integer> pieceOf, final List<Integer> pieceRows,
		final Map<BlockPos, Double> patchEdges
	) {
		record Step(BlockPos pos, int piece, double distance) {
		}

		PriorityQueue<Step> queue = new PriorityQueue<>(Comparator.comparingDouble(Step::distance));
		if (patchEdges != null) {
			distances.forEach((pos, distance) -> {
				double edge = patchEdges.get(pos);
				if (edge > Double.NEGATIVE_INFINITY) {
					// From the patch's edge as from its outermost blocks, half a block in, as from any other piece
					queue.add(new Step(pos, 0, Math.max(0.0, distance - edge) + 0.5));
				}
			});
		}

		pieceOf.forEach((pos, piece) -> queue.add(new Step(pos, piece, 0.0)));
		Map<BlockPos, Nearest> nearest = new HashMap<>();
		while (!queue.isEmpty()) {
			Step step = queue.poll();
			int row = pieceRows.get(step.piece());
			Nearest found = nearest.get(step.pos());
			if (found == null) {
				nearest.put(step.pos(), new Nearest(step.piece(), step.distance(), -1, 0.0));
			} else if (found.second() < 0 && pieceRows.get(found.first()) != row) {
				nearest.put(step.pos(), new Nearest(found.first(), found.firstDistance(), step.piece(), step.distance()));
			} else {
				continue;
			}

			for (BlockPos neighbor : BlockPos.betweenClosed(step.pos().offset(-1, -1, -1), step.pos().offset(1, 1, 1))) {
				if (!distances.containsKey(neighbor)) {
					continue;
				}

				Nearest reached = nearest.get(neighbor);
				if (reached != null && (reached.second() >= 0 || pieceRows.get(reached.first()) == row)) {
					continue;
				}

				int offsets = neighbor.distManhattan(step.pos());
				queue.add(new Step(neighbor.immutable(), step.piece(), step.distance() + STEP_LENGTHS[offsets]));
			}
		}

		return nearest;
	}

	/**
	 * How far apart two blocks are that share a face (1 offset), an edge (2) or a corner (3).
	 */
	private static final double[] STEP_LENGTHS = {0.0, 1.0, Math.sqrt(2.0), Math.sqrt(3.0)};

	/**
	 * Picks for each piece of stops its segment of the run, one of its row's. The path's is the start segment
	 * ({@code pathCounts}), or else the biggest piece's is its row's nearest to it, whatever the selected row; from
	 * there, nearest pairs of pieces first, each next piece takes the segment that puts it as far along the run from
	 * its partner as the two are apart in blocks (by ratio), so the bands between them keep near their own
	 * thickness: two stops far apart get a gradient that turns back and forth between them. With bands under a
	 * block, squeezing counts for more than stretching, the more the thinner they are. Next to the path, the
	 * way the gradient runs is preferred a little. A piece paired with none placed takes its row's first segment.
	 */
	private static int[] occurrences(
		final PainterTape tape, final List<Integer> pieceRows, final Map<BlockPos, Integer> pieceOf, final Map<Long, Double> gaps,
		final int startSegment, final boolean pathCounts
	) {
		record Link(double gap, int from, int to) {
		}

		int pieces = pieceRows.size();
		List<List<Link>> links = new ArrayList<>();
		for (int piece = 0; piece < pieces; piece++) {
			links.add(new ArrayList<>());
		}

		gaps.forEach((key, gap) -> {
			int a = (int) (key >>> 32);
			int b = (int) (long) key;
			links.get(a).add(new Link(gap, a, b));
			links.get(b).add(new Link(gap, b, a));
		});

		double thinnest = 1.0;
		for (double width : tape.widths()) {
			thinnest = Math.min(thinnest, width);
		}

		// Bands under a block, squeezed further, would lose their rows
		double squeezeCost = 1.0 / (thinnest * thinnest * thinnest);
		int[] occurrences = new int[pieces];
		boolean[] placed = new boolean[pieces];
		PriorityQueue<Link> queue = new PriorityQueue<>(Comparator.comparingDouble(Link::gap));
		occurrences[0] = startSegment;
		placed[0] = true;
		int root = 0;
		if (!pathCounts) {
			int[] sizes = new int[pieces];
			pieceOf.values().forEach(piece -> sizes[piece]++);
			for (int piece = 1; piece < pieces; piece++) {
				if (sizes[piece] > sizes[root]) {
					root = piece;
				}
			}

			occurrences[root] = nearestOccurrence(tape, pieceRows.get(root), startSegment);
			placed[root] = true;
		}

		queue.addAll(links.get(root));
		int unplaced = 1;
		while (true) {
			while (!queue.isEmpty()) {
				Link link = queue.poll();
				if (placed[link.to()]) {
					continue;
				}

				double bestCost = Double.MAX_VALUE;
				int best = 0;
				for (int segment : tape.occurrences(pieceRows.get(link.to()), occurrences[link.from()])) {
					occurrences[link.to()] = segment;
					double[] edges = edges(tape, occurrences, Math.min(link.from(), link.to()), Math.max(link.from(), link.to()));
					double span = Math.max(Math.abs(edges[1] - edges[0]), 0.5);
					double ratio = Math.log(span / Math.max(link.gap(), 0.5));
					double cost = ratio > 0.0 ? squeezeCost * ratio : -ratio;
					if (link.from() == 0 && segment < occurrences[0]) {
						cost += AGAINST_DIRECTION_COST;
					}

					if (cost < bestCost) {
						bestCost = cost;
						best = segment;
					}
				}

				occurrences[link.to()] = best;
				placed[link.to()] = true;
				for (Link onward : links.get(link.to())) {
					if (!placed[onward.to()]) {
						queue.add(onward);
					}
				}
			}

			while (unplaced < pieces && placed[unplaced]) {
				unplaced++;
			}

			if (unplaced >= pieces) {
				return occurrences;
			}

			occurrences[unplaced] = nearestOccurrence(tape, pieceRows.get(unplaced), startSegment);
			placed[unplaced] = true;
			queue.addAll(links.get(unplaced));
		}
	}

	private static final double AGAINST_DIRECTION_COST = 0.3;

	private static int nearestOccurrence(final PainterTape tape, final int row, final int around) {
		return tape.occurrences(row, around).stream().min(Comparator.comparingInt(segment -> Math.abs(segment - around))).orElse(around);
	}

	/**
	 * Where the run is at the facing sides of pieces {@code a} and {@code b} ({@code a} the lower number). A stop
	 * covers its segment, so its facing side is the segment's end towards the other; the path sits at its segment's
	 * start, its band running out from it towards the other.
	 */
	private static double[] edges(final PainterTape tape, final int[] occurrences, final int a, final int b) {
		int from = occurrences[a];
		int to = occurrences[b];
		boolean up = to > from;
		double start = up ? tape.end(from) : tape.start(from);
		return new double[] {start, up ? tape.start(to) : tape.end(to)};
	}

	/**
	 * The phase of a block between two pieces of stops: from the one's facing side to the other's, by how far along
	 * the way between them it is. Off to the side of the way, and behind a stop, it carries on past the nearer stop
	 * at one per block, beyond its band: behind a stop the gradient goes on the way it came, and to the side of it
	 * the stop's own band carries on.
	 */
	private static double phaseBetween(final PainterTape tape, final int[] occurrences, final Map<Long, Double> gaps, final Nearest near) {
		boolean firstIsA = near.first() < near.second();
		int a = firstIsA ? near.first() : near.second();
		int b = firstIsA ? near.second() : near.first();
		double toA = firstIsA ? near.firstDistance() : near.secondDistance();
		double toB = firstIsA ? near.secondDistance() : near.firstDistance();
		double gap = Math.max(gaps.get(pairKey(a, b)), 0.5);
		double[] edges = edges(tape, occurrences, a, b);
		double direction = occurrences[b] > occurrences[a] ? 1.0 : -1.0;
		// How far along the way from a (0) to b (gap), and how far off it
		double along = Math.clamp((toA - toB + gap) / 2.0, 0.0, gap);
		// No further off than the nearer piece is: the gap is the shortest between the two anywhere, and here, by a
		// long piece's far end, the way can be longer
		double off = Math.clamp((toA + toB - gap) / 2.0, 0.0, Math.min(toA, toB));
		double side = 1.0 - 2.0 * along / gap;
		int nearer = side > 0.0 ? occurrences[a] : occurrences[b];
		double skipped = (tape.end(nearer) - tape.start(nearer)) * Math.min(1.0, off);
		return edges[0] + (edges[1] - edges[0]) * along / gap - Math.copySign(Math.sqrt(Math.abs(side)), side) * (off + skipped) * direction;
	}

	/**
	 * How far below the deepest point of a turn, in rows, its core reaches (see {@link #shapeTurns}).
	 */
	private static final double CORE = 0.25;

	/**
	 * Shapes the end rows where the run turns at them, so that they come out as clean patches and bands, as the start
	 * does: around its peak the gradient lies nearly flat, and the end row would follow every little bend of it. Each
	 * turn's core, its blocks within {@link #CORE} of the deepest around them, grows by half a band's thickness every way (a
	 * block at least) into the end row: a peak becomes a round patch, a ridge a band of even thickness. What else of
	 * the turn there was goes to the next row. A turn cut short by the edge of the area, and the band the path starts
	 * in ({@code startRow}), stay as they are.
	 */
	private static void shapeTurns(
		final List<BlockPos> targets, final Map<BlockPos, Double> places, final Map<BlockPos, Integer> rows,
		final Map<BlockPos, Integer> ideals, final double[] widths, final int startRow, final Map<BlockPos, Double> distances,
		final double reach
	) {
		int last = widths.length - 1;
		Set<BlockPos> seen = new HashSet<>();
		for (BlockPos pos : targets) {
			Integer end = ideals.get(pos);
			if (end == null || end != 0 && end != last || !seen.add(pos)) {
				continue;
			}

			List<BlockPos> turn = new ArrayList<>(List.of(pos));
			boolean keep = false;
			for (int index = 0; index < turn.size(); index++) {
				BlockPos block = turn.get(index);
				keep |= distances.get(block) >= reach - EDGE || end == startRow && distances.get(block) < widths[end] + 1.0;
				for (BlockPos neighbor : BlockPos.betweenClosed(block.offset(-1, -1, -1), block.offset(1, 1, 1))) {
					Integer other = ideals.get(neighbor);
					if (other != null && other.equals(end) && !seen.contains(neighbor)) {
						BlockPos found = neighbor.immutable();
						seen.add(found);
						turn.add(found);
					}
				}
			}

			if (keep) {
				continue;
			}

			// The core, then everything within reach of it, through the painted blocks
			double radius = Math.max(1.0, widths[end] / 2.0) + 0.01;
			Map<BlockPos, BlockPos> source = new HashMap<>();
			ArrayDeque<BlockPos> queue = new ArrayDeque<>();
			// A block is of the core if it is near as deep as the deepest around it: the core of each peak and ridge
			int around = (int) Math.ceil(widths[end]) + 1;
			Set<BlockPos> inTurn = new HashSet<>(turn);
			for (BlockPos block : turn) {
				double depth = depth(places, block, end);
				double deepestAround = depth;
				for (BlockPos other : BlockPos.betweenClosed(block.offset(-around, -around, -around), block.offset(around, around, around))) {
					if (inTurn.contains(other)) {
						deepestAround = Math.max(deepestAround, depth(places, other, end));
					}
				}

				if (depth >= deepestAround - CORE) {
					source.put(block, block);
					queue.add(block);
				}
			}

			while (!queue.isEmpty()) {
				BlockPos block = queue.poll();
				BlockPos from = source.get(block);
				for (Direction direction : Direction.values()) {
					BlockPos neighbor = PainterTidy.across(distances, block, direction);
					if (neighbor != null && ideals.containsKey(neighbor) && !source.containsKey(neighbor) && Math.sqrt(neighbor.distSqr(from)) <= radius) {
						source.put(neighbor, from);
						queue.add(neighbor);
					}
				}
			}

			int next = end == 0 ? 1 : last - 1;
			for (BlockPos block : turn) {
				if (!source.containsKey(block)) {
					rows.put(block, next);
					ideals.put(block, next);
				}
			}

			for (BlockPos block : source.keySet()) {
				rows.put(block, end);
				ideals.put(block, end);
				seen.add(block);
			}
		}
	}

	/**
	 * How far, in rows, {@code pos} is into the end row {@code end}: from 0 at its edge to 1 at its deepest, below 0
	 * outside it.
	 */
	private static double depth(final Map<BlockPos, Double> places, final BlockPos pos, final int end) {
		double place = places.get(pos);
		return end == 0 ? 0.5 - place : place - (end - 0.5);
	}

}
