package com.ookasamoti.iroha.mixin;

import com.ookasamoti.iroha.blockpainter.client.GuiItemTint;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Remembers the color {@link GuiItemTint#color} held when the item was drawn.
 */
@Mixin(GuiItemRenderState.class)
public abstract class GuiItemRenderStateMixin implements GuiItemTint.Tinted {
	@Unique
	private int iroha$color = GuiItemTint.NONE;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void iroha$takeTint(CallbackInfo ci) {
		this.iroha$color = GuiItemTint.color;
	}

	@Override
	public int iroha$color() {
		return this.iroha$color;
	}
}
