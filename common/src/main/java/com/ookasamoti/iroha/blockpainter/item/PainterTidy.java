package com.ookasamoti.iroha.blockpainter.item;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.jspecify.annotations.Nullable;

/**
 * The rules a Gradient's bands are tidied to, as they look side by side (see {@link #tidy}). Throughout, two blocks
 * share a face as they look: on a slope or a staircase, a block a step up or down with nothing between counts too
 * (see {@link #across}).
 */
final class PainterTidy {
	private PainterTidy() {
	}

	/**
	 * The directions and the axes, made once: {@code values()} makes a new array each time.
	 */
	private static final Direction[] DIRECTIONS = Direction.values();
	private static final Direction.Axis[] AXIS_VALUES = Direction.Axis.values();

	/**
	 * Tidies the bands of a laid out gradient to the rules below, in order.
	 * <ol>
	 * <li>Blocks of rows apart (see {@link PainterSpacing#apart}) never share a face, but where a band runs across
	 * between them at a slant (see {@link #clash}; {@link #separate}).
	 * <li>A block of a row a block thick or more shares a face with its own row, or is joined to it at a single
	 * corner ({@link #removeDots}).
	 * <li>No edge between rows runs too evenly: straight for three blocks or more, at 45 degrees for
	 * {@link #DIAGONAL}, or zigzagging a block to and fro for {@link #ZIGZAG} ({@link #breakEvenEdges}).
	 * </ol>
	 * Only the blocks in {@code ideals} move, each to within a row of the row it belongs to there; the rest (the
	 * stops, the patches of the path and the seeds) stay.
	 */
	static void tidy(
		final List<BlockPos> targets, final Map<BlockPos, Integer> rows, final Map<BlockPos, Integer> ideals, final PainterSpacing spacing,
		final RandomSource random
	) {
		separate(rows, ideals, spacing, spacing.widths().length - 1);
		removeDots(targets, rows, ideals, spacing);
		breakEvenEdges(targets, rows, ideals, spacing, random);
	}

	/**
	 * How many times, on average, {@link #separate} may move each block painted.
	 */
	private static final int SEPARATE_MOVES = 4;

	/**
	 * Moves blocks one row at a time until no two that share a face clash (see {@link #clash}).
	 * Of the two, the one further from its own row (swaying put it there) moves back towards it; when both are where
	 * they belong, one steps towards the other's row. Only blocks in {@code ideals} move.
	 */
	static void separate(final Map<BlockPos, Integer> rows, final Map<BlockPos, Integer> ideals, final PainterSpacing spacing, final int last) {
		ArrayDeque<BlockPos> queue = new ArrayDeque<>(ideals.keySet());
		int moves = ideals.size() * SEPARATE_MOVES;
		while (!queue.isEmpty() && moves > 0) {
			BlockPos pos = queue.poll();
			for (Direction direction : DIRECTIONS) {
				BlockPos neighbor = across(rows, pos, direction);
				Integer other = neighbor == null ? null : rows.get(neighbor);
				int row = rows.get(pos);
				if (other == null || !clash(rows, spacing, pos, row, neighbor, other, direction.getAxis())) {
					continue;
				}

				int posSway = ideals.containsKey(pos) ? Math.abs(row - ideals.get(pos)) : -1;
				int neighborSway = ideals.containsKey(neighbor) ? Math.abs(other - ideals.get(neighbor)) : -1;
				if (posSway < 0 && neighborSway < 0) {
					continue;
				}

				BlockPos moved = posSway >= neighborSway ? pos : neighbor;
				int from = rows.get(moved);
				int ideal = ideals.get(moved);
				int towards = from != ideal ? ideal : rows.get(moved == pos ? neighbor : pos);
				rows.put(moved, Math.clamp(from + Integer.signum(towards - from), 0, last));
				moves--;
				queue.add(pos);
				queue.add(neighbor);
				break;
			}
		}
	}

	/**
	 * The target next to {@code pos} across {@code face} as it looks: the one sharing that face, or where there is
	 * none, one a step up or down from it, on a slope or a staircase, touching {@code pos} only along an edge with
	 * nothing of the area between (not {@code pos} moved that way either). Null if there is neither.
	 *
	 * @param targets the area's blocks, as keys
	 */
	static @Nullable BlockPos across(final Map<BlockPos, ?> targets, final BlockPos pos, final Direction face) {
		return along(targets, pos, face, face.getAxis());
	}

