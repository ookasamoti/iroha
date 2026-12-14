package com.ookasamoti.iroha.blockbrush.client.model;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.ookasamoti.iroha.blockbrush.item.BrushPalette;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

/**
 * Item model type {@code iroha:selected_entry}: draws the palette entry selected in a Block Box (or Block Brush)
 * instead of the tool itself, the way vanilla's bundle/selected_item draws a bundle's selected item. The Block Box
 * uses it while held, so the hand shows the block that will be placed: an unlit campfire looks unlit, since an entry
 * with a remembered state is drawn by {@link BlockStateItemModel}. With nothing selected it draws {@code fallback}.
 */
public class SelectedEntryItemModel implements ItemModel {
	private final ItemModel fallback;

	private SelectedEntryItemModel(final ItemModel fallback) {
		this.fallback = fallback;
	}

	@Override
	public void update(
		final ItemStackRenderState output,
		final ItemStack item,
		final ItemModelResolver resolver,
		final ItemDisplayContext displayContext,
		final @Nullable ClientLevel level,
		final @Nullable ItemOwner owner,
		final int seed
	) {
		output.appendModelIdentityElement(this);
		ItemStack selected = BrushPalette.of(item).selectedItem();
		if (selected.isEmpty()) {
			this.fallback.update(output, item, resolver, displayContext, level, owner, seed);
		} else {
			resolver.appendItemLayers(output, selected, displayContext, level, owner, seed);
		}
	}

	public record Unbaked(ItemModel.Unbaked fallback) implements ItemModel.Unbaked {
		public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			ItemModels.CODEC.fieldOf("fallback").forGetter(Unbaked::fallback)
		).apply(instance, Unbaked::new));

		@Override
		public MapCodec<Unbaked> type() {
			return MAP_CODEC;
		}

		@Override
		public void resolveDependencies(final ResolvableModel.Resolver resolver) {
			this.fallback.resolveDependencies(resolver);
		}

		@Override
		public ItemModel bake(final ItemModel.BakingContext context, final Matrix4fc transformation) {
			return new SelectedEntryItemModel(this.fallback.bake(context, transformation));
		}
	}
}
