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
	 * Tidies the bands of a laid out gradient to the rules below, in order.
	 * <ol>
	 * <li>Blocks of rows apart (see {@link PainterSpacing#apart}) never share a face ({@link #separate}).
	 * <li>A block of a row a block thick or more shares a face with its own row, or is joined to it at a single
	 * corner ({@link #removeDots}).
	 * <li>No edge between rows runs straight for three blocks or more ({@link #breakStraightEdges}).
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
		breakStraightEdges(targets, rows, ideals, spacing, random);
	}

	/**
	 * How many times, on average, {@link #separate} may move each block painted.
	 */
	private static final int SEPARATE_MOVES = 4;

	/**
	 * Moves blocks one row at a time until no two that share a face are of rows apart (see {@link PainterSpacing#apart}).
	 * Of the two, the one further from its own row (swaying put it there) moves back towards it; when both are where
	 * they belong, one steps towards the other's row. Only blocks in {@code ideals} move.
	 */
	static void separate(final Map<BlockPos, Integer> rows, final Map<BlockPos, Integer> ideals, final PainterSpacing spacing, final int last) {
		ArrayDeque<BlockPos> queue = new ArrayDeque<>(ideals.keySet());
		int moves = ideals.size() * SEPARATE_MOVES;
		while (!queue.isEmpty() && moves > 0) {
			BlockPos pos = queue.poll();
			for (Direction direction : Direction.values()) {
				BlockPos neighbor = across(rows, pos, direction);
				Integer other = neighbor == null ? null : rows.get(neighbor);
				int row = rows.get(pos);
				if (other == null || !spacing.apart(row, other)) {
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
				rows.put(moved, Mth.clamp(from + Integer.signum(towards - from), 0, last));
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

		for (Direction step : Direction.values()) {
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
		for (Direction direction : Direction.values()) {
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
	 * Whether {@code pos} could take {@code row} with no face neighbour of a row apart (only {@link PainterSpacing#apart}
	 * counts).
	 */
	private static boolean fits(final Map<BlockPos, Integer> rows, final PainterSpacing spacing, final BlockPos pos, final int row) {
		for (Direction direction : Direction.values()) {
			BlockPos next = across(rows, pos, direction);
			Integer other = next == null ? null : rows.get(next);
			if (other != null && spacing.apart(other, row)) {
				return false;
			}
		}

		return true;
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
	 * Rounds of {@link #breakStraightEdges}.
	 */
	private static final int STRAIGHT_ROUNDS = 4;

	/**
	 * How many blocks behind a move {@link #breakStraightEdges} may push along with it.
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
	 * Breaks up straight edges: where three or more blocks of a row run in a line along a face of another row, one
	 * block at a time goes over to the row across, or the block across comes over, whichever leaves fewer such runs
	 * around (see {@link #straightGain}). Where that would put it face to face with a row apart, the block behind is pushed a row along too (and
	 * so on, a few deep), so that the bands kink together. A move is only made where it leaves fewer runs, keeps rows
	 * apart from sharing a face, strays no block and keeps each block within a row of where it belongs. Stops never
	 * move, nor the patches of the path and the seeds; the rows the run turns at do, so that their patches' edges are
	 * no straighter than the rest.
	 */
	static void breakStraightEdges(
		final List<BlockPos> targets, final Map<BlockPos, Integer> rows, final Map<BlockPos, Integer> ideals, final PainterSpacing spacing,
		final RandomSource random
	) {
		for (int round = 0; round < STRAIGHT_ROUNDS; round++) {
			boolean changed = false;
			for (BlockPos pos : targets) {
				Integer row = rows.get(pos);
				if (row == null || !isStraightMiddle(rows, pos)) {
					continue;
				}

				Map<BlockPos, Integer> best = null;
				// A move that changes nothing around may still free a run further on: tried at times, but not last
				int bestGain = 0;
				double bestTie = 0.0;
				for (Direction direction : Direction.values()) {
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

						int gain = straightGain(rows, spacing, moves);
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
		for (Direction direction : Direction.values()) {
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
	 * How many fewer straight runs there are around {@code moves} once they are made, blocks joined to their row only
	 * at corners counting {@link #LONE_COST} each, or -1 if they would leave a block not joined to its row at all (a
	 * stray) or rows apart face to face.
	 */
	private static int straightGain(final Map<BlockPos, Integer> rows, final PainterSpacing spacing, final Map<BlockPos, Integer> moves) {
		Set<BlockPos> around = new HashSet<>();
		for (BlockPos pos : moves.keySet()) {
			for (BlockPos block : BlockPos.betweenClosed(pos.offset(-2, -2, -2), pos.offset(2, 2, 2))) {
				around.add(block.immutable());
			}
		}

		int before = 0;
		for (BlockPos block : around) {
			before += straightMiddles(rows, block) + LONE_COST * lone(rows, spacing, block);
		}

		Map<BlockPos, Integer> old = new HashMap<>();
		moves.forEach((pos, row) -> old.put(pos, rows.put(pos, row)));
		try {
			int after = 0;
			for (BlockPos block : around) {
				after += straightMiddles(rows, block) + LONE_COST * lone(rows, spacing, block);
			}

			for (BlockPos pos : moves.keySet()) {
				List<BlockPos> touching = new ArrayList<>(List.of(pos));
				for (Direction direction : Direction.values()) {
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
		for (Direction face : Direction.values()) {
			if (!isEdge(rows, pos, row, face)) {
				continue;
			}

			for (Direction.Axis axis : Direction.Axis.values()) {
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
