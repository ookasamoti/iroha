package com.ookasamoti.iroha.blockpainter.item;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * The blocks within a radius of a Block Painter path, with their distance to it. The path is taken as the line
 * through its points, so a drag paints a smooth tube rather than a row of spheres.
 */
public final class PainterPath {
	private PainterPath() {
	}

	/**
	 * Returns every block whose center lies within {@code radius} + 0.5 of the path, with its distance to the path.
	 */
	public static Map<BlockPos, Double> distances(final List<BlockPos> path, final int radius) {
		List<Integer> kept = thin(path, radius);
		double reach = radius + 0.5;
		Map<BlockPos, Double> distances = new HashMap<>();
		for (int i = 0; i < kept.size(); i++) {
			int next = kept.get(Math.min(i + 1, kept.size() - 1));
			Vec3 a = Vec3.atCenterOf(path.get(kept.get(i)));
			Vec3 b = Vec3.atCenterOf(path.get(next));
			BlockPos min = BlockPos.containing(Math.min(a.x, b.x) - reach, Math.min(a.y, b.y) - reach, Math.min(a.z, b.z) - reach);
			BlockPos max = BlockPos.containing(Math.max(a.x, b.x) + reach, Math.max(a.y, b.y) + reach, Math.max(a.z, b.z) + reach);
			for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
				Vec3 point = Vec3.atCenterOf(pos);
				double t = along(point, a, b);
				double distance = point.distanceTo(a.add(b.subtract(a).scale(t)));
				if (distance <= reach) {
					distances.merge(pos.immutable(), distance, Math::min);
				}
			}
		}

		return distances;
	}

	/**
	 * Returns the indices of the points kept: drops points closer than half the radius to the one kept before them,
	 * keeping the last. Dragging gives a point every tick, mostly next to each other, and each segment costs the
	 * volume around it.
	 */
	private static List<Integer> thin(final List<BlockPos> path, final int radius) {
		double spacing = Math.max(1.0, radius / 2.0);
		List<Integer> kept = new ArrayList<>();
		for (int i = 0; i < path.size(); i++) {
			if (kept.isEmpty() || i == path.size() - 1 || Math.sqrt(path.get(i).distSqr(path.get(kept.getLast()))) >= spacing) {
				kept.add(i);
			}
		}

		return kept;
	}

	/**
	 * How far along the segment from {@code a} to {@code b} (0 to 1) the point closest to {@code point} lies.
	 */
	private static double along(final Vec3 point, final Vec3 a, final Vec3 b) {
		Vec3 ab = b.subtract(a);
		double lengthSqr = ab.lengthSqr();
		return lengthSqr == 0.0 ? 0.0 : Math.clamp(point.subtract(a).dot(ab) / lengthSqr, 0.0, 1.0);
	}
}
