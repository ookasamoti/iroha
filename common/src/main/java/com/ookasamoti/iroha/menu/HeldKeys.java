package com.ookasamoti.iroha.menu;

import com.mojang.blaze3d.platform.InputConstants;
import com.ookasamoti.iroha.mixin.KeyMappingAccessor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * Client only. Whether a key mapping's key is held right now. While a screen is open vanilla stops updating
 * {@link KeyMapping#isDown}, so the keyboard is asked directly.
 */
public final class HeldKeys {
	private HeldKeys() {
	}

	public static boolean isHeld(final KeyMapping mapping) {
		InputConstants.Key key = ((KeyMappingAccessor) mapping).iroha$getKey();
		return key.getType() == InputConstants.Type.KEYSYM
			? InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), key.getValue())
			: mapping.isDown();
	}
}
