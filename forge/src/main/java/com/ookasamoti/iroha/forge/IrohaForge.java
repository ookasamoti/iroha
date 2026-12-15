package com.ookasamoti.iroha.forge;

import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.compat.CustomPacketPayload;
import com.ookasamoti.iroha.network.IrohaPayloads;
import com.ookasamoti.iroha.registry.IrohaRegistration;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.event.EventNetworkChannel;
import net.minecraftforge.registries.RegisterEvent;

@Mod(Iroha.MOD_ID)
public class IrohaForge {
	/**
	 * Each payload's own channel, by its id (see IrohaPayloads).
	 */
	static final Map<ResourceLocation, EventNetworkChannel> CHANNELS = new HashMap<>();

	public IrohaForge() {
		IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
		if (FMLEnvironment.dist == Dist.CLIENT) {
			IrohaForgeClient.init(modBus);
		}

		// Forge's registries only accept new entries while their RegisterEvent is being fired
		modBus.addListener((RegisterEvent event) -> IrohaRegistration.register(event.getRegistryKey()));
		modBus.addListener(IrohaForge::addToCreativeTab);
		IrohaPayloads.SERVERBOUND.forEach(entry -> registerServerbound(entry));
		IrohaPayloads.CLIENTBOUND.forEach(entry -> registerClientbound(entry));

		MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent event) -> {
			if (event.phase == TickEvent.Phase.END) {
				Iroha.onServerTick(event.getServer());
			}
		});
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
			if (event.getEntity() instanceof ServerPlayer player) {
				Iroha.onPlayerJoin(player);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
			if (event.getEntity() instanceof ServerPlayer player) {
				Iroha.onPlayerLeave(player);
			}
		});
	}

	/**
	 * A channel that the other side may lack: the client can still join servers without Iroha (vanilla ones
	 * included), where Iroha stays quiet, see IrohaPayloads.serverHasIroha.
	 */
	private static void channel(final ResourceLocation id, final Consumer<NetworkEvent> listener) {
		EventNetworkChannel channel = NetworkRegistry.ChannelBuilder.named(id)
			.networkProtocolVersion(() -> "1")
			.clientAcceptedVersions(NetworkRegistry.acceptMissingOr("1"))
			.serverAcceptedVersions(NetworkRegistry.acceptMissingOr("1"))
			.eventNetworkChannel();
		channel.addListener(listener);
		CHANNELS.put(id, channel);
	}

	private static <T extends CustomPacketPayload> void registerServerbound(final IrohaPayloads.Serverbound<T> entry) {
		channel(entry.type().id(), event -> {
			NetworkEvent.Context context = event.getSource().get();
			FriendlyByteBuf buffer = event.getPayload();
			if (buffer != null && context.getDirection().getReceptionSide().isServer()) {
				T payload = entry.codec().decode(buffer);
				ServerPlayer player = context.getSender();
				context.enqueueWork(() -> {
					if (player != null) {
						entry.handler().accept(player, payload);
					}
				});
				context.setPacketHandled(true);
			}
		});
	}

	private static <T extends CustomPacketPayload> void registerClientbound(final IrohaPayloads.Clientbound<T> entry) {
		channel(entry.type().id(), event -> {
			NetworkEvent.Context context = event.getSource().get();
			FriendlyByteBuf buffer = event.getPayload();
			if (buffer != null && context.getDirection().getReceptionSide().isClient()) {
				T payload = entry.codec().decode(buffer);
				context.enqueueWork(() -> entry.handler().accept(payload));
				context.setPacketHandled(true);
			}
		});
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
