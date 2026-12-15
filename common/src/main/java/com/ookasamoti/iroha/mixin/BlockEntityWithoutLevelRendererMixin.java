package com.ookasamoti.iroha.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.ookasamoti.iroha.blockbrush.client.model.LegacyItemModels;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the Block Box, whose item model is a built-in entity model like a chest's, as a chest of its own texture
 * (see {@link LegacyItemModels#renderBlockBox}).
 */
@Mixin(BlockEntityWithoutLevelRenderer.class)
public abstract class BlockEntityWithoutLevelRendererMixin {
	@Inject(method = "renderByItem", at = @At("HEAD"), cancellable = true)
	private void iroha$renderBlockBox(
		final ItemStack stack, final ItemDisplayContext displayContext, final PoseStack poseStack, final MultiBufferSource buffers,
		final int light, final int overlay, final CallbackInfo ci
	) {
		if (LegacyItemModels.renderBlockBox(stack, poseStack, buffers, light, overlay)) {
			ci.cancel();
		}
	}

	@Inject(method = "onResourceManagerReload", at = @At("TAIL"))
	private void iroha$reload(final ResourceManager resourceManager, final CallbackInfo ci) {
		LegacyItemModels.reload();
	}
}
