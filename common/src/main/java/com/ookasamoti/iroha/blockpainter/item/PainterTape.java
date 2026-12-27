package com.ookasamoti.iroha.blockpainter.item;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;

/**
 * The run a Gradient follows: the filled rows in order and back again, over and over, as segments each as long
 * as its row's band is thick. A segment is numbered along the whole run, so the phase of a block (how far along
 * the run it is) gives its segment and so its row. With fewer than three rows there is no turning back: the run
 * goes from the start row to the other and stays there.
 */
final class PainterTape {
	private final double[] widths;
	private final int[] sequence;
	private final double[] starts;
	private final boolean turns;

	private PainterTape(final double[] widths, final int[] sequence, final boolean turns) {
		this.widths = widths;
		this.sequence = sequence;
		this.turns = turns;
		this.starts = new double[sequence.length + 1];
		for (int index = 0; index < sequence.length; index++) {
			this.starts[index + 1] = this.starts[index] + widths[sequence[index]];
		}
	}

	/**
	 * The phase midway between the turn at the first row and the one at the last, in the first lap; such places
	 * come every half a lap.
	 */
	double middle() {
		int last = this.widths.length - 1;
		return (this.widths[0] / 2.0 + this.starts[last] + this.widths[last] / 2.0) / 2.0;
	}

	/**
	 * How long one lap of the run is: through the list and back, or through it once where it does not turn.
	 */
	double length() {
		return this.starts[this.sequence.length];
	}

	/**
	 * How long one lap would be with every band at least {@code thickness} blocks thick.
	 */
	double lengthAtLeast(final double thickness) {
		double length = 0.0;
		for (int row : this.sequence) {
			length += Math.max(this.widths[row], thickness);
		}

		return length;
	}

	static PainterTape of(final double[] widths, final int startRow) {
		int count = widths.length;
		if (count < 3) {
			return new PainterTape(widths, count == 1 ? new int[] {0} : new int[] {startRow, 1 - startRow}, false);
		}

		int[] sequence = new int[2 * count - 2];
		for (int row = 0; row < count; row++) {
			sequence[row] = row;
		}

		for (int back = 1; back < count - 1; back++) {
			sequence[count - 1 + back] = count - 1 - back;
		}

		return new PainterTape(widths, sequence, true);
	}

	private double period() {
		return this.starts[this.sequence.length];
	}

	int row(final int segment) {
		return this.turns
			? this.sequence[Math.floorMod(segment, this.sequence.length)]
			: this.sequence[Math.clamp(segment, 0, this.sequence.length - 1)];
	}

	double start(final int segment) {
		if (!this.turns) {
			return this.starts[Math.clamp(segment, 0, this.sequence.length)];
		}

		return Math.floorDiv(segment, this.sequence.length) * this.period() + this.starts[Math.floorMod(segment, this.sequence.length)];
	}

	double end(final int segment) {
		return this.start(segment + 1);
	}

	int segmentAt(final double phase) {
		if (!this.turns) {
			for (int index = 0; index < this.sequence.length - 1; index++) {
				if (phase < this.starts[index + 1]) {
					return index;
				}
			}

			return this.sequence.length - 1;
		}

		int lap = (int) Math.floor(phase / this.period());
		double within = phase - lap * this.period();
		for (int index = 0; index < this.sequence.length; index++) {
			if (within < this.starts[index + 1]) {
				return lap * this.sequence.length + index;
			}
		}

		return lap * this.sequence.length + this.sequence.length - 1;
	}

	/**
	 * Each row's band thickness in blocks.
	 */
	double[] widths() {
		return this.widths;
	}

	boolean turns() {
		return this.turns;
	}

	/**
	 * Which way the rows go through {@code segment}: +1 down the list, -1 up it.
	 */
	int direction(final int segment) {
		if (this.turns) {
			return this.row(segment + 1) > this.row(segment) ? 1 : -1;
		}

		if (this.sequence.length == 1) {
			return 1;
		}

		return this.sequence[1] > this.sequence[0] ? 1 : -1;
	}

	/**
	 * Whether the run turns back in {@code segment}: one of the end rows, where it turns.
	 */
	boolean isTurn(final int segment) {
		int row = this.row(segment);
		return this.turns && (row == 0 || row == this.widths.length - 1);
	}

	/**
	 * The segment the path is in: of the start row, on the way down the list, or up it if the gradient runs up.
	 */
	int startSegment(final int row, final boolean up) {
		if (!this.turns) {
			return 0;
		}

		return up && row > 0 && row < this.widths.length - 1 ? this.sequence.length - row : row;
	}

	/**
	 * The segments of {@code row} within three laps of {@code around}.
	 */
	List<Integer> occurrences(final int row, final int around) {
		List<Integer> found = new ArrayList<>();
		if (!this.turns) {
			for (int index = 0; index < this.sequence.length; index++) {
				if (this.sequence[index] == row) {
					found.add(index);
				}
			}

			return found;
		}

		int laps = 3 * this.sequence.length;
		for (int segment = around - laps; segment <= around + laps; segment++) {
			if (this.row(segment) == row) {
				found.add(segment);
			}
		}

		return found;
	}
}
