package com.ookasamoti.iroha.blockbrush.item;

import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.registry.IrohaDataComponents;
import java.lang.reflect.Method;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.FrontAndTop;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.level.block.state.properties.SideChainPart;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.ticks.LevelTickAccess;
import net.minecraft.world.ticks.ScheduledTick;
import net.minecraft.world.ticks.TickPriority;
import org.jspecify.annotations.Nullable;

/**
 * Server side logic of the Block Box: places palette blocks, including the block state picked with pick block.
 */
public final class BlockBoxPlacer {
	/**
	 * Value types of properties that come from where and how a block is placed (its orientation, which half of a
	 * double block it is, how it connects to its neighbours) rather than from what the block is.
	 */
	private static final Set<Class<?>> PLACEMENT_VALUE_TYPES = Set.of(
		Direction.class, Direction.Axis.class, FrontAndTop.class, AttachFace.class, Half.class, StairsShape.class,
		RailShape.class, DoubleBlockHalf.class, BedPart.class, ChestType.class, DoorHingeSide.class,
		BellAttachType.class, WallSide.class, RedstoneSide.class, SideChainPart.class
	);
	private static final Set<String> PLACEMENT_PROPERTY_NAMES = Set.of(
		"waterlogged", "north", "east", "south", "west", "up", "down", "rotation", "in_wall", "powered",
		"signal_fire", "hanging", "attached"
	);

	private static final ResourceLocation PALETTE_BLOCK_MODEL = Iroha.id("palette_entry");

	/**
	 * Whether a Block Box placement is running, for mixins that change what happens while a block is placed (see
	 * SignBlockMixin). Placing only ever happens on the server thread.
	 */
	private static boolean placing;

	/**
	 * The state remembered by the entry being placed, if any, for {@link #restore}.
	 */
	private static @Nullable BlockState stored;

	/**
	 * Where the block is placed, during the second placement attempt only (see {@link #survivesWithoutSupport}).
	 */
	private static @Nullable BlockPos relaxedPos;

	/**
	 * Whether {@link #survivesWithoutSupport} is running, so canSurvive asked from within answers as usual.
	 */
	private static boolean checking;

	/**
	 * Where the last attempt placed, or tried to place, its block.
	 */
	private static BlockPos placedPos = BlockPos.ZERO;

	private static final RandomSource RANDOM = RandomSource.create();

	/**
	 * Whether a block class reacts to neighbour changes in neighborChanged, not only in updateShape.
	 */
	private static final ClassValue<Boolean> CHECKS_NEIGHBOURS = new ClassValue<>() {
		@Override
		protected Boolean computeValue(final Class<?> type) {
			for (Class<?> current = type; current != null && current != BlockBehaviour.class; current = current.getSuperclass()) {
				try {
					current.getDeclaredMethod(NEIGHBOR_CHANGED.getName(), NEIGHBOR_CHANGED.getParameterTypes());
					return true;
				} catch (NoSuchMethodException e) {
					// Not overridden here
				}
			}

			return false;
		}
	};

	/**
	 * BlockBehaviour#neighborChanged, found by its parameters as its name differs once obfuscated or remapped.
	 */
	private static final Method NEIGHBOR_CHANGED = neighborChanged();

	private static Method neighborChanged() {
		Class<?>[] parameters = {
			BlockState.class, net.minecraft.world.level.Level.class, BlockPos.class, Block.class,
			net.minecraft.world.level.redstone.Orientation.class, boolean.class
		};
		for (Method method : BlockBehaviour.class.getDeclaredMethods()) {
			if (method.getReturnType() == void.class && java.util.Arrays.equals(method.getParameterTypes(), parameters)) {
				return method;
			}
		}

		throw new IllegalStateException("BlockBehaviour#neighborChanged not found");
	}

	private BlockBoxPlacer() {
	}

