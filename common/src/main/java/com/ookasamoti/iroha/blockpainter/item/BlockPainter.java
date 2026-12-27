package com.ookasamoti.iroha.blockpainter.item;

import com.ookasamoti.iroha.compat.Reach;
import com.ookasamoti.iroha.blockbrush.item.BlockBrushPainter;
import com.ookasamoti.iroha.blockpainter.menu.BlockPainterMenu;
import com.ookasamoti.iroha.mixin.BlockDisplayAccessor;
import com.ookasamoti.iroha.registry.IrohaDataComponents;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.Display;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * The server side of the Block Painter: painting a sphere, undoing it, and the requests from its menu and hotkeys.
 */
public final class BlockPainter {
	/**
	 * Each player's most recent paint, which right click undoes.
	 */
	private static final Map<UUID, Undo> LAST_PAINT = new ConcurrentHashMap<>();

	private BlockPainter() {
	}

	/**
	 * The most points of a path the client may send: a little under a minute of dragging, one point per tick.
	 */
	public static final int MAX_PATH = 1024;
	/**
	 * How far past their reach a path's points may be: the player may have moved since pointing at the first ones.
	 */
	private static final double PATH_REACH_SLACK = 16.0;

	/**
	 * Paints everything within the painter's radius of {@code path} that is joined to it, block to block at a face, an
	 * edge or a corner, by its pattern: a single click is a path of one block, a sphere; dragging with right click held
	 * traces a longer one, a tube along it. Gradient measures each
	 * block's distance to the path, so its bands follow it. Each block keeps its shape the way the Block Brush
	 * paints it (stone stairs painted with oak planks become oak stairs); blocks that cannot be painted that way, air
	 * and blocks of another shape among them, stay as they are. The whole path is one paint for undo.
	 */
	public static void paint(final ServerPlayer player, final List<BlockPos> path, final List<Integer> colors) {
		ItemStack painter = heldPainter(player);
		ServerLevel level = player.serverLevel();
		List<BlockPos> reachable = path.stream()
			.limit(MAX_PATH)
			.filter(pos -> level.isLoaded(pos) && Reach.canInteractWithBlock(player, pos, PATH_REACH_SLACK) && level.mayInteract(player, pos))
			.toList();
		if (painter == null || reachable.isEmpty()) {
			return;
		}

		List<Change> changes = paintArea(level, player, reachable, PainterSettings.of(painter), colors);
		if (changes.isEmpty()) {
			return;
		}

		LAST_PAINT.put(player.getUUID(), new Undo(level.dimension(), changes));
		SoundType soundType = level.getBlockState(changes.get(0).pos()).getSoundType();
		level.playSound(null, reachable.get(reachable.size() - 1), soundType.getPlaceSound(), SoundSource.BLOCKS, (soundType.getVolume() + 1.0F) / 2.0F, soundType.getPitch() * 0.8F);
	}

	/**
	 * Paints everything within the radius of {@code path} and returns what changed. {@code player} only limits it
	 * to the blocks the player may edit (spawn protection and the like).
	 *
	 * @param colors each row's average color, as the client sent it (see {@link PainterPatterns#assign})
	 */
	static List<Change> paintArea(
		final ServerLevel level, final ServerPlayer player, final List<BlockPos> path, final PainterSettings settings, final List<Integer> colors
	) {
		Targets targets = Targets.of(settings);
		Map<BlockPos, Double> distances = new HashMap<>();
		// Each target's state, read once: the pattern and the painting below both need it
		Map<BlockPos, BlockState> states = new HashMap<>();
		Map<Block, Boolean> included = new HashMap<>();
		// The rest of the area's blocks, never painted: Grow still grows the shape of those of its rows
		Map<BlockPos, Block> others = new HashMap<>();
		// Only the blocks joined to the path within the radius, block to block, at a face, an edge or a corner: what
		// is in the sphere but not joined to it stays as it is. Blocks that are no targets still join others
		Long2DoubleOpenHashMap squared = PainterPath.squaredDistances(path, settings.options().radius());
		LongOpenHashSet seen = new LongOpenHashSet();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		for (BlockPos pos : path) {
			if (squared.containsKey(pos.asLong()) && seen.add(pos.asLong())) {
				queue.add(pos);
			}
		}

		while (!queue.isEmpty()) {
			BlockPos pos = queue.poll();
			if (!level.isLoaded(pos)) {
				continue;
			}

			BlockState state = level.getBlockState(pos);
			if (state.isAir()) {
				continue;
			}

			if (included.computeIfAbsent(state.getBlock(), targets::includes) && level.mayInteract(player, pos)) {
				distances.put(pos, Math.sqrt(squared.get(pos.asLong())));
				states.put(pos, state);
			} else {
				others.put(pos, state.getBlock());
			}

			for (int x = -1; x <= 1; x++) {
				for (int y = -1; y <= 1; y++) {
					for (int z = -1; z <= 1; z++) {
						long next = BlockPos.offset(pos.asLong(), x, y, z);
						if (squared.containsKey(next) && seen.add(next)) {
							queue.add(BlockPos.of(next));
						}
					}
				}
			}
		}

		Set<BlockPos> hidden = new HashSet<>();
		for (BlockPos pos : distances.keySet()) {
			if (isCovered(level, pos, states)) {
				hidden.add(pos);
			}
		}

		List<Change> changes = new ArrayList<>();
		// Most targets share a few states and the pattern a few blocks, so each pair is worked out once
		Map<BlockState, Map<Block, Optional<BlockState>>> replacements = new HashMap<>();
		PainterPatterns.assign(settings, path, distances, pos -> states.get(pos).getBlock(), others, hidden, colors, level.getRandom()).forEach((pos, block) -> {
			BlockState old = states.get(pos);
			BlockState replacement = replacements.computeIfAbsent(old, key -> new HashMap<>())
				.computeIfAbsent(block, key -> Optional.ofNullable(BlockBrushPainter.createReplacement(old, key, false)))
				.orElse(null);
			if (replacement == null || losesContents(level, pos, replacement)) {
				return;
			}

			replacement = Block.updateFromNeighbourShapes(replacement, level, pos);
			if (BlockBrushPainter.replaceKeepingContents(level, pos, replacement)) {
				changes.add(new Change(pos, old, replacement.getBlock()));
			}
		});
		return changes;
	}

