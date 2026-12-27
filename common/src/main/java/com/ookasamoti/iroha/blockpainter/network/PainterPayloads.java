package com.ookasamoti.iroha.blockpainter.network;

import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.blockpainter.item.BlockPainter;
import com.ookasamoti.iroha.blockpainter.item.PainterSettings;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client requests for the Block Painter.
 */
public final class PainterPayloads {
	private PainterPayloads() {
	}

	/**
	 * Right click released: paints around the blocks pointed at while it was held, one for a plain click.
	 *
	 * @param colors the average color of each row's block (0 for an empty row), which only the client can work out
	 *               from the textures: automatic Gradient weights go by them
	 */
	public record Paint(List<BlockPos> path, List<Integer> colors) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Paint> TYPE = new CustomPacketPayload.Type<>(Iroha.id("painter_paint"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Paint> STREAM_CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(BlockPainter.MAX_PATH)), Paint::path,
			ByteBufCodecs.INT.apply(ByteBufCodecs.list(PainterSettings.ROWS)), Paint::colors,
			Paint::new
		);

		@Override
		public CustomPacketPayload.Type<Paint> type() {
			return TYPE;
		}
	}

	/**
	 * Pick block: registers the looked at block in the first empty row.
	 */
	public record Pick(BlockPos pos) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Pick> TYPE = new CustomPacketPayload.Type<>(Iroha.id("painter_pick"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Pick> STREAM_CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, Pick::pos,
			Pick::new
		);

		@Override
		public CustomPacketPayload.Type<Pick> type() {
			return TYPE;
		}
	}

	/**
	 * Pick block on a block display (a color palette's blocks): registers the shown block.
	 */
	public record PickDisplay(int entityId) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<PickDisplay> TYPE = new CustomPacketPayload.Type<>(Iroha.id("painter_pick_display"));
		public static final StreamCodec<RegistryFriendlyByteBuf, PickDisplay> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, PickDisplay::entityId,
			PickDisplay::new
		);

		@Override
		public CustomPacketPayload.Type<PickDisplay> type() {
			return TYPE;
		}
	}

	/**
	 * Right click: undoes the last paint.
	 */
	public record Undo() implements CustomPacketPayload {
		public static final Undo INSTANCE = new Undo();
		public static final CustomPacketPayload.Type<Undo> TYPE = new CustomPacketPayload.Type<>(Iroha.id("painter_undo"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Undo> STREAM_CODEC = StreamCodec.unit(INSTANCE);

		@Override
		public CustomPacketPayload.Type<Undo> type() {
			return TYPE;
		}
	}

	/**
	 * Hotkey + right click: opens the menu.
	 */
	public record Open() implements CustomPacketPayload {
		public static final Open INSTANCE = new Open();
		public static final CustomPacketPayload.Type<Open> TYPE = new CustomPacketPayload.Type<>(Iroha.id("painter_open"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Open> STREAM_CODEC = StreamCodec.unit(INSTANCE);

		@Override
		public CustomPacketPayload.Type<Open> type() {
			return TYPE;
		}
	}

	/**
	 * Radius hotkey + right click (+1) or left click (-1).
	 */
	public record Radius(int delta) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Radius> TYPE = new CustomPacketPayload.Type<>(Iroha.id("painter_radius"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Radius> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Radius::delta,
			Radius::new
		);

		@Override
		public CustomPacketPayload.Type<Radius> type() {
			return TYPE;
		}
	}

	/**
	 * Hotkey + mouse wheel: moves the selected row in {@code direction} (+1 down or -1 up).
	 */
	public record Cycle(int direction) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Cycle> TYPE = new CustomPacketPayload.Type<>(Iroha.id("painter_cycle"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Cycle> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Cycle::direction,
			Cycle::new
		);

		@Override
		public CustomPacketPayload.Type<Cycle> type() {
			return TYPE;
		}
	}

	/**
	 * The menu's widgets changed.
	 */
	public record Options(PainterSettings.Options options) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Options> TYPE = new CustomPacketPayload.Type<>(Iroha.id("painter_options"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Options> STREAM_CODEC = StreamCodec.composite(
			PainterSettings.Options.STREAM_CODEC, Options::options,
			Options::new
		);

		@Override
		public CustomPacketPayload.Type<Options> type() {
			return TYPE;
		}
	}
}
