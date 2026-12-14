package com.ookasamoti.iroha.registry;

import com.ookasamoti.iroha.Iroha;
import com.ookasamoti.iroha.blockbrush.item.BlockBoxItem;
import com.ookasamoti.iroha.blockbrush.item.BlockBrushItem;
import com.ookasamoti.iroha.blockpainter.item.BlockPainterItem;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.GameMasterBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

public final class IrohaItems {
	public static Item BLOCK_BRUSH;
	public static Item BLOCK_BOX;
	public static Item BLOCK_PAINTER;
	public static Item PALETTE_BLOCK;

	private IrohaItems() {
	}

	static void register() {
		BLOCK_BRUSH = register("block_brush", BlockBrushItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));
		BLOCK_BOX = register("block_box", BlockBoxItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));
		BLOCK_PAINTER = register("block_painter", BlockPainterItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));
		PALETTE_BLOCK = register(
			"palette_block", properties -> new GameMasterBlockItem(IrohaBlocks.PALETTE_BLOCK, properties),
			new Item.Properties().rarity(Rarity.EPIC).useBlockDescriptionPrefix()
		);
	}

	private static Item register(final String name, final Function<Item.Properties, Item> factory, final Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Iroha.id(name));
		return IrohaRegistration.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}
}
