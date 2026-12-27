package com.ookasamoti.iroha.mixin;

import com.ookasamoti.iroha.blockbrush.client.BlockBrushClient;
import com.ookasamoti.iroha.blockpainter.client.BlockPainterClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Replaces vanilla use/pick handling while the Block Brush or Block Box is in the main hand, so that right click goes
 * to the tool instead of placing blocks or opening containers and pick block edits the palette. Attack is only taken
 * over for the Block Brush, whose left click restores instead of breaking; the Block Box breaks blocks as usual.
 * The Block Painter takes over use, attack and pick block alike (see BlockPainterClient), on the same sides as the
 * Block Brush: right click paints, left click undoes. With anything else in hand, pick block switches to a Block Box
 * in the inventory holding the block, when there is one (see BoxPick).
 */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	@Shadow
	public @Nullable LocalPlayer player;

	@Shadow
	private int rightClickDelay;

	// Called on click and then, while use is held, whenever rightClickDelay is back at 0. The cancel skips vanilla
	// setting it, so the brush is called every tick; the Block Box asks for vanilla's delay between placements.
	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void iroha$useBrush(CallbackInfo ci) {
		if (BlockBrushClient.isHoldingTool(this.player)) {
			this.rightClickDelay = BlockBrushClient.use((Minecraft) (Object) this);
			ci.cancel();
		} else if (BlockPainterClient.isHoldingPainter(this.player)) {
			this.rightClickDelay = BlockPainterClient.use((Minecraft) (Object) this);
			ci.cancel();
		}
	}

	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void iroha$restoreOnClick(CallbackInfoReturnable<Boolean> cir) {
		if (BlockBrushClient.isHoldingBrush(this.player)) {
			BlockBrushClient.attack((Minecraft) (Object) this);
			cir.setReturnValue(false);
		} else if (BlockPainterClient.isHoldingPainter(this.player)) {
			BlockPainterClient.attack((Minecraft) (Object) this);
			cir.setReturnValue(false);
		}
	}

	// Called every tick; down is true while attack is held with no screen open
	@Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
	private void iroha$restoreWhileHeld(boolean down, CallbackInfo ci) {
		if (BlockBrushClient.isHoldingBrush(this.player)) {
			if (down) {
				BlockBrushClient.attack((Minecraft) (Object) this);
			}

			ci.cancel();
		} else if (BlockPainterClient.isHoldingPainter(this.player)) {
			// Left click only undoes, once per click, and never breaks the block
			ci.cancel();
		}
	}

	@Inject(method = "pickBlockOrEntity", at = @At("HEAD"), cancellable = true)
	private void iroha$pickIntoPalette(CallbackInfo ci) {
		if (BlockBrushClient.isHoldingTool(this.player)) {
			BlockBrushClient.pick((Minecraft) (Object) this);
			ci.cancel();
		} else if (BlockPainterClient.isHoldingPainter(this.player)) {
			BlockPainterClient.pick((Minecraft) (Object) this);
			ci.cancel();
		} else if (BlockBrushClient.pickFromBox((Minecraft) (Object) this)) {
			// A Block Box in the inventory holds the block: switching to it comes before vanilla's pick block
			ci.cancel();
		}
	}
}
