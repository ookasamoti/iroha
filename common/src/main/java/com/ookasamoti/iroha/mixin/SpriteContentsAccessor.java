package com.ookasamoti.iroha.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * テクスチャ平均色の解析に、スプライトの元画像(NativeImage)へ直接アクセスする必要があるため。
 * 以前はaccess widenerで公開していたが、NeoForgeと共通化するためMixinのAccessorにしている。
 */
@Mixin(SpriteContents.class)
public interface SpriteContentsAccessor {
	@Accessor("originalImage")
	NativeImage iroha$getOriginalImage();
}
