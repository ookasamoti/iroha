package com.ookasamoti.iroha.colorpalette.client;

import com.ookasamoti.iroha.colorpalette.block.PaletteBlockEntity;
import net.minecraft.client.Minecraft;

/**
 * PaletteBlock(共通コード)からクライアント専用の画面を開くための入口。
 * 呼ばれるのはクライアント側だけなので、専用サーバーではこのクラスは読み込まれない。
 */
public final class PaletteBlockClient {
	private PaletteBlockClient() {
	}

	public static void openScreen(final PaletteBlockEntity blockEntity) {
		Minecraft.getInstance().gui.setScreen(new PaletteBlockScreen(blockEntity));
	}
}
