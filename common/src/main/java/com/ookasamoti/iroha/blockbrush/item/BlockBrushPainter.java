package com.ookasamoti.iroha.blockbrush.item;

import com.ookasamoti.iroha.registry.IrohaDataComponents;
import com.google.common.base.Suppliers;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import com.ookasamoti.iroha.blockbrush.menu.BrushPaletteMenu;
import com.ookasamoti.iroha.mixin.BlockDisplayAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.BlockFamilies;
import net.minecraft.data.BlockFamily;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.MossyCarpetBlock;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.WaterloggedTransparentBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * Server side logic of the Block Brush, which swaps a block for another one while keeping its shape and state, and
 * of the Block Box, which places blocks. Both share the palette handling.
 */
public final class BlockBrushPainter {
	/**
	 * A block shape that may only be swapped for a block of the same shape (stairs for stairs, slab for slab, ...),
	 * with the id suffixes blocks of that shape usually have.
	 */
	private record Shape(List<Class<? extends Block>> types, List<String> suffixes) {
		Shape(final Class<? extends Block> type, final String... suffixes) {
			this(List.of(type), List.of(suffixes));
		}

		boolean matches(final Block block) {
			return this.types.stream().anyMatch(type -> type.isInstance(block));
		}
	}

	/**
	 * The shapes, a subclass before its superclass (a wall torch is also a TorchBlock), since a block takes the first
	 * shape it is an instance of.
	 */
	private static final List<Shape> SHAPES = List.of(
		new Shape(StairBlock.class, "stairs"),
		new Shape(SlabBlock.class, "slab"),
		new Shape(WallBlock.class, "wall"),
		new Shape(FenceBlock.class, "fence"),
		new Shape(FenceGateBlock.class, "fence_gate"),
		new Shape(TrapDoorBlock.class, "trapdoor"),
		new Shape(BasePressurePlateBlock.class, "pressure_plate"),
		new Shape(ButtonBlock.class, "button"),
		// Glass panes and metal bars (iron_bars, copper_bars) share a class
		new Shape(IronBarsBlock.class, "pane", "bars"),
		// The pale moss carpet is a carpet of a class of its own, of the same height when it has no sides
		new Shape(List.of(CarpetBlock.class, MossyCarpetBlock.class), List.of("carpet")),
		// Shelves are not in vanilla's block families, so they are found by name only (oak_planks -> oak_shelf)
		new Shape(ShelfBlock.class, "shelf"),
		new Shape(StandingSignBlock.class, "sign"),
		new Shape(WallSignBlock.class, "wall_sign"),
		new Shape(CeilingHangingSignBlock.class, "hanging_sign"),
		new Shape(WallHangingSignBlock.class, "wall_hanging_sign"),
		new Shape(WallTorchBlock.class, "wall_torch"),
		new Shape(TorchBlock.class, "torch"),
		new Shape(LanternBlock.class, "lantern"),
		new Shape(ChainBlock.class, "chain"),
		new Shape(CopperBulbBlock.class, "bulb"),
		new Shape(WaterloggedTransparentBlock.class, "grate"),
		new Shape(LightningRodBlock.class, "lightning_rod")
	);

	/**
	 * A full block one pixel lower, like a dirt path or farmland.
	 */
	private static final VoxelShape ONE_PIXEL_LOWER = Block.box(0.0, 0.0, 0.0, 16.0, 15.0, 16.0);

	/**
	 * Id suffixes of base blocks that their variants drop (oak_planks -> oak_stairs, white_wool -> white_carpet).
	 */
	private static final List<String> BASE_SUFFIXES = List.of("_planks", "_wool", "_block");