	/**
	 * Creates the palette entry for picking {@code state}: the block's own item, remembering any state beyond its
	 * orientation (an unlit campfire, three candles) and a banner's patterns. Blocks without an item, like potted plants, are shown with
	 * their pick block item and placed from the remembered state alone. Returns an empty stack when nothing fits.
	 * {@code inWorld} tells whether {@code state} is the block placed at {@code pos}; when it is only shown there, as
	 * by a color palette's block display, a block entity at {@code pos} belongs to something else and is not read.
	 */
	static ItemStack entry(final LevelReader level, final BlockPos pos, final BlockState state, final boolean inWorld) {
		if (state.isAir()) {
			return ItemStack.EMPTY;
		}

		Block block = state.getBlock();
		BlockState kept = normalize(state);
		if (block.asItem() instanceof BlockItem item) {
			ItemStack stack = BrushPalette.entry(item);
			if (!kept.equals(normalize(block.defaultBlockState()))) {
				setState(stack, kept);
			}

			// Placing applies these to the new banner, just like a patterned banner item would
			if (inWorld && level.getBlockEntity(pos) instanceof BannerBlockEntity banner && !banner.getPatterns().layers().isEmpty()) {
				stack.set(DataComponents.BANNER_PATTERNS, banner.getPatterns());
			}

			return stack;
		}

		ItemStack shown = state.getCloneItemStack(level, pos, false);
		if (shown.isEmpty()) {
			return ItemStack.EMPTY;
		}

		ItemStack stack = BrushPalette.entry(shown.getItem());
		setState(stack, kept);
		stack.set(DataComponents.ITEM_NAME, block.getName());
		return stack;
	}

	/**
	 * Remembers {@code state} on the entry and has it drawn with the block's model (see BlockStateItemModel), since
	 * the item alone would not show the difference.
	 */
	private static void setState(final ItemStack stack, final BlockState state) {
		stack.set(IrohaDataComponents.PALETTE_STATE, state);
		stack.set(DataComponents.ITEM_MODEL, PALETTE_BLOCK_MODEL);
	}

	/**
	 * Places {@code selected} against the clicked face like using it would, in its remembered state. When that places
	 * nothing, tries once more, letting the block go wherever it would stay (see {@link #survivesWithoutSupport}).
	 */
	static void place(final ServerPlayer player, final BlockHitResult hit, final ItemStack selected) {
		placing = true;
		stored = selected.get(IrohaDataComponents.PALETTE_STATE);
		try {
			placeSelected(player, hit, selected);
		} finally {
			placing = false;
			stored = null;
		}
	}

	/**
	 * Applies the remembered state of the entry being placed to {@code placementState}, the state its item is about
	 * to place: everything but how it is placed is taken from the remembered state. Called by BlockItemMixin; returns
	 * {@code placementState} itself when no Block Box placement is running or nothing is remembered.
	 */
	public static BlockState restore(final BlockState placementState) {
		return placing && stored != null ? copyKept(stored, placementState) : placementState;
	}

	/**
	 * Whether the block being placed right now is placed by the Block Box.
	 */
	public static boolean isPlacing() {
		return placing;
	}

	private static void placeSelected(final ServerPlayer player, final BlockHitResult hit, final ItemStack selected) {
		BlockState placed = attempt(player, hit, selected);
		if (placed == null) {
			// Nothing placed: try again, now letting the block go anywhere it would stay
			relaxedPos = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, selected, hit).getClickedPos();
			try {
				placed = attempt(player, hit, selected);
			} finally {
				relaxedPos = null;
			}
		}

