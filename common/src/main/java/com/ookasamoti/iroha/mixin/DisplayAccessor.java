package com.ookasamoti.iroha.mixin;

import com.mojang.math.Transformation;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * カラーパレットのblock_displayを生成時に設定するため。バニラではprivate(/summonのNBT経由でのみ設定される)。
 */
@Mixin(Display.class)
public interface DisplayAccessor {
	@Invoker("setWidth")
	void iroha$setWidth(float width);

	@Invoker("setHeight")
	void iroha$setHeight(float height);

	@Invoker("setTransformation")
	void iroha$setTransformation(Transformation transformation);
}
