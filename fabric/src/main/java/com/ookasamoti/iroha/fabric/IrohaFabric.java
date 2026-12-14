package com.ookasamoti.iroha.fabric;

import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.network.IrohaPayloads;
import com.ookasamoti.iroha.registry.IrohaRegistration;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public class IrohaFabric implements ModInitializer {
	@Override
	public void onInitialize() {
		// Fabric's registries stay open during initialization, so everything can be registered right away
		IrohaRegistration.ORDER.forEach(IrohaRegistration::register);

		IrohaPayloads.SERVERBOUND.forEach(IrohaFabric::registerServerbound);
		IrohaPayloads.CLIENTBOUND.forEach(entry -> registerClientboundType(entry));

		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.OP_BLOCKS).register(output -> {
			if (output.shouldShowOpRestrictedItems() && IrohaPayloads.serverHasIroha()) {
				output.insertAfter(Items.DEBUG_STICK, Iroha.operatorTabItems().toArray(Item[]::new));
			}
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> Iroha.onPlayerJoin(handler.getPlayer()));
		ServerTickEvents.END_SERVER_TICK.register(Iroha::onServerTick);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Iroha.onPlayerLeave(handler.getPlayer()));
	}

	private static <T extends CustomPacketPayload> void registerServerbound(final IrohaPayloads.Serverbound<T> entry) {
		PayloadTypeRegistry.serverboundPlay().register(entry.type(), entry.codec());
		ServerPlayNetworking.registerGlobalReceiver(entry.type(), (payload, context) -> entry.handler().accept(context.player(), payload));
	}

	/**
	 * The receivers are registered by the client entrypoint, see IrohaFabricClient.
	 */
	private static <T extends CustomPacketPayload> void registerClientboundType(final IrohaPayloads.Clientbound<T> entry) {
		PayloadTypeRegistry.clientboundPlay().register(entry.type(), entry.codec());
	}
}
