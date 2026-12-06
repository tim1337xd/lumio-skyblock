package dev.tim1337.lumio.skyblock.profit;

import net.minecraft.network.chat.Component;

/**
 * How long a tracker's panels stay after the last action of its activity ("Stays after activity", on each tracker; 2026-11-28). The names of the
 * values stay as they were under "Stays after mining", so the mining panel keeps what the player set.
 */
public enum ActivityStay {
	SECONDS_15("15 s", 15_000L),
	MINUTE_1("1 min", 60_000L),
	MINUTES_5("5 min", 300_000L);

	private final Component name;
	private final long millis;

	ActivityStay(String name, long millis) {
		this.name = Component.literal(name);
		this.millis = millis;
	}

	public Component displayName() {
		return name;
	}

	public long millis() {
		return millis;
	}
}
