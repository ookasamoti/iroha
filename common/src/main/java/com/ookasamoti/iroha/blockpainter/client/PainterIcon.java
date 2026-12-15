package com.ookasamoti.iroha.blockpainter.client;

import com.ookasamoti.iroha.blockpainter.item.PainterPattern;
import com.ookasamoti.iroha.blockpainter.item.PainterSettings;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import com.mojang.blaze3d.vertex.PoseStack;

/**
 * What the Block Painter shows over its icon in a slot:
 * <ul>
 *   <li>on the left, the selected row's block at half size, with the rows above and below it smaller (Clustered:
 *   the base, with the cluster below)</li>
 *   <li>in Gradient, the side the gradient does not run to darkened, so the icon reads as the gradient's start</li>
 *   <li>the radius where the stack count would be</li>
 * </ul>
 */
public final class PainterIcon {
	private static final float SELECTED_SCALE = 0.5F;
	private static final float NEIGHBOUR_SCALE = 0.375F;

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
			selected = pattern.firstSlot();
			above = -1;
			below = pattern.firstSlot() + 1;
		}

		// Over the item and below nothing, like the stack count
		PoseStack overlay = graphics.pose();
		overlay.pushPose();
		overlay.translate(0.0F, 0.0F, 200.0F);
		boolean gradient = pattern == PainterPattern.GRADIENT;
		drawBlock(graphics, items, above, x + 1, y - 2, NEIGHBOUR_SCALE, gradient && !settings.gradientUp());
		drawBlock(graphics, items, below, x + 1, y + 12, NEIGHBOUR_SCALE, gradient && settings.gradientUp());
		drawBlock(graphics, items, selected, x, y + 4, SELECTED_SCALE, false);

		String radius = Integer.toString(settings.options().radius());
		graphics.drawString(font, radius, x + 19 - 2 - font.width(radius), y + 6 + 3, -1, true);
		overlay.popPose();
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
