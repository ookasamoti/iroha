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
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

/**
 * Turns clicks into Block Painter requests:
 * <ul>
 *   <li>left click paints around the clicked block; held, it traces a path through every block the crosshair
 *   passes over and paints along all of it on release</li>
 *   <li>right click undoes the last paint</li>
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
	 * The blocks pointed at since left click was pressed, in order; null while it is not held.
	 */
	private static @Nullable List<BlockPos> path;

	private BlockPainterClient() {
	}

	public static boolean isHoldingPainter(final @Nullable LocalPlayer player) {
		return player != null && player.getMainHandItem().getItem() instanceof BlockPainterItem;
	}

	public static void onEndTick() {
		tick++;
	}

	/**
	 * Handles use (right click) and returns how many ticks vanilla should wait before calling again while it is held.
	 */
	public static int use(final Minecraft minecraft) {
		boolean held = lastUseTick >= tick - 1;
		lastUseTick = tick;
		if (held) {
			return 0;
		}

		if (BlockBrushClient.PALETTE_KEY.isDown()) {
			IrohaPayloads.sendToServer(PainterPayloads.Open.INSTANCE);
		} else {
			IrohaPayloads.sendToServer(PainterPayloads.Undo.INSTANCE);
			swing(minecraft.player);
		}

		return 0;
	}

	/**
	 * Handles attack (left click) being pressed.
	 */
	public static void attack(final Minecraft minecraft) {
		path = new ArrayList<>();
		extendPath(minecraft);
	}

	/**
	 * Called every tick: {@code down} tells whether left click is still held (and no screen is open). The path
	 * grows while it is, and is painted once it is let go.
	 */
	public static void continueAttack(final Minecraft minecraft, final boolean down) {
		if (path == null) {
			return;
		}

		if (down) {
			extendPath(minecraft);
			return;
		}

		List<BlockPos> finished = path;
		path = null;
		if (!finished.isEmpty()) {
			IrohaPayloads.sendToServer(new PainterPayloads.Paint(finished));
			swing(minecraft.player);
		}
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

	private static void swing(final LocalPlayer player) {
		player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getInteractAnimation(), false);
	}
}
