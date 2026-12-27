package com.ookasamoti.iroha.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.ookasamoti.iroha.blockpainter.client.BlockPainterClient;
import net.minecraft.client.renderer.MultiBufferSource;
import com.ookasamoti.iroha.colorpalette.client.ClientHighlightState;
import com.ookasamoti.iroha.colorpalette.client.HighlightRenderer;
import com.ookasamoti.iroha.colorpalette.palette.HighlightMarker;
import net.minecraft.client.renderer.debug.GameTestDebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * カラーパレットの面ハイライトと、ブロックペインターで長押し中になぞったブロックの輪郭を描画する。
 * LevelRendererが毎フレーム、デバッグ描画の後にこのメソッドを呼ぶ(ローダーに依存しない)。
 */
@Mixin(GameTestDebugRenderer.class)
public abstract class GameTestBlockHighlightRendererMixin {
	@Inject(method = "render", at = @At("TAIL"))
	private void iroha$emitPaletteHighlights(final PoseStack poseStack, final MultiBufferSource buffers, final double camX, final double camY, final double camZ, final CallbackInfo ci) {
		for (HighlightMarker marker : ClientHighlightState.get()) {
			HighlightRenderer.drawFace(poseStack, buffers, marker.pos(), marker.direction());
		}

		BlockPainterClient.renderPath(poseStack, buffers);
	}
}
