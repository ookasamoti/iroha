package com.ookasamoti.iroha.fabric;

import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.blockbrush.client.BlockBrushClient;
import com.ookasamoti.iroha.blockbrush.client.model.BlockStateItemModel;
import com.ookasamoti.iroha.blockbrush.client.model.SelectedEntryItemModel;
import com.ookasamoti.iroha.blockbrush.client.screen.BrushPaletteScreen;
import com.ookasamoti.iroha.blockpainter.client.BlockPainterClient;
import com.ookasamoti.iroha.blockpainter.client.BlockPainterScreen;
import com.ookasamoti.iroha.network.IrohaPayloads;
import com.ookasamoti.iroha.registry.IrohaMenus;
import com.ookasamoti.iroha.colorpalette.client.ClientHighlightState;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public class IrohaFabricClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ItemModels.ID_MAPPER.put(Iroha.id("block_state"), BlockStateItemModel.Unbaked.MAP_CODEC);
		ItemModels.ID_MAPPER.put(Iroha.id("selected_entry"), SelectedEntryItemModel.Unbaked.MAP_CODEC);
		KeyMapping.Category.register(BlockBrushClient.CATEGORY.id());
		KeyBindingHelper.registerKeyBinding(BlockBrushClient.PALETTE_KEY);
		KeyBindingHelper.registerKeyBinding(BlockPainterClient.RADIUS_KEY);
		MenuScreens.register(IrohaMenus.BRUSH_PALETTE, BrushPaletteScreen::new);
		MenuScreens.register(IrohaMenus.BLOCK_PAINTER, BlockPainterScreen::new);
		ClientTickEvents.END_CLIENT_TICK.register(BlockBrushClient::onEndTick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientHighlightState.clear());

		IrohaPayloads.CLIENTBOUND.forEach(IrohaFabricClient::registerReceiver);
	}

	private static <T extends CustomPacketPayload> void registerReceiver(final IrohaPayloads.Clientbound<T> entry) {
		ClientPlayNetworking.registerGlobalReceiver(entry.type(), (payload, context) -> entry.handler().accept(payload));
	}
}
