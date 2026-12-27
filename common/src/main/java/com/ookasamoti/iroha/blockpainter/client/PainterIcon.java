package com.ookasamoti.iroha.blockpainter.client;

import com.ookasamoti.iroha.blockpainter.item.PainterPattern;
import com.ookasamoti.iroha.blockpainter.item.PainterSettings;
import java.util.List;
import java.util.function.IntPredicate;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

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

	public static void draw(final GuiGraphicsExtractor graphics, final Font font, final ItemStack painter, final int x, final int y) {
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

		// The blocks go over the radius where they meet, the row below the selected one most of all: a later stratum,
		// since text otherwise goes over items
		if (!inCreativeList) {
			drawRadius(graphics, font, "r" + settings.options().radius(), x, y);
		}

		graphics.nextStratum();
		boolean gradient = pattern.hasDirection();
		drawBlock(graphics, items, above, x + 1, y - 2, NEIGHBOUR_SCALE, gradient && !settings.gradientUp());
		drawBlock(graphics, items, below, x + 1, y + 12, NEIGHBOUR_SCALE, gradient && settings.gradientUp());
		drawBlock(graphics, items, selected, x, y + 4, SELECTED_SCALE, false);
	}

	/**
	 * Draws {@code label} at {@link #RADIUS_SCALE} of the font size, its bottom right corner where the stack count's
	 * would be.
	 */
	private static void drawRadius(final GuiGraphicsExtractor graphics, final Font font, final String label, final int x, final int y) {
		Matrix3x2fStack pose = graphics.pose();
		pose.pushMatrix();
		pose.translate(x + 19 - 2, y + 6 + 3 + font.lineHeight);
		pose.scale(RADIUS_SCALE, RADIUS_SCALE);
		graphics.text(font, label, -font.width(label), -font.lineHeight, RADIUS_COLOR, true);
		pose.popMatrix();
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
		final GuiGraphicsExtractor graphics, final List<ItemStack> items, final int slot, final int x, final int y, final float scale, final boolean dark
	) {
		if (slot < 0 || items.get(slot).isEmpty()) {
			return;
		}

		Matrix3x2fStack pose = graphics.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(scale, scale);
		GuiItemTint.color = dark ? GuiItemTint.DARK : GuiItemTint.NONE;
		try {
			graphics.fakeItem(items.get(slot), 0, 0);
		} finally {
			GuiItemTint.color = GuiItemTint.NONE;
		}

		pose.popMatrix();
	}
}
