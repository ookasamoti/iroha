package com.ookasamoti.iroha.mixin;

import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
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
 * - getBoundingBox(): 当たり判定はEntityType登録時の固定サイズ(width=0,height=0)を元に
 *   キャッシュされたAABBフィールドを返すだけで、サーバー側でrefreshDimensions()を呼んでも
 *   その効果はサーバー側のエンティティにしか反映されない。ネットワーク経由で再構築される
 *   クライアント側のエンティティにも常に正しい当たり判定を持たせるため、現在位置から
 *   毎回フルブロック分のAABBを直接計算して返すようにする（エンティティ座標はセル中心、
 *   PaletteGenerationServiceのspawnDisplay参照）。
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

	@Inject(method = "getBoundingBox", at = @At("HEAD"), cancellable = true)
	private void iroha$boundingBox(CallbackInfoReturnable<AABB> cir) {
		if ((Object) this instanceof Display.BlockDisplay) {
			Entity self = (Entity) (Object) this;
			double x = self.getX();
			double y = self.getY();
			double z = self.getZ();
			cir.setReturnValue(new AABB(x - 0.5, y, z - 0.5, x + 0.5, y + 1.0, z + 0.5));
		}
	}
}
