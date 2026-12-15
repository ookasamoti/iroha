package com.ookasamoti.iroha.colorpalette.palette;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import com.ookasamoti.iroha.colorpalette.network.PaletteColorEntry;
import com.ookasamoti.iroha.colorpalette.state.ColorPaletteSavedData;
import com.ookasamoti.iroha.colorpalette.block.PaletteBlockEntity;
import com.ookasamoti.iroha.colorpalette.state.PaletteInstance;
import com.ookasamoti.iroha.registry.IrohaBlocks;
import com.ookasamoti.iroha.mixin.BlockDisplayAccessor;
import com.ookasamoti.iroha.mixin.DisplayAccessor;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import com.mojang.math.Transformation;

import com.ookasamoti.iroha.colorpalette.network.ColorPaletteNetworking;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * サーバー側でカラーパレットを実際にワールドへ生成する処理。
 * クライアントから届いたテクスチャ色データを元に配置座標を計算し、block_displayを生成する。
 * 複数テクスチャを持つブロック(chiseled系等)は実ブロックをそのまま表示しつつ、
 * 評価対象の面をHighlightMarkerとして記録する（クライアント側でGizmo線として描画される）。
 */
public final class PaletteGenerationService {
	// ブロック同士の境界が分かりやすいよう、1ブロックの範囲内で少し縮小して中央に配置する。
	// HighlightRenderer側の面ハイライト表示もこのスケールに合わせる。
	public static final float DISPLAY_SCALE = 0.9f;
	public static final float DISPLAY_MARGIN = (1.0f - DISPLAY_SCALE) / 2.0f;

	private PaletteGenerationService() {
	}

	/**
	 * 同じ原点のパレットが既にあれば置き換える（Palette Blockで生成し直した場合など）。
	 */
	public static PaletteInstance generate(ServerLevel level, BlockPos origin, PaletteSettings settings, List<PaletteColorEntry> colorEntries) {
		PaletteInstance existing = ColorPaletteSavedData.get(level).findByOrigin(origin);
		if (existing != null) {
			despawn(level, existing);
		}
		return place(level, origin, settings.saturationScale(), settings.lightnessScale(), settings.align(), colorEntries);
	}

	/**
	 * 既存パレットを新しいスケール・align方針で再配置する。生成時の色データは引き継ぐ。
	 */
	public static PaletteInstance regenerate(ServerLevel level, PaletteInstance target, PaletteSettings settings) {
		despawn(level, target);
		return place(level, target.origin(), settings.saturationScale(), settings.lightnessScale(), settings.align(), target.sourceEntries());
	}

	/**
	 * パレットのブロックディスプレイが表しているブロックを、align=true（グリッドに揃えた）
	 * 座標で実際にワールドへ設置する。パレット自体の現在のalign設定やブロックディスプレイには
	 * 影響しない。砂利や砂などの落下するブロックは、下が空気の場合バリアブロックで支えて
	 * 落下しないようにする。
	 */
	public static int placeRealBlocks(ServerLevel level, PaletteInstance target) {
		PaletteLayout layout = new PaletteLayout(target.origin(), target.saturationScale(), target.lightnessScale());
		List<PalettePlacementResolver.PlacedEntry> placed = PalettePlacementResolver.resolve(layout, target.sourceEntries(), true);

		int count = 0;
		for (PalettePlacementResolver.PlacedEntry entry : placed) {
			BlockState state = resolveBlockState(entry.entry());
			if (state == null) {
				continue;
			}
			BlockPos pos = BlockPos.containing(entry.pos());
			if (!level.setBlock(pos, state, Block.UPDATE_ALL)) {
				continue;
			}
			count++;

			if (state.getBlock() instanceof FallingBlock) {
				BlockPos below = pos.below();
				if (level.getBlockState(below).isAir()) {
					level.setBlock(below, Blocks.BARRIER.defaultBlockState(), Block.UPDATE_ALL);
				}
			}
		}
		return count;
	}

	/**
	 * パレットを削除する。読み込まれていない表示エンティティは、読み込まれたときに消す（{@link #sweep}）。
	 */
	public static void despawn(ServerLevel level, PaletteInstance instance) {
		ColorPaletteSavedData data = ColorPaletteSavedData.get(level);
		List<UUID> unloaded = new ArrayList<>();
		for (UUID id : instance.displayIds()) {
			var entity = level.getEntity(id);
			if (entity != null) {
				entity.discard();
			} else {
				unloaded.add(id);
			}
		}
		data.addPendingDiscards(unloaded);
		data.removePalette(instance);
		updatePaletteBlock(level, instance.origin(), false);
	}