		if (placed != null) {
			// BlockItem plays the sound for everyone but the player itself; when placing ourselves, we do that part too
			boolean withItem = stored == null || stored.getBlock().asItem() instanceof BlockItem;
			playPlaceSound(player, placedPos, placed, !withItem);
		}
	}

	private static @Nullable BlockState attempt(final ServerPlayer player, final BlockHitResult hit, final ItemStack selected) {
		// A copy each time, so nothing is ever used up
		BlockPlaceContext context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, selected.copy(), hit);
		placedPos = context.getClickedPos();
		if (stored != null && !(stored.getBlock().asItem() instanceof BlockItem)) {
			return placeWithoutItem(player, context, stored);
		}

		return selected.getItem() instanceof BlockItem blockItem ? placeWithItem(context, blockItem) : null;
	}

	/**
	 * Places the entry with its item, like using it would. The remembered state goes in through BlockItemMixin, so
	 * BlockItem#place sets the final state once and everything after it (block entity data, setPlacedBy, the sound)
	 * sees that state.
	 */
	private static @Nullable BlockState placeWithItem(final BlockPlaceContext context, final BlockItem blockItem) {
		if (!blockItem.place(context).consumesAction()) {
			return null;
		}

		placedPos = context.getClickedPos();
		return context.getLevel().getBlockState(placedPos);
	}

	/**
	 * Places a block that has no item of its own (a potted plant), following what BlockItem does.
	 */
	private static @Nullable BlockState placeWithoutItem(final ServerPlayer player, final BlockPlaceContext context, final BlockState stored) {
		if (!context.canPlace()) {
			return null;
		}

		BlockState state = stored.getBlock().getStateForPlacement(context);
		return state == null ? null : placeState(player, context, copyKept(stored, state));
	}

	/**
	 * Places {@code state} the way BlockItem#place does once it knows the state: checks that it can stay there and
	 * fits, sets it, applies the item's block entity data and runs the block's placement callback.
	 */
	private static @Nullable BlockState placeState(final ServerPlayer player, final BlockPlaceContext context, final BlockState placementState) {
		ServerLevel level = player.level();
		BlockPos pos = context.getClickedPos();
		BlockState state = Block.updateFromNeighbourShapes(placementState, level, pos);
		if (!state.canSurvive(level, pos) || !level.isUnobstructed(state, pos, CollisionContext.placementContext(player))) {
			return null;
		}

		if (!level.setBlock(pos, state, Block.UPDATE_ALL_IMMEDIATE)) {
			return null;
		}

		BlockItem.updateCustomBlockEntityTag(level, player, pos, context.getItemInHand());
		state.getBlock().setPlacedBy(level, pos, state, player, context.getItemInHand());
		level.gameEvent(GameEvent.BLOCK_PLACE, pos, GameEvent.Context.of(player, state));
		return state;
	}

	/**
	 * Whether {@code state} would stay at {@code pos} once placed, for the second placement attempt, where this
	 * stands in for the checks that decide whether a block may be placed (canSurvive, and a wall hanging sign's
	 * canPlace). Some blocks are placed only where they could hang or stand, but never check that again: a candle
	 * stays when the block below it goes, and a wall hanging sign can hang between two others or from nothing at all.
	 * <p>
	 * A block checks whether it stays when a neighbour changes, in updateShape, which turns it into air (or schedules
	 * a tick that breaks it), or in neighborChanged. So the state stays if updateShape against each of the current
	 * neighbours leaves it as it is and schedules no block tick. Blocks with a neighborChanged of their own (rails,
	 * repeaters) cannot be tried without changing the world, so they are never placed this way.
	 */
	public static boolean survivesWithoutSupport(final BlockState state, final LevelReader level, final BlockPos pos) {
		if (checking || !pos.equals(relaxedPos) || CHECKS_NEIGHBOURS.get(state.getBlock().getClass())) {
			return false;
		}

		// updateShape asks canSurvive itself, which must answer as usual then
		checking = true;
		try {
			TickRecorder ticks = new TickRecorder();
			for (Direction direction : Direction.values()) {
				BlockPos neighbourPos = pos.relative(direction);
				if (state.updateShape(level, ticks, pos, direction, neighbourPos, level.getBlockState(neighbourPos), RANDOM) != state) {
					return false;
				}
			}

			return !ticks.blockTickScheduled;
		} finally {
			checking = false;
		}
	}

	/**
	 * Takes the ticks updateShape schedules instead of scheduling them, noting whether any is a block tick.
	 */
	private static final class TickRecorder implements ScheduledTickAccess {
		private boolean blockTickScheduled;

		@Override
		public <T> ScheduledTick<T> createTick(final BlockPos pos, final T type, final int tickDelay, final TickPriority priority) {
			return new ScheduledTick<>(type, pos, tickDelay, priority, 0L);
		}

		@Override
		public <T> ScheduledTick<T> createTick(final BlockPos pos, final T type, final int tickDelay) {
			return this.createTick(pos, type, tickDelay, TickPriority.NORMAL);
		}

		@Override
		public LevelTickAccess<Block> getBlockTicks() {
			return new Ticks<>(() -> this.blockTickScheduled = true);
		}

		@Override
		public LevelTickAccess<Fluid> getFluidTicks() {
			return new Ticks<>(() -> {
			});
		}

		private record Ticks<T>(Runnable onSchedule) implements LevelTickAccess<T> {
			@Override
			public void schedule(final ScheduledTick<T> tick) {
				this.onSchedule.run();
			}

			@Override
			public boolean hasScheduledTick(final BlockPos pos, final T type) {
				return false;
			}

			@Override
			public boolean willTickThisTick(final BlockPos pos, final T type) {
				return false;
			}

			@Override
			public int count() {
				return 0;
			}
		}
	}

	/**
	 * BlockItem plays the place sound for everyone but the placing player, whose client normally plays it itself
	 * but knows nothing about this placement.
	 */
	private static void playPlaceSound(final ServerPlayer player, final BlockPos pos, final BlockState state, final boolean forOthers) {
		SoundType soundType = state.getSoundType();
		float volume = (soundType.getVolume() + 1.0F) / 2.0F;
		float pitch = soundType.getPitch() * 0.8F;
		if (forOthers) {
			player.level().playSound(player, pos, soundType.getPlaceSound(), SoundSource.BLOCKS, volume, pitch);
		}

		player.connection.send(new ClientboundSoundPacket(
			BuiltInRegistries.SOUND_EVENT.wrapAsHolder(soundType.getPlaceSound()), SoundSource.BLOCKS,
			pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, volume, pitch, player.getRandom().nextLong()
		));
	}

	/**
	 * Resets the properties that placing decides, so the same block picked in any orientation gives the same entry.
	 */
	private static BlockState normalize(final BlockState state) {
		BlockState defaults = state.getBlock().defaultBlockState();
		BlockState normalized = state;
		for (Property<?> property : state.getProperties()) {
			if (isPlacementProperty(state, property)) {
				normalized = copyValue(defaults, property, normalized);
			}
		}

		return normalized;
	}

	/**
	 * Copies the remembered properties of {@code stored} onto {@code placed} by name, which also carries them over
	 * between related blocks such as a wall torch and a torch.
	 */
	private static BlockState copyKept(final BlockState stored, final BlockState placed) {
		BlockState result = placed;
		for (Property<?> property : stored.getProperties()) {
			if (!isPlacementProperty(stored, property)) {
				Property<?> target = placed.getBlock().getStateDefinition().getProperty(property.getName());
				if (target != null) {
					result = withValue(result, target, valueName(stored, property));
				}
			}
		}

		return result;
	}

	private static boolean isPlacementProperty(final BlockState state, final Property<?> property) {
		if (property == BlockStateProperties.SLAB_TYPE) {
			// Top or bottom depends on where it is placed, but a double slab is a block of its own
			return state.getValue(BlockStateProperties.SLAB_TYPE) != SlabType.DOUBLE;
		}

		return PLACEMENT_VALUE_TYPES.contains(property.getValueClass()) || PLACEMENT_PROPERTY_NAMES.contains(property.getName());
	}

	private static <T extends Comparable<T>> BlockState copyValue(final BlockState from, final Property<T> property, final BlockState to) {
		return to.setValue(property, from.getValue(property));
	}

	private static <T extends Comparable<T>> String valueName(final BlockState state, final Property<T> property) {
		return property.getName(state.getValue(property));
	}

	private static <T extends Comparable<T>> BlockState withValue(final BlockState state, final Property<T> property, final String valueName) {
		return property.getValue(valueName).map(value -> state.setValue(property, value)).orElse(state);
	}
}
