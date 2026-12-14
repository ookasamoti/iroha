package com.ookasamoti.iroha.blockpainter.client;

/**
 * Lets GUI code draw an item multiplied by a color, here to draw a block darkened. Items in the GUI are drawn into an
 * atlas once and copied to the screen from there; the copy is what gets the color (see GuiRendererMixin), so the
 * same item can be drawn plain in one place and darkened in another.
 *
 * <p>Set {@link #color} around a GuiGraphicsExtractor item call: the item render state it creates takes the color
 * (see GuiItemRenderStateMixin).
 */
public final class GuiItemTint {
	public static final int NONE = -1;
	/**
	 * Roughly the light of a block's shaded underside.
	 */
	public static final int DARK = 0xFF505050;

	public static int color = NONE;

	private GuiItemTint() {
	}

	/**
	 * Implemented by GuiItemRenderState through GuiItemRenderStateMixin.
	 */
	public interface Tinted {
		int iroha$color();
	}
}
