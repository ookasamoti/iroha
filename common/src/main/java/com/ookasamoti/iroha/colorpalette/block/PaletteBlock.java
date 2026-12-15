package com.ookasamoti.iroha.colorpalette.block;

import com.ookasamoti.iroha.colorpalette.client.PaletteBlockClient;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * カラーパレットの原点になるブロック。右クリックでストラクチャーブロック風の設定画面を開き、
 * 彩度・明度のスケールとalignを設定してこのブロックを原点にパレットを生成/再配置/削除する。
 * ストラクチャーブロックと同じく、クリエイティブかつゲームマスター権限を持つプレイヤーだけが扱える。
 */
public class PaletteBlock extends BaseEntityBlock implements GameMasterBlock {
	public static final MapCodec<PaletteBlock> CODEC = simpleCodec(PaletteBlock::new);

	public PaletteBlock(final BlockBehaviour.Properties properties) {
		super(properties);
	}

	@Override
	protected MapCodec<PaletteBlock> codec() {
		return CODEC;
	}

	@Override
	public void onRemove(final BlockState state, final Level level, final BlockPos pos, final BlockState newState, final boolean movedByPiston) {
		if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
			PaletteBlockEntity.removed(serverLevel, pos);
		}

		super.onRemove(state, level, pos, newState, movedByPiston);
	}

	/**
	 * Draws the block model, which a block entity block hides by default before Minecraft 1.21.4.
	 */
	@Override
	public RenderShape getRenderShape(final BlockState state) {
		return RenderShape.MODEL;
	}

	@Override
	public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
		return new PaletteBlockEntity(pos, state);
	}

	@Override
	public InteractionResult use(final BlockState state, final Level level, final BlockPos pos, final Player player, final InteractionHand hand, final BlockHitResult hitResult) {
		if (!(level.getBlockEntity(pos) instanceof PaletteBlockEntity blockEntity) || !player.canUseGameMasterBlocks()) {
			return InteractionResult.PASS;
		}

		// 画面はクライアントだけで開く。サーバーとのやり取りは画面のボタンからPaletteBlockUpdatePayloadで行う。
		if (level.isClientSide()) {
			PaletteBlockClient.openScreen(blockEntity);
		}

		return InteractionResult.SUCCESS;
	}
}
