package com.ookasamoti.iroha.colorpalette.palette;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;

/**
 * パレット生成時の配置設定。
 * saturationScale: 彩度の半径スケール（ブロック数）。
 * lightnessScale: 明度の高さスケール（ブロック数）。
 * align: true ならブロックグリッドに揃えて配置する。
 */
public record PaletteSettings(int saturationScale, int lightnessScale, boolean align) {
	public static final int DEFAULT_SATURATION_SCALE = 16;
	public static final int DEFAULT_LIGHTNESS_SCALE = 64;
	public static final PaletteSettings DEFAULT = new PaletteSettings(DEFAULT_SATURATION_SCALE, DEFAULT_LIGHTNESS_SCALE, true);

	// Palette Blockのスライダーの範囲。
	public static final int MIN_SCALE = 1;
	public static final int MAX_SATURATION_SCALE = 64;
	public static final int MAX_LIGHTNESS_SCALE = 256;

	public static final StreamCodec<RegistryFriendlyByteBuf, PaletteSettings> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, PaletteSettings::saturationScale,
		ByteBufCodecs.VAR_INT, PaletteSettings::lightnessScale,
		ByteBufCodecs.BOOL, PaletteSettings::align,
		PaletteSettings::new
	);

	/**
	 * Palette Blockで設定できる範囲に収める。クライアントから届いた値は必ずこれを通す。
	 */
	public PaletteSettings clampToSliders() {
		return new PaletteSettings(
			Math.clamp(saturationScale, MIN_SCALE, MAX_SATURATION_SCALE),
			Math.clamp(lightnessScale, MIN_SCALE, MAX_LIGHTNESS_SCALE),
			align
		);
	}
}
