package com.ookasamoti.iroha.blockbrush.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.blockbrush.item.BrushPalette;
import com.ookasamoti.iroha.registry.IrohaDataComponents;
import com.ookasamoti.iroha.registry.IrohaItems;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * How Iroha's items are drawn before Minecraft 1.21.4, which has no item model types of its own to do it with (see
 * ItemRendererMixin, ItemColorsMixin and BlockEntityWithoutLevelRendererMixin):
 * <ul>
 *   <li>a palette entry remembering a block state is drawn with that state's block model, raised in the hand so low
 *   blocks such as candles do not sit at the bottom of the held cube</li>
 *   <li>the Block Box is a chest of its own texture, and in the hand shows its selected entry</li>
 * </ul>
 */
public final class LegacyItemModels {
	private static final Direction[] QUAD_DIRECTIONS = {null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
	/**
	 * The ints per vertex in a baked quad: position (3), color, uv (2), light and normal.
	 */
	private static final int VERTEX_STRIDE = 8;
	private static final Material BLOCK_BOX_TEXTURE = new Material(Sheets.CHEST_SHEET, Iroha.id("entity/chest/block_box"));

	/**
	 * The model of each state drawn so far, null for states without quads (drawn by a block entity renderer). Dropped
	 * when the models are reloaded, which {@link #transformsSource} notices.
	 */
	private static final Map<BlockState, @Nullable BakedModel> BY_STATE = new HashMap<>();
	private static @Nullable BakedModel transformsSource;
	private static @Nullable ModelPart chestModel;

	private LegacyItemModels() {
	}

	/**
	 * The model to draw {@code stack} with instead of its own, or null to keep its own.
	 */
	public static @Nullable BakedModel replace(final ItemStack stack) {
		BlockState state = IrohaDataComponents.PALETTE_STATE.get(stack);
		if (state == null) {
			return null;
		}

		// Block items take their display transforms (the tilted view in the GUI and so on) from block/block, as stone does
		BakedModel blockItem = itemModel(Items.STONE);
		if (blockItem != transformsSource) {
			transformsSource = blockItem;
			BY_STATE.clear();
		}

		BakedModel model = BY_STATE.computeIfAbsent(state, key -> bake(key, blockItem));
		if (model != null) {
			return model;
		}

		// A block drawn by its block entity renderer: show the entry's item as usual instead
		return null;
	}

	private static BakedModel itemModel(final Item item) {
		return Minecraft.getInstance().getItemRenderer().getItemModelShaper().getItemModel(item);
	}

	/**
	 * What to draw instead of {@code stack} in {@code displayContext}: the Block Box shows its selected entry in the
	 * hand. Returns {@code stack} itself otherwise.
	 */
	public static ItemStack shown(final ItemStack stack, final ItemDisplayContext displayContext) {
		if (!stack.is(IrohaItems.BLOCK_BOX) || displayContext == ItemDisplayContext.GUI
			|| displayContext == ItemDisplayContext.GROUND || displayContext == ItemDisplayContext.FIXED) {
			return stack;
		}

		ItemStack selected = BrushPalette.of(stack).selectedItem();
		return selected.isEmpty() ? stack : selected;
	}

	/**
	 * Draws the Block Box as a chest of its own texture. Returns whether {@code stack} was the Block Box.
	 */
	public static boolean renderBlockBox(final ItemStack stack, final PoseStack poseStack, final MultiBufferSource buffers, final int light, final int overlay) {
		if (!stack.is(IrohaItems.BLOCK_BOX)) {
			return false;
		}

		if (chestModel == null) {
			chestModel = Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.CHEST);
		}

		poseStack.pushPose();
		// As a chest item: a chest block facing north
		poseStack.translate(0.5F, 0.5F, 0.5F);
		poseStack.mulPose(Axis.YP.rotationDegrees(-180.0F));
		poseStack.translate(-0.5F, -0.5F, -0.5F);
		VertexConsumer buffer = BLOCK_BOX_TEXTURE.buffer(buffers, RenderType::entityCutout);
		// Closed: the lid and lock lie as baked
		chestModel.getChild("bottom").render(poseStack, buffer, light, overlay);
		chestModel.getChild("lid").render(poseStack, buffer, light, overlay);
		chestModel.getChild("lock").render(poseStack, buffer, light, overlay);
		poseStack.popPose();
		return true;
	}

