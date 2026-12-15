package com.ookasamoti.iroha.colorpalette.state;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.colorpalette.network.PaletteColorEntry;
import com.ookasamoti.iroha.colorpalette.palette.HighlightMarker;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * ワールド(ディメンション)内に生成された全カラーパレットを保持する永続データ。
 */
public final class ColorPaletteSavedData extends SavedData {
	private static final Codec<PaletteInstance> INSTANCE_CODEC = RecordCodecBuilder.create(instance -> instance.group(
			BlockPos.CODEC.fieldOf("origin").forGetter(PaletteInstance::origin),
			Codec.INT.fieldOf("saturation_scale").forGetter(PaletteInstance::saturationScale),
			Codec.INT.fieldOf("lightness_scale").forGetter(PaletteInstance::lightnessScale),
			Codec.BOOL.fieldOf("align").forGetter(PaletteInstance::align),
			PaletteColorEntry.CODEC.listOf().fieldOf("source_entries").forGetter(PaletteInstance::sourceEntries),
			UUIDUtil.CODEC.listOf().fieldOf("displays").forGetter(PaletteInstance::displayIds),
			HighlightMarker.CODEC.listOf().fieldOf("highlights").forGetter(PaletteInstance::highlights)
	).apply(instance, PaletteInstance::new));

	public static final Codec<ColorPaletteSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			INSTANCE_CODEC.listOf().fieldOf("palettes").forGetter(data -> data.palettes),
			UUIDUtil.CODEC.listOf().optionalFieldOf("pending_discards", List.of()).forGetter(data -> List.copyOf(data.pendingDiscards))
	).apply(instance, ColorPaletteSavedData::new));

	private static final String ID = Iroha.MOD_ID + "_color_palettes";

	public static final SavedData.Factory<ColorPaletteSavedData> FACTORY = new SavedData.Factory<>(
			ColorPaletteSavedData::new,
			(tag, registries) -> CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag)
					.resultOrPartial(error -> Iroha.LOGGER.error("Could not read color palettes: {}", error))
					.orElseGet(ColorPaletteSavedData::new),
			DataFixTypes.LEVEL
	);

	private final List<PaletteInstance> palettes;
	/**
	 * 削除したパレットの表示エンティティのうち、削除時に読み込まれていなかったもの。読み込まれたときに消す
	 * （PaletteGenerationService#sweep）。
	 */
	private final Set<UUID> pendingDiscards;

	public ColorPaletteSavedData() {
		this(new ArrayList<>(), List.of());
	}

	private ColorPaletteSavedData(List<PaletteInstance> palettes, List<UUID> pendingDiscards) {
		this.palettes = new ArrayList<>(palettes);
		this.pendingDiscards = new LinkedHashSet<>(pendingDiscards);
	}

	public Set<UUID> pendingDiscards() {
		return pendingDiscards;
	}

	public void addPendingDiscards(Collection<UUID> ids) {
		if (pendingDiscards.addAll(ids)) {
			setDirty();
		}
	}

	public static ColorPaletteSavedData get(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(FACTORY, ID);
	}

	@Override
	public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries) {
		CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), this)
				.resultOrPartial(error -> Iroha.LOGGER.error("Could not save color palettes: {}", error))
				.ifPresent(encoded -> tag.merge((CompoundTag) encoded));
		return tag;
	}

	public List<PaletteInstance> palettes() {
		return palettes;
	}

	public void addPalette(PaletteInstance instance) {
		palettes.add(instance);
		setDirty();
	}

	public void removePalette(PaletteInstance instance) {
		if (palettes.remove(instance)) {
			setDirty();
		}
	}

	public List<HighlightMarker> allHighlights() {
		List<HighlightMarker> result = new ArrayList<>();
		for (PaletteInstance instance : palettes) {
			result.addAll(instance.highlights());
		}
		return result;
	}

	/**
	 * 指定座標(Palette Blockの位置)を原点とするパレットを探す。
	 */
	public PaletteInstance findByOrigin(BlockPos origin) {
		for (PaletteInstance instance : palettes) {
			if (instance.origin().equals(origin)) {
				return instance;
			}
		}
		return null;
	}
}
