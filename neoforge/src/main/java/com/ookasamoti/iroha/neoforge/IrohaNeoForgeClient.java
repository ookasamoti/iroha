package com.ookasamoti.iroha.neoforge;

import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.blockbrush.client.BlockBrushClient;
import com.ookasamoti.iroha.blockbrush.client.model.BlockStateItemModel;
import com.ookasamoti.iroha.blockbrush.client.model.SelectedEntryItemModel;
import com.ookasamoti.iroha.blockbrush.client.screen.BrushPaletteScreen;
import com.ookasamoti.iroha.blockpainter.client.BlockPainterClient;
import com.ookasamoti.iroha.blockpainter.client.BlockPainterScreen;
import com.ookasamoti.iroha.blockbrush.menu.BrushPaletteMenu;
import com.ookasamoti.iroha.blockpainter.menu.BlockPainterMenu;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import com.ookasamoti.iroha.colorpalette.client.ClientHighlightState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client only setup, the NeoForge counterpart of IrohaFabricClient.
 */
@Mod(value = Iroha.MOD_ID, dist = Dist.CLIENT)
public class IrohaNeoForgeClient {
	public IrohaNeoForgeClient(final IEventBus modBus) {
		// Item model types and menu screens are client registries since 26.4
		modBus.addListener(RegisterEvent.class, event -> {
			event.register(ClientRegistries.ITEM_MODEL_TYPE, helper -> {
				helper.register(Iroha.id("block_state"), BlockStateItemModel.Unbaked.MAP_CODEC);
				helper.register(Iroha.id("selected_entry"), SelectedEntryItemModel.Unbaked.MAP_CODEC);
			});
			event.register(ClientRegistries.MENU_SCREEN, helper -> {
				helper.register(Iroha.id("brush_palette"), (MenuScreens.ScreenConstructor<BrushPaletteMenu, BrushPaletteScreen>) BrushPaletteScreen::new);
				helper.register(Iroha.id("block_painter"), (MenuScreens.ScreenConstructor<BlockPainterMenu, BlockPainterScreen>) BlockPainterScreen::new);
			});
		});
		modBus.addListener(RegisterKeyMappingsEvent.class, event -> {
			event.registerCategory(BlockBrushClient.CATEGORY);
			event.register(BlockBrushClient.PALETTE_KEY);
			event.register(BlockPainterClient.RADIUS_KEY);
		});

		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> BlockBrushClient.onEndTick(Minecraft.getInstance()));
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> ClientHighlightState.clear());
	}
}
