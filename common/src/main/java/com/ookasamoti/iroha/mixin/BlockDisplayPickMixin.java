package com.ookasamoti.iroha.mixin;

import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * カラーパレットのblock_displayを通常のブロックのように扱えるようにする。
 * いずれもDisplay$BlockDisplayではオーバーライドされておらずEntity側にしか存在しないため、
 * Entityを対象にinstanceofで絞り込む。
 *
 * - isPickable(): Entityのデフォルトはfalseで、block_displayはクロスヘアの対象（pick block、
 *   EntitySelector.CAN_BE_PICKED）に一切ならない。trueを返すようにする。
 * - getPickResult(): pick blockで由来のブロックのアイテムを取得できるようにする。
 * - makeBoundingBox(Vec3): 当たり判定はEntityType登録時の固定サイズ(width=0,height=0)から作られ、
 *   サーバー側でrefreshDimensions()を呼んでもその効果はサーバー側のエンティティにしか反映されない。
 *   ネットワーク経由で再構築されるクライアント側のエンティティにも正しい当たり判定を持たせるため、
 *   当たり判定を作る処理そのものを、位置からフルブロック分のAABBを作るものに差し替える（エンティティ座標は
 *   セル中心、PaletteGenerationServiceのspawnDisplay参照）。当たり判定は位置が変わったとき(setPos)に
 *   作られてフィールドに保持されるので、取得(getBoundingBox)のたびに作り直す必要はない。
 */
@Mixin(Entity.class)
public abstract class BlockDisplayPickMixin {
	@Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
	private void iroha$isPickable(CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof Display.BlockDisplay) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "getPickResult", at = @At("HEAD"), cancellable = true)
	private void iroha$pickResult(CallbackInfoReturnable<ItemStack> cir) {
		if ((Object) this instanceof Display.BlockDisplay display) {
			BlockState state = ((BlockDisplayAccessor) display).iroha$getBlockState();
			if (!state.isAir()) {
				cir.setReturnValue(new ItemStack(state.getBlock()));
			}
		}
	}

	@Inject(method = "makeBoundingBox(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/AABB;", at = @At("HEAD"), cancellable = true)
	private void iroha$boundingBox(Vec3 position, CallbackInfoReturnable<AABB> cir) {
		if ((Object) this instanceof Display.BlockDisplay) {
			cir.setReturnValue(new AABB(position.x() - 0.5, position.y(), position.z() - 0.5, position.x() + 0.5, position.y() + 1.0, position.z() + 0.5));
		}
	}
}
