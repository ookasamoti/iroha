package com.ookasamoti.iroha.colorpalette.client;

import com.ookasamoti.iroha.colorpalette.client.texture.TextureColorAnalyzer;
import com.ookasamoti.iroha.colorpalette.network.GeneratePalettePayload;
import com.ookasamoti.iroha.colorpalette.network.PaletteColorEntry;
import com.ookasamoti.iroha.colorpalette.palette.BlockEligibility;
import com.ookasamoti.iroha.colorpalette.palette.PaletteFilter;
import com.ookasamoti.iroha.colorpalette.palette.PaletteSettings;
import com.ookasamoti.iroha.platform.Services;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * クライアント側でカラーパレット生成に必要なテクスチャ色解析を行い、
 * サーバーへ生成リクエストを送信する。
 * Palette Blockの画面のGenerateボタンから呼ばれる。
 */
public final class ClientPaletteGenerator {
	private ClientPaletteGenerator() {
	}

	public static void generate(BlockPos origin, PaletteFilter filter, PaletteSettings settings) {
		List<PaletteColorEntry> entries = new ArrayList<>();

		for (Block block : BlockEligibility.collectEligibleBlocks(filter)) {
			BlockState state = block.defaultBlockState();
			Identifier blockId = BuiltInRegistries.BLOCK.getKey(block);

			List<TextureColorAnalyzer.TextureEntry> textures = TextureColorAnalyzer.analyze(state);
			// 全面同一テクスチャのみ：テクスチャが1種類で、6面すべてに面がある（モデルの面が欠けていない）ブロックだけ残す
			if (filter.uniformTextureOnly() && !TextureColorAnalyzer.isUniform(state, textures)) {
				continue;
			}

			for (TextureColorAnalyzer.TextureEntry textureEntry : textures) {
				entries.add(new PaletteColorEntry(
						blockId, textureEntry.textureId(), textureEntry.argb(),
						textureEntry.direction(), textureEntry.multiFace(), textureEntry.overallAverageArgb()
				));
			}
		}

		Services.PLATFORM.sendToServer(new GeneratePalettePayload(origin, settings, filter, entries));
	}
}
