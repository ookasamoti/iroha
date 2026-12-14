package com.ookasamoti.iroha.colorpalette.client.texture;

import com.mojang.blaze3d.platform.NativeImage;
import com.ookasamoti.iroha.mixin.SpriteContentsAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.resources.metadata.animation.AnimationFrame;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * ブロックの面ごとのテクスチャを解析し、面ごとの平均色を求める。
 * 6面すべてが同一テクスチャであれば結果は1件、chiseled系など複数テクスチャを
 * 使うブロックであればテクスチャごとに複数件返す。
 */
public final class TextureColorAnalyzer {
	// 面ジオメトリの取得に使う乱数。フルキューブの形状は乱数に依存しないため固定シードで問題ない。
	private static final long GEOMETRY_SEED = 42L;
	// 面を調べる順番。同じテクスチャを複数の面で使っている場合、先に調べた面がハイライト表示の代表になる。
	// 見下ろして確認しやすい上面を最優先、見えにくい下面を最後にする（側面はDirection.values()の順）。
	private static final Direction[] FACE_PRIORITY = {
		Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.DOWN
	};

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
	 * analyzeの結果。uniform: 6面すべてに面があり、すべて同じテクスチャか（全面同一テクスチャのみのフィルタに使う）。
	 */
	public record Analysis(List<TextureEntry> textures, boolean uniform) {
	}

	/**
	 * テクスチャ(スプライト名) -> tint適用前の平均色。同じテクスチャは多くのブロックで使い回されるため
	 * （原木の上面と木、各色の羊毛とカーペットなど）、1回のパレット生成の間は計算結果を共有する。
	 * アニメーションテクスチャは.mcmetaの読み込みも伴うので効果が大きい。
	 */
	public static final class ColorCache {
		private final Map<Identifier, Integer> rawColors = new HashMap<>();

		int rawColor(TextureAtlasSprite sprite) {
			return this.rawColors.computeIfAbsent(sprite.contents().name(), name -> averageColor(sprite));
		}
	}

