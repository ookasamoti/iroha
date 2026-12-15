package com.ookasamoti.iroha.registry;

import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;

/**
 * Registers Iroha's content one registry at a time. Fabric calls {@link #register} for every registry in
 * {@link #ORDER} during mod initialization; NeoForge calls it from its RegisterEvent, the only time its registries
 * accept new entries. Either way each holder class assigns its fields while its registry is being filled.
 */
public final class IrohaRegistration {
	/**
	 * Registries in the order their contents depend on each other (items need blocks, block entity types need blocks).
	 */
	public static final List<ResourceKey<? extends Registry<?>>> ORDER = List.of(
		Registries.DATA_COMPONENT_TYPE, Registries.BLOCK, Registries.ITEM, Registries.BLOCK_ENTITY_TYPE, Registries.MENU
	);

	private IrohaRegistration() {
	}

	public static void register(final ResourceKey<? extends Registry<?>> registry) {
		if (registry.equals(Registries.DATA_COMPONENT_TYPE)) {
			IrohaDataComponents.register();
		} else if (registry.equals(Registries.BLOCK)) {
			IrohaBlocks.register();
		} else if (registry.equals(Registries.ITEM)) {
			IrohaItems.register();
		} else if (registry.equals(Registries.BLOCK_ENTITY_TYPE)) {
			IrohaBlockEntities.register();
		} else if (registry.equals(Registries.MENU)) {
			IrohaMenus.register();
		}
	}

	static <V, T extends V> T register(final Registry<V> registry, final ResourceKey<V> key, final T value) {
		return Registry.register(registry, key, value);
	}

	static <V, T extends V> T register(final Registry<V> registry, final ResourceLocation id, final T value) {
		return Registry.register(registry, id, value);
	}
}
