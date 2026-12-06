package dev.tim1337.lumio.skyblock.world;

/**
 * Tells a teleport of the player (Hyperion, Etherwarp, a leap) from walking: a move of more than a few blocks between two ticks. The outlines
 * check what the player sees again in the tick of a teleport, so nothing seen from the old place stays outlined.
 */
public final class TeleportWatch {
	/** Farther than this in one tick is a teleport; sprinting and falling stay well under it. */
	static final double JUMP_BLOCKS = 2.5;

	private double lastX = Double.NaN;
	private double lastY;
	private double lastZ;

	/** @return whether the player jumped here from the last tick's place; the first place after {@link #reset()} never counts */
	public boolean jumped(double x, double y, double z) {
		boolean jumped = !Double.isNaN(lastX) && jump(x - lastX, y - lastY, z - lastZ);
		lastX = x;
		lastY = y;
		lastZ = z;
		return jumped;
	}

	/** A new world: the next place is a start, not a teleport. */
	public void reset() {
		lastX = Double.NaN;
	}

	static boolean jump(double dx, double dy, double dz) {
		return dx * dx + dy * dy + dz * dz > JUMP_BLOCKS * JUMP_BLOCKS;
	}
}