	/**
	 * {@link #across}, only through steps that do not go along {@code axis}: the next block in a line running across
	 * that axis.
	 */
	private static @Nullable BlockPos along(final Map<BlockPos, ?> targets, final BlockPos pos, final Direction direction, final Direction.Axis axis) {
		BlockPos next = pos.relative(direction);
		if (targets.containsKey(next)) {
			return next;
		}

		for (Direction step : DIRECTIONS) {
			if (step.getAxis() == direction.getAxis() || step.getAxis() == axis) {
				continue;
			}

			BlockPos stepped = next.relative(step);
			if (targets.containsKey(stepped) && !targets.containsKey(pos.relative(step))) {
				return stepped;
			}
		}

		return null;
	}

	/**
	 * Whether {@code other} is a target of the same row as {@code pos}.
	 */
	private static boolean sameRow(final Map<BlockPos, Integer> rows, final BlockPos pos, final BlockPos other) {
		Integer row = rows.get(other);
		return row != null && row.equals(rows.get(pos));
	}

	/**
	 * How many blocks of its own row share a face with {@code pos}.
	 */
	private static int faceTouches(final Map<BlockPos, Integer> rows, final BlockPos pos) {
		int touches = 0;
		for (Direction direction : DIRECTIONS) {
			BlockPos next = across(rows, pos, direction);
			if (next != null && sameRow(rows, pos, next)) {
				touches++;
			}
		}

		return touches;
	}

	/**
	 * How many blocks of its own row touch {@code pos} only at an edge or a corner.
	 */
	private static int cornerTouches(final Map<BlockPos, Integer> rows, final BlockPos pos) {
		int touches = 0;
		for (BlockPos neighbor : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
			if (neighbor.distManhattan(pos) >= 2 && sameRow(rows, pos, neighbor)) {
				touches++;
			}
		}

		return touches;
	}

	/**
	 * Whether {@code pos} could take {@code row} with no face neighbour it clashes with (see {@link #clash}).
	 */
	private static boolean fits(final Map<BlockPos, Integer> rows, final PainterSpacing spacing, final BlockPos pos, final int row) {
		for (Direction direction : DIRECTIONS) {
			BlockPos next = across(rows, pos, direction);
			Integer other = next == null ? null : rows.get(next);
			if (other != null && clash(rows, spacing, pos, row, next, other, direction.getAxis())) {
				return false;
			}
		}

		return true;
	}

	/**
	 * Whether {@code pos} of {@code row} and {@code next} of {@code other}, sharing a face across {@code axis}, look
	 * wrong together: rows apart (see {@link PainterSpacing#apart}), unless only one row lies between them and both
	 * have a block of it beside them, across the line between them: a thin band running across there at a slant,
	 * which shows in the other direction instead.
	 */
	static boolean clash(
		final Map<BlockPos, Integer> rows, final PainterSpacing spacing, final BlockPos pos, final int row, final BlockPos next, final int other,
		final Direction.Axis axis
	) {
		if (!spacing.apart(row, other)) {
			return false;
		}

		if (Math.abs(row - other) != 2) {
			return true;
		}

		int middle = (row + other) / 2;
		return !beside(rows, pos, middle, axis) || !beside(rows, next, middle, axis);
	}

	/**
	 * Whether {@code pos} shares a face with a block of {@code row} across {@code axis}, not along it.
	 */
	private static boolean beside(final Map<BlockPos, Integer> rows, final BlockPos pos, final int row, final Direction.Axis axis) {
		for (Direction direction : DIRECTIONS) {
			if (direction.getAxis() == axis) {
				continue;
			}

			BlockPos next = across(rows, pos, direction);
			Integer other = next == null ? null : rows.get(next);
			if (other != null && other == row) {
				return true;
			}
		}

		return false;
	}

