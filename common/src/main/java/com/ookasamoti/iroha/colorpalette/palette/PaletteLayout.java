package com.ookasamoti.iroha.colorpalette.palette;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * 色相環に沿った円柱状のカラーパレット配置を計算する。
 * north(-Z方向)を彩度によらず色相0(赤)とし、上から見て時計回りに色相が進む。
 * 中心が彩度0、外側ほど高彩度。origin基準で(origin.y + BLACK_POINT_OFFSET)が明度0%(黒)になる。
 * 座標は小数点2桁までの精度で計算される。
 */
public final class PaletteLayout {
	// 対象座標の3ブロック上が黒100%になるように配置する。
	public static final int BLACK_POINT_OFFSET = 3;

	private final BlockPos origin;
	private final int saturationScale;
	private final int lightnessScale;

	public PaletteLayout(BlockPos origin, int saturationScale, int lightnessScale) {
		this.origin = origin;
		this.saturationScale = saturationScale;
		this.lightnessScale = lightnessScale;
	}

	public int bottomY() {
		return origin.getY() + BLACK_POINT_OFFSET;
	}

	public int topY() {
		return bottomY() + lightnessScale;
	}

	/**
	 * 色相・彩度・明度から小数点2桁精度の正確な座標を計算する。
	 */
	public Vec3 position(Hsv color) {
		double angle = color.hue() * Math.PI * 2.0;
		double radius = color.saturation() * saturationScale;

		double x = origin.getX() + Math.sin(angle) * radius;
		double z = origin.getZ() - Math.cos(angle) * radius;
		double y = bottomY() + color.value() * lightnessScale;

		return new Vec3(round2(x), round2(y), round2(z));
	}

	/**
	 * position()の逆変換。resizeで元の色相・彩度・明度を復元するために使う。
	 */
	public Hsv hsvFromPosition(Vec3 pos) {
		double dx = pos.x() - origin.getX();
		double dz = pos.z() - origin.getZ();
		double radius = Math.sqrt(dx * dx + dz * dz);

		double angle = Math.atan2(dx, -dz);
		if (angle < 0) {
			angle += Math.PI * 2.0;
		}

		float hue = saturationScale == 0 ? 0f : (float) (angle / (Math.PI * 2.0));
		float saturation = saturationScale == 0 ? 0f : (float) Math.min(1.0, radius / saturationScale);
		float value = lightnessScale == 0 ? 0f : (float) Math.min(1.0, Math.max(0.0, (pos.y() - bottomY()) / (double) lightnessScale));

		return new Hsv(hue, saturation, value);
	}

	public static double round2(double v) {
		return Math.round(v * 100.0) / 100.0;
	}
}
