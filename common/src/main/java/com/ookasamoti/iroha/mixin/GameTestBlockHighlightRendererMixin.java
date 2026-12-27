package com.ookasamoti.iroha.mixin;

import com.ookasamoti.iroha.blockpainter.client.BlockPainterClient;
import com.ookasamoti.iroha.colorpalette.client.ClientHighlightState;
import com.ookasamoti.iroha.colorpalette.client.HighlightRenderer;
import com.ookasamoti.iroha.colorpalette.palette.HighlightMarker;
import net.minecraft.client.renderer.debug.GameTestBlockHighlightRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * カラーパレットの面ハイライトと、ブロックペインターで長押し中になぞったブロックの輪郭をGizmoとして描画する。
 * LevelExtractorが毎フレーム、デバッグ描画と並んでこのメソッドを呼ぶため、ここではGizmoの収集先が有効になっている。
 * (Fabric APIのLevelRenderEvents.BEFORE_GIZMOS相当で、ローダーに依存しない)
 */
@Mixin(GameTestBlockHighlightRenderer.class)
public abstract class GameTestBlockHighlightRendererMixin {
	@Inject(method = "emitGizmos", at = @At("TAIL"))
	private void iroha$emitPaletteHighlights(final CallbackInfo ci) {
		for (HighlightMarker marker : ClientHighlightState.get()) {
			HighlightRenderer.drawFace(marker.pos(), marker.direction());
		}

		BlockPainterClient.emitPathGizmos();
	}
}
