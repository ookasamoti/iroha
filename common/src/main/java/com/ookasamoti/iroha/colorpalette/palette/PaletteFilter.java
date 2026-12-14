package com.ookasamoti.iroha.colorpalette.palette;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * パレット生成時に、どのブロックを含めるかの設定。生成時にだけ使い、Done(並べ直し)には影響しない。
 * includeBlockEntities: チェストや炉などブロックエンティティを持つブロックも含める（旧コマンドの -e）。
 * includeCreativeBlocks: 岩盤やコマンドブロックなど、サバイバルでは入手できないブロックも含める。
 * uniformTextureOnly: 6面すべてが同じテクスチャのブロックだけを含める。
 */
public record PaletteFilter(boolean includeBlockEntities, boolean includeCreativeBlocks, boolean uniformTextureOnly) {
	public static final PaletteFilter DEFAULT = new PaletteFilter(false, false, false);

	public static final StreamCodec<RegistryFriendlyByteBuf, PaletteFilter> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.BOOL, PaletteFilter::includeBlockEntities,
		ByteBufCodecs.BOOL, PaletteFilter::includeCreativeBlocks,
		ByteBufCodecs.BOOL, PaletteFilter::uniformTextureOnly,
		PaletteFilter::new
	);
}
