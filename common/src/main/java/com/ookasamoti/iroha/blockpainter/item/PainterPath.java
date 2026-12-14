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
		List<Vec3> points = thin(path, radius);
		double reach = radius + 0.5;
		Map<BlockPos, Double> distances = new HashMap<>();
		for (int i = 0; i < points.size(); i++) {
			Vec3 a = points.get(i);
			Vec3 b = points.get(Math.min(i + 1, points.size() - 1));
			BlockPos min = BlockPos.containing(Math.min(a.x, b.x) - reach, Math.min(a.y, b.y) - reach, Math.min(a.z, b.z) - reach);
			BlockPos max = BlockPos.containing(Math.max(a.x, b.x) + reach, Math.max(a.y, b.y) + reach, Math.max(a.z, b.z) + reach);
			for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
				double distance = distanceToSegment(Vec3.atCenterOf(pos), a, b);
				if (distance <= reach) {
					distances.merge(pos.immutable(), distance, Math::min);
				}
			}
		}

		return distances;
	}

	/**
	 * Drops points closer than half the radius to the one kept before them, keeping the last: dragging gives a
	 * point every tick, mostly next to each other, and each segment costs the volume around it.
	 */
	private static List<Vec3> thin(final List<BlockPos> path, final int radius) {
		double spacing = Math.max(1.0, radius / 2.0);
		List<Vec3> points = new ArrayList<>();
		for (int i = 0; i < path.size(); i++) {
			Vec3 point = Vec3.atCenterOf(path.get(i));
			if (points.isEmpty() || i == path.size() - 1 || point.distanceTo(points.getLast()) >= spacing) {
				points.add(point);
			}
		}

		return points;
	}

	private static double distanceToSegment(final Vec3 point, final Vec3 a, final Vec3 b) {
		Vec3 ab = b.subtract(a);
		double lengthSqr = ab.lengthSqr();
		double t = lengthSqr == 0.0 ? 0.0 : Math.clamp(point.subtract(a).dot(ab) / lengthSqr, 0.0, 1.0);
		return point.distanceTo(a.add(ab.scale(t)));
	}
}
