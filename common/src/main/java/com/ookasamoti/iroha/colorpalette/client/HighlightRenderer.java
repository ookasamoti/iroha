package com.ookasamoti.iroha.colorpalette.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.ookasamoti.iroha.colorpalette.palette.PaletteGenerationService;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor.ARGB32;
import net.minecraft.world.phys.Vec3;

/**
 * 複数テクスチャを持つブロックのパレットエントリについて、評価対象の面を線の矩形枠で示す。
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

	public static void drawFace(PoseStack poseStack, MultiBufferSource buffers, Vec3 pos, Direction direction) {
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
		Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
		if (!camera.isInitialized()) {
			return;
		}

		Vec3 cam = camera.getPosition();
		LevelRenderer.renderLineBox(
			poseStack, buffers.getBuffer(RenderType.lines()),
			Math.min(a.x, b.x) - cam.x, Math.min(a.y, b.y) - cam.y, Math.min(a.z, b.z) - cam.z,
			Math.max(a.x, b.x) - cam.x, Math.max(a.y, b.y) - cam.y, Math.max(a.z, b.z) - cam.z,
			ARGB32.red(COLOR) / 255.0F, ARGB32.green(COLOR) / 255.0F, ARGB32.blue(COLOR) / 255.0F, ARGB32.alpha(COLOR) / 255.0F
		);
	}

	private static Vec3 corner(Vec3 pos, double dx, double dy, double dz) {
		return new Vec3(pos.x() + dx, pos.y() + dy, pos.z() + dz);
	}
}
