package com.ookasamoti.iroha.colorpalette.palette;

import net.minecraft.util.FastColor.ARGB32;
import net.minecraft.world.phys.Vec3;
import com.ookasamoti.iroha.colorpalette.network.PaletteColorEntry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * HSVから計算した座標が重複した場合の解決を含めた配置計算。
 *
 * まず、小数点2桁精度で完全に同じ座標になったエントリ同士（例：logの側面とwoodなど、
 * テクスチャが完全一致し色も一致するもの）を重複排除する。評価対象面の色と6面平均色の差が
 * 最も小さい（＝最も均一な面を持つ）エントリだけを残し、他は削除する。この重複排除はalignの
 * 設定に関わらず常に行う。
 *
 * その後、align設定に応じて配置する。
 * align=false: 重複排除後の座標にそのまま（小数点2桁精度で）配置する。
 * align=true: 座標をブロックグリッド（整数座標）に揃えて配置する。同じセルに複数エントリが
 *   来た場合はセル中心に最も近いものがそのセルを取り、それ以外は上下前後左右斜めに隣接する
 *   26セル（自身の実座標に近い順）へ退避する。空きが無ければそのエントリは破棄する。
 */
public final class PalettePlacementResolver {
	public record PlacedEntry(Vec3 pos, PaletteColorEntry entry) {
	}

	private record Candidate(Vec3 pos, PaletteColorEntry entry) {
	}

	private record Cell(int x, int y, int z) {
		Vec3 corner() {
			return new Vec3(x, y, z);
		}

		Vec3 center() {
			return new Vec3(x + 0.5, y + 0.5, z + 0.5);
		}
	}

	private PalettePlacementResolver() {
	}

	public static List<PlacedEntry> resolve(PaletteLayout layout, List<PaletteColorEntry> entries, boolean align) {
		List<Candidate> candidates = new ArrayList<>(entries.size());
		for (PaletteColorEntry entry : entries) {
			Hsv hsv = Hsv.fromRgb(ARGB32.red(entry.argb()), ARGB32.green(entry.argb()), ARGB32.blue(entry.argb()));
			candidates.add(new Candidate(layout.position(hsv), entry));
		}

		List<Candidate> deduped = dedupeExactPositions(candidates);

		return align ? resolveAligned(deduped) : toPlacedEntries(deduped);
	}

	/**
	 * 小数点2桁精度で完全に同じ座標になったエントリ同士を重複排除する。
	 * 評価対象面の色と6面平均色の差が最も小さい（＝最も均一な面を持つ）エントリを残す。
	 */
	private static List<Candidate> dedupeExactPositions(List<Candidate> candidates) {
		Map<Vec3, List<Candidate>> groups = new LinkedHashMap<>();
		for (Candidate candidate : candidates) {
			groups.computeIfAbsent(candidate.pos(), key -> new ArrayList<>()).add(candidate);
		}

		List<Candidate> result = new ArrayList<>(groups.size());
		for (List<Candidate> group : groups.values()) {
			Candidate best = group.size() == 1
					? group.get(0)
					: group.stream().min(Comparator.comparingLong(PalettePlacementResolver::uniformity)).orElseThrow();
			result.add(best);
		}
		return result;
	}

	private static List<PlacedEntry> toPlacedEntries(List<Candidate> candidates) {
		List<PlacedEntry> result = new ArrayList<>(candidates.size());
		for (Candidate candidate : candidates) {
			result.add(new PlacedEntry(candidate.pos(), candidate.entry()));
		}
		return result;
	}

	private static List<PlacedEntry> resolveAligned(List<Candidate> candidates) {
		Map<Cell, List<Candidate>> groups = new LinkedHashMap<>();
		Map<Candidate, Cell> naturalCellOf = new HashMap<>();
		for (Candidate candidate : candidates) {
			Cell cell = new Cell(
					(int) Math.round(candidate.pos().x()),
					(int) Math.round(candidate.pos().y()),
					(int) Math.round(candidate.pos().z())
			);
			naturalCellOf.put(candidate, cell);
			groups.computeIfAbsent(cell, key -> new ArrayList<>()).add(candidate);
		}

		Set<Cell> occupied = new HashSet<>();
		List<PlacedEntry> result = new ArrayList<>();
		List<Candidate> overflow = new ArrayList<>();

		for (Map.Entry<Cell, List<Candidate>> group : groups.entrySet()) {
			Cell cell = group.getKey();
			List<Candidate> members = group.getValue();
			members.sort(Comparator.comparingDouble(c -> c.pos().distanceToSqr(cell.center())));

			Candidate winner = members.get(0);
			occupied.add(cell);
			result.add(new PlacedEntry(cell.corner(), winner.entry()));

			for (int i = 1; i < members.size(); i++) {
				overflow.add(members.get(i));
			}
		}

		for (Candidate candidate : overflow) {
			Cell natural = naturalCellOf.get(candidate);
			Cell target = findFreeNeighbor(natural, candidate.pos(), occupied);
			if (target == null) {
				continue;
			}
			occupied.add(target);
			result.add(new PlacedEntry(target.corner(), candidate.entry()));
		}

		return result;
	}

	private static Cell findFreeNeighbor(Cell natural, Vec3 realPos, Set<Cell> occupied) {
		List<Cell> neighbors = new ArrayList<>(26);
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (dx == 0 && dy == 0 && dz == 0) {
						continue;
					}
					neighbors.add(new Cell(natural.x() + dx, natural.y() + dy, natural.z() + dz));
				}
			}
		}
		neighbors.sort(Comparator.comparingDouble(c -> realPos.distanceToSqr(c.center())));

		for (Cell candidate : neighbors) {
			if (!occupied.contains(candidate)) {
				return candidate;
			}
		}
		return null;
	}

	private static long uniformity(Candidate candidate) {
		return colorDistanceSqr(candidate.entry().argb(), candidate.entry().overallAverageArgb());
	}

	private static long colorDistanceSqr(int a, int b) {
		long dr = ARGB32.red(a) - ARGB32.red(b);
		long dg = ARGB32.green(a) - ARGB32.green(b);
		long db = ARGB32.blue(a) - ARGB32.blue(b);
		return dr * dr + dg * dg + db * db;
	}
}