	/**
	 * Whether {@code pos} cannot be seen: every side of it is against a full block that hides it (an unloaded one
	 * counts as such). {@code states} holds the targets' states, read already.
	 */
	private static boolean isCovered(final ServerLevel level, final BlockPos pos, final Map<BlockPos, BlockState> states) {
		for (Direction direction : Direction.values()) {
			BlockPos next = pos.relative(direction);
			if (!level.isLoaded(next)) {
				continue;
			}

			BlockState state = states.containsKey(next) ? states.get(next) : level.getBlockState(next);
			if (!state.canOcclude() || !state.isCollisionShapeFullBlock(level, next)) {
				return false;
			}
		}

		return true;
	}

	/**
	 * Puts back what the player's most recent paint replaced. A block changed again since is left alone.
	 */
	public static void undo(final ServerPlayer player) {
		if (heldPainter(player) == null) {
			return;
		}

		Undo undo = LAST_PAINT.remove(player.getUUID());
		ServerLevel level = player.serverLevel();
		if (undo == null || undo.dimension() != level.dimension()) {
			return;
		}

		restore(level, undo.changes());
		SoundType soundType = undo.changes().get(0).old().getSoundType();
		level.playSound(null, undo.changes().get(0).pos(), soundType.getPlaceSound(), SoundSource.BLOCKS, (soundType.getVolume() + 1.0F) / 2.0F, soundType.getPitch() * 0.8F);
	}

	static void restore(final ServerLevel level, final List<Change> changes) {
		for (Change change : changes) {
			if (level.isLoaded(change.pos()) && level.getBlockState(change.pos()).is(change.painted())) {
				BlockBrushPainter.replaceKeepingContents(level, change.pos(), change.old());
			}
		}
	}

	public static void forget(final ServerPlayer player) {
		LAST_PAINT.remove(player.getUUID());
	}

	/**
	 * Hotkey for the radius + right click (+1) or left click (-1).
	 */
	public static void changeRadius(final ServerPlayer player, final int delta) {
		ItemStack painter = heldPainter(player);
		if (painter != null) {
			PainterSettings settings = PainterSettings.of(painter);
			PainterSettings.Options options = settings.options().withRadius(settings.options().radius() + Integer.signum(delta));
			IrohaDataComponents.PAINTER_SETTINGS.set(painter, settings.withOptions(options));
			player.displayClientMessage(Component.translatable("iroha.block_painter.radius.value", options.radius()), true);
		}
	}

	/**
	 * Hotkey + wheel: moves the selected row.
	 */
	public static void cycle(final ServerPlayer player, final int direction) {
		ItemStack painter = heldPainter(player);
		if (painter == null) {
			return;
		}

		PainterSettings settings = PainterSettings.of(painter).cycle(Integer.signum(direction));
		IrohaDataComponents.PAINTER_SETTINGS.set(painter, settings);
		int slot = settings.selectedSlot();
		if (slot >= 0 && !settings.items().get(slot).isEmpty()) {
			player.displayClientMessage(settings.items().get(slot).getHoverName(), true);
		}
	}

	/**
	 * Pick block: registers the looked at block in the first empty row, top to bottom, or where it is a row already
	 * and the pattern has a selection, selects that row. Like the Block Brush it goes by material, so picking oak
	 * stairs registers oak planks.
	 */
	public static void pick(final ServerPlayer player, final BlockPos pos) {
		if (BlockBrushPainter.canReach(player, pos)) {
			register(player, player.level().getBlockState(pos));
		}
	}