	/**
	 * Vanilla variants whose base cannot be told from their ids, mapped to it: every copper variant goes with the
	 * copper block of the same weathering and waxing (lightning_rod has no "copper" in its id at all), and a few
	 * iron and gold blocks have names of their own.
	 */
	private static final Supplier<Map<Block, Block>> EXTRA_BASES = Suppliers.memoize(() -> {
		Map<Block, Block> bases = new HashMap<>();
		List<Block> copperBlocks = copper("copper_block", "copper");
		for (String id : List.of("copper_bars", "copper_chain", "copper_lantern", "copper_bulb", "copper_grate", "lightning_rod")) {
			List<Block> variants = copper(id, id);
			if (!variants.isEmpty()) {
				for (int i = 0; i < variants.size(); i++) {
					bases.put(variants.get(i), copperBlocks.get(i));
				}
			}
		}

		bases.put(Blocks.LANTERN, Blocks.IRON_BLOCK);
		bases.put(Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE, Blocks.IRON_BLOCK);
		bases.put(Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE, Blocks.GOLD_BLOCK);
		return bases;
	});

	/**
	 * Full blocks that count as one material: a variant found for one of them serves them all. Copper comes as a
	 * block, cut and chiseled, whose variants are split between them (lanterns and bars go with the block, stairs
	 * and slabs with cut copper), so each of the three, of the same weathering and waxing, paints them all.
	 */
	private static final Supplier<Map<Block, List<Block>>> MATERIAL_GROUPS = Suppliers.memoize(() -> {
		Map<Block, List<Block>> groups = new HashMap<>();
		List<Block> blocks = copper("copper_block", "copper");
		List<Block> cut = copper("cut_copper", "cut_copper");
		List<Block> chiseled = copper("chiseled_copper", "chiseled_copper");
		for (int i = 0; i < blocks.size(); i++) {
			List<Block> group = chiseled.isEmpty() ? List.of(blocks.get(i), cut.get(i)) : List.of(blocks.get(i), cut.get(i), chiseled.get(i));
			group.forEach(member -> groups.put(member, group));
		}
		return groups;
	});

	/**
	 * A copper block's eight weathering and waxing variants, always in the same order, or none if this version has no
	 * such block. Looked up by id, as the way vanilla groups them differs from version to version.
	 *
	 * @param unaffected the id of the plain variant
	 * @param stem the id the weathered variants put their prefix to (copper_block weathers into exposed_copper)
	 */
	private static List<Block> copper(final String unaffected, final String stem) {
		List<String> ids = List.of(
			unaffected, "exposed_" + stem, "weathered_" + stem, "oxidized_" + stem,
			"waxed_" + unaffected, "waxed_exposed_" + stem, "waxed_weathered_" + stem, "waxed_oxidized_" + stem
		);
		List<Block> blocks = new ArrayList<>();
		for (String id : ids) {
			Block block = BuiltInRegistries.BLOCK.getValue(ResourceLocation.withDefaultNamespace(id));
			if (block == Blocks.AIR) {
				return List.of();
			}
			blocks.add(block);
		}
		return blocks;
	}

	/**
	 * Vanilla's block families by their base block.
	 */
	private static final Supplier<Map<Block, BlockFamily>> FAMILIES = Suppliers.memoize(() -> {
		Map<Block, BlockFamily> families = new HashMap<>();
		BlockFamilies.getAllFamilies().forEach(family -> families.putIfAbsent(family.getBaseBlock(), family));
		return families;
	});

	/**
	 * {@link #EXTRA_BASES} the other way around: each base with its variants.
	 */
	private static final Supplier<Map<Block, List<Block>>> EXTRA_VARIANTS = Suppliers.memoize(() -> {
		Map<Block, List<Block>> variants = new HashMap<>();
		EXTRA_BASES.get().forEach((variant, base) -> variants.computeIfAbsent(base, key -> new ArrayList<>()).add(variant));
		return variants;
	});

