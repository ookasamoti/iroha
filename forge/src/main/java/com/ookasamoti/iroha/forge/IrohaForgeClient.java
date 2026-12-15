package com.ookasamoti.iroha.forge;

import com.ookasamoti.iroha.blockbrush.client.BlockBrushClient;
import com.ookasamoti.iroha.blockbrush.client.screen.BrushPaletteScreen;
import com.ookasamoti.iroha.blockpainter.client.BlockPainterClient;
import com.ookasamoti.iroha.blockpainter.client.BlockPainterScreen;
import com.ookasamoti.iroha.colorpalette.client.ClientHighlightState;
import com.ookasamoti.iroha.registry.IrohaMenus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Client only setup, the Forge counterpart of IrohaFabricClient.
 */
public final class IrohaForgeClient {
	private IrohaForgeClient() {
	}

	/**
	 * Called by IrohaForge on the client only.
	 */
	static void init(final IEventBus modBus) {
		modBus.addListener((RegisterKeyMappingsEvent event) -> {
			event.register(BlockBrushClient.PALETTE_KEY);
			event.register(BlockPainterClient.RADIUS_KEY);
		});
		modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> {
			MenuScreens.register(IrohaMenus.BRUSH_PALETTE, BrushPaletteScreen::new);
			MenuScreens.register(IrohaMenus.BLOCK_PAINTER, BlockPainterScreen::new);
		}));

		MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
			if (event.phase == TickEvent.Phase.END) {
				BlockBrushClient.onEndTick(Minecraft.getInstance());
			}
		});
		MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> ClientHighlightState.clear());
	}
}
