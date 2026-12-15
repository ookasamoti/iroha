package com.ookasamoti.iroha.blockbrush.client.model;

import com.mojang.serialization.MapCodec;
import com.ookasamoti.iroha.registry.IrohaDataComponents;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.function.Consumer;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.item.BlockModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * Item model type {@code iroha:block_state}: draws the block state remembered by a Block Box palette entry with its
 * block model, held like a block item, so a potted plant or an unlit campfire looks like what will be placed.
 * In the hand the model is raised so its vertical middle sits at the block's middle: low blocks such as candles and
 * campfires would otherwise sit at the bottom of the held cube, mostly below the screen in first person.
 */
public class BlockStateItemModel implements ItemModel {
	/**
	 * Block items take their display transforms (the tilted view in the GUI and so on) from this model.
	 */
	private static final ResourceLocation TRANSFORMS_MODEL = ResourceLocation.withDefaultNamespace("block/block");
	private static final Direction[] QUAD_DIRECTIONS = {null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

	private final ItemTransforms transforms;
	private final boolean usesBlockLight;
	/**
	 * Models are baked again on every resource reload, which also drops this cache.
	 */
	private final Map<BlockState, Baked> byState = new HashMap<>();
	/**
	 * The display transforms raised by each hand offset in use, by display context, so drawing in the hand allocates
	 * nothing per frame.
	 */
	private final Map<Float, Map<ItemDisplayContext, ItemTransform>> heldTransforms = new HashMap<>();

	private BlockStateItemModel(final ItemTransforms transforms, final boolean usesBlockLight) {
		this.transforms = transforms;
		this.usesBlockLight = usesBlockLight;
	}

	@Override
	public void update(
		final ItemStackRenderState output,
		final ItemStack item,
		final ItemModelResolver resolver,
		final ItemDisplayContext displayContext,
		final @Nullable ClientLevel level,
		final @Nullable LivingEntity owner,
		final int seed
	) {
		BlockState state = item.get(IrohaDataComponents.PALETTE_STATE);
		Baked baked = state == null ? null : this.byState.computeIfAbsent(state, BlockStateItemModel::bakeState);
		if (baked == null || baked.isEmpty()) {
			// Blocks drawn by a block entity renderer have no quads, so show the entry's item as usual instead. Item
			// models may still select on the state (the copper golem statue's pose), so hand it over as the
			// block_state component; this copy is only drawn, never placed.
			ItemStack plain = item.copy();
			plain.set(DataComponents.ITEM_MODEL, item.getItem().components().get(DataComponents.ITEM_MODEL));
			if (baked != null) {
				plain.set(DataComponents.BLOCK_STATE, baked.stateProperties());
			}

			resolver.appendItemLayers(output, plain, displayContext, level, owner, seed);
			return;
		}

		output.appendModelIdentityElement(this);
		output.appendModelIdentityElement(state);
		ItemTransform transform = isHeld(displayContext) && baked.handOffset() != 0.0F
			? this.heldTransforms.computeIfAbsent(baked.handOffset(), offset -> new HashMap<>())
				.computeIfAbsent(displayContext, context -> raised(this.transforms.getTransform(context), baked.handOffset()))
			: this.transforms.getTransform(displayContext);
		if (!baked.quads().isEmpty()) {
			ItemStackRenderState.LayerRenderState layer = this.newLayer(output, baked, transform);
			int[] tints = layer.prepareTintLayers(baked.tints().length);
			System.arraycopy(baked.tints(), 0, tints, 0, baked.tints().length);
			layer.setRenderType(baked.renderType());
			layer.prepareQuadList().addAll(baked.quads());
		}

		if (!baked.shaded().quads().isEmpty()) {
			this.newLayer(output, baked, transform).setupSpecialModel(ShadedQuadRenderer.INSTANCE, baked.shaded());
		}

		if (baked.animated()) {
			output.setAnimated();
		}
	}

	private static BlockItemStateProperties stateProperties(final BlockState state) {
		Map<String, String> properties = new HashMap<>();
		for (Property<?> property : state.getProperties()) {
			properties.put(property.getName(), valueName(state, property));
		}

		return new BlockItemStateProperties(properties);
	}

	private static <T extends Comparable<T>> String valueName(final BlockState state, final Property<T> property) {
		return property.getName(state.getValue(property));
	}

	/**
	 * Whether the item is drawn in a hand, in first or third person.
	 */
	private static boolean isHeld(final ItemDisplayContext displayContext) {
		return displayContext.firstPerson()
			|| displayContext == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
			|| displayContext == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
	}

	private ItemStackRenderState.LayerRenderState newLayer(final ItemStackRenderState output, final Baked baked, final ItemTransform transform) {
		ItemStackRenderState.LayerRenderState layer = output.newLayer();
		layer.setExtents(baked.extents());
		layer.setUsesBlockLight(this.usesBlockLight);
		layer.setParticleIcon(baked.model().particleIcon());
		layer.setTransform(transform);
		return layer;
	}

	/**
	 * The display transform with the model raised by offset in model space. The transform scales and rotates the model
	 * after its translation, so the raise is turned and scaled the same way and added to the translation.
	 */
	private static ItemTransform raised(final ItemTransform transform, final float offset) {
		Vector3f raise = new Vector3f(0.0F, offset, 0.0F).mul(transform.scale());
		new Quaternionf().rotationXYZ(
			(float) Math.toRadians(transform.rotation().x()), (float) Math.toRadians(transform.rotation().y()), (float) Math.toRadians(transform.rotation().z())
		).transform(raise);
		return new ItemTransform(transform.rotation(), raise.add(transform.translation()), transform.scale());
	}

	private static Baked bakeState(final BlockState state) {
		Minecraft minecraft = Minecraft.getInstance();
		BlockStateModel model = minecraft.getModelManager().getBlockModelShaper().getBlockModel(state);
		List<BlockModelPart> parts = new ArrayList<>();
		model.collectParts(RandomSource.create(42L), parts);

		List<BakedQuad> all = new ArrayList<>();
		List<BakedQuad> plain = new ArrayList<>();
		List<BakedQuad> shaded = new ArrayList<>();
		int maxTint = -1;
		for (BlockModelPart part : parts) {
			for (Direction direction : QUAD_DIRECTIONS) {
				for (BakedQuad quad : part.getQuads(direction)) {
					all.add(quad);
					(shadeDirection(quad) == null ? plain : shaded).add(quad);
					maxTint = Math.max(maxTint, quad.tintIndex());
				}
			}
		}

		// Item rendering looks tints up by layer, so give it the block's colors without a world position
		BlockColors blockColors = minecraft.getBlockColors();
		int[] tints = new int[maxTint + 1];
		for (int tintIndex = 0; tintIndex <= maxTint; tintIndex++) {
			int color = blockColors.getColor(state, null, null, tintIndex);
			tints[tintIndex] = color == -1 ? -1 : ARGB.opaque(color);
		}

		List<BakedQuad> allQuads = List.copyOf(all);
		RenderType renderType = ItemBlockRenderTypes.getRenderType(state);
		boolean animated = allQuads.stream().anyMatch(quad -> quad.sprite().contents().createTicker() != null);
		return new Baked(
			model, List.copyOf(plain), ShadedQuads.of(shaded, tints, renderType),
			Suppliers.memoize(() -> BlockModelWrapper.computeExtents(allQuads)), tints, handOffset(allQuads), stateProperties(state),
			renderType, animated
		);
	}

	/**
	 * How far to raise the model in the hand so the middle of its height lands on the block's middle (y = 0.5 in
	 * model space, where a full block spans 0 to 1). A full block, or anything already centered, gets 0.
	 */
	private static float handOffset(final List<BakedQuad> quads) {
		float minY = Float.POSITIVE_INFINITY;
		float maxY = Float.NEGATIVE_INFINITY;
		for (BakedQuad quad : quads) {
			for (int vertex = 0; vertex < 4; vertex++) {
				float y = position(quad, vertex).y();
				minY = Math.min(minY, y);
				maxY = Math.max(maxY, y);
			}
		}

		return minY > maxY ? 0.0F : 0.5F - (minY + maxY) / 2.0F;
	}

	/**
	 * Returns the direction a quad should be lit as instead of its own, or null to light it normally. That is its
	 * shade direction override, or up for faces at an angle, like the crossed planes of plants: some models (such
	 * as the flower pots Sodium replaces) still mark those with the old "shade": false, which 26.3 no longer reads.
	 */
	private static @Nullable Direction shadeDirection(final BakedQuad quad) {
		Vector3f origin = position(quad, 0);
		Vector3f normal = position(quad, 1).sub(origin).cross(position(quad, 2).sub(origin));
		if (normal.lengthSquared() < 1.0E-8F) {
			return null;
		}

		normal.normalize();
		float axisAligned = Math.max(Math.abs(normal.x()), Math.max(Math.abs(normal.y()), Math.abs(normal.z())));
		return axisAligned > 0.999F ? null : Direction.UP;
	}

	/**
	 * The ints per vertex in a baked quad: position (3), color, uv (2), light and normal.
	 */
	private static final int VERTEX_STRIDE = 8;

	/**
	 * The position of one of a quad's four vertices, as a new vector.
	 */
	private static Vector3f position(final BakedQuad quad, final int vertex) {
		int[] vertices = quad.vertices();
		int i = vertex * VERTEX_STRIDE;
		return new Vector3f(Float.intBitsToFloat(vertices[i]), Float.intBitsToFloat(vertices[i + 1]), Float.intBitsToFloat(vertices[i + 2]));
	}

	/**
	 * @param handOffset how far the model is raised while held (see {@link #handOffset})
	 * @param stateProperties the state as a block_state component, for entries drawn as their item
	 */
	private record Baked(
		BlockStateModel model, List<BakedQuad> quads, ShadedQuads shaded, Supplier<Vector3f[]> extents, int[] tints, float handOffset,
		BlockItemStateProperties stateProperties, RenderType renderType, boolean animated
	) {
		boolean isEmpty() {
			return this.quads.isEmpty() && this.shaded.quads().isEmpty();
		}
	}

	/**
	 * Faces lit by another direction than their own (see {@link #shadeDirection}), such as the crossed planes of a
	 * potted plant, which the block renderer lights as if they faced up. Grouped by render type, each with the
	 * direction it is lit as and its tint, all worked out once when the state is first drawn.
	 */
	private record ShadedQuads(List<BakedQuad> quads, Map<RenderType, List<ShadedQuad>> byRenderType) {
		static ShadedQuads of(final List<BakedQuad> quads, final int[] tints, final RenderType renderType) {
			Map<RenderType, List<ShadedQuad>> byRenderType = new LinkedHashMap<>();
			for (BakedQuad quad : quads) {
				int color = quad.isTinted() && quad.tintIndex() < tints.length ? tints[quad.tintIndex()] : -1;
				byRenderType.computeIfAbsent(renderType, type -> new ArrayList<>())
					.add(new ShadedQuad(quad, shadeDirection(quad).getUnitVec3f(), color));
			}

			return new ShadedQuads(List.copyOf(quads), byRenderType);
		}
	}

	private record ShadedQuad(BakedQuad quad, Vector3fc normal, int color) {
	}

	/**
	 * Draws {@link ShadedQuads} with their shade direction as the vertex normal. Item rendering otherwise lights a face by
	 * its own direction (or, with Sodium, by its geometry), which leaves the diagonal planes dark.
	 */
	private static final class ShadedQuadRenderer implements SpecialModelRenderer<ShadedQuads> {
		static final ShadedQuadRenderer INSTANCE = new ShadedQuadRenderer();

		@Override
		public void render(
			final @Nullable ShadedQuads argument,
			final ItemDisplayContext displayContext,
			final PoseStack poseStack,
			final MultiBufferSource buffers,
			final int lightCoords,
			final int overlayCoords,
			final boolean hasFoil
		) {
			if (argument == null) {
				return;
			}

			PoseStack.Pose pose = poseStack.last();
			argument.byRenderType().forEach((renderType, quads) -> {
				VertexConsumer buffer = buffers.getBuffer(renderType);
				Vector3f normal = new Vector3f();
				Vector3f position = new Vector3f();
				for (ShadedQuad shaded : quads) {
					BakedQuad quad = shaded.quad();
					pose.transformNormal(shaded.normal(), normal);
					for (int vertex = 0; vertex < 4; vertex++) {
						pose.pose().transformPosition(position(quad, vertex), position);
						int[] vertices = quad.vertices();
						buffer.addVertex(
							position.x(), position.y(), position.z(), shaded.color(), Float.intBitsToFloat(vertices[vertex * VERTEX_STRIDE + 4]), Float.intBitsToFloat(vertices[vertex * VERTEX_STRIDE + 5]),
							overlayCoords, lightCoords, normal.x(), normal.y(), normal.z()
						);
					}
				}
			});
		}

		@Override
		public void getExtents(final java.util.Set<Vector3f> output) {
		}

		@Override
		public @Nullable ShadedQuads extractArgument(final ItemStack stack) {
			return null;
		}
	}

	public record Unbaked() implements ItemModel.Unbaked {
		public static final MapCodec<Unbaked> MAP_CODEC = MapCodec.unit(new Unbaked());

		@Override
		public MapCodec<Unbaked> type() {
			return MAP_CODEC;
		}

		@Override
		public void resolveDependencies(final ResolvableModel.Resolver resolver) {
			resolver.markDependency(TRANSFORMS_MODEL);
		}

		@Override
		public ItemModel bake(final ItemModel.BakingContext context) {
			ResolvedModel model = context.blockModelBaker().getModel(TRANSFORMS_MODEL);
			return new BlockStateItemModel(model.getTopTransforms(), model.getTopGuiLight().lightLikeBlock());
		}
	}
}
