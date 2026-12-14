package com.ookasamoti.iroha.colorpalette.client.texture;

import com.mojang.blaze3d.platform.NativeImage;
import com.ookasamoti.iroha.mixin.SpriteContentsAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ブロックの面ごとのテクスチャを解析し、面ごとの平均色を求める。
 * 6面すべてが同一テクスチャであれば結果は1件、chiseled系など複数テクスチャを
 * 使うブロックであればテクスチャごとに複数件返す。
 */
public final class TextureColorAnalyzer {
	// 面ジオメトリの取得に使う乱数。フルキューブの形状は乱数に依存しないため固定シードで問題ない。
	private static final long GEOMETRY_SEED = 42L;

	private TextureColorAnalyzer() {
	}

	public record FaceTexture(Identifier textureId, TextureAtlasSprite sprite, int tintIndex) {
	}

	/**
	 * direction: このテクスチャが使われている面の代表方向（ハイライト表示に使う）。
	 * multiFace: このブロックが複数の異なるテクスチャを持つ場合true（面ハイライトを表示すべきかの判定に使う）。
	 * overallAverageArgb: 6面すべての色の平均（同一座標での重複解決時に、面の均一性を比較する指標として使う）。
	 */
	public record TextureEntry(Identifier textureId, int argb, Direction direction, boolean multiFace, int overallAverageArgb) {
	}

	/**
	 * 対象BlockStateの6面で使用されているテクスチャを収集する（面 -> テクスチャ）。
	 */
	public static Map<Direction, FaceTexture> collectFaceTextures(BlockState state) {
		Minecraft mc = Minecraft.getInstance();
		BlockStateModel model = mc.getModelManager().getBlockStateModelSet().get(state);

		List<BlockStateModelPart> parts = new ArrayList<>();
		model.collectParts(RandomSource.create(GEOMETRY_SEED), parts);

		Map<Direction, FaceTexture> result = new LinkedHashMap<>();
		for (Direction direction : Direction.values()) {
			for (BlockStateModelPart part : parts) {
				List<BakedQuad> quads = part.getQuads(direction);
				if (quads.isEmpty()) {
					continue;
				}
				BakedQuad quad = quads.get(0);
				TextureAtlasSprite sprite = quad.materialInfo().sprite();
				int tintIndex = quad.materialInfo().tintIndex();
				result.put(direction, new FaceTexture(sprite.contents().name(), sprite, tintIndex));
				break;
			}
		}
		return result;
	}

	/**
	 * 6面のテクスチャをテクスチャ単位でグルーピングし、それぞれの平均色(ARGB, 不透明)を計算する。
	 * 全面が同一テクスチャの場合は要素数1になる。
	 */
	public static List<TextureEntry> analyze(BlockState state) {
		Map<Direction, FaceTexture> faces = collectFaceTextures(state);

		// テクスチャ単位の最終色（tint適用済み）を先に計算する。
		Map<Identifier, Integer> colorByTexture = new LinkedHashMap<>();
		Map<Identifier, Direction> representativeDirection = new LinkedHashMap<>();
		for (Map.Entry<Direction, FaceTexture> entry : faces.entrySet()) {
			FaceTexture face = entry.getValue();
			colorByTexture.computeIfAbsent(face.textureId(), id -> {
				int rawColor = averageColor(face.sprite());
				return face.tintIndex() >= 0 ? applyTint(state, face.tintIndex(), rawColor) : rawColor;
			});
			representativeDirection.putIfAbsent(face.textureId(), entry.getKey());
		}

		boolean multiFace = colorByTexture.size() > 1;

		// 6面（存在する面のみ）の色の単純平均。
		long sumR = 0;
		long sumG = 0;
		long sumB = 0;
		for (Direction direction : faces.keySet()) {
			int color = colorByTexture.get(faces.get(direction).textureId());
			sumR += ARGB.red(color);
			sumG += ARGB.green(color);
			sumB += ARGB.blue(color);
		}
		int faceCount = Math.max(1, faces.size());
		int overallAverageArgb = ARGB.color(255, (int) (sumR / faceCount), (int) (sumG / faceCount), (int) (sumB / faceCount));

		List<TextureEntry> entries = new ArrayList<>();
		for (Map.Entry<Identifier, Integer> entry : colorByTexture.entrySet()) {
			Direction direction = representativeDirection.get(entry.getKey());
			entries.add(new TextureEntry(entry.getKey(), entry.getValue(), direction, multiFace, overallAverageArgb));
		}
		return entries;
	}

	/**
	 * 6面すべてが同じテクスチャか。analyze(state)の結果を受け取り、テクスチャが1種類であることに加えて
	 * 6面すべてに面があることを確かめる（面が欠けたモデルは「全面同じ」とはみなさない）。
	 */
	public static boolean isUniform(BlockState state, List<TextureEntry> textures) {
		return textures.size() == 1 && collectFaceTextures(state).size() == Direction.values().length;
	}

	private static int applyTint(BlockState state, int tintIndex, int rawColor) {
		BlockTintSource tintSource = Minecraft.getInstance().getBlockColors().getTintSource(state, tintIndex);
		if (tintSource == null) {
			return rawColor;
		}
		int tint = tintSource.color(state);
		int r = ARGB.red(rawColor) * ARGB.red(tint) / 255;
		int g = ARGB.green(rawColor) * ARGB.green(tint) / 255;
		int b = ARGB.blue(rawColor) * ARGB.blue(tint) / 255;
		return ARGB.color(255, r, g, b);
	}

	/**
	 * テクスチャの1フレーム目について、完全透明(alpha=0)なピクセルを除外した平均色を求める。
	 * 半透明ピクセル(ガラス等)はalphaを無視し不透明として扱う。
	 */
	private static int averageColor(TextureAtlasSprite sprite) {
		NativeImage image = ((SpriteContentsAccessor) sprite.contents()).iroha$getOriginalImage();
		int width = sprite.contents().width();
		int height = sprite.contents().height();

		long sumR = 0;
		long sumG = 0;
		long sumB = 0;
		long count = 0;

		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				int pixel = image.getPixel(x, y);
				if (ARGB.alpha(pixel) == 0) {
					continue;
				}
				sumR += ARGB.red(pixel);
				sumG += ARGB.green(pixel);
				sumB += ARGB.blue(pixel);
				count++;
			}
		}

		if (count == 0) {
			// 全ピクセルが完全透明な異常系のフォールバック：透明度を無視して平均を取る。
			for (int y = 0; y < height; y++) {
				for (int x = 0; x < width; x++) {
					int pixel = image.getPixel(x, y);
					sumR += ARGB.red(pixel);
					sumG += ARGB.green(pixel);
					sumB += ARGB.blue(pixel);
					count++;
				}
			}
		}

		if (count == 0) {
			return ARGB.color(255, 0, 0, 0);
		}

		return ARGB.color(255, (int) (sumR / count), (int) (sumG / count), (int) (sumB / count));
	}
}
