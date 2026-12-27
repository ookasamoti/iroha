package com.ookasamoti.iroha.blockpainter.item;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Three-dimensional simplex noise, from -1 to 1, for the bends of {@link PainterPatterns}. Unlike noise blended
 * between the points of a cube grid, it runs no way more than another, so its contours draw no straight edges. Its
 * own, rather than the game's, so that every version paints alike.
 */
final class PainterNoise {
	private static final double SKEW = 1.0 / 3.0;
	private static final double UNSKEW = 1.0 / 6.0;
	private static final int[][] GRADIENTS = {
		{1, 1, 0}, {-1, 1, 0}, {1, -1, 0}, {-1, -1, 0}, {1, 0, 1}, {-1, 0, 1},
		{1, 0, -1}, {-1, 0, -1}, {0, 1, 1}, {0, -1, 1}, {0, 1, -1}, {0, -1, -1}
	};

	private final int[] permutation = new int[512];

	PainterNoise(final RandomSource random) {
		int[] values = new int[256];
		for (int index = 0; index < 256; index++) {
			values[index] = index;
		}

		for (int index = 255; index > 0; index--) {
			int other = random.nextInt(index + 1);
			int value = values[index];
			values[index] = values[other];
			values[other] = value;
		}

		for (int index = 0; index < 512; index++) {
			this.permutation[index] = values[index & 255];
		}
	}

	double get(final double x, final double y, final double z) {
		double skew = (x + y + z) * SKEW;
		int i = Mth.floor(x + skew);
		int j = Mth.floor(y + skew);
		int k = Mth.floor(z + skew);
		double unskew = (i + j + k) * UNSKEW;
		double x0 = x - (i - unskew);
		double y0 = y - (j - unskew);
		double z0 = z - (k - unskew);

		// Which of the six tetrahedra of the skewed cube the point is in: the corners between, in order
		int i1;
		int j1;
		int k1;
		int i2;
		int j2;
		int k2;
		if (x0 >= y0) {
			if (y0 >= z0) {
				i1 = 1; j1 = 0; k1 = 0; i2 = 1; j2 = 1; k2 = 0;
			} else if (x0 >= z0) {
				i1 = 1; j1 = 0; k1 = 0; i2 = 1; j2 = 0; k2 = 1;
			} else {
				i1 = 0; j1 = 0; k1 = 1; i2 = 1; j2 = 0; k2 = 1;
			}
		} else if (y0 < z0) {
			i1 = 0; j1 = 0; k1 = 1; i2 = 0; j2 = 1; k2 = 1;
		} else if (x0 < z0) {
			i1 = 0; j1 = 1; k1 = 0; i2 = 0; j2 = 1; k2 = 1;
		} else {
			i1 = 0; j1 = 1; k1 = 0; i2 = 1; j2 = 1; k2 = 0;
		}

		int ii = i & 255;
		int jj = j & 255;
		int kk = k & 255;
		double value = this.corner(ii, jj, kk, x0, y0, z0)
			+ this.corner(ii + i1, jj + j1, kk + k1, x0 - i1 + UNSKEW, y0 - j1 + UNSKEW, z0 - k1 + UNSKEW)
			+ this.corner(ii + i2, jj + j2, kk + k2, x0 - i2 + 2.0 * UNSKEW, y0 - j2 + 2.0 * UNSKEW, z0 - k2 + 2.0 * UNSKEW)
			+ this.corner(ii + 1, jj + 1, kk + 1, x0 - 1.0 + 3.0 * UNSKEW, y0 - 1.0 + 3.0 * UNSKEW, z0 - 1.0 + 3.0 * UNSKEW);
		return 32.0 * value;
	}

	private double corner(final int i, final int j, final int k, final double x, final double y, final double z) {
		double falloff = 0.6 - x * x - y * y - z * z;
		if (falloff <= 0.0) {
			return 0.0;
		}

		int[] gradient = GRADIENTS[this.permutation[i + this.permutation[j + this.permutation[k]]] % 12];
		falloff *= falloff;
		return falloff * falloff * (gradient[0] * x + gradient[1] * y + gradient[2] * z);
	}
}
