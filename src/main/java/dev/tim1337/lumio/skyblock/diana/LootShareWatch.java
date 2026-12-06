/*
 * The counting of the player's damage on a rare mob (hits, damage numbers, the loot share line) is adapted from SBO
 * (https://github.com/SkyblockOverhaul/SBO), src/main/kotlin/net/sbo/mod/: diana/LootshareDisplay.kt.
 *
 * Copyright 2026 the SBO contributors (SkyblockOverhaul)
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0 (also in this jar as
 * assets/lumio-skyblock/skyblock/diana/LICENSE-sbo.txt). Unless required by applicable law or agreed to in writing, software distributed
 * under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under the License.
 *
 * Changed: adapted from Kotlin to Java for Lumio: Hypixel SkyBlock (2026), with its own names and parts around it.
 */
package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.util.TextColors;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Who in the party counts for loot share on a rare mob of the party (2026-12-02, DianaAdditions.png), from what the client really knows:
 * <ul>
 * <li>the player: the mob is the player's own, or the player's melee hits on it add up to 1 % of its most health (SBO's rule), each hit read from the
 * first damage number that appears at the mob right after it;
 * <li>another member: they found the mob (they posted it), or their SBO said in party chat that they secured it. Nothing else tells whether another
 * player hit a mob, so any other member is only in range or not.
 * </ul>
 * Which mobs of the party live, and when each ends, it takes from {@link SharedRareMobs}, the same state the waypoints show, so the two never disagree; an
 * ended mob stays for {@link #AFTER_END_MILLIS} with its last states. One that hatches from its cocoon is on the watch anew: its finder still counts, every
 * hit starts again (recorded 2026-12-02: full health, a loot share line of its own, and the members' mods told of it a second time). Plain logic, unit tested.
 */
final class LootShareWatch {
	/** What a member's dot says: counts for loot share, near the mob without counting as far as known, or too far away. */
	enum State {
		COUNTS, NEAR, FAR
	}

	/**
	 * One member's row.
	 *
	 * @param known whether the state is sure; a member in range whose hits the client cannot know may count or not
	 */
	record Row(String name, State state, String note, boolean known) {
	}

	/** Where a member is: how far from the mob, or below 0 while the client does not have them. */
	interface Distances {
		double of(String name, Target target);
	}

	/** A rare mob of the party. */
	static final class Target {
		final DianaMob mob;
		/** Who found it; empty for the player. */
		final String finder;
		final long since;
		/** From when on a member's message counts for this mob. */
		private final long heardFrom;
		private final SharedRareMobs.Marker party;
		/** When it was noticed that it ended, or -1 while it lives. */
		private long endedAt = -1;
		private double mostHealth = -1;
		private double damage;
		private boolean told;
		/** The player's hits no damage number was read for yet, oldest first. */
		private final ArrayDeque<Long> hits = new ArrayDeque<>();

		private Target(SharedRareMobs.Marker party) {
			this.party = party;
			this.mob = party.mob;
			this.finder = party.sender;
			this.since = party.since;
			// a hatched mob is a new one for loot share, with its full health: only what came after the life before counts
			this.heardFrom = party.hatched() ? party.hatchedAfter : party.since - LEAD_MILLIS;
		}

		/** @return where the mob is: where the client had it last, else the posted place */
		double x() {
			return party.seen ? party.mobX : party.x + 0.5;
		}

		double y() {
			return party.seen ? party.mobY : party.y;
		}

		double z() {
			return party.seen ? party.mobZ : party.z + 0.5;
		}

		boolean own() {
			return party.own();
		}

		/** @return whether the mob is no more: the panel keeps its last states */
		boolean ended() {
			return endedAt >= 0;
		}

		/** @return whether the player's hits reached the share that counts */
		boolean secured() {
			return mostHealth > 0 && damage >= mostHealth * SHARE;
		}

		private double distanceSq(double atX, double atY, double atZ) {
			double dx = atX - x();
			double dy = atY - y();
			double dz = atZ - z();
			return dx * dx + dy * dy + dz * dz;
		}
	}

	/** The part of a mob's most health a player has to deal (SBO). */
	static final double SHARE = 0.01;
	/** A damage number belongs to a hit of the player's this long after it, this near the mob (SBO). */
	static final long HIT_MILLIS = 900L;
	/** A hit is kept this much longer, as a number gets its text only a moment after it appeared. */
	static final long NAME_MILLIS = 1_000L;
	static final double SPLASH_REACH = 5.0;
	/** A party message this long before the mob was posted still counts (SBO: the post and the message may cross). */
	static final long LEAD_MILLIS = 30_000L;
	/** An ended mob stays this long, with its last states. */
	static final long AFTER_END_MILLIS = 3_000L;
	private static final int MOST_HITS = 32;

	/** SBO's party message of a secured loot share: any text that ends in its mark, or the older fixed line. */
	private static final Pattern SECURED = Pattern.compile("^(?:\\[SBO] Lootshared .{1,40}!|.{0,200}\\[SBO-LS])$");
	private static final Pattern PARTY = Pattern.compile("^Party > (?:\\[[^]]{1,20}] )?(\\w{1,16})(?: [^:]{0,8})?: (.+)$");
	/** A damage number as the server shows it over a hit mob: digits with commas or a unit, between marks of its kind. */
	private static final Pattern SPLASH = Pattern.compile("^[^\\w]{0,3}(\\d[\\d,.]{0,18})([kKmMbB]?)[^\\w]{0,4}$");

	private final List<Target> targets = new ArrayList<>();
	/** When each member's message said they secured a loot share, by lower-case name. */
	private final Map<String, Long> secured = new HashMap<>();

	/** Every look: the party's living mobs are on the watch, the ended ones for a moment longer. */
	void follow(Collection<SharedRareMobs.Marker> living, long now) {
		for (SharedRareMobs.Marker marker : living) {
			// one the player took from a chat line himself may be no mob of the party
			if (!marker.picked && targets.stream().noneMatch(target -> target.party == marker)) {
				targets.add(new Target(marker));
			}
		}
		for (Target target : targets) {
			if (target.endedAt < 0 && target.party.end != null) {
				target.endedAt = now;
			}
		}
		targets.removeIf(target -> target.ended() && now - target.endedAt >= AFTER_END_MILLIS);
		if (targets.isEmpty()) {
			secured.values().removeIf(at -> now - at > LEAD_MILLIS);
		}
	}

	/** A plain party chat line: SBO's message that its sender secured a loot share. */
	void partyLine(String line, long now) {
		Matcher party = PARTY.matcher(line);
		if (!party.matches()) {
			return;
		}
		if (SECURED.matcher(party.group(2).strip()).matches()) {
			secured.put(party.group(1).toLowerCase(Locale.ROOT), now);
		}
	}

	/** The name tag of a rare mob the client has: how much health the mob has at most, if it is one of the party's. */
	void health(int tagId, String tagText) {
		for (Target target : targets) {
			if (target.party.matchedTag == tagId) {
				double most = RareMobHealth.most(tagText);
				if (most > 0) {
					target.mostHealth = most;
				}
			}
		}
	}

	/** The player hit something at this place: a hit on the nearest mob on the watch that is seen there. */
	void hit(double x, double y, double z, long now) {
		Target target = nearestSeen(x, y, z);
		if (target != null && target.hits.size() < MOST_HITS) {
			target.hits.addLast(now);
		}
	}

	/** @return whether a hit of the player's still waits for its damage number, so new name tags are worth reading */
	boolean awaitsSplash(long now) {
		for (Target target : targets) {
			dropOldHits(target, now);
			if (!target.hits.isEmpty()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * A damage number appeared: it is the player's when one of the player's hits on the mob there came just before; one number per hit.
	 *
	 * @param appeared when its tag appeared, before it got its text
	 */
	void splash(String tagText, double x, double y, double z, long appeared) {
		double amount = splashAmount(tagText);
		Target target = amount <= 0 ? null : nearestSeen(x, y, z);
		if (target == null) {
			return;
		}
		for (Iterator<Long> each = target.hits.iterator(); each.hasNext();) {
			long after = appeared - each.next();
			if (after >= 0 && after <= HIT_MILLIS) {
				each.remove();
				target.damage += amount;
				return;
			}
		}
	}

	private static void dropOldHits(Target target, long now) {
		while (!target.hits.isEmpty() && now - target.hits.peekFirst() > HIT_MILLIS + NAME_MILLIS) {
			target.hits.removeFirst();
		}
	}

	private Target nearestSeen(double x, double y, double z) {
		Target nearest = null;
		double best = SPLASH_REACH * SPLASH_REACH;
		for (Target target : targets) {
			double distance = target.distanceSq(x, y, z);
			if (target.party.seen && distance <= best) {
				best = distance;
				nearest = target;
			}
		}
		return nearest;
	}

	/** @return the damage a number over a mob says, or -1 for any other name */
	static double splashAmount(String tagText) {
		Matcher splash = SPLASH.matcher(TextColors.noColors(tagText).strip());
		return splash.matches() ? RareMobHealth.amount(splash.group(1), splash.group(2).toLowerCase(Locale.ROOT)) : -1;
	}

	/** @return the mob the panel is about: a living one before an ended one, then one the client has had, then the newest; null for none */
	Target current() {
		Target found = null;
		for (Target target : targets) {
			if (found == null || rank(target) >= rank(found)) {
				found = target;
			}
		}
		return found;
	}

	private static int rank(Target target) {
		return (target.ended() ? 0 : 2) + (target.party.seen ? 1 : 0);
	}

	/** @return the mob whose loot share the player secured just now, once per mob and never the player's own; null otherwise */
	DianaMob newlySecured() {
		for (Target target : targets) {
			if (!target.told && !target.own() && target.secured()) {
				target.told = true;
				return target.mob;
			}
		}
		return null;
	}

	/**
	 * The rows of the panel, the player first.
	 *
	 * @param members   the party's other members, in their order
	 * @param distances how far each is from the mob
	 * @param range     within how many blocks a player is near the mob
	 */
	List<Row> rows(Target target, String self, List<String> members, Distances distances, double range) {
		List<Row> rows = new ArrayList<>(members.size() + 1);
		double own = distances.of(self, target);
		if (target.own()) {
			rows.add(new Row(self, State.COUNTS, "found it", true));
		} else if (target.secured()) {
			rows.add(new Row(self, State.COUNTS, "hit it", true));
		} else {
			rows.add(own >= 0 && own <= range ? new Row(self, State.NEAR, "no hit yet", true) : far(self, own));
		}
		for (String name : members) {
			if (name.equalsIgnoreCase(self)) {
				continue;
			}
			Long said = secured.get(name.toLowerCase(Locale.ROOT));
			double distance = distances.of(name, target);
			if (name.equalsIgnoreCase(target.finder)) {
				rows.add(new Row(name, State.COUNTS, "found it", true));
			} else if (said != null && said >= target.heardFrom) {
				rows.add(new Row(name, State.COUNTS, "hit it", true));
			} else if (distance >= 0 && distance <= range) {
				rows.add(new Row(name, State.NEAR, "in range", false));
			} else {
				rows.add(far(name, distance));
			}
		}
		return rows;
	}

	private static Row far(String name, double distance) {
		return new Row(name, State.FAR, distance < 0 ? "away" : Math.round(distance) + " m", true);
	}

	/** @return how many can share: "2 of 4"; "2–3 of 4" while members in range may have hit it without the client knowing */
	static String canShare(List<Row> rows) {
		int sure = 0;
		int maybe = 0;
		for (Row row : rows) {
			if (row.state() == State.COUNTS) {
				sure++;
			} else if (!row.known()) {
				maybe++;
			}
		}
		return (maybe == 0 ? String.valueOf(sure) : sure + "–" + (sure + maybe)) + " of " + rows.size();
	}

	boolean isEmpty() {
		return targets.isEmpty();
	}

	/** Another lobby, or the ritual left: no mob stays. */
	void clear() {
		targets.clear();
		secured.clear();
	}
}
