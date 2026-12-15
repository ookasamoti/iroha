package com.ookasamoti.iroha.neoforge;

import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.network.IrohaPayloads;
import com.ookasamoti.iroha.registry.IrohaRegistration;
import com.ookasamoti.iroha.compat.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.TickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlerEvent;
import net.neoforged.neoforge.network.registration.IPayloadRegistrar;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod(Iroha.MOD_ID)
public class IrohaNeoForge {
	public IrohaNeoForge(final IEventBus modBus) {
		// NeoForge's registries only accept new entries while their RegisterEvent is being fired
		if (FMLEnvironment.dist == Dist.CLIENT) {
			IrohaNeoForgeClient.init(modBus);
		}

		modBus.addListener(RegisterEvent.class, event -> IrohaRegistration.register(event.getRegistryKey()));
		modBus.addListener(RegisterPayloadHandlerEvent.class, IrohaNeoForge::registerPayloads);
		modBus.addListener(BuildCreativeModeTabContentsEvent.class, IrohaNeoForge::addToCreativeTab);

		NeoForge.EVENT_BUS.addListener(TickEvent.ServerTickEvent.class, event -> {
			if (event.phase == TickEvent.Phase.END) {
				Iroha.onServerTick(event.getServer());
			}
		});
		NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, event -> {
			if (event.getEntity() instanceof ServerPlayer player) {
				Iroha.onPlayerJoin(player);
			}
		});
		NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> {
			if (event.getEntity() instanceof ServerPlayer player) {
				Iroha.onPlayerLeave(player);
			}
		});
	}

	private static void registerPayloads(final RegisterPayloadHandlerEvent event) {
		// Optional, so the client can still join servers without Iroha (vanilla ones included): NeoForge refuses a
		// connection that lacks a required channel. Iroha itself stays quiet there, see IrohaPayloads.serverHasIroha.
		IPayloadRegistrar registrar = event.registrar(Iroha.MOD_ID).versioned("1").optional();
		IrohaPayloads.SERVERBOUND.forEach(entry -> registerServerbound(registrar, entry));
		IrohaPayloads.CLIENTBOUND.forEach(entry -> registerClientbound(registrar, entry));
	}

	private static <T extends CustomPacketPayload> void registerServerbound(final IPayloadRegistrar registrar, final IrohaPayloads.Serverbound<T> entry) {
		ResourceLocation id = entry.type().id();
		registrar.play(id, buffer -> ChannelPayload.read(id, buffer), handlers -> handlers.server((payload, context) -> {
			T decoded = entry.codec().decode(payload.data());
			context.workHandler().submitAsync(() -> context.player().ifPresent(player -> entry.handler().accept((ServerPlayer) player, decoded)));
		}));
	}

	private static <T extends CustomPacketPayload> void registerClientbound(final IPayloadRegistrar registrar, final IrohaPayloads.Clientbound<T> entry) {
		ResourceLocation id = entry.type().id();
		registrar.play(id, buffer -> ChannelPayload.read(id, buffer), handlers -> handlers.client((payload, context) -> {
			T decoded = entry.codec().decode(payload.data());
			context.workHandler().submitAsync(() -> entry.handler().accept(decoded));
		}));
	}

	private static void addToCreativeTab(final BuildCreativeModeTabContentsEvent event) {
		// Operator Utilities tab only shows its contents to players with the "Operator Items Tab" option enabled
		if (!event.getTabKey().equals(CreativeModeTabs.OP_BLOCKS) || !event.hasPermissions() || !IrohaPayloads.serverHasIroha()) {
			return;
		}

		ItemStack previous = new ItemStack(Items.DEBUG_STICK);
		for (Item item : Iroha.operatorTabItems()) {
			ItemStack stack = new ItemStack(item);
			event.getEntries().putAfter(previous, stack, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
			previous = stack;
		}
	}
}
