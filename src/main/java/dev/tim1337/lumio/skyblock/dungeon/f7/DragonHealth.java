package dev.tim1337.lumio.skyblock.dungeon.f7;

import dev.tim1337.lumio.api.experimental.util.ShortNumber;

/** How a dragon's health is written: short ("497M"), green from 750 million, yellow from 500 million, gold from 250 million, red below. */
public final class DragonHealth {
	static final float GREEN_FROM = 750_000_000f;
	static final float YELLOW_FROM = 500_000_000f;
	static final float GOLD_FROM = 250_000_000f;
	static final int GREEN = 0x55FF55;
	static final int YELLOW = 0xFFFF55;
	static final int GOLD = 0xFFAA00;
	static final int RED = 0xFF5555;

	private DragonHealth() {
	}

	/** @return the health's color, 0xRRGGBB */
	public static int rgb(float health) {
		return health >= GREEN_FROM ? GREEN : health >= YELLOW_FROM ? YELLOW : health >= GOLD_FROM ? GOLD : RED;
	}

	/** @return the health written short, as the game writes big numbers */
	public static String text(float health) {
		return ShortNumber.of(Long.toString((long) Math.max(0f, health)));
	}
}
