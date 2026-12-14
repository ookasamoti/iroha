package com.ookasamoti.iroha.colorpalette.state;

import net.minecraft.core.BlockPos;
import com.ookasamoti.iroha.colorpalette.network.PaletteColorEntry;
import com.ookasamoti.iroha.colorpalette.palette.HighlightMarker;
import com.ookasamoti.iroha.colorpalette.palette.PaletteSettings;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * ワールドに生成済みの1つのカラーパレットを表す。
 * origin はPalette Blockの座標（円柱の彩度0・原点。パレットはこの3ブロック上から始まる）。
 * sourceEntries は生成時にクライアントが解析した色データそのもので、resizeの際に
 * 新しいスケールで配置計算をやり直す（align判定を含む）ために保持する。
 * align は生成時の配置方針で、resize時も同じ配置方針を使う。
 * highlights は複数テクスチャを持つブロック(chiseled系等)のエントリについて、
 * どの面を評価したかを示すマーカー（クライアント側でGizmoとして描画される）。
 */
public final class PaletteInstance {
	private final BlockPos origin;
	private final int saturationScale;
	private final int lightnessScale;
	private final boolean align;
	private final List<PaletteColorEntry> sourceEntries;
	private final List<UUID> displayIds;
	private final List<HighlightMarker> highlights;

	public PaletteInstance(
			BlockPos origin, int saturationScale, int lightnessScale, boolean align,
			List<PaletteColorEntry> sourceEntries, List<UUID> displayIds, List<HighlightMarker> highlights
	) {
		this.origin = origin;
		this.saturationScale = saturationScale;
		this.lightnessScale = lightnessScale;
		this.align = align;
		this.sourceEntries = new ArrayList<>(sourceEntries);
		this.displayIds = new ArrayList<>(displayIds);
		this.highlights = new ArrayList<>(highlights);
	}

	public BlockPos origin() {
		return origin;
	}

	public int saturationScale() {
		return saturationScale;
	}

	public int lightnessScale() {
		return lightnessScale;
	}

	public boolean align() {
		return align;
	}

	public PaletteSettings settings() {
		return new PaletteSettings(saturationScale, lightnessScale, align);
	}

	public List<PaletteColorEntry> sourceEntries() {
		return sourceEntries;
	}

	public List<UUID> displayIds() {
		return displayIds;
	}

	public List<HighlightMarker> highlights() {
		return highlights;
	}
}
