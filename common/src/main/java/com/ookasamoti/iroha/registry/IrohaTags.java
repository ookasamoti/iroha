package com.ookasamoti.iroha.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import com.ookasamoti.iroha.Iroha;

public final class IrohaTags {
	// カラーパレット生成対象から除外するブロック（スポナー、vault、ビーコンなど）。
	// データパックやMOD側から追加/削除で拡張できるようタグとして定義する。
	public static final TagKey<Block> EXCLUDED_FROM_PALETTE =
			TagKey.create(Registries.BLOCK, Iroha.id("excluded_from_palette"));

	// サバイバルでは入手できないのに壊せるブロック（補強された深層岩、虫食いブロックなど）。
	// 壊せないブロック（岩盤、コマンドブロックなど）はタグに入れなくてもクリエイティブ専用として扱う。
	// Palette Blockで「クリエイティブブロック」をOFFにしたとき除外される。
	public static final TagKey<Block> CREATIVE_ONLY =
			TagKey.create(Registries.BLOCK, Iroha.id("creative_only"));

	private IrohaTags() {
	}
}
