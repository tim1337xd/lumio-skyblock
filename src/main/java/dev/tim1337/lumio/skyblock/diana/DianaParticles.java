package dev.tim1337.lumio.skyblock.diana;

/**
 * What a particle packet of the server means during the ritual, from its kind, count, spread and speed (2026-11-28; values the open-source Diana
 * mods read the same way, to be confirmed in recordings): the spade's trail, a burrow of each kind, or the arrow after digging. A burrow counts only
 * from its own pattern (kind, count, spread on all three axes and speed), inside the burrow region and on a block a burrow can be on (2026-12-05: an
 * event egg's crits, three with a spread of 0.25 and no speed, made the grass under it a mob burrow). Plain logic.
 */
final class DianaParticles {
	static final String LAVA = "minecraft:dripping_lava";
	static final String ENCHANTED_HIT = "minecraft:enchanted_hit";
	static final String CRIT = "minecraft:crit";
	static final String DUST = "minecraft:dust";
	static final String LARGE_SMOKE = "minecraft:large_smoke";
	private static final float SMOKE_SPEED = 0.01f;
	private static final float SMOKE_MARGIN = 0.001f;
	/** The trail's lava flies down at this speed; a treasure burrow's barely moves. */
	private static final double TRAIL_SPEED = -0.5;
	private static final double SPEED_MARGIN = 0.05;
	/** A treasure burrow's lava is spread over the block; the trail's is not. */
	private static final double BURROW_SPREAD = 0.2;
	private static final int TRAIL_COUNT = 2;
	private static final int START_COUNT = 4;
	private static final int MOB_COUNT = 3;
	private static final int TREASURE_COUNT = 2;
	/** A burrow's particles, all kinds: spread this far across the block and this little upward, at this speed (every one in the recordings). */
	private static final float BURROW_SPREAD_ACROSS = 0.5f;
	private static final float TREASURE_SPREAD_ACROSS = 0.35f;
	private static final float BURROW_SPREAD_UP = 0.1f;
	private static final float BURROW_SPEED = 0.01f;
	/** The packet's floats arrive as sent; a little room for rounding. */
	private static final float PATTERN_MARGIN = 0.005f;

	/** What the world says of a burrow's block. */
	interface Ground {
		/** @return whether the block's terrain is known: loaded, or on the Hub's burrow list */
		boolean known(int x, int y, int z);

		/** @return whether a burrow can be on the block ({@link BurrowGround#holdsBurrow}), or it is being dug just now */
		boolean holds(int x, int y, int z);
	}

	private DianaParticles() {
	}

	/** @return whether a packet is a point of the spade's trail */
	static boolean trail(String kind, int count, float speed, float spreadX) {
		return LAVA.equals(kind) && count == TRAIL_COUNT && (Math.abs(speed - TRAIL_SPEED) < SPEED_MARGIN || Math.abs(spreadX) < BURROW_SPREAD / 4
			&& speed < 0);
	}

	/**
	 * @return the burrow kind a packet shows by its pattern, or null for none (a footstep, the trail, an event egg or gift, anything else): four
	 *         enchanted hits, three crits or two drops of lava, spread 0.5 (the lava 0.35) across and 0.1 up, at speed 0.01 (the values SBO and
	 *         SkyHanni read, and every burrow's in the recordings)
	 */
	static DianaBurrow burrow(String kind, int count, float speed, float spreadX, float spreadY, float spreadZ) {
		if (!near(speed, BURROW_SPEED) || !near(spreadY, BURROW_SPREAD_UP)) {
			return null;
		}
		boolean across = near(spreadX, BURROW_SPREAD_ACROSS) && near(spreadZ, BURROW_SPREAD_ACROSS);
		if (ENCHANTED_HIT.equals(kind) && count == START_COUNT && across) {
			return DianaBurrow.START;
		}
		if (CRIT.equals(kind) && count == MOB_COUNT && across) {
			return DianaBurrow.MOB;
		}
		if (LAVA.equals(kind) && count == TREASURE_COUNT && near(spreadX, TREASURE_SPREAD_ACROSS) && near(spreadZ, TREASURE_SPREAD_ACROSS)) {
			return DianaBurrow.TREASURE;
		}
		return null;
	}

	/**
	 * @return whether a burrow can be on the block under burrow particles: inside the burrow region ({@link BurrowRegion}), and where its terrain is
	 *         known, a block a burrow can be on (not the grass under an egg, a head or a gift)
	 */
	static boolean onBurrowGround(int[] block, Ground ground) {
		int x = block[0];
		int y = block[1];
		int z = block[2];
		return BurrowRegion.contains(x, y, z) && (!ground.known(x, y, z) || ground.holds(x, y, z));
	}

	private static boolean near(float value, float wanted) {
		return Math.abs(value - wanted) < PATTERN_MARGIN;
	}

	/**
	 * @return whether a packet is the smoke puff the game shows over a block the player clicked with the spade where no burrow is (any more): one
	 *         large smoke, no spread, speed 0.01 (SBO's values; in the recordings every puff over a burrow's block came after it was gone)
	 */
	static boolean smoke(String kind, float speed, float spreadX, float spreadY, float spreadZ) {
		return LARGE_SMOKE.equals(kind) && Math.abs(speed - SMOKE_SPEED) < SMOKE_MARGIN && spreadX == 0 && spreadY == 0 && spreadZ == 0;
	}

	/** @return the burrow's block below a burrow particle: the block the particle floats over */
	static int[] burrowBlock(double x, double y, double z) {
		return new int[] {(int) Math.floor(x), (int) Math.floor(y) - 1, (int) Math.floor(z)};
	}

	/** @return whether a packet is a point of the arrow after digging: dust with no count, its spread a color code */
	static boolean arrow(String kind, int count) {
		return DUST.equals(kind) && count == 0;
	}
}
