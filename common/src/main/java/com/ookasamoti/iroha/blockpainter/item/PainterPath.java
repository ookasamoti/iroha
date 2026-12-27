package com.ookasamoti.iroha.blockpainter.item;

import net.minecraft.util.Mth;
import it.unimi.dsi.fastutil.longs.Long2DoubleMap;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;

/**
 * The blocks within a radius of a Block Painter path, with their distance to it. The path is taken as the line
 * through its points, so a drag paints a smooth tube rather than a row of spheres.
 */
public final class PainterPath {
	private PainterPath() {
	}

	/**
	 * Returns every block whose center lies within {@code radius} + 0.5 of the path, with its distance to the path.
	 * Plain arithmetic on block coordinates (a block's center is its corner + 0.5 on each axis, which cancels out of
	 * the differences): a radius 64 sphere alone is over a million blocks to measure.
	 */
	public static Map<BlockPos, Double> distances(final List<BlockPos> path, final int radius) {
		Long2DoubleOpenHashMap squared = squaredDistances(path, radius);
		Map<BlockPos, Double> distances = new HashMap<>(squared.size() * 4 / 3 + 1);
		for (Long2DoubleMap.Entry entry : squared.long2DoubleEntrySet()) {
			distances.put(BlockPos.of(entry.getLongKey()), Math.sqrt(entry.getDoubleValue()));
		}

		return distances;
	}

	/**
	 * {@link #distances} squared, keyed by {@link BlockPos#asLong}: small enough to hold for a whole sphere, of which
	 * the painter only takes the blocks it reaches.
	 */
	public static Long2DoubleOpenHashMap squaredDistances(final List<BlockPos> path, final int radius) {
		List<Integer> kept = thin(path, radius);
		double reach = radius + 0.5;
		double reachSqr = reach * reach;
		Long2DoubleOpenHashMap squared = new Long2DoubleOpenHashMap();
		squared.defaultReturnValue(Double.MAX_VALUE);
		for (int i = 0; i < kept.size(); i++) {
			BlockPos a = path.get(kept.get(i));
			BlockPos b = path.get(kept.get(Math.min(i + 1, kept.size() - 1)));
			int abX = b.getX() - a.getX();
			int abY = b.getY() - a.getY();
			int abZ = b.getZ() - a.getZ();
			double lengthSqr = (double) abX * abX + (double) abY * abY + (double) abZ * abZ;
			int minX = Math.min(a.getX(), b.getX()) - radius;
			int minY = Math.min(a.getY(), b.getY()) - radius;
			int minZ = Math.min(a.getZ(), b.getZ()) - radius;
			int maxX = Math.max(a.getX(), b.getX()) + radius;
			int maxY = Math.max(a.getY(), b.getY()) + radius;
			int maxZ = Math.max(a.getZ(), b.getZ()) + radius;
			for (int x = minX; x <= maxX; x++) {
				for (int y = minY; y <= maxY; y++) {
					for (int z = minZ; z <= maxZ; z++) {
						int apX = x - a.getX();
						int apY = y - a.getY();
						int apZ = z - a.getZ();
						// The point of the segment nearest this block
						double t = lengthSqr == 0.0 ? 0.0 : Mth.clamp((apX * (double) abX + apY * (double) abY + apZ * (double) abZ) / lengthSqr, 0.0, 1.0);
						double dX = apX - t * abX;
						double dY = apY - t * abY;
						double dZ = apZ - t * abZ;
						double distanceSqr = dX * dX + dY * dY + dZ * dZ;
						if (distanceSqr <= reachSqr) {
							long key = BlockPos.asLong(x, y, z);
							if (distanceSqr < squared.get(key)) {
								squared.put(key, distanceSqr);
							}
						}
					}
				}
			}
		}

		return squared;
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
			if (kept.isEmpty() || i == path.size() - 1 || Math.sqrt(path.get(i).distSqr(path.get(kept.get(kept.size() - 1)))) >= spacing) {
				kept.add(i);
			}
		}

		return kept;
	}
}
