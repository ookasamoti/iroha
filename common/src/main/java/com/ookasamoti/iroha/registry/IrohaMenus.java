package com.ookasamoti.iroha.registry;

import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.blockbrush.menu.BrushPaletteMenu;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;

public final class IrohaMenus {
	public static MenuType<BrushPaletteMenu> BRUSH_PALETTE;

	private IrohaMenus() {
	}

	static void register() {
		BRUSH_PALETTE = IrohaRegistration.register(
			BuiltInRegistries.MENU, Iroha.id("brush_palette"), new MenuType<>(BrushPaletteMenu::new, FeatureFlags.VANILLA_SET)
		);
	}
}
