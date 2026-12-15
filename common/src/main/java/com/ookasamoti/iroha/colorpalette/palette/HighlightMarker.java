package com.ookasamoti.iroha.colorpalette.palette;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import com.ookasamoti.iroha.compat.ByteBufCodecs;
import com.ookasamoti.iroha.compat.StreamCodec;
import net.minecraft.world.phys.Vec3;

/**
 * 複数テクスチャを持つブロック(chiseled系等)のパレットエントリについて、
 * どの面のテクスチャを評価したかを示すハイライト情報。
 * クライアント側でGizmo(構造物ブロックの範囲選択と同様の線描画)として表示する。
 * pos はエントリの実際の配置座標（align=falseの場合は小数点を含む）。
 */
public record HighlightMarker(Vec3 pos, Direction direction) {
	public static final Codec<HighlightMarker> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Vec3.CODEC.fieldOf("pos").forGetter(HighlightMarker::pos),
			Direction.CODEC.fieldOf("direction").forGetter(HighlightMarker::direction)
	).apply(instance, HighlightMarker::new));

	private static final StreamCodec<FriendlyByteBuf, Vec3> VEC3_CODEC = StreamCodec.composite(
			ByteBufCodecs.DOUBLE, Vec3::x, ByteBufCodecs.DOUBLE, Vec3::y, ByteBufCodecs.DOUBLE, Vec3::z, Vec3::new
	);

	public static final StreamCodec<FriendlyByteBuf, HighlightMarker> STREAM_CODEC = StreamCodec.composite(
			VEC3_CODEC, HighlightMarker::pos,
			ByteBufCodecs.DIRECTION, HighlightMarker::direction,
			HighlightMarker::new
	);
}
