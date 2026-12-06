package dev.tim1337.lumio.skyblock.dungeon;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Where the server last put an entity, not the place the client smooths it toward: the blood camp's skulls and the Ice Path's silverfish are read
 * from it, so a move that the client is still sliding toward, or a teleport, counts the moment it comes.
 */
public final class ServerPlace {
	private ServerPlace() {
	}

	/**
	 * @return the target of the entity's interpolation while it has one, else its place. Every way the server moves it counts alike (a step, a
	 *         position sync, a teleport packet); the place its step packets count from does not follow a teleport packet, which a vanilla /tp sends.
	 */
	public static Vec3 of(Entity entity) {
		if (!entity.isInterpolating()) {
			return entity.position();
		}
		//#if 26.3
		//$ net.minecraft.core.PositionAndRotation target = entity.getInterpolation().target();
		//$ return target == null ? entity.position() : target.position();
		//#else
		return entity.getInterpolation().position();
		//#endif
	}
}
