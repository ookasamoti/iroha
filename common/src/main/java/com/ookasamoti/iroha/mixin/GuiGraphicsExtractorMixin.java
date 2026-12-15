package com.ookasamoti.iroha.mixin;

import com.ookasamoti.iroha.blockbrush.item.BrushPalette;
import com.ookasamoti.iroha.blockbrush.item.PaletteToolItem;
import com.ookasamoti.iroha.blockpainter.client.PainterIcon;
import com.ookasamoti.iroha.blockpainter.item.BlockPainterItem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import com.mojang.blaze3d.vertex.PoseStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the selected palette block of the Block Brush or Block Box at half size in the bottom left corner of the brush's slot,
 * and the Block Painter's selected blocks and radius over its icon (see {@link PainterIcon}).
 */
@Mixin(GuiGraphics.class)
public abstract class GuiGraphicsExtractorMixin {
	@Shadow
	public abstract PoseStack pose();

	@Shadow
	public abstract void renderFakeItem(ItemStack itemStack, int x, int y);

	@Inject(method = "renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At("TAIL"))
	private void iroha$drawSelectedBlock(Font font, ItemStack itemStack, int x, int y, @Nullable String countText, CallbackInfo ci) {
		if (itemStack.getItem() instanceof BlockPainterItem) {
			PainterIcon.draw((GuiGraphics) (Object) this, font, itemStack, x, y);
			return;
		}

		if (!(itemStack.getItem() instanceof PaletteToolItem)) {
			return;
		}

		ItemStack selected = BrushPalette.of(itemStack).selectedItem();
		if (selected.isEmpty()) {
			return;
		}

		PoseStack pose = this.pose();
		pose.pushPose();
		// Over the item, like the stack count
		pose.translate(x, y + 8, 200.0F);
		pose.scale(0.5F, 0.5F, 1.0F);
		this.renderFakeItem(selected, 0, 0);
		pose.popPose();
	}
}