	/**
	 * A block sharing no face with its row either touches it at exactly one corner or takes the row most of its
	 * surroundings have (of those it fits): a block alone, or one hanging between two or more corners, looks like a
	 * stray. A few rounds, as a change can leave a neighbour stray. A row thinner than a block may only show as lone
	 * blocks, so its blocks stay.
	 */
	static void removeDots(final List<BlockPos> targets, final Map<BlockPos, Integer> rows, final Map<BlockPos, Integer> ideals, final PainterSpacing spacing) {
		for (int round = 0; round < DOT_ROUNDS; round++) {
			boolean changed = false;
			for (BlockPos pos : targets) {
				if (!ideals.containsKey(pos) || spacing.isThin(rows.get(pos)) || faceTouches(rows, pos) > 0 || cornerTouches(rows, pos) == 1) {
					continue;
				}

				int row = rows.get(pos);
				Map<Integer, Integer> around = new HashMap<>();
				for (BlockPos neighbor : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
					Integer other = rows.get(neighbor);
					if (other != null && other != row) {
						around.merge(other, 1, Integer::sum);
					}
				}

				Optional<Integer> chosen = around.entrySet().stream()
					.filter(entry -> fits(rows, spacing, pos, entry.getKey()))
					.max(Map.Entry.<Integer, Integer>comparingByValue().thenComparing(entry -> -Math.abs(entry.getKey() - ideals.get(pos))))
					.map(Map.Entry::getKey);
				if (chosen.isPresent()) {
					rows.put(pos, chosen.get());
					changed = true;
				}
			}

			if (!changed) {
				return;
			}
		}
	}

	private static final int DOT_ROUNDS = 3;

	/**
	 * Rounds of {@link #breakEvenEdges}.
	 */
	private static final int STRAIGHT_ROUNDS = 4;

	/**
	 * How many blocks behind a move {@link #breakEvenEdges} may push along with it.
	 */
	/**
	 * What a block joined to its row only at corners counts for in {@link #straightGain}, against the middle of a
	 * straight run: breaking runs up is not worth scattering blocks.
	 */
	private static final int LONE_COST = 2;

	/**
	 * 1 if {@code pos} is a block of a row thicker than a block with no face on its row, joined to it only at
	 * corners; else 0.
	 */
	private static int lone(final Map<BlockPos, Integer> rows, final PainterSpacing spacing, final BlockPos pos) {
		Integer row = rows.get(pos);
		return row != null && !spacing.isThin(row) && faceTouches(rows, pos) == 0 ? 1 : 0;
	}
	private static final int PUSH_DEPTH = 2;

	/**
	 * Breaks up edges that run too evenly (see {@link #tidy}): where blocks of a row run so along a face of another
	 * row, one block at a time goes over to the row across, or the block across comes over, whichever leaves fewer
	 * such runs around (see {@link #straightGain}). Where that would put it face to face with a row apart, the block behind is pushed a row along too (and
	 * so on, a few deep), so that the bands kink together. A move is only made where it leaves fewer runs, keeps rows
	 * apart from sharing a face, strays no block and keeps each block within a row of where it belongs. Stops never
	 * move, nor the patches of the path and the seeds; the rows the run turns at do, so that their patches' edges are
	 * no straighter than the rest.
	 */
	static void breakEvenEdges(
		final List<BlockPos> targets, final Map<BlockPos, Integer> rows, final Map<BlockPos, Integer> ideals, final PainterSpacing spacing,
		final RandomSource random
	) {
		// What straightGain and evenEdges come to for each block as the rows stand, until they change
		Map<BlockPos, Integer> scores = new HashMap<>();
		Map<BlockPos, Integer> evens = new HashMap<>();
		for (int round = 0; round < STRAIGHT_ROUNDS; round++) {
			boolean changed = false;
			for (BlockPos pos : targets) {
				Integer row = rows.get(pos);
				if (row == null || !isStraightMiddle(rows, pos) && evens.computeIfAbsent(pos, key -> evenEdges(rows, key)) == 0) {
					continue;
				}

				Map<BlockPos, Integer> best = null;
				// A move that changes nothing around may still free a run further on: tried at times, but not last
				int bestGain = 0;
				double bestTie = 0.0;
				for (Direction direction : DIRECTIONS) {
					BlockPos across = across(rows, pos, direction);
					Integer other = across == null ? null : rows.get(across);
					if (other == null || other.equals(row)) {
						continue;
					}

					for (int option = 0; option < 2; option++) {
						Map<BlockPos, Integer> moves = new HashMap<>();
						if (!plan(rows, ideals, spacing, option == 0 ? pos : across, option == 0 ? other : row, PUSH_DEPTH, moves)) {
							continue;
						}

						int gain = straightGain(rows, spacing, moves, scores, evens);
						double tie = random.nextDouble();
						if (gain > bestGain || gain == bestGain && tie > bestTie) {
							best = moves;
							bestGain = gain;
							bestTie = tie;
						}
					}
				}

				if (best != null && (bestGain > 0 || round < STRAIGHT_ROUNDS - 1 && random.nextBoolean())) {
					rows.putAll(best);
					// Only what the moved blocks could change is worked out again
					forgetNear(scores, best.keySet(), SCORE_REACH);
					forgetNear(evens, best.keySet(), EVEN_REACH);
					changed = true;
				}
			}

			if (!changed) {
				return;
			}
		}
	}

