package com.ookasamoti.iroha.network;

import com.ookasamoti.iroha.colorpalette.client.ClientHighlightState;
import com.ookasamoti.iroha.colorpalette.network.ColorPaletteNetworking;
import com.ookasamoti.iroha.colorpalette.network.GeneratePalettePayload;
import com.ookasamoti.iroha.colorpalette.network.PaletteBlockUpdatePayload;
import com.ookasamoti.iroha.colorpalette.network.SyncHighlightsPayload;
import com.ookasamoti.iroha.blockbrush.item.BlockBrushPainter;
import com.ookasamoti.iroha.blockbrush.network.BoxPlacePayload;
import com.ookasamoti.iroha.blockbrush.network.BrushPaintPayload;
import com.ookasamoti.iroha.blockbrush.network.BrushPalettePayloads;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * Every payload Iroha sends, with its handler. The loaders only register these: Fabric through Fabric API, NeoForge
 * through RegisterPayloadHandlersEvent. Both run the handlers on the main thread.
 */
public final class IrohaPayloads {
	/**
	 * Client to server.
	 */
	public static final List<Serverbound<?>> SERVERBOUND = List.of(
		new Serverbound<>(BrushPaintPayload.TYPE, BrushPaintPayload.STREAM_CODEC, (player, payload) ->
			BlockBrushPainter.paint(player, payload.pos(), payload.restore())),
		new Serverbound<>(BoxPlacePayload.TYPE, BoxPlacePayload.STREAM_CODEC, (player, payload) ->
			BlockBrushPainter.place(player, payload.hit())),
		new Serverbound<>(BrushPalettePayloads.Open.TYPE, BrushPalettePayloads.Open.STREAM_CODEC, (player, payload) ->
			BlockBrushPainter.openPalette(player)),
		new Serverbound<>(BrushPalettePayloads.Cycle.TYPE, BrushPalettePayloads.Cycle.STREAM_CODEC, (player, payload) ->
			BlockBrushPainter.cyclePalette(player, payload.direction())),
		new Serverbound<>(BrushPalettePayloads.Pick.TYPE, BrushPalettePayloads.Pick.STREAM_CODEC, (player, payload) ->
			BlockBrushPainter.pick(player, payload.pos())),
		new Serverbound<>(BrushPalettePayloads.PickDisplay.TYPE, BrushPalettePayloads.PickDisplay.STREAM_CODEC, (player, payload) ->
			BlockBrushPainter.pickDisplay(player, payload.entityId())),
		new Serverbound<>(GeneratePalettePayload.TYPE, GeneratePalettePayload.STREAM_CODEC, ColorPaletteNetworking::handleGenerate),
		new Serverbound<>(PaletteBlockUpdatePayload.TYPE, PaletteBlockUpdatePayload.STREAM_CODEC, ColorPaletteNetworking::handlePaletteBlockUpdate)
	);

	/**
	 * Server to client. The handlers are lambdas rather than method references on purpose: a lambda body only loads
	 * the client classes it calls when it runs, which never happens on a dedicated server.
	 */
	public static final List<Clientbound<?>> CLIENTBOUND = List.of(
		new Clientbound<>(SyncHighlightsPayload.TYPE, SyncHighlightsPayload.STREAM_CODEC, payload ->
			ClientHighlightState.set(payload.markers()))
	);

	private IrohaPayloads() {
	}

	public record Serverbound<T extends CustomPacketPayload>(
		CustomPacketPayload.Type<T> type,
		StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
		BiConsumer<ServerPlayer, T> handler
	) {
	}

	public record Clientbound<T extends CustomPacketPayload>(
		CustomPacketPayload.Type<T> type,
		StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
		Consumer<T> handler
	) {
	}
}
