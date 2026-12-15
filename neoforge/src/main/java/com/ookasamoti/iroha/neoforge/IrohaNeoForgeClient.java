package com.ookasamoti.iroha.neoforge;

import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.blockbrush.client.BlockBrushClient;
import com.ookasamoti.iroha.blockbrush.client.screen.BrushPaletteScreen;
import com.ookasamoti.iroha.blockpainter.client.BlockPainterClient;
import com.ookasamoti.iroha.blockpainter.client.BlockPainterScreen;
import com.ookasamoti.iroha.registry.IrohaMenus;
import net.minecraft.client.Minecraft;
import com.ookasamoti.iroha.colorpalette.client.ClientHighlightState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.TickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client only setup, the NeoForge counterpart of IrohaFabricClient.
 */
public final class IrohaNeoForgeClient {
	private IrohaNeoForgeClient() {
	}

	/**
	 * Called by IrohaNeoForge on the client only.
	 */
	static void init(final IEventBus modBus) {
		modBus.addListener(RegisterKeyMappingsEvent.class, event -> {
			event.register(BlockBrushClient.PALETTE_KEY);
			event.register(BlockPainterClient.RADIUS_KEY);
		});
		modBus.addListener(RegisterMenuScreensEvent.class, event -> {
			event.register(IrohaMenus.BRUSH_PALETTE, BrushPaletteScreen::new);
			event.register(IrohaMenus.BLOCK_PAINTER, BlockPainterScreen::new);
		});

		NeoForge.EVENT_BUS.addListener(TickEvent.ClientTickEvent.class, event -> {
			if (event.phase == TickEvent.Phase.END) {
				BlockBrushClient.onEndTick(Minecraft.getInstance());
			}
		});
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> ClientHighlightState.clear());
	}
}