	/**
	 * The shape of each block asked about so far (empty for blocks of no shape), as painting asks again and again.
	 */
	private static final Map<Block, Optional<Shape>> SHAPE_OF = new ConcurrentHashMap<>();
	/**
	 * {@link #findBase} and {@link #findVariant} answers. Both depend only on the block registry, which is frozen
	 * by the time anything paints, and they are asked for every block a Block Painter paints.
	 */
	private static final Map<Block, Block> BASE_OF = new ConcurrentHashMap<>();
	private static final Map<Shape, Map<Block, Optional<Block>>> VARIANT_OF = new ConcurrentHashMap<>();

	/**
	 * Shaped variants of vanilla block families and {@link #EXTRA_BASES} mapped to their base block
	 * (oak_stairs -> oak_planks).
	 */
	private static final Supplier<Map<Block, Block>> VARIANT_BASES = Suppliers.memoize(() -> {
		Map<Block, Block> bases = new HashMap<>(EXTRA_BASES.get());
		BlockFamilies.getAllFamilies().forEach(family -> family.getVariants().values().forEach(variant -> {
			if (variantShape(variant) != null) {
				bases.putIfAbsent(variant, family.getBaseBlock());
			}
		}));
		return bases;
	});

	/**
	 * The block replaced by each player's most recent palette paint, used by left click.
	 */
	private static final Map<UUID, Block> LAST_REPLACED = new ConcurrentHashMap<>();

	private BlockBrushPainter() {
	}

	public static void paint(final ServerPlayer player, final BlockPos pos, final boolean restore) {
		ItemStack brush = heldBrush(player);
		if (brush == null || !canReach(player, pos)) {
			return;
		}

		ServerLevel level = player.level();
		Block source = restore ? LAST_REPLACED.get(player.getUUID()) : BrushPalette.of(brush).selectedBlock();
		if (source == null) {
			return;
		}

		BlockState target = level.getBlockState(pos);
		BlockState replacement = createReplacement(target, source, restore);
		if (replacement == null) {
			return;
		}

		replacement = Block.updateFromNeighbourShapes(replacement, level, pos);
		if (!replaceKeepingContents(level, pos, replacement)) {
			return;
		}

		if (!restore) {
			// Remember the material rather than the shape, so left click restores cherry stairs onto any shape as cherry
			LAST_REPLACED.put(player.getUUID(), findBase(target.getBlock()));
		}

		SoundType soundType = replacement.getSoundType();
		level.playSound(null, pos, soundType.getPlaceSound(), SoundSource.BLOCKS, (soundType.getVolume() + 1.0F) / 2.0F, soundType.getPitch() * 0.8F);
	}