	/**
	 * Plans {@code pos} going over to {@code row} into {@code moves}, with the blocks it would then face that are of a
	 * row apart pushed a row towards it, up to {@code depth} deep. False if it cannot be done: a block not in {@code ideals} would
	 * have to move, a block would leave the row next to where it belongs, or would end up with no face on its row.
	 */
	private static boolean plan(
		final Map<BlockPos, Integer> rows, final Map<BlockPos, Integer> ideals, final PainterSpacing spacing, final BlockPos pos, final int row,
		final int depth, final Map<BlockPos, Integer> moves
	) {
		Integer ideal = ideals.get(pos);
		if (ideal == null || Math.abs(row - ideal) > 1 || moves.containsKey(pos)) {
			return false;
		}

		moves.put(pos, row);
		for (Direction direction : DIRECTIONS) {
			BlockPos neighbor = across(rows, pos, direction);
			if (neighbor == null) {
				continue;
			}

			Integer other = moves.containsKey(neighbor) ? moves.get(neighbor) : rows.get(neighbor);
			if (other == null || !spacing.apart(other, row)) {
				continue;
			}

			if (depth == 0 || !plan(rows, ideals, spacing, neighbor.immutable(), other + Integer.signum(row - other), depth - 1, moves)) {
				return false;
			}
		}

		return true;
	}

	/**
	 * How many fewer straight runs there are around {@code moves} once they are made, and too even runs at a slant or
	 * zigzagging through them (see {@link #evenEdges}), blocks joined to their row only at corners counting
	 * {@link #LONE_COST} each, or -1 if they would leave a block not joined to its row at all (a stray) or blocks
	 * that clash face to face. {@code scores} and {@code evens} keep what each block comes to before the moves, as
	 * long as the rows stand.
	 */
	private static int straightGain(
		final Map<BlockPos, Integer> rows, final PainterSpacing spacing, final Map<BlockPos, Integer> moves, final Map<BlockPos, Integer> scores,
		final Map<BlockPos, Integer> evens
	) {
		// Only blocks of the area count: the rest have no row, before or after
		Set<BlockPos> around = new HashSet<>();
		for (BlockPos pos : moves.keySet()) {
			for (BlockPos block : BlockPos.betweenClosed(pos.offset(-2, -2, -2), pos.offset(2, 2, 2))) {
				if (rows.containsKey(block)) {
					around.add(block.immutable());
				}
			}
		}

		int before = 0;
		for (BlockPos block : around) {
			before += scores.computeIfAbsent(block, key -> straightMiddles(rows, key) + LONE_COST * lone(rows, spacing, key));
		}

		for (BlockPos pos : moves.keySet()) {
			before += evens.computeIfAbsent(pos, key -> evenEdges(rows, key));
		}

		Map<BlockPos, Integer> old = new HashMap<>();
		moves.forEach((pos, row) -> old.put(pos, rows.put(pos, row)));
		try {
			int after = 0;
			for (BlockPos block : around) {
				after += straightMiddles(rows, block) + LONE_COST * lone(rows, spacing, block);
			}

			for (BlockPos pos : moves.keySet()) {
				after += evenEdges(rows, pos);
			}

			for (BlockPos pos : moves.keySet()) {
				List<BlockPos> touching = new ArrayList<>(List.of(pos));
				for (Direction direction : DIRECTIONS) {
					BlockPos next = across(rows, pos, direction);
					if (next != null) {
						touching.add(next);
					}
				}

				for (BlockPos block : touching) {
					Integer row = rows.get(block);
					if (row == null) {
						continue;
					}

					if (!spacing.isThin(row) && faceTouches(rows, block) == 0 && cornerTouches(rows, block) == 0) {
						return -1;
					}

					if (!fits(rows, spacing, block, row)) {
						return -1;
					}
				}
			}

			return before - after;
		} finally {
			rows.putAll(old);
		}
	}

