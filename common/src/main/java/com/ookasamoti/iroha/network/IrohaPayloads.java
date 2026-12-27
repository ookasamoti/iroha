package com.ookasamoti.iroha.network;

import com.ookasamoti.iroha.colorpalette.client.ClientHighlightState;
import com.ookasamoti.iroha.colorpalette.network.ColorPaletteNetworking;
import com.ookasamoti.iroha.colorpalette.network.GeneratePalettePayload;
import com.ookasamoti.iroha.colorpalette.network.PaletteBlockUpdatePayload;
import com.ookasamoti.iroha.colorpalette.network.SyncHighlightsPayload;
import com.ookasamoti.iroha.blockbrush.item.BlockBrushPainter;
import com.ookasamoti.iroha.blockbrush.item.BoxPick;
import com.ookasamoti.iroha.blockbrush.network.BoxPlacePayload;
import com.ookasamoti.iroha.blockbrush.network.BrushPaintPayload;
import com.ookasamoti.iroha.blockbrush.network.BrushPalettePayloads;
import com.ookasamoti.iroha.blockpainter.item.BlockPainter;
import com.ookasamoti.iroha.blockpainter.network.PainterPayloads;
import com.ookasamoti.iroha.platform.Services;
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
		new Serverbound<>(BrushPalettePayloads.PickFromBox.TYPE, BrushPalettePayloads.PickFromBox.STREAM_CODEC, (player, payload) ->
			BoxPick.pick(player, payload.pos())),
		new Serverbound<>(BrushPalettePayloads.PickDisplayFromBox.TYPE, BrushPalettePayloads.PickDisplayFromBox.STREAM_CODEC, (player, payload) ->
			BoxPick.pickDisplay(player, payload.entityId())),
		new Serverbound<>(PainterPayloads.Paint.TYPE, PainterPayloads.Paint.STREAM_CODEC, (player, payload) ->
			BlockPainter.paint(player, payload.path(), payload.colors())),
		new Serverbound<>(PainterPayloads.Pick.TYPE, PainterPayloads.Pick.STREAM_CODEC, (player, payload) ->
			BlockPainter.pick(player, payload.pos())),
		new Serverbound<>(PainterPayloads.PickDisplay.TYPE, PainterPayloads.PickDisplay.STREAM_CODEC, (player, payload) ->
			BlockPainter.pickDisplay(player, payload.entityId())),
		new Serverbound<>(PainterPayloads.Undo.TYPE, PainterPayloads.Undo.STREAM_CODEC, (player, payload) ->
			BlockPainter.undo(player)),
		new Serverbound<>(PainterPayloads.Open.TYPE, PainterPayloads.Open.STREAM_CODEC, (player, payload) ->
			BlockPainter.openMenu(player)),
		new Serverbound<>(PainterPayloads.Radius.TYPE, PainterPayloads.Radius.STREAM_CODEC, (player, payload) ->
			BlockPainter.changeRadius(player, payload.delta())),
		new Serverbound<>(PainterPayloads.Cycle.TYPE, PainterPayloads.Cycle.STREAM_CODEC, (player, payload) ->
			BlockPainter.cycle(player, payload.direction())),
		new Serverbound<>(PainterPayloads.Options.TYPE, PainterPayloads.Options.STREAM_CODEC, (player, payload) ->
			BlockPainter.updateOptions(player, payload.options())),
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

	/**
	 * Whether the server the client is playing on runs Iroha too. Client only. The same client may join servers
	 * without it (Iroha used only in single player): there Iroha's items are kept out of the creative inventory,
	 * since the server would not know them and drops the connection when one is taken, and block displays are left
	 * as vanilla has them (see BlockDisplayPickMixin).
	 */
	public static boolean serverHasIroha() {
		return Services.PLATFORM.canSendToServer(BrushPaintPayload.TYPE);
	}

	/**
	 * Sends {@code payload} to the server if it runs Iroha; a server without it would not understand the payload.
	 */
	public static void sendToServer(final CustomPacketPayload payload) {
		if (serverHasIroha()) {
			Services.PLATFORM.sendToServer(payload);
		}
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
