package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.skyblock.data.OutsideText;
import dev.tim1337.lumio.api.experimental.util.TextColors;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which kills and drops are the player's own and which came by loot share (2026-12-01, on SBO's rule; values only). The server's line
 * "LOOT SHARE You received loot for assisting <player>!" is the one sign: a rare mob of the ritual that dies near the player within two seconds of
 * it was a loot share kill, and a drop line within two seconds after it is a loot share. Everything else is the player's own: his mobs are
 * counted when he digs them out, his drops when no such line came just before. The line with an item ("LOOT SHARE! You received 2 King Minos
 * Shards for assisting …!") is no sign: it also comes on the player's own mob (the recording of 2026-12-01, 00:59:17). A treasure dug out of a
 * burrow is never a loot share. Plain logic, unit tested.
 */
final class LootShareRule {
	/** How long the line counts for a death or a drop line, before or after it: SBO's two seconds. */
	static final long WINDOW_MILLIS = 2_000L;
	/** A rare mob counts as died near the player within this reach, in blocks: SBO's. */
	static final double DEATH_REACH = 30.0;

	/** "LOOT SHARE You received loot for assisting SomePlayer!": without the "!" after SHARE and without an item. */
	private static final Pattern LINE = Pattern.compile("^LOOT SHARE You received loot for assisting ([A-Za-z0-9_]{1,16})!$");
	/** The health in a rare mob's name tag: "… Minos Inquisitor 0/80M❤", the part before the slash. */
	private static final Pattern HEALTH = Pattern.compile("([0-9][0-9.,]*[kKmMbB]?)/[0-9][0-9.,]*[kKmMbB]?❤");
	private static final long NEVER = Long.MIN_VALUE / 2;

	private long lineAt = NEVER;
	/** Per rare mob: when its last loot share kill was counted (once per window, as SBO), and a death still waiting for the line. */
	private final Map<DianaMob, Long> countedAt = new EnumMap<>(DianaMob.class);
	private final Map<DianaMob, Long> diedAt = new EnumMap<>(DianaMob.class);

	/** @return whether a server line (codes taken out) is the loot share sign */
	static boolean sign(String plain) {
		return LINE.matcher(plain.strip()).matches();
	}

	/** @return the player the loot share sign names, whose mob it was, or null for any other line */
	static String assisted(String plain) {
		Matcher line = LINE.matcher(plain.strip());
		return line.matches() ? line.group(1) : null;
	}

	/** @return whether a rare mob's name tag reads no health left: the server's death ("§c0§r§f/§r§a80M§r§c❤") */
	static boolean deadTag(String tagText) {
		Matcher health = HEALTH.matcher(TextColors.noColors(OutsideText.cut(tagText, OutsideText.MOST_NAME)));
		if (!health.find()) {
			return false;
		}
		String left = health.group(1);
		for (int i = 0; i < left.length(); i++) {
			char c = left.charAt(i);
			if (c >= '1' && c <= '9') {
				return false;
			}
		}
		return true;
	}

	/**
	 * The loot share line came: from now on for two seconds a rare mob's death and a drop line are loot shares; a death seen just before it
	 * counts now.
	 *
	 * @param counted filled with the rare mobs whose loot share kill counts now
	 */
	void line(long now, List<DianaMob> counted) {
		lineAt = now;
		for (Map.Entry<DianaMob, Long> died : diedAt.entrySet()) {
			if (now - died.getValue() <= WINDOW_MILLIS && count(died.getKey(), now)) {
				counted.add(died.getKey());
			}
		}
		diedAt.clear();
	}

	/**
	 * A rare mob of the ritual died near the player.
	 *
	 * @return whether it counts as a loot share kill now; otherwise it waits two seconds for the line
	 */
	boolean died(DianaMob mob, long now) {
		if (!mob.rare()) {
			return false;
		}
		if (now - lineAt <= WINDOW_MILLIS) {
			return count(mob, now);
		}
		diedAt.put(mob, now);
		return false;
	}

	/** @return whether a drop line now is a loot share: the line came within two seconds before it, and it is no burrow's treasure */
	boolean shared(DianaDrop drop, long now) {
		return drop.source() != DianaDrop.Source.BURROW && now - lineAt >= 0 && now - lineAt <= WINDOW_MILLIS;
	}

	/**
	 * A loot share drop of a rare mob came: that mob's loot share kill is proven, also when its tag is read dead only after the drop line (a scan
	 * a tick later). Counted once per window, so the death read afterwards adds nothing.
	 *
	 * @return whether the kill counts now (it was not counted yet in this window)
	 */
	boolean droppedBy(DianaMob mob, long now) {
		diedAt.remove(mob);
		return mob != null && mob.rare() && count(mob, now);
	}

	/** Leaving the ritual: nothing waits. */
	void clear() {
		lineAt = NEVER;
		countedAt.clear();
		diedAt.clear();
	}

	private boolean count(DianaMob mob, long now) {
		Long last = countedAt.get(mob);
		if (last != null && now - last <= WINDOW_MILLIS) {
			return false;
		}
		countedAt.put(mob, now);
		return true;
	}
}