	private static boolean isStraightMiddle(final Map<BlockPos, Integer> rows, final BlockPos pos) {
		return straightMiddles(rows, pos) > 0;
	}

	/**
	 * In how many ways {@code pos} is the middle of three blocks of its row in a line, each with a block of another row
	 * on the same face.
	 */
	private static int straightMiddles(final Map<BlockPos, Integer> rows, final BlockPos pos) {
		Integer row = rows.get(pos);
		if (row == null) {
			return 0;
		}

		int count = 0;
		for (Direction face : DIRECTIONS) {
			if (!isEdge(rows, pos, row, face)) {
				continue;
			}

			for (Direction.Axis axis : AXIS_VALUES) {
				if (axis == face.getAxis()) {
					continue;
				}

				Direction along = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
				if (isEdge(rows, along(rows, pos, along, face.getAxis()), row, face)
					&& isEdge(rows, along(rows, pos, along.getOpposite(), face.getAxis()), row, face)) {
					count++;
				}
			}
		}

		return count;
	}

	/**
	 * How long an edge may run at 45 degrees, or zigzagging a block to and fro, before it looks too even: one block
	 * less. Straight, it may run two (see {@link #straightMiddles}).
	 */
	private static final int DIAGONAL = 4;
	private static final int ZIGZAG = 6;

	/**
	 * The ways along the axes.
	 */
	private static final int[][] AXES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

	/**
	 * How many runs of edge at 45 degrees or zigzagging (see {@link #tidy}) {@code pos} is part of, on either side of
	 * the edge. Straight runs are {@link #straightMiddles}.
	 */
	private static int evenEdges(final Map<BlockPos, Integer> rows, final BlockPos pos) {
		Integer row = rows.get(pos);
		if (row == null) {
			return 0;
		}

		// Whether the block next to pos along each way is of another row: pos is in a run only where the run's edge
		// passes beside it, on its side (that way) or across (the other way)
		boolean[] edge = new boolean[AXES.length];
		boolean any = false;
		for (int a = 0; a < AXES.length; a++) {
			Integer other = rows.get(pos.offset(AXES[a][0], AXES[a][1], AXES[a][2]));
			edge[a] = other != null && other.intValue() != row;
			any |= edge[a];
		}

		if (!any) {
			return 0;
		}

		int found = 0;
		BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
		for (int[] u : AXES) {
			for (int[] v : AXES) {
				if (u[0] * v[0] + u[1] * v[1] + u[2] * v[2] != 0) {
					continue;
				}

				for (int kind = 1; kind < 3; kind++) {
					int length = kind == 1 ? DIAGONAL : ZIGZAG;
					int[] out = kind == 2 ? u : v;
					int ahead = axisOf(out);
					for (int side = 0; side < 2; side++) {
						// pos as a block of the run on its side, with another row ahead; or as the one across, with
						// another row behind
						if (!edge[side == 0 ? ahead : ahead ^ 1]) {
							continue;
						}

						// The run's block here, and whether the blocks before and after it in the run could be of its row:
						// at 45 degrees a step along u and v; in a zigzag along v and back or on along u, by k's parity
						int cx = pos.getX() - side * out[0];
						int cy = pos.getY() - side * out[1];
						int cz = pos.getZ() - side * out[2];
						Integer runRow = rows.get(probe.set(cx, cy, cz));
						if (runRow == null) {
							continue;
						}

						boolean[] before = new boolean[2];
						boolean[] after = new boolean[2];
						for (int parity = 0; parity < 2; parity++) {
							int back = kind == 1 ? 1 : parity == 0 ? -1 : 1;
							int on = kind == 1 ? 1 : parity == 0 ? 1 : -1;
							before[parity] = sameAs(rows, probe, cx - v[0] - back * u[0], cy - v[1] - back * u[1], cz - v[2] - back * u[2], runRow);
							after[parity] = sameAs(rows, probe, cx + v[0] + on * u[0], cy + v[1] + on * u[1], cz + v[2] + on * u[2], runRow);
						}

						for (int k = 0; k < length; k++) {
							if (k > 0 && !before[k % 2] || k < length - 1 && !after[k % 2]) {
								continue;
							}

							int a = kind == 1 ? k : k % 2;
							int x = pos.getX() - a * u[0] - k * v[0] - side * out[0];
							int y = pos.getY() - a * u[1] - k * v[1] - side * out[1];
							int z = pos.getZ() - a * u[2] - k * v[2] - side * out[2];
							if (evenEdge(rows, kind, u, v, x, y, z, length, probe)) {
								found++;
							}
						}
					}
				}
			}
		}

		return found;
	}