	/**
	 * 対象BlockStateの6面で使用されているテクスチャを収集する（面 -> テクスチャ）。結果はFACE_PRIORITYの順に並ぶ。
	 */
	public static Map<Direction, FaceTexture> collectFaceTextures(BlockState state) {
		Minecraft mc = Minecraft.getInstance();
		BlockStateModel model = mc.getModelManager().getBlockStateModelSet().get(state);

		List<BlockStateModelPart> parts = new ArrayList<>();
		model.collectParts(RandomSource.create(GEOMETRY_SEED), parts);

		Map<Direction, FaceTexture> result = new LinkedHashMap<>();
		for (Direction direction : FACE_PRIORITY) {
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
	public static Analysis analyze(BlockState state, ColorCache cache) {
		Map<Direction, FaceTexture> faces = collectFaceTextures(state);

		// テクスチャ単位の最終色（tint適用済み）を先に計算する。
		Map<Identifier, Integer> colorByTexture = new LinkedHashMap<>();
		Map<Identifier, Direction> representativeDirection = new LinkedHashMap<>();
		for (Map.Entry<Direction, FaceTexture> entry : faces.entrySet()) {
			FaceTexture face = entry.getValue();
			colorByTexture.computeIfAbsent(face.textureId(), id -> {
				int rawColor = cache.rawColor(face.sprite());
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

		// 全面同一：テクスチャが1種類であることに加えて、6面すべてに面がある（面が欠けたモデルは「全面同じ」とはみなさない）
		boolean uniform = entries.size() == 1 && faces.size() == Direction.values().length;
		return new Analysis(entries, uniform);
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
	 * テクスチャの平均色を求める。完全透明(alpha=0)なピクセルは除外し、半透明ピクセル(ガラス等)はalphaを無視し不透明として扱う。
	 * アニメーションテクスチャは、ゲーム中に表示される色を時間で平均した色にする（frameWeights参照）。
	 * 例えばプリズマリンは4フレームを不均等な順番で補間しながら表示するため、1フレーム目だけでは実際の印象とずれる。
	 */
	private static int averageColor(TextureAtlasSprite sprite) {
		NativeImage image = ((SpriteContentsAccessor) sprite.contents()).iroha$getOriginalImage();
		int frameWidth = sprite.contents().width();
		int frameHeight = sprite.contents().height();
		int frameColumns = Math.max(1, image.getWidth() / frameWidth);
		int frameCount = frameColumns * Math.max(1, image.getHeight() / frameHeight);
		double[] weights = frameWeights(sprite.contents().name(), frameCount);

		// 各フレームの不透明ピクセルの合計を、フレームの表示時間で重み付けして足し合わせる
		double sumR = 0;
		double sumG = 0;
		double sumB = 0;
		double count = 0;
		for (int frame = 0; frame < frameCount; frame++) {
			if (weights[frame] <= 0) {
				continue;
			}
			long[] sums = frameSums(image, (frame % frameColumns) * frameWidth, (frame / frameColumns) * frameHeight, frameWidth, frameHeight, false);
			sumR += sums[0] * weights[frame];
			sumG += sums[1] * weights[frame];
			sumB += sums[2] * weights[frame];
			count += sums[3] * weights[frame];
		}

		if (count == 0) {
			// 全ピクセルが完全透明な異常系のフォールバック：透明度を無視して1フレーム目の平均を取る。
			long[] sums = frameSums(image, 0, 0, frameWidth, frameHeight, true);
			sumR = sums[0];
			sumG = sums[1];
			sumB = sums[2];
			count = sums[3];
		}

		if (count == 0) {
			return ARGB.color(255, 0, 0, 0);
		}

		return ARGB.color(255, (int) (sumR / count), (int) (sumG / count), (int) (sumB / count));
	}

	/**
	 * 1フレーム分の領域について、ピクセルのRGBの合計と数を返す（{r, g, b, count}）。
	 * includeTransparentがfalseなら完全透明なピクセルは数えない。
	 */
	private static long[] frameSums(NativeImage image, int left, int top, int width, int height, boolean includeTransparent) {
		long[] sums = new long[4];
		for (int y = top; y < top + height; y++) {
			for (int x = left; x < left + width; x++) {
				int pixel = image.getPixel(x, y);
				if (!includeTransparent && ARGB.alpha(pixel) == 0) {
					continue;
				}
				sums[0] += ARGB.red(pixel);
				sums[1] += ARGB.green(pixel);
				sums[2] += ARGB.blue(pixel);
				sums[3]++;
			}
		}
		return sums;
	}

	/**
	 * 画像内の各フレームが、アニメーション1周のうちどれだけの時間表示されるか（重み）を返す。
	 * テクスチャの.mcmetaのanimationセクションを、適用中のリソースパックから読み直して求める
	 * （SpriteContentsが持つフレーム情報はprivateな内部クラスで外から扱えないため）。
	 * フレーム列の解釈はバニラ(SpriteContents#createAnimatedTexture)に合わせる：
	 * - framesの指定が無ければ、画像内の全フレームを順にframetimeずつ表示する
	 * - 表示時間が0以下、または範囲外のフレームは無視する
	 * - 有効なフレームが1つ以下ならアニメーションせず、画像の先頭フレームだけが表示される
	 * - interpolateがtrueなら、各フレームの表示時間のあいだ次のフレームへ線形に混ざっていくため、
	 *   時間平均ではその表示時間を今のフレームと次のフレームに半分ずつ配分したのと同じになる
	 * .mcmetaが読めない場合は、全フレームを均等に扱う。
	 */
	private static double[] frameWeights(Identifier spriteName, int frameCount) {
		double[] weights = new double[frameCount];
		weights[0] = 1;
		if (frameCount <= 1) {
			return weights;
		}

		AnimationMetadataSection animation;
		try {
			Optional<Resource> resource = Minecraft.getInstance().getResourceManager()
				.getResource(SpriteSource.TEXTURE_ID_CONVERTER.idToFile(spriteName));
			animation = resource.isPresent() ? resource.get().metadata().getSection(AnimationMetadataSection.TYPE).orElse(null) : null;
		} catch (IOException | RuntimeException e) {
			animation = null;
		}

		if (animation == null) {
			Arrays.fill(weights, 1);
			return weights;
		}

		List<int[]> frames = new ArrayList<>();
		if (animation.frames().isEmpty()) {
			for (int index = 0; index < frameCount; index++) {
				frames.add(new int[] {index, animation.defaultFrameTime()});
			}
		} else {
			for (AnimationFrame frame : animation.frames().get()) {
				int time = frame.timeOr(animation.defaultFrameTime());
				if (time > 0 && frame.index() >= 0 && frame.index() < frameCount) {
					frames.add(new int[] {frame.index(), time});
				}
			}
		}

		if (frames.size() <= 1) {
			return weights;
		}

		weights[0] = 0;
		for (int i = 0; i < frames.size(); i++) {
			int index = frames.get(i)[0];
			int time = frames.get(i)[1];
			if (animation.interpolatedFrames()) {
				int next = frames.get((i + 1) % frames.size())[0];
				weights[index] += time / 2.0;
				weights[next] += time / 2.0;
			} else {
				weights[index] += time;
			}
		}
		return weights;
	}
}
