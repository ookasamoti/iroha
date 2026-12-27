package com.ookasamoti.iroha.blockpainter.item;

import net.minecraft.util.Mth;

/**
 * Which rows may not share a face (as they look; see {@link PainterTidy#across}): those with bands between them a block thick or more all told. Rows next to
 * each other always may, and so may rows with only thinner bands between them, which could not show anyway: with
 * bands half a block thick, a row may touch the one after next, not the one after that.
 *
 * @param before for each row, how thick the bands before it are all told
 * @param widths each row's band thickness
 */
record PainterSpacing(double[] before, double[] widths) {
	static PainterSpacing of(final double[] widths) {
		double[] before = new double[widths.length + 1];
		for (int row = 0; row < widths.length; row++) {
			before[row + 1] = before[row] + widths[row];
		}

		return new PainterSpacing(before, widths);
	}

	/**
	 * Whether blocks of rows {@code a} and {@code b} may not share a face.
	 */
	boolean apart(final int a, final int b) {
		return this.between(a, b) >= 1.0 - 1.0E-6;
	}

	/**
	 * How thick the bands of the rows between {@code a} and {@code b} are all told; 0 for the same row or the next.
	 */
	double between(final int a, final int b) {
		return Math.max(0.0, this.before[Math.max(a, b)] - this.before[Math.min(a, b) + 1]);
	}

	/**
	 * Whether {@code row}'s band is thinner than a block.
	 */
	boolean isThin(final int row) {
		return this.widths[row] < 1.0;
	}

	/**
	 * How many blocks of band thickness lie before {@code place} (see {@link #place(PainterTape, double, int)}), from
	 * the first row's band's start: through each row's band at its own thickness.
	 */
	double thickness(final double place) {
		int last = this.widths.length - 1;
		int row = Math.clamp(Mth.floor(place + 0.5), 0, last);
		return this.before[row] + (place - (row - 0.5)) * this.widths[row];
	}

	/**
	 * The place {@code thickness} blocks of band thickness in, the other way from {@link #thickness}.
	 */
	double place(final double thickness) {
		int last = this.widths.length - 1;
		int row = 0;
		while (row < last && thickness >= this.before[row + 1]) {
			row++;
		}

		return row - 0.5 + (thickness - this.before[row]) / Math.max(this.widths[row], 1.0E-6);
	}
}
