package com.ookasamoti.iroha.blockpainter.client;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.Camera;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack;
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
import net.minecraft.core.Direction;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.phys.Vec3;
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
 *   passes over, marking them, and paints along all of it on release</li>
 *   <li>left click undoes the last paint; while right click is held, it takes the block looked at out of the path
 *   instead, until the crosshair passes over it again</li>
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
	/**
	 * The outline of the blocks traced so far, as lines from corner to corner, worked out again as the path grows: it
	 * is drawn every frame.
	 */
	private static List<Vec3[]> outline = List.of();
	private static int outlined = -1;
	/**
	 * A block left click took out of the path: it is not traced again until the crosshair has left it.
	 */
	private static @Nullable BlockPos skipped;
	private static final int OUTLINE_COLOR = 0xFFFFFFFF;

	private BlockPainterClient() {
	}

	public static boolean isHoldingPainter(final @Nullable LocalPlayer player) {
		return player != null && player.getMainHandItem().getItem() instanceof BlockPainterItem;
	}

	public static void onEndTick(final Minecraft minecraft) {
		tick++;
		// Right click let go (or a screen opened): paint the path traced while it was held
		if (path != null && (!minecraft.options.keyUse.isDown() || minecraft.screen != null)) {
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
			outlined = -1;
			skipped = null;
			extendPath(minecraft);
		}

		return 0;
	}

	/**
	 * Handles attack (left click) being pressed: undoes the last paint, or while right click is held, takes the
	 * block looked at out of the path traced so far.
	 */
	public static void attack(final Minecraft minecraft) {
		if (path != null) {
			if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
				BlockPos pos = hit.getBlockPos().immutable();
				// Every time it was passed over
				if (path.removeIf(pos::equals)) {
					outlined = -1;
					skipped = pos;
				}
			}

			return;
		}

		IrohaPayloads.sendToServer(PainterPayloads.Undo.INSTANCE);
		swing(minecraft.player);
	}

	private static void extendPath(final Minecraft minecraft) {
		if (!(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return;
		}

		if (skipped != null) {
			if (skipped.equals(hit.getBlockPos())) {
				return;
			}

			skipped = null;
		}

		if (path.size() < BlockPainter.MAX_PATH && (path.isEmpty() || !path.get(path.size() - 1).equals(hit.getBlockPos()))) {
			path.add(hit.getBlockPos().immutable());
		}
	}

	/**
	 * Draws the outline of the blocks traced so far while right click is held, called each frame alongside the color
	 * palette's highlights (see GameTestBlockHighlightRendererMixin).
	 */
	public static void renderPath(final PoseStack poseStack, final MultiBufferSource buffers) {
		if (path == null) {
			return;
		}

		Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
		if (!camera.isInitialized()) {
			return;
		}

		if (outlined != path.size()) {
			outline = outline(path);
			outlined = path.size();
		}

		Vec3 cam = camera.getPosition();
		PoseStack.Pose pose = poseStack.last();
		VertexConsumer lines = buffers.getBuffer(RenderType.lines());
		for (Vec3[] line : outline) {
			Vec3 normal = line[1].subtract(line[0]).normalize();
			lines.vertex(pose.pose(), (float) (line[0].x - cam.x), (float) (line[0].y - cam.y), (float) (line[0].z - cam.z))
				.color(OUTLINE_COLOR).normal(pose.normal(), (float) normal.x, (float) normal.y, (float) normal.z).endVertex();
			lines.vertex(pose.pose(), (float) (line[1].x - cam.x), (float) (line[1].y - cam.y), (float) (line[1].z - cam.z))
				.color(OUTLINE_COLOR).normal(pose.normal(), (float) normal.x, (float) normal.y, (float) normal.z).endVertex();
		}
	}

	/**
	 * The edges of the shape {@code blocks} make together. An edge of a block is one of the shape's where of the four
	 * blocks around it one or three are in, or two across from each other; two side by side make a flat face there,
	 * and four are inside.
	 */
	private static List<Vec3[]> outline(final List<BlockPos> blocks) {
		Set<BlockPos> in = new HashSet<>(blocks);
		Set<Long> seen = new HashSet<>();
		List<Vec3[]> lines = new ArrayList<>();
		for (BlockPos pos : in) {
			for (Direction.Axis axis : Direction.Axis.values()) {
				Direction.Axis b = Direction.Axis.values()[(axis.ordinal() + 1) % 3];
				Direction.Axis c = Direction.Axis.values()[(axis.ordinal() + 2) % 3];
				// The block's four edges along the axis, each at a corner on its low end
				for (int db = 0; db < 2; db++) {
					for (int dc = 0; dc < 2; dc++) {
						BlockPos corner = pos.relative(b, db).relative(c, dc);
						if (!seen.add(corner.asLong() * 3 + axis.ordinal())) {
							continue;
						}

						boolean[] around = new boolean[4];
						int count = 0;
						for (int k = 0; k < 4; k++) {
							around[k] = in.contains(corner.relative(b, -(k & 1)).relative(c, -(k >> 1)));
							count += around[k] ? 1 : 0;
						}

						boolean across = count == 2 && around[0] == around[3];
						if (count == 1 || count == 3 || across) {
							Vec3 start = new Vec3(corner.getX(), corner.getY(), corner.getZ());
							BlockPos end = corner.relative(axis, 1);
							lines.add(new Vec3[] {start, new Vec3(end.getX(), end.getY(), end.getZ())});
						}
					}
				}
			}
		}

		return lines;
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
		player.swing(InteractionHand.MAIN_HAND);
	}
}