	/**
	 * 定期的に呼ぶ後片付け。
	 * <ul>
	 *   <li>原点のPalette Blockがなくなったパレットを削除する。コマンド（/setblock、/fill）で置き換えられたブロックは
	 *   壊れたときの処理（preRemoveSideEffects）を通らないので、ここで拾う。原点が読み込まれているときだけ調べる</li>
	 *   <li>削除時に読み込まれていなかった表示エンティティを、読み込まれていれば消す</li>
	 * </ul>
	 */
	public static void sweep(ServerLevel level) {
		ColorPaletteSavedData data = ColorPaletteSavedData.get(level);
		boolean removed = false;
		for (PaletteInstance instance : List.copyOf(data.palettes())) {
			if (level.isLoaded(instance.origin()) && !level.getBlockState(instance.origin()).is(IrohaBlocks.PALETTE_BLOCK)) {
				despawn(level, instance);
				removed = true;
			}
		}

		if (data.pendingDiscards().removeIf(id -> {
			var entity = level.getEntity(id);
			if (entity == null) {
				return false;
			}
			entity.discard();
			return true;
		})) {
			data.setDirty();
		}

		if (removed) {
			ColorPaletteNetworking.broadcastHighlights(level);
		}
	}

	/**
	 * 原点のPalette Blockに、パレットの有無を伝える（画面のボタンの有効/無効や表示に使う）。
	 * ブロック自体が壊されている途中（preRemoveSideEffects）では、既に別のブロックになっているので何もしない。
	 */
	private static void updatePaletteBlock(ServerLevel level, BlockPos origin, boolean hasPalette) {
		if (level.isLoaded(origin)
				&& level.getBlockState(origin).is(IrohaBlocks.PALETTE_BLOCK)
				&& level.getBlockEntity(origin) instanceof PaletteBlockEntity blockEntity) {
			blockEntity.setHasPalette(hasPalette);
		}
	}

	private static PaletteInstance place(
			ServerLevel level, BlockPos origin, int saturationScale, int lightnessScale,
			boolean align, List<PaletteColorEntry> colorEntries
	) {
		PaletteLayout layout = new PaletteLayout(origin, saturationScale, lightnessScale);
		List<PalettePlacementResolver.PlacedEntry> placed = PalettePlacementResolver.resolve(layout, colorEntries, align);

		List<UUID> displayIds = new ArrayList<>(placed.size());
		List<HighlightMarker> highlights = new ArrayList<>();
		for (PalettePlacementResolver.PlacedEntry entry : placed) {
			BlockState state = resolveBlockState(entry.entry());
			if (state == null) {
				continue;
			}

			UUID id = spawnDisplay(level, entry.pos(), state);
			if (id != null) {
				displayIds.add(id);
			}

			if (entry.entry().multiFace()) {
				highlights.add(new HighlightMarker(entry.pos(), entry.entry().direction()));
			}
		}

		PaletteInstance instance = new PaletteInstance(origin, saturationScale, lightnessScale, align, colorEntries, displayIds, highlights);
		ColorPaletteSavedData.get(level).addPalette(instance);
		updatePaletteBlock(level, origin, true);
		return instance;
	}

	/**
	 * pos はブロックセルの角（コーナー）を基準とした座標。
	 * block_displayの見た目はエンティティ座標を角として描画されるが、当たり判定
	 * （BlockDisplayPickMixinでオーバーライドしたgetBoundingBox()）はエンティティ座標を
	 * セル中心とみなしてフルブロック分のAABBを計算するため、エンティティ座標自体はセル中心
	 * (x+0.5, y, z+0.5)に置き、Transformationの平行移動でその分を打ち消して見た目の位置を
	 * 合わせている。
	 */
	public static UUID spawnDisplay(ServerLevel level, Vec3 pos, BlockState state) {
		Display.BlockDisplay display = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
		display.setPos(pos.x() + 0.5, pos.y(), pos.z() + 0.5);
		((BlockDisplayAccessor) display).iroha$setBlockState(state);
		DisplayAccessor accessor = (DisplayAccessor) display;
		accessor.iroha$setWidth(1.0f);
		accessor.iroha$setHeight(1.0f);
		accessor.iroha$setTransformation(new Transformation(
				new Vector3f(DISPLAY_MARGIN - 0.5f, DISPLAY_MARGIN, DISPLAY_MARGIN - 0.5f),
				new Quaternionf(),
				new Vector3f(DISPLAY_SCALE, DISPLAY_SCALE, DISPLAY_SCALE),
				new Quaternionf()
		));
		if (!level.addFreshEntity(display)) {
			return null;
		}
		return display.getUUID();
	}

	private static BlockState resolveBlockState(PaletteColorEntry entry) {
		ResourceLocation blockId = entry.blockId();
		if (!BuiltInRegistries.BLOCK.containsKey(blockId)) {
			return null;
		}
		Block block = BuiltInRegistries.BLOCK.getValue(blockId);
		return block.defaultBlockState();
	}
}
