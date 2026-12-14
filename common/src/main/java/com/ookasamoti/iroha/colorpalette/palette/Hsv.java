package com.ookasamoti.iroha.colorpalette.palette;

/**
 * hue: 0.0〜1.0未満（1周）。0=赤。
 * saturation: 0.0（無彩色）〜1.0（高彩度）。
 * value: 0.0（黒）〜1.0（白）。
 */
public record Hsv(float hue, float saturation, float value) {
	public static Hsv fromRgb(int r, int g, int b) {
		float rf = r / 255f;
		float gf = g / 255f;
		float bf = b / 255f;

		float max = Math.max(rf, Math.max(gf, bf));
		float min = Math.min(rf, Math.min(gf, bf));
		float delta = max - min;

		float hue;
		if (delta < 1.0e-6f) {
			hue = 0f;
		} else if (max == rf) {
			hue = (((gf - bf) / delta) % 6f) / 6f;
		} else if (max == gf) {
			hue = (((bf - rf) / delta) + 2f) / 6f;
		} else {
			hue = (((rf - gf) / delta) + 4f) / 6f;
		}
		if (hue < 0f) {
			hue += 1f;
		}

		float saturation = max < 1.0e-6f ? 0f : delta / max;
		float value = max;

		return new Hsv(hue, saturation, value);
	}
}
