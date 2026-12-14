package com.ookasamoti.iroha.colorpalette.palette;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import com.ookasamoti.iroha.registry.IrohaTags;

import java.util.ArrayList;
import java.util.List;

/**
 * カラーパレットに配置するブロックを決定するフィルタ。
 * 対象は操作判定（Interaction Box）がフルブロックのブロック。
 * スポナー・vault・ビーコンなどは除外タグで除外する。
 * そのほかPaletteFilterの設定に従い、ブロックエンティティを持つブロックやクリエイティブ専用ブロックを除外する。
 * 全面同一テクスチャかどうかはテクスチャ解析が必要なため、ここではなくClientPaletteGeneratorで判定する。
 */
public final class BlockEligibility {
	private BlockEligibility() {
	}

	public static boolean isEligible(Block block, PaletteFilter filter) {
		BlockState state = block.defaultBlockState();

		if (state.isAir()) {
			return false;
		}

		Holder<Block> holder = BuiltInRegistries.BLOCK.wrapAsHolder(block);
		if (holder.is(IrohaTags.EXCLUDED_FROM_PALETTE)) {
			return false;
		}

		if (!filter.includeBlockEntities() && block instanceof EntityBlock) {
			return false;
		}

		if (!filter.includeCreativeBlocks() && isCreativeOnly(state, holder)) {
			return false;
		}

		// 操作判定（outline shape）がフルキューブかどうかで判定する。
		// 衝突判定（collision shape）は無視するため、泥ブロックやハチミツブロックも対象に含まれる。
		return Shapes.block().equals(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
	}

	/**
	 * サバイバルでは入手できないブロックか。
	 * 壊せないブロック（岩盤、バリア、コマンドブロック、ストラクチャーブロックなど）と、
	 * 壊せても手に入らないブロック（creative_onlyタグ：補強された深層岩、虫食いブロックなど）が該当する。
	 */
	private static boolean isCreativeOnly(BlockState state, Holder<Block> holder) {
		return state.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) < 0.0F || holder.is(IrohaTags.CREATIVE_ONLY);
	}

	public static List<Block> collectEligibleBlocks(PaletteFilter filter) {
		List<Block> result = new ArrayList<>();
		for (Block block : BuiltInRegistries.BLOCK) {
			if (isEligible(block, filter)) {
				result.add(block);
			}
		}
		return result;
	}
}
