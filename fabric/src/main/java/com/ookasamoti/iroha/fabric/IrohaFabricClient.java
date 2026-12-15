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
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public class IrohaFabricClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// Item model types and menu screens are client registries since 26.4; Fabric keeps them open during init
		Registry.register(BuiltInClientRegistries.ITEM_MODEL_TYPE, Iroha.id("block_state"), BlockStateItemModel.Unbaked.MAP_CODEC);
		Registry.register(BuiltInClientRegistries.ITEM_MODEL_TYPE, Iroha.id("selected_entry"), SelectedEntryItemModel.Unbaked.MAP_CODEC);
		KeyMapping.Category.register(BlockBrushClient.CATEGORY.id());
		KeyMappingHelper.registerKeyMapping(BlockBrushClient.PALETTE_KEY);
		KeyMappingHelper.registerKeyMapping(BlockPainterClient.RADIUS_KEY);
		registerScreen(IrohaMenus.BRUSH_PALETTE, BrushPaletteScreen::new);
		registerScreen(IrohaMenus.BLOCK_PAINTER, BlockPainterScreen::new);
		ClientTickEvents.END_CLIENT_TICK.register(BlockBrushClient::onEndTick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientHighlightState.clear());

		IrohaPayloads.CLIENTBOUND.forEach(IrohaFabricClient::registerReceiver);
	}

	private static <M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void registerScreen(
		final MenuType<M> type, final MenuScreens.ScreenConstructor<M, U> constructor
	) {
		Registry.register(BuiltInClientRegistries.MENU_SCREEN, BuiltInRegistries.MENU.getKey(type), constructor);
	}

	private static <T extends CustomPacketPayload> void registerReceiver(final IrohaPayloads.Clientbound<T> entry) {
		ClientPlayNetworking.registerGlobalReceiver(entry.type(), (payload, context) -> entry.handler().accept(payload));
	}
}