	/**
	 * How far, block by block along each axis, a block's row counts towards another's {@link #straightMiddles} and
	 * {@link #lone}, and towards its {@link #evenEdges}, at the most: a step up or down included.
	 */
	private static final int SCORE_REACH = 3;
	private static final int EVEN_REACH = 7;

	/**
	 * Drops from {@code known} the blocks within {@code reach} of any of {@code moved} along each axis.
	 */
	private static void forgetNear(final Map<BlockPos, Integer> known, final Set<BlockPos> moved, final int reach) {
		known.keySet().removeIf(pos -> {
			for (BlockPos near : moved) {
				if (Math.abs(pos.getX() - near.getX()) <= reach && Math.abs(pos.getY() - near.getY()) <= reach
					&& Math.abs(pos.getZ() - near.getZ()) <= reach) {
					return true;
				}
			}

			return false;
		});
	}

	/**
	 * Whether the block at (x, y, z) is of {@code row}.
	 */
	private static boolean sameAs(final Map<BlockPos, Integer> rows, final BlockPos.MutableBlockPos probe, final int x, final int y, final int z, final int row) {
		Integer here = rows.get(probe.set(x, y, z));
		return here != null && here == row;
	}

	/**
	 * The index in {@link #AXES} of a way along an axis; that of the opposite way is it with the lowest bit flipped.
	 */
	private static int axisOf(final int[] way) {
		for (int a = 0; a < AXES.length; a++) {
			if (AXES[a][0] == way[0] && AXES[a][1] == way[1] && AXES[a][2] == way[2]) {
				return a;
			}
		}

		throw new IllegalArgumentException();
	}

	/**
	 * Whether a run of edge starts at (x, y, z): its blocks all of one row, each with one of another row across the
	 * edge from it, {@code v} from it at 45 degrees ({@code kind} 1), {@code u} for a zigzag (2). The {@code k}-th
	 * block lies along {@code u} and {@code v} at once from the first at 45 degrees, along {@code v} a block to and
	 * fro along {@code u} in a zigzag. {@code probe} is only for looking blocks up.
	 */
	private static boolean evenEdge(
		final Map<BlockPos, Integer> rows, final int kind, final int[] u, final int[] v, final int x, final int y, final int z, final int length,
		final BlockPos.MutableBlockPos probe
	) {
		Integer row = rows.get(probe.set(x, y, z));
		if (row == null) {
			return false;
		}

		int[] out = kind == 2 ? u : v;
		for (int k = 0; k < length; k++) {
			int a = kind == 1 ? k : k % 2;
			int inX = x + a * u[0] + k * v[0];
			int inY = y + a * u[1] + k * v[1];
			int inZ = z + a * u[2] + k * v[2];
			Integer here = rows.get(probe.set(inX, inY, inZ));
			if (here == null || here.intValue() != row) {
				return false;
			}

			Integer across = rows.get(probe.set(inX + out[0], inY + out[1], inZ + out[2]));
			if (across == null || across.intValue() == row) {
				return false;
			}
		}

		return true;
	}

	/**
	 * Whether {@code pos} is of {@code row} and has a block of another row on {@code face}.
	 */
	private static boolean isEdge(final Map<BlockPos, Integer> rows, final @Nullable BlockPos pos, final int row, final Direction face) {
		if (pos == null) {
			return false;
		}

		Integer here = rows.get(pos);
		if (here == null || here != row) {
			return false;
		}

		BlockPos next = across(rows, pos, face);
		Integer other = next == null ? null : rows.get(next);
		return other != null && other != row;
	}

}
