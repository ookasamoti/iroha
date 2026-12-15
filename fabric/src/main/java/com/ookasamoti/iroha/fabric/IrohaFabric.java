package com.ookasamoti.iroha.fabric;

import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.network.IrohaPayloads;
import com.ookasamoti.iroha.registry.IrohaRegistration;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import com.ookasamoti.iroha.compat.CustomPacketPayload;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public class IrohaFabric implements ModInitializer {
	@Override
	public void onInitialize() {
		// Fabric's registries stay open during initialization, so everything can be registered right away
		IrohaRegistration.ORDER.forEach(IrohaRegistration::register);

		IrohaPayloads.SERVERBOUND.forEach(IrohaFabric::registerServerbound);

		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.OP_BLOCKS).register(output -> {
			if (output.shouldShowOpRestrictedItems() && IrohaPayloads.serverHasIroha()) {
				output.addAfter(Items.DEBUG_STICK, Iroha.operatorTabItems().toArray(Item[]::new));
			}
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> Iroha.onPlayerJoin(handler.getPlayer()));
		ServerTickEvents.END_SERVER_TICK.register(Iroha::onServerTick);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Iroha.onPlayerLeave(handler.getPlayer()));
	}

	/**
	 * Decodes on the network thread, while the buffer is there, and handles on the main thread.
	 */
	private static <T extends CustomPacketPayload> void registerServerbound(final IrohaPayloads.Serverbound<T> entry) {
		ServerPlayNetworking.registerGlobalReceiver(entry.type().id(), (server, player, handler, buffer, sender) -> {
			T payload = entry.codec().decode(buffer);
			server.execute(() -> entry.handler().accept(player, payload));
		});
	}
}
