package com.ookasamoti.iroha.colorpalette.client;

import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;
import com.ookasamoti.iroha.colorpalette.palette.PaletteGenerationService;

/**
 * 複数テクスチャを持つブロックのパレットエントリについて、評価対象の面をGizmoの矩形枠で示す。
 * ストラクチャーブロックの範囲選択と同様の線描画を利用する。
 * ブロックディスプレイ自体が縮小表示(PaletteGenerationService.DISPLAY_SCALE)されているため、
 * ハイライト枠もその面に合わせて同じだけ縮小する。
 */
public final class HighlightRenderer {
	private static final int COLOR = 0xFF00E5FF;
	private static final double MIN = PaletteGenerationService.DISPLAY_MARGIN;
	private static final double MAX = 1.0 - PaletteGenerationService.DISPLAY_MARGIN;

	private HighlightRenderer() {
	}

	public static void drawFace(Vec3 pos, Direction direction) {
		Vec3 a;
		Vec3 b;
		switch (direction) {
			case UP -> {
				a = corner(pos, MIN, MAX, MIN);
				b = corner(pos, MAX, MAX, MAX);
			}
			case DOWN -> {
				a = corner(pos, MIN, MIN, MIN);
				b = corner(pos, MAX, MIN, MAX);
			}
			case NORTH -> {
				a = corner(pos, MIN, MIN, MIN);
				b = corner(pos, MAX, MAX, MIN);
			}
			case SOUTH -> {
				a = corner(pos, MIN, MIN, MAX);
				b = corner(pos, MAX, MAX, MAX);
			}
			case WEST -> {
				a = corner(pos, MIN, MIN, MIN);
				b = corner(pos, MIN, MAX, MAX);
			}
			case EAST -> {
				a = corner(pos, MAX, MIN, MIN);
				b = corner(pos, MAX, MAX, MAX);
			}
			default -> {
				return;
			}
		}
		Gizmos.rect(a, b, direction, GizmoStyle.stroke(COLOR));
	}

	private static Vec3 corner(Vec3 pos, double dx, double dy, double dz) {
		return new Vec3(pos.x() + dx, pos.y() + dy, pos.z() + dz);
	}
}
