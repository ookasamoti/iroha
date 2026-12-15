package com.ookasamoti.iroha.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.ookasamoti.iroha.blockbrush.client.model.LegacyItemModels;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Draws palette entries with their block state's model and the held Block Box as its selected entry (see
 * {@link LegacyItemModels}).
 */
@Mixin(ItemRenderer.class)
public abstract class ItemRendererMixin {
	@Shadow
	public abstract void renderStatic(
		@Nullable LivingEntity entity, ItemStack stack, ItemDisplayContext displayContext, boolean leftHand, PoseStack poseStack,
		MultiBufferSource buffers, @Nullable Level level, int light, int overlay, int seed
	);

	@Inject(method = "getModel", at = @At("HEAD"), cancellable = true)
	private void iroha$replaceModel(
		final ItemStack stack, final @Nullable Level level, final @Nullable LivingEntity entity, final int seed, final CallbackInfoReturnable<BakedModel> cir
	) {
		BakedModel replacement = LegacyItemModels.replace(stack);
		if (replacement != null) {
			cir.setReturnValue(replacement);
		}
	}

	@Inject(
		method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void iroha$showSelectedEntry(
		final @Nullable LivingEntity entity, final ItemStack stack, final ItemDisplayContext displayContext, final boolean leftHand,
		final PoseStack poseStack, final MultiBufferSource buffers, final @Nullable Level level, final int light, final int overlay, final int seed,
		final CallbackInfo ci
	) {
		ItemStack shown = LegacyItemModels.shown(stack, displayContext);
		if (shown != stack) {
			this.renderStatic(entity, shown, displayContext, leftHand, poseStack, buffers, level, light, overlay, seed);
			ci.cancel();
		}
	}
}
