package com.ookasamoti.iroha;

import com.ookasamoti.iroha.colorpalette.network.ColorPaletteNetworking;
import com.ookasamoti.iroha.blockbrush.item.BlockBrushPainter;
import com.ookasamoti.iroha.blockpainter.item.BlockPainter;
import com.ookasamoti.iroha.registry.IrohaItems;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import com.ookasamoti.iroha.colorpalette.palette.PaletteGenerationService;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Common entry points. The loader modules forward their lifecycle events here.
 */
public final class Iroha {
	public static final String MOD_ID = "iroha";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private Iroha() {
	}

	public static ResourceLocation id(final String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}

	public static void onPlayerJoin(final ServerPlayer player) {
		ColorPaletteNetworking.sendHighlights(player);
	}

	/**
	 * How often, in ticks, palettes whose Palette Block is gone are cleaned up (see PaletteGenerationService#sweep).
	 */
	private static final int PALETTE_SWEEP_INTERVAL = 100;

	public static void onServerTick(final MinecraftServer server) {
		if (server.getTickCount() % PALETTE_SWEEP_INTERVAL == 0) {
			for (ServerLevel level : server.getAllLevels()) {
				PaletteGenerationService.sweep(level);
			}
		}
	}

	public static void onPlayerLeave(final ServerPlayer player) {
		BlockBrushPainter.forget(player);
		BlockPainter.forget(player);
	}

	/**
	 * Items added to the Operator Utilities tab after the debug stick, in order. That tab only shows its contents to
	 * players with the "Operator Items Tab" option enabled.
	 */
	public static List<Item> operatorTabItems() {
		return List.of(IrohaItems.BLOCK_BRUSH, IrohaItems.BLOCK_BOX, IrohaItems.BLOCK_PAINTER, IrohaItems.PALETTE_BLOCK);
	}
}
