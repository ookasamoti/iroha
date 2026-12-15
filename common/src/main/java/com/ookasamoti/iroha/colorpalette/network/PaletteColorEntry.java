package com.ookasamoti.iroha.colorpalette.network;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * クライアントが解析した「1テクスチャ分」の色情報。
 * 単一テクスチャのブロックならブロック1つにつき1件、chiseled系など複数テクスチャを
 * 持つブロックであればブロック1つにつき複数件送られる。
 * multiFaceがtrueの場合、サーバー側でdirectionの面をハイライト表示する。
 * overallAverageArgbは6面の平均色で、同一座標での重複解決時の均一性比較に使う。
 */
public record PaletteColorEntry(ResourceLocation blockId, ResourceLocation textureId, int argb, Direction direction, boolean multiFace, int overallAverageArgb) {
	public static final StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, PaletteColorEntry> STREAM_CODEC = StreamCodec.composite(
			ResourceLocation.STREAM_CODEC, PaletteColorEntry::blockId,
			ResourceLocation.STREAM_CODEC, PaletteColorEntry::textureId,
			ByteBufCodecs.INT, PaletteColorEntry::argb,
			Direction.STREAM_CODEC, PaletteColorEntry::direction,
			ByteBufCodecs.BOOL, PaletteColorEntry::multiFace,
			ByteBufCodecs.INT, PaletteColorEntry::overallAverageArgb,
			PaletteColorEntry::new
	);

	// resizeで再配置し直すために、生成時のエントリ一覧をそのままSavedDataへ永続化するためのCodec。
	public static final Codec<PaletteColorEntry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			ResourceLocation.CODEC.fieldOf("block").forGetter(PaletteColorEntry::blockId),
			ResourceLocation.CODEC.fieldOf("texture").forGetter(PaletteColorEntry::textureId),
			Codec.INT.fieldOf("argb").forGetter(PaletteColorEntry::argb),
			Direction.CODEC.fieldOf("direction").forGetter(PaletteColorEntry::direction),
			Codec.BOOL.fieldOf("multi_face").forGetter(PaletteColorEntry::multiFace),
			Codec.INT.fieldOf("overall_average_argb").forGetter(PaletteColorEntry::overallAverageArgb)
	).apply(instance, PaletteColorEntry::new));
}