	/**
	 * Forgets the chest model, baked again from the reloaded entity models.
	 */
	public static void reload() {
		chestModel = null;
	}

	private static @Nullable BakedModel bake(final BlockState state, final BakedModel blockItem) {
		BakedModel model = Minecraft.getInstance().getModelManager().getBlockModelShaper().getBlockModel(state);
		List<BakedQuad> quads = new ArrayList<>();
		for (Direction direction : QUAD_DIRECTIONS) {
			quads.addAll(model.getQuads(state, direction, RandomSource.create(42L)));
		}

		if (quads.isEmpty()) {
			return null;
		}

		return new QuadModel(List.copyOf(quads), model.getParticleIcon(), blockItem.usesBlockLight(), raised(blockItem.getTransforms(), handOffset(quads)));
	}

	/**
	 * How far to raise the model in the hand so the middle of its height lands on the block's middle (y = 0.5 in
	 * model space, where a full block spans 0 to 1). A full block, or anything already centered, gets 0.
	 */
	private static float handOffset(final List<BakedQuad> quads) {
		float minY = Float.POSITIVE_INFINITY;
		float maxY = Float.NEGATIVE_INFINITY;
		for (BakedQuad quad : quads) {
			int[] vertices = quad.getVertices();
			for (int vertex = 0; vertex < 4; vertex++) {
				float y = Float.intBitsToFloat(vertices[vertex * VERTEX_STRIDE + 1]);
				minY = Math.min(minY, y);
				maxY = Math.max(maxY, y);
			}
		}

		return minY > maxY ? 0.0F : 0.5F - (minY + maxY) / 2.0F;
	}

	/**
	 * The display transform with the model raised by offset in model space. The transform scales and rotates the model
	 * after its translation, so the raise is turned and scaled the same way and added to the translation.
	 */
	private static ItemTransform raised(final ItemTransform transform, final float offset) {
		Vector3f raise = new Vector3f(0.0F, offset, 0.0F).mul(transform.scale);
		new Quaternionf().rotationXYZ(
			(float) Math.toRadians(transform.rotation.x()), (float) Math.toRadians(transform.rotation.y()), (float) Math.toRadians(transform.rotation.z())
		).transform(raise);
		return new ItemTransform(new Vector3f(transform.rotation), raise.add(transform.translation), new Vector3f(transform.scale));
	}

	/**
	 * The transforms with the hand ones raised by offset (see {@link #raised}).
	 */
	private static ItemTransforms raised(final ItemTransforms transforms, final float offset) {
		return offset == 0.0F ? transforms : new ItemTransforms(
			raised(transforms.thirdPersonLeftHand, offset), raised(transforms.thirdPersonRightHand, offset),
			raised(transforms.firstPersonLeftHand, offset), raised(transforms.firstPersonRightHand, offset),
			transforms.head, transforms.gui, transforms.ground, transforms.fixed
		);
	}

	/**
	 * The quads of one block state, all drawn whatever side they face, with the display transforms of a block item.
	 */
	private record QuadModel(List<BakedQuad> quads, TextureAtlasSprite particle, boolean blockLight, ItemTransforms transforms) implements BakedModel {
		@Override
		public List<BakedQuad> getQuads(final @Nullable BlockState state, final @Nullable Direction direction, final RandomSource random) {
			return direction == null ? this.quads : List.of();
		}

		@Override
		public boolean useAmbientOcclusion() {
			return true;
		}

		@Override
		public boolean isGui3d() {
			return true;
		}

		@Override
		public boolean usesBlockLight() {
			return this.blockLight;
		}

		@Override
		public boolean isCustomRenderer() {
			return false;
		}

		@Override
		public TextureAtlasSprite getParticleIcon() {
			return this.particle;
		}

		@Override
		public ItemTransforms getTransforms() {
			return this.transforms;
		}

		@Override
		public ItemOverrides getOverrides() {
			return ItemOverrides.EMPTY;
		}
	}
}
