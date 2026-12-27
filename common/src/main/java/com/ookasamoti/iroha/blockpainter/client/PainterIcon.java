package com.ookasamoti.iroha.blockpainter.client;

import com.ookasamoti.iroha.blockpainter.item.PainterPattern;
import com.ookasamoti.iroha.blockpainter.item.PainterSettings;
import java.util.List;
import java.util.function.IntPredicate;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import com.mojang.blaze3d.vertex.PoseStack;

/**
 * What the Block Painter shows over its icon in a slot:
 * <ul>
 *   <li>on the left, the selected row's block at half size, with the rows above and below it smaller (Clustered:
 *   the first base, with the first cluster below)</li>
 *   <li>in Gradient and Grow, the side the rows run to first on top, the other darkened</li>
 *   <li>the radius where the stack count would be, small, after an "r", under the blocks; not in the creative menu's item list</li>
 * </ul>
 */
public final class PainterIcon {
	private static final float SELECTED_SCALE = 0.5F;
	private static final float NEIGHBOUR_SCALE = 0.375F;
	/**
	 * The radius label's color: white, as a stack count's.
	 */
	private static final int RADIUS_COLOR = 0xFFFFFFFF;
	/**
	 * The radius label's size against the font's: 6 pixels high rather than 8, leaving room for the blocks.
	 */
	private static final float RADIUS_SCALE = 0.75F;

	/**
	 * Whether a slot of the creative menu's item list is being drawn (see AbstractContainerScreenMixin): the radius
	 * is not shown there.
	 */
	public static boolean inCreativeList;

	private PainterIcon() {
	}

	public static void draw(final GuiGraphics graphics, final Font font, final ItemStack painter, final int x, final int y) {
		PainterSettings settings = PainterSettings.of(painter);
		List<ItemStack> items = settings.items();
		PainterPattern pattern = settings.options().pattern();
		int selected;
		int above;
		int below;
		if (pattern.hasSelection()) {
			selected = settings.selectedSlot();
			above = settings.neighbourSlot(items, -1);
			below = settings.neighbourSlot(items, 1);
		} else {
			PainterSettings.Options options = settings.options();
			selected = firstRow(items, row -> pattern != PainterPattern.CLUSTERED || options.isBase(row), -1);
			above = -1;
			below = firstRow(items, row -> pattern != PainterPattern.CLUSTERED || options.isCluster(row), pattern == PainterPattern.CLUSTERED ? -1 : selected);
		}

		// Over the item and below nothing, like the stack count; the blocks, drawn as items, go a little further out
		// than the radius, so they are drawn over it where they meet
		PoseStack overlay = graphics.pose();
		overlay.pushPose();
		overlay.translate(0.0F, 0.0F, 200.0F);
		boolean gradient = pattern.hasDirection();
		drawBlock(graphics, items, above, x + 1, y - 2, NEIGHBOUR_SCALE, gradient && !settings.gradientUp());
		drawBlock(graphics, items, below, x + 1, y + 12, NEIGHBOUR_SCALE, gradient && settings.gradientUp());
		drawBlock(graphics, items, selected, x, y + 4, SELECTED_SCALE, false);
		if (!inCreativeList) {
			drawRadius(graphics, font, "r" + settings.options().radius(), x, y);
		}

		overlay.popPose();
	}

	/**
	 * Draws {@code label} at {@link #RADIUS_SCALE} of the font size, its bottom right corner where the stack count's
	 * would be.
	 */
	private static void drawRadius(final GuiGraphics graphics, final Font font, final String label, final int x, final int y) {
		PoseStack pose = graphics.pose();
		pose.pushPose();
		pose.translate(x + 19 - 2, y + 6 + 3 + font.lineHeight, 0.0F);
		pose.scale(RADIUS_SCALE, RADIUS_SCALE, 1.0F);
		graphics.drawString(font, label, -font.width(label), -font.lineHeight, RADIUS_COLOR, true);
		pose.popPose();
	}

	/**
	 * The first filled row after {@code after} that {@code uses}, or -1.
	 */
	private static int firstRow(final List<ItemStack> items, final IntPredicate uses, final int after) {
		for (int row = after + 1; row < PainterSettings.ROWS; row++) {
			if (!items.get(row).isEmpty() && uses.test(row)) {
				return row;
			}
		}

		return -1;
	}

	private static void drawBlock(
		final GuiGraphics graphics, final List<ItemStack> items, final int slot, final int x, final int y, final float scale, final boolean dark
	) {
		if (slot < 0 || items.get(slot).isEmpty()) {
			return;
		}

		PoseStack pose = graphics.pose();
		pose.pushPose();
		pose.translate(x, y, 0.0F);
		pose.scale(scale, scale, 1.0F);
		GuiItemTint.set(dark ? GuiItemTint.DARK : GuiItemTint.NONE);
		try {
			graphics.renderFakeItem(items.get(slot), 0, 0);
		} finally {
			GuiItemTint.set(GuiItemTint.NONE);
		}

		pose.popPose();
	}
}