	/**
	 * Pick block on a block display, such as a color palette's: registers the block it shows.
	 */
	public static void pickDisplay(final ServerPlayer player, final int entityId) {
		if (player.level().getEntity(entityId) instanceof Display.BlockDisplay display && Reach.canInteractWithEntity(player, display, 1.0)) {
			register(player, ((BlockDisplayAccessor) display).iroha$getBlockState());
		}
	}

	private static void register(final ServerPlayer player, final BlockState state) {
		ItemStack painter = heldPainter(player);
		ItemStack entry = new ItemStack(BlockBrushPainter.findBase(state.getBlock()).asItem());
		if (painter == null || !PainterSettings.accepts(entry)) {
			return;
		}

		PainterSettings settings = PainterSettings.of(painter);
		NonNullList<ItemStack> items = settings.items();
		int empty = -1;
		for (int slot = 0; slot < PainterSettings.ROWS; slot++) {
			if (ItemStack.isSameItem(items.get(slot), entry)) {
				if (settings.options().pattern().hasSelection()) {
					// Already a row: selected instead, as the Block Brush does, keeping the way the gradient runs
					IrohaDataComponents.PAINTER_SETTINGS.set(painter, settings.withSelectedSlot(slot, settings.gradientUp()));
					player.displayClientMessage(entry.getHoverName(), true);
				} else {
					player.displayClientMessage(Component.translatable("iroha.block_painter.already_registered", entry.getHoverName()), true);
				}

				return;
			}

			if (empty < 0 && items.get(slot).isEmpty()) {
				empty = slot;
			}
		}

		if (empty < 0) {
			player.displayClientMessage(Component.translatable("iroha.block_painter.rows_full"), true);
			return;
		}

		items.set(empty, entry);
		IrohaDataComponents.PAINTER_SETTINGS.set(painter, settings.withItems(items));
		player.displayClientMessage(entry.getHoverName(), true);
	}

	public static void openMenu(final ServerPlayer player) {
		ItemStack painter = heldPainter(player);
		if (painter != null) {
			player.openMenu(new SimpleMenuProvider((containerId, inventory, p) -> new BlockPainterMenu(containerId, inventory, painter), painter.getHoverName()));
		}
	}

	/**
	 * The menu's widgets changed: stores their values, leaving the blocks and the selection as they are.
	 */
	public static void updateOptions(final ServerPlayer player, final PainterSettings.Options options) {
		ItemStack painter = heldPainter(player);
		if (painter != null) {
			IrohaDataComponents.PAINTER_SETTINGS.set(painter, PainterSettings.of(painter).withOptions(options.sanitized()));
		}
	}

	/**
	 * Whether replacing the block at {@code pos} would throw away what its block entity holds (a barrel's items):
	 * only a block entity of the same kind takes it over.
	 */
	private static boolean losesContents(final ServerLevel level, final BlockPos pos, final BlockState replacement) {
		BlockEntity blockEntity = level.getBlockEntity(pos);
		return blockEntity != null && !blockEntity.getType().isValid(replacement);
	}

	/**
	 * Returns the Block Painter in the player's main hand, or null when there is none or the player may not use it.
	 */
	private static @Nullable ItemStack heldPainter(final ServerPlayer player) {
		ItemStack stack = player.getMainHandItem();
		return stack.getItem() instanceof BlockPainterItem && player.canUseGameMasterBlocks() ? stack : null;
	}

	/**
	 * @param painted the block the paint put there, to tell whether it has been changed since
	 */
	record Change(BlockPos pos, BlockState old, Block painted) {
	}

	private record Undo(ResourceKey<Level> dimension, List<Change> changes) {
	}

	/**
	 * Which blocks may be painted over. Blocks are compared by material too, so listing oak planks also covers oak
	 * stairs. A whitelist always takes the blocks of the rows too, so painting again over a painted area works:
	 * with the list empty only those are painted over. A blacklist that is empty lets every block be.
	 */
	private record Targets(Set<Block> listed, Set<Block> patternBlocks, boolean whitelist) {
		static Targets of(final PainterSettings settings) {
			List<ItemStack> items = settings.items();
			Set<Block> listed = items.subList(PainterSettings.TARGET_SLOT, PainterSettings.SLOTS).stream()
				.map(PainterSettings::blockOf).filter(java.util.Objects::nonNull).map(BlockBrushPainter::findBase).collect(Collectors.toSet());
			Set<Block> patternBlocks = items.subList(0, PainterSettings.ROWS).stream()
				.map(PainterSettings::blockOf).filter(java.util.Objects::nonNull).map(BlockBrushPainter::findBase).collect(Collectors.toSet());
			return new Targets(listed, patternBlocks, settings.options().whitelist());
		}

		boolean includes(final Block block) {
			Block material = BlockBrushPainter.findBase(block);
			boolean isListed = this.listed.contains(material) || this.listed.contains(block);
			if (!this.whitelist) {
				return !isListed;
			}

			return isListed || this.patternBlocks.contains(material) || this.patternBlocks.contains(block);
		}
	}
}
