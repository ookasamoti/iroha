package com.ookasamoti.iroha.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/**
 * Before Minecraft 1.20.5, which gives players attributes for these, how far a player reaches blocks and entities.
 */
public final class Reach {
	private Reach() {
	}

	/**
	 * Whether {@code pos} is within the player's reach, give or take {@code slack} blocks.
	 */
	public static boolean canInteractWithBlock(final Player player, final BlockPos pos, final double slack) {
		double range = (player.isCreative() ? 5.0 : 4.5) + slack;
		return new AABB(pos).distanceToSqr(player.getEyePosition()) < range * range;
	}

	/**
	 * Whether {@code entity} is within the player's reach, give or take {@code slack} blocks.
	 */
	public static boolean canInteractWithEntity(final Player player, final Entity entity, final double slack) {
		double range = (player.isCreative() ? 5.0 : 3.0) + slack;
		return entity.getBoundingBox().distanceToSqr(player.getEyePosition()) < range * range;
	}
}