	/**
	 * Sets {@code replacement} at {@code pos}. When the old and the new block keep the same kind of block entity
	 * (one shelf painted into another), its contents move over: the books on a shelf stay on it instead of being
	 * dropped, which is what removing a container block entity normally does.
	 */
	public static boolean replaceKeepingContents(final ServerLevel level, final BlockPos pos, final BlockState replacement) {
		BlockEntity old = level.getBlockEntity(pos);
		BlockEntityType<?> type = old == null ? null : old.getType();
		if (type == null || !type.isValid(replacement)) {
			return level.setBlock(pos, replacement, Block.UPDATE_ALL);
		}

		CompoundTag contents = old.saveCustomOnly(level.registryAccess());
		// Skips the old block entity's removal side effects, that is dropping its contents
		if (!level.setBlock(pos, replacement, Block.UPDATE_ALL | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS)) {
			return false;
		}

		BlockEntity replaced = level.getBlockEntity(pos);
		if (replaced != null && replaced.getType() == type) {
			replaced.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), contents));
			replaced.setChanged();
			level.sendBlockUpdated(pos, replacement, replacement, Block.UPDATE_ALL);
		}

		return true;
	}

	public static void forget(final ServerPlayer player) {
		LAST_REPLACED.remove(player.getUUID());
	}

	public static void openPalette(final ServerPlayer player) {
		ItemStack brush = heldTool(player);
		if (brush != null) {
			player.openMenu(new SimpleMenuProvider((containerId, inventory, p) -> new BrushPaletteMenu(containerId, inventory, brush), brush.getHoverName()));
		}
	}

	public static void cyclePalette(final ServerPlayer player, final int direction) {
		ItemStack brush = heldTool(player);
		if (brush == null) {
			return;
		}

		BrushPalette palette = BrushPalette.of(brush).cycle(Integer.signum(direction));
		brush.set(IrohaDataComponents.BRUSH_PALETTE, palette);
		showSelected(player, palette);
	}

	/**
	 * Selects the block at {@code pos} in the palette, appending it when it is not there yet. For the Block Brush it
	 * goes by material like left click, so picking cherry stairs selects cherry planks; the Block Box takes the block
	 * as it is, along with its state apart from orientation.
	 */
	public static void pick(final ServerPlayer player, final BlockPos pos) {
		ItemStack brush = heldTool(player);
		if (brush == null || !canReach(player, pos)) {
			return;
		}

		select(player, brush, pos, player.level().getBlockState(pos), true);
	}

	/**
	 * Pick block on a block display, such as a color palette's: selects the block it shows the same way
	 * {@link #pick} does for a placed block.
	 */
	public static void pickDisplay(final ServerPlayer player, final int entityId) {
		ItemStack brush = heldTool(player);
		if (brush == null
			|| !(player.level().getEntity(entityId) instanceof Display.BlockDisplay display)
			|| !player.canInteractWithEntity(display, 1.0)) {
			return;
		}

		select(player, brush, display.blockPosition(), ((BlockDisplayAccessor) display).iroha$getBlockState(), false);
	}

	/**
	 * Selects {@code state} in the palette of {@code brush}, appending it when it is not there yet. {@code inWorld}
	 * tells whether {@code state} is placed at {@code pos} or only shown there by a block display.
	 */
	private static void select(final ServerPlayer player, final ItemStack brush, final BlockPos pos, final BlockState state, final boolean inWorld) {
		ItemStack entry = brush.getItem() instanceof BlockBoxItem
			? BlockBoxPlacer.entry(player.level(), pos, state, inWorld)
			: BrushPalette.entry(findBase(state.getBlock()).asItem());
		if (!BrushPalette.accepts(entry)) {
			return;
		}

		BrushPalette palette = BrushPalette.of(brush);
		int slot = palette.indexOf(entry);
		if (slot < 0) {
			slot = palette.appendSlot();
			if (slot < 0) {
				player.displayClientMessage(Component.translatable("item.iroha.block_brush.palette_full"), true);
				return;
			}

			NonNullList<ItemStack> items = palette.items();
			items.set(slot, entry);
			palette = palette.withItems(items);
		}

		palette = palette.withSelected(slot);
		brush.set(IrohaDataComponents.BRUSH_PALETTE, palette);
		showSelected(player, palette);
	}

	private static void showSelected(final ServerPlayer player, final BrushPalette palette) {
		ItemStack selected = palette.selectedItem();
		if (!selected.isEmpty()) {
			player.displayClientMessage(selected.getHoverName(), true);
		}
	}

	/**
	 * Places the Block Box's selected block against the clicked face, the same way using the block item would.
	 */
	public static void place(final ServerPlayer player, final BlockHitResult hit) {
		ItemStack box = heldTool(player);
		if (box != null && box.getItem() instanceof BlockBoxItem && canReach(player, hit.getBlockPos())) {
			BlockBoxPlacer.place(player, hit, BrushPalette.of(box).selectedItem());
		}
	}

	/**
	 * Returns the Block Brush in the player's main hand, or null when there is none or the player may not use it.
	 */
	private static @Nullable ItemStack heldBrush(final ServerPlayer player) {
		ItemStack stack = heldTool(player);
		return stack != null && stack.getItem() instanceof BlockBrushItem ? stack : null;
	}

	/**
	 * Returns the palette tool (Block Brush or Block Box) in the player's main hand, or null when there is none or
	 * the player may not use it.
	 */
	private static @Nullable ItemStack heldTool(final ServerPlayer player) {
		ItemStack stack = player.getMainHandItem();
		return stack.getItem() instanceof PaletteToolItem && player.canUseGameMasterBlocks() ? stack : null;
	}

	public static boolean canReach(final ServerPlayer player, final BlockPos pos) {
		ServerLevel level = player.level();
		return level.isLoaded(pos) && player.canInteractWithBlock(pos, 1.0) && level.mayInteract(player, pos);
	}

	/**
	 * Returns the state {@code source} should take when it replaces {@code target}, or null if it may not replace it.
	 *
	 * @param keepShape whether a variant source may only replace the same variant, even on a full block target
	 */
	public static @Nullable BlockState createReplacement(final BlockState target, final Block source, final boolean keepShape) {
		if (target.isAir() || isMultiBlock(target)) {
			return null;
		}

		// A full block paints a variant target with its own variant of that shape (oak planks on stairs -> oak stairs)
		Shape targetShape = variantShape(target.getBlock());
		Shape sourceShape = variantShape(source);
		if (keepShape && targetShape == null && sourceShape != null) {
			return null;
		}

		Block block = targetShape == null || targetShape == sourceShape ? source : findVariant(source, targetShape);
		if (block == null || block == target.getBlock() || isMultiBlock(block.defaultBlockState())) {
			return null;
		}

		BlockState replacement = block.defaultBlockState();
		for (Property<?> property : target.getProperties()) {
			replacement = copyProperty(target, property, replacement);
		}

		// Only ever swap a block for one of the same shape: a flower pot never paints over a full block, nor the
		// other way around, when no variant of that shape was found
		return hasSameShape(target, replacement) ? replacement : null;
	}

	/**
	 * Whether the two states have the same outline, the shape the crosshair outlines, apart from what their
	 * neighbours add (the outline is taken without a world around). Full blocks and blocks one pixel lower (a dirt
	 * path, farmland) count as the same shape.
	 */
	private static boolean hasSameShape(final BlockState a, final BlockState b) {
		VoxelShape shapeA = a.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		VoxelShape shapeB = b.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		return isSame(shapeA, shapeB) || isNearlyFull(shapeA) && isNearlyFull(shapeB);
	}

	private static boolean isNearlyFull(final VoxelShape shape) {
		return isSame(shape, Shapes.block()) || isSame(shape, ONE_PIXEL_LOWER);
	}

	private static boolean isSame(final VoxelShape a, final VoxelShape b) {
		return !Shapes.joinIsNotEmpty(a, b, BooleanOp.NOT_SAME);
	}

	private static @Nullable Shape variantShape(final Block block) {
		return SHAPE_OF.computeIfAbsent(block, key -> SHAPES.stream().filter(shape -> shape.matches(key)).findFirst()).orElse(null);
	}

	/**
	 * Finds the block of the given shape made from {@code base}: from {@link #EXTRA_BASES} and vanilla block families
	 * first, falling back to id naming conventions for blocks without a family (mostly modded ones).
	 */
	private static @Nullable Block findVariant(final Block base, final Shape shape) {
		return VARIANT_OF.computeIfAbsent(shape, key -> new ConcurrentHashMap<>())
			.computeIfAbsent(base, key -> Optional.ofNullable(searchVariant(key, shape)))
			.orElse(null);
	}

	private static @Nullable Block searchVariant(final Block base, final Shape shape) {
		Block variant = findOwnVariant(base, shape);
		if (variant != null) {
			return variant;
		}

		// Then those of the same material (cut copper's stairs for a copper block)
		for (Block member : MATERIAL_GROUPS.get().getOrDefault(base, List.of())) {
			if (member != base && (variant = findOwnVariant(member, shape)) != null) {
				return variant;
			}
		}

		return null;
	}

	private static @Nullable Block findOwnVariant(final Block base, final Shape shape) {
		for (Block variant : EXTRA_VARIANTS.get().getOrDefault(base, List.of())) {
			if (variantShape(variant) == shape) {
				return variant;
			}
		}

		BlockFamily family = FAMILIES.get().get(base);
		if (family != null) {
			for (Block variant : family.getVariants().values()) {
				if (variantShape(variant) == shape) {
					return variant;
				}
			}
		}

		ResourceLocation id = BuiltInRegistries.BLOCK.getKey(base);
		for (String name : baseNames(id.getPath())) {
			for (String suffix : shape.suffixes()) {
				Block variant = BuiltInRegistries.BLOCK.getValue(id.withPath(name + "_" + suffix));
				if (variantShape(variant) == shape) {
					return variant;
				}
			}
		}

		return null;
	}

	/**
	 * The reverse of {@link #findVariant}: returns the base block {@code block} is a variant of (cherry stairs ->
	 * cherry planks), or {@code block} itself when it is not a variant or its base cannot be found.
	 */
	public static Block findBase(final Block block) {
		return BASE_OF.computeIfAbsent(block, BlockBrushPainter::searchBase);
	}

	private static Block searchBase(final Block block) {
		Shape shape = variantShape(block);
		if (shape == null) {
			return block;
		}

		Block base = VARIANT_BASES.get().get(block);
		if (base != null) {
			return base;
		}

		String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
		for (String suffix : shape.suffixes()) {
			if (!path.endsWith("_" + suffix)) {
				continue;
			}

			String name = path.substring(0, path.length() - suffix.length() - 1);
			List<String> candidates = new ArrayList<>(List.of(name, name + "s"));
			for (String baseSuffix : BASE_SUFFIXES) {
				candidates.add(name + baseSuffix);
			}

			for (String candidate : candidates) {
				Block candidateBlock = BuiltInRegistries.BLOCK.getValue(BuiltInRegistries.BLOCK.getKey(block).withPath(candidate));
				// Only accept a full block that really leads back here. Full: materials are (planks, wool, bricks),
				// while a same-named plant is not (bamboo for bamboo_shelf, which should be bamboo_planks). Leading
				// back also rules out air, which is what a missing id gives.
				if (variantShape(candidateBlock) == null && isFullBlock(candidateBlock) && findVariant(candidateBlock, shape) == block) {
					return candidateBlock;
				}
			}
		}

		return block;
	}

	private static boolean isFullBlock(final Block block) {
		return Shapes.block().equals(block.defaultBlockState().getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
	}

	private static List<String> baseNames(final String path) {
		List<String> names = new ArrayList<>(List.of(path));
		for (String suffix : BASE_SUFFIXES) {
			if (path.endsWith(suffix)) {
				names.add(path.substring(0, path.length() - suffix.length()));
			}
		}

		// stone_bricks -> stone_brick_stairs
		if (path.endsWith("s")) {
			names.add(path.substring(0, path.length() - 1));
		}

		return names;
	}

	/**
	 * Doors, beds, tall plants and the like span several blocks, and swapping only one part of them would break them.
	 */
	private static boolean isMultiBlock(final BlockState state) {
		return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || state.hasProperty(BlockStateProperties.BED_PART);
	}

	/**
	 * Copies the value of {@code property} (facing, type, waterlogged, ...) to a property of the same name, when the
	 * replacement has one that accepts the value.
	 */
	private static <T extends Comparable<T>> BlockState copyProperty(final BlockState from, final Property<T> property, final BlockState to) {
		Property<?> targetProperty = to.getBlock().getStateDefinition().getProperty(property.getName());
		return targetProperty == null ? to : withValue(to, targetProperty, property.getName(from.getValue(property)));
	}

	private static <T extends Comparable<T>> BlockState withValue(final BlockState state, final Property<T> property, final String valueName) {
		return property.getValue(valueName).map(value -> state.setValue(property, value)).orElse(state);
	}
}
