package com.ookasamoti.iroha.blockpainter.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.util.FastColor.ARGB32;

/**
 * Lets GUI code draw an item multiplied by a color, here to draw a block darkened. GuiGraphics draws an item right
 * away, so the shader color set around the call is what it gets.
 */
public final class GuiItemTint {
	public static final int NONE = -1;
	/**
	 * Roughly the light of a block's shaded underside.
	 */
	public static final int DARK = 0xFF505050;

	private GuiItemTint() {
	}

	/**
	 * Multiplies the items drawn from now on by {@code color}, or stops with {@link #NONE}.
	 */
	public static void set(final int color) {
		if (color == NONE) {
			RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		} else {
			RenderSystem.setShaderColor(ARGB32.red(color) / 255.0F, ARGB32.green(color) / 255.0F, ARGB32.blue(color) / 255.0F, 1.0F);
		}
	}
}
