package com.ookasamoti.iroha.blockpainter.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.ookasamoti.iroha.blockbrush.client.BlockBrushClient;
import com.ookasamoti.iroha.blockpainter.item.BlockPainter;
import com.ookasamoti.iroha.blockpainter.item.BlockPainterItem;
import com.ookasamoti.iroha.blockpainter.item.PainterSettings;
import com.ookasamoti.iroha.blockpainter.network.PainterPayloads;
import com.ookasamoti.iroha.network.IrohaPayloads;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import java.util.ArrayList;
import java.util.List;
import com.ookasamoti.iroha.colorpalette.client.texture.TextureColorAnalyzer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

/**
 * Turns clicks into Block Painter requests:
 * <ul>
 *   <li>right click paints around the clicked block; held, it traces a path through every block the crosshair
 *   passes over and paints along all of it on release</li>
 *   <li>left click undoes the last paint</li>
 * </ul>
 * The same sides as the Block Brush, which paints with right click and restores with left click.
 * <ul>
 *   <li>pick block registers the looked at block in the first empty row</li>
 *   <li>the palette hotkey (shared with the Block Brush) + right click opens the menu, + wheel moves the selected row</li>
 *   <li>the radius hotkey + wheel widens (up) or narrows (down) the radius by 1</li>
 * </ul>
 */
public final class BlockPainterClient {
	public static final KeyMapping RADIUS_KEY = new KeyMapping(
		"key.iroha.block_painter_radius", InputConstants.KEY_LALT, BlockBrushClient.CATEGORY
	);

	private static long tick;
	/**
	 * The tick right click was last handled on. Vanilla calls use every tick while it is held, and only the first
	 * call of a press counts.
	 */
	private static long lastUseTick = Long.MIN_VALUE;
	/**
	 * The blocks pointed at since right click was pressed, in order; null while it is not held.
	 */
	private static @Nullable List<BlockPos> path;

	private BlockPainterClient() {
	}

	public static boolean isHoldingPainter(final @Nullable LocalPlayer player) {
		return player != null && player.getMainHandItem().getItem() instanceof BlockPainterItem;
	}

	public static void onEndTick(final Minecraft minecraft) {
		tick++;
		// Right click let go (or a screen opened): paint the path traced while it was held
		if (path != null && (!minecraft.options.keyUse.isDown() || minecraft.gui.screen() != null)) {
			List<BlockPos> finished = path;
			path = null;
			if (!finished.isEmpty() && minecraft.player != null) {
				IrohaPayloads.sendToServer(new PainterPayloads.Paint(finished, rowColors(minecraft.player)));
				swing(minecraft.player);
			}
		}
	}

	/**
	 * Handles use (right click) and returns how many ticks vanilla should wait before calling again while it is held.
	 */
	public static int use(final Minecraft minecraft) {
		boolean held = lastUseTick >= tick - 1;
		lastUseTick = tick;
		if (held) {
			// Vanilla calls again every tick while right click is held: the path grows
			if (path != null) {
				extendPath(minecraft);
			}

			return 0;
		}

		if (BlockBrushClient.PALETTE_KEY.isDown()) {
			IrohaPayloads.sendToServer(PainterPayloads.Open.INSTANCE);
		} else {
			path = new ArrayList<>();
			extendPath(minecraft);
		}

		return 0;
	}

	/**
	 * Handles attack (left click) being pressed: undoes the last paint.
	 */
	public static void attack(final Minecraft minecraft) {
		IrohaPayloads.sendToServer(PainterPayloads.Undo.INSTANCE);
		swing(minecraft.player);
	}

	private static void extendPath(final Minecraft minecraft) {
		if (path.size() < BlockPainter.MAX_PATH
			&& minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
			&& (path.isEmpty() || !path.getLast().equals(hit.getBlockPos()))) {
			path.add(hit.getBlockPos().immutable());
		}
	}

	public static void pick(final Minecraft minecraft) {
		if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
			IrohaPayloads.sendToServer(new PainterPayloads.Pick(hit.getBlockPos()));
		} else if (minecraft.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Display.BlockDisplay display) {
			IrohaPayloads.sendToServer(new PainterPayloads.PickDisplay(display.getId()));
		}
	}

	/**
	 * Palette hotkey + wheel moves the selected row, radius hotkey + wheel changes the radius, instead of scrolling
	 * the hotbar. {@code direction} follows the hotbar: -1 for the wheel turned up. Returns whether vanilla may still
	 * scroll the hotbar.
	 */
	public static boolean onHotbarScroll(final int direction) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (!isHoldingPainter(player)) {
			return true;
		}

		if (RADIUS_KEY.isDown()) {
			// Up widens
			IrohaPayloads.sendToServer(new PainterPayloads.Radius(-direction));
			return false;
		}

		if (!BlockBrushClient.PALETTE_KEY.isDown()) {
			return true;
		}

		if (PainterSettings.of(player.getMainHandItem()).options().pattern().hasSelection()) {
			IrohaPayloads.sendToServer(new PainterPayloads.Cycle(direction));
		}

		return false;
	}

	/**
	 * The average color of each row's block, from its textures as the color palette works it out; 0 for an empty
	 * row.
	 */
	private static List<Integer> rowColors(final LocalPlayer player) {
		List<ItemStack> items = PainterSettings.of(player.getMainHandItem()).items();
		TextureColorAnalyzer.ColorCache cache = new TextureColorAnalyzer.ColorCache();
		List<Integer> colors = new ArrayList<>(PainterSettings.ROWS);
		for (int row = 0; row < PainterSettings.ROWS; row++) {
			Block block = PainterSettings.blockOf(items.get(row));
			List<TextureColorAnalyzer.TextureEntry> textures = block == null ? List.of() : TextureColorAnalyzer.analyze(block.defaultBlockState(), cache).textures();
			colors.add(textures.isEmpty() ? 0 : textures.get(0).overallAverageArgb());
		}

		return colors;
	}

	private static void swing(final LocalPlayer player) {
		player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getInteractAnimation(), false);
	}
}
