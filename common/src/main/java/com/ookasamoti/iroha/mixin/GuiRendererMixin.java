package com.ookasamoti.iroha.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.ookasamoti.iroha.blockpainter.client.GuiItemTint;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Copies a GUI item from the item atlas multiplied by the color it was drawn with (see {@link GuiItemTint}).
 * The atlas holds the item with premultiplied alpha, so multiplying by a gray darkens it without touching its
 * transparency.
 */
@Mixin(GuiRenderer.class)
public abstract class GuiRendererMixin {
	@ModifyArg(
		method = "submitBlitFromItemAtlas",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/state/gui/BlitRenderState;<init>"),
		index = 11
	)
	private int iroha$tintItem(final int color, @Local(argsOnly = true) final GuiItemRenderState itemState) {
		int tint = ((GuiItemTint.Tinted) (Object) itemState).iroha$color();
		return tint == GuiItemTint.NONE ? color : ARGB.multiply(color, tint);
	}
}
