package com.ookasamoti.iroha.blockbrush.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.blockbrush.item.BlockBoxItem;
import com.ookasamoti.iroha.blockbrush.item.BlockBrushItem;
import com.ookasamoti.iroha.blockbrush.item.BoxPick;
import com.ookasamoti.iroha.blockbrush.item.PaletteToolItem;
import com.ookasamoti.iroha.blockbrush.network.BoxPlacePayload;
import com.ookasamoti.iroha.blockbrush.network.BrushPaintPayload;
import com.ookasamoti.iroha.blockbrush.network.BrushPalettePayloads;
import com.ookasamoti.iroha.blockpainter.client.BlockPainterClient;
import com.ookasamoti.iroha.mixin.BlockDisplayAccessor;
import com.ookasamoti.iroha.network.IrohaPayloads;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

/**
 * Turns held mouse buttons into Block Brush and Block Box requests. Vanilla calls into here every tick while use or attack is
 * held (see MinecraftMixin), so dragging the view paints every block the crosshair passes over. The Block Box instead
 * places like a block item: once per click, then every {@link #PLACE_DELAY} ticks while use is held.
 */
public final class BlockBrushClient {
	public static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Iroha.id("block_brush"));
	/**
	 * Held together with right click to open the palette, or with the mouse wheel to cycle it.
	 */
	public static final KeyMapping PALETTE_KEY = new KeyMapping(
		"key.iroha.block_brush_palette", InputConstants.KEY_LCONTROL, CATEGORY
	);

	/**
	 * Ticks between Block Box placements while use is held, the same as vanilla's right click delay for block items.
	 */
	public static final int PLACE_DELAY = 4;

	private enum Action {
		PAINT,
		RESTORE,
		OPEN_PALETTE
	}

	private static long tick;
	private static long lastActionTick = Long.MIN_VALUE;
	private static @Nullable Action lastAction;
	private static @Nullable BlockPos lastPos;

	private BlockBrushClient() {
	}

	public static boolean isHoldingBrush(final @Nullable LocalPlayer player) {
		return player != null && player.getMainHandItem().getItem() instanceof BlockBrushItem;
	}

	/**
	 * Whether the player holds the Block Brush or the Block Box.
	 */
	public static boolean isHoldingTool(final @Nullable LocalPlayer player) {
		return player != null && player.getMainHandItem().getItem() instanceof PaletteToolItem;
	}

	public static void onEndTick(final Minecraft minecraft) {
		tick++;
		BlockPainterClient.onEndTick(minecraft);
	}

	/**
	 * Handles use (right click) and returns how many ticks vanilla should wait before calling again while it is held.
	 */
	public static int use(final Minecraft minecraft) {
		if (!PALETTE_KEY.isDown()) {
			if (minecraft.player.getMainHandItem().getItem() instanceof BlockBoxItem) {
				place(minecraft);
				return PLACE_DELAY;
			}

			paint(minecraft, Action.PAINT);
		} else if (!continueAction(Action.OPEN_PALETTE)) {
			// Only once per press, vanilla keeps calling this while the button is held
			IrohaPayloads.sendToServer(BrushPalettePayloads.Open.INSTANCE);
		}

		return 0;
	}

	public static void attack(final Minecraft minecraft) {
		paint(minecraft, Action.RESTORE);
	}

	public static void pick(final Minecraft minecraft) {
		if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
			IrohaPayloads.sendToServer(new BrushPalettePayloads.Pick(hit.getBlockPos()));
		} else if (minecraft.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Display.BlockDisplay display) {
			// A color palette's blocks are block displays, made pickable by BlockDisplayPickMixin
			IrohaPayloads.sendToServer(new BrushPalettePayloads.PickDisplay(display.getId()));
		}
	}

	/**
	 * Pick block with anything else in hand: when a Block Box in the inventory holds the looked at block, asks the
	 * server to switch to it and select the block, and returns true so vanilla's pick block is skipped. Returns false,
	 * leaving pick block to vanilla, when no box holds it.
	 */
	public static boolean pickFromBox(final Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		if (player == null || minecraft.level == null) {
			return false;
		}

		if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
			BlockPos pos = hit.getBlockPos();
			if (BoxPick.find(player, minecraft.level, pos, minecraft.level.getBlockState(pos), true) != null) {
				IrohaPayloads.sendToServer(new BrushPalettePayloads.PickFromBox(pos));
				return true;
			}
		} else if (minecraft.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Display.BlockDisplay display
			&& BoxPick.find(player, minecraft.level, display.blockPosition(), ((BlockDisplayAccessor) display).iroha$getBlockState(), false) != null) {
			IrohaPayloads.sendToServer(new BrushPalettePayloads.PickDisplayFromBox(display.getId()));
			return true;
		}

		return false;
	}

	/**
	 * Hotkey + wheel cycles the palette instead of the hotbar. Returns whether vanilla may still scroll the hotbar.
	 */
	public static boolean onHotbarScroll(final int oldSlot, final int newSlot) {
		// Follow the hotbar's direction, minding its wrap around
		int delta = newSlot - oldSlot;
		if (delta > 4) {
			delta -= 9;
		} else if (delta < -4) {
			delta += 9;
		}

		if (!isHoldingTool(Minecraft.getInstance().player) || !PALETTE_KEY.isDown()) {
			return BlockPainterClient.onHotbarScroll(Integer.signum(delta));
		}

		IrohaPayloads.sendToServer(new BrushPalettePayloads.Cycle(Integer.signum(delta)));
		return false;
	}

	private static void paint(final Minecraft minecraft, final Action action) {
		if (!continueAction(action)) {
			lastPos = null;
		}

		if (!(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return;
		}

		BlockPos pos = hit.getBlockPos();
		if (pos.equals(lastPos)) {
			return;
		}

		lastPos = pos.immutable();
		IrohaPayloads.sendToServer(new BrushPaintPayload(lastPos, action == Action.RESTORE));
		LocalPlayer player = minecraft.player;
		player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getInteractAnimation(), false);
	}

	/**
	 * Places against the face the crosshair is on. The clicked block's own right click action (opening a door or a
	 * chest) never runs: vanilla's use handling is skipped entirely (see MinecraftMixin), as if sneaking.
	 */
	private static void place(final Minecraft minecraft) {
		if (!(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return;
		}

		IrohaPayloads.sendToServer(new BoxPlacePayload(hit));
		LocalPlayer player = minecraft.player;
		player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getInteractAnimation(), false);
	}

	/**
	 * Records {@code action} for this tick and returns whether it continues the one from the previous tick, i.e.
	 * the same button is still being held.
	 */
	private static boolean continueAction(final Action action) {
		boolean continuing = lastActionTick >= tick - 1 && lastAction == action;
		lastActionTick = tick;
		lastAction = action;
		return continuing;
	}
}
