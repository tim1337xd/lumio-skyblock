package dev.tim1337.lumio.skyblock.diana;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntPredicate;

/**
 * The party's rare mobs that ended a moment ago and may hatch from a cocoon (2026-12-03). Recorded on 2026-12-02, 20:45:42: the cocoon's stands came in
 * the tick of an Inquisitor's death, at its place, stood for 128 ticks, and as they went a new Inquisitor stood there, another entity with another tag
 * and full health. So a mob is back when a cocoon that belongs to its end is gone and a living mob of its kind, never seen before, first shows right at
 * it. Without the cocoon nothing comes back: a mob of the kind that only walks by is another one. Plain logic, unit tested.
 *
 * <p>The moment a cocoon is known as a mob's, the mob was spun into it ({@link #spun()}, for its alert, 2026-12-05): once per cocoon, and only for a
 * mob whose end the client saw, so a cocoon that only stands near a posted place never counts.
 */
final class CocoonedMobs {
	/** How long after its end a mob may hatch: the cocoons stand 6.4 s, longer while the server lags. */
	static final long MOST_MILLIS = 12_000L;
	/** A cocoon came with the death the client got: at most this long before or after it. */
	static final long WITH_DEATH_MILLIS = 1_500L;
	/** The new mob's tag shows at most this long before its cocoon is gone, or after (a Sphinx's tag came about 3 s after its dig). */
	static final long TAG_BEFORE_MILLIS = 1_000L;
	static final long TAG_AFTER_MILLIS = 4_000L;
	/** How near a cocoon is to where its mob died, and the new mob to its cocoon, in blocks. */
	static final double ACROSS_BLOCKS = 4.0;
	static final double UP_BLOCKS = 5.0;
	/** The most mobs kept: as many as can be known. */
	private static final int MOST = 8;
	/** The cocoons told already, the newest {@link #MOST}: one seen again, by another stand or after it was out of range, is told no more. */
	private final List<Stand> told = new ArrayList<>();
	/** The mobs spun into their cocoon at the last look. */
	private final List<Ended> spun = new ArrayList<>();

	/** A stand with a cocoon's head, and since when the client has it. */
	record Stand(int id, double x, double y, double z, long since) {
	}

	/** A mob that is back, and the life before. */
	record Hatched(Ended before, SharedMobLook.Seen tag) {
	}

	private static final class Cocoon {
		final Stand stand;
		long goneAt = -1;

		Cocoon(Stand stand) {
			this.stand = stand;
		}
	}

	/** A tag that first showed at a cocoon. */
	private record Fresh(Cocoon cocoon, long at) {
	}

	/** A mob that ended. */
	static final class Ended {
		final String key;
		final SharedRareMobs.Marker marker;
		/** Whether the client had the mob up to its end, so its place is known; else only the posted one is. */
		private final boolean placeKnown;
		/** When the first look after its end was, or -1 before it. */
		private long at = -1;
		private final Map<Integer, Cocoon> cocoons = new LinkedHashMap<>();
		/** Stands that are no cocoon of this mob, and tags of its kind that are other mobs. */
		private final IntOpenHashSet otherStands = new IntOpenHashSet();
		private final IntOpenHashSet otherTags = new IntOpenHashSet();
		private final Int2ObjectOpenHashMap<Fresh> fresh = new Int2ObjectOpenHashMap<>();
		/** Whether its cocoon was told: once per life. */
		private boolean spunTold;

		private Ended(String key, SharedRareMobs.Marker marker) {
			this.key = key;
			this.marker = marker;
			this.placeKnown = marker.end == SharedRareMobs.End.DIED || marker.matchedTag != SharedRareMobs.NO_TAG;
		}

		long at() {
			return at;
		}

		/** @return how far a point is from where the mob ended, squared */
		private double distanceSq(double x, double y, double z) {
			return placeKnown ? SharedRareMobs.distanceSq(x - marker.mobX, y - marker.mobY, z - marker.mobZ) : marker.distanceSq(x, y, z);
		}

		private boolean belongs(Stand stand, List<SharedMobLook.Seen> deaths) {
			if (!placeKnown) {
				return distanceSq(stand.x, stand.y, stand.z) <= SharedRareMobs.DEATH_NEAR_SPOT_BLOCKS * SharedRareMobs.DEATH_NEAR_SPOT_BLOCKS;
			}
			if (!atCocoon(stand, marker.mobX, marker.mobY, marker.mobZ) || Math.abs(stand.since - at) > WITH_DEATH_MILLIS) {
				return false;
			}
			// two of a kind died side by side: the cocoon is the nearer one's
			double own = distanceSq(stand.x, stand.y, stand.z);
			for (SharedMobLook.Seen death : deaths) {
				if (death.mob() == marker.mob && !samePlace(death) && SharedRareMobs.distanceSq(stand.x - death.x(), stand.y - death.y(), stand.z - death.z()) < own) {
					return false;
				}
			}
			return true;
		}

		/** @return whether a death is this mob's own: its tag and its body lie this near to each other */
		private boolean samePlace(SharedMobLook.Seen death) {
			double dx = death.x() - marker.mobX;
			double dz = death.z() - marker.mobZ;
			return dx * dx + dz * dz <= 1.0;
		}
	}

	private final List<Ended> ended = new ArrayList<>();

	private static boolean atCocoon(Stand stand, double x, double y, double z) {
		double dx = stand.x - x;
		double dz = stand.z - z;
		return dx * dx + dz * dz <= ACROSS_BLOCKS * ACROSS_BLOCKS && Math.abs(stand.y - y) <= UP_BLOCKS;
	}

	/** A mob ended in a way a cocoon can be behind. */
	void remember(String key, SharedRareMobs.Marker marker) {
		if (ended.size() >= MOST) {
			ended.remove(0);
		}
		ended.add(new Ended(key, marker));
	}

	/** The sender posted a mob of the kind again: that line's marker stands for it. */
	void forget(String key) {
		ended.removeIf(each -> each.key.equals(key));
	}

	void clear() {
		ended.clear();
		told.clear();
		spun.clear();
	}

	boolean isEmpty() {
		return ended.isEmpty();
	}

	/**
	 * One look of the client.
	 *
	 * @param tags   the rare mobs' name tags the client has
	 * @param stands the stands with a cocoon's head
	 * @param deaths the rare mobs that died a moment ago
	 * @param known  the tags that are known as another mob of the party
	 * @return the mobs that hatched in this look; they are remembered no more
	 */
	List<Hatched> look(long now, List<SharedMobLook.Seen> tags, List<Stand> stands, List<SharedMobLook.Seen> deaths, IntPredicate known) {
		spun.clear();
		if (ended.isEmpty()) {
			return List.of();
		}
		for (Iterator<Ended> each = ended.iterator(); each.hasNext();) {
			Ended one = each.next();
			if (one.at < 0) {
				one.at = now;
				// the mobs that are here already did not hatch
				tags.forEach(tag -> one.otherTags.add(tag.id()));
			} else if (now - one.at > MOST_MILLIS) {
				each.remove();
				continue;
			}
			Stand first = followCocoons(one, stands, deaths, now);
			if (first != null) {
				tellSpun(one, first);
			}
			followTags(one, tags, known, now);
		}
		List<Hatched> hatched = new ArrayList<>();
		for (Hatched next = nearest(tags); next != null; next = nearest(tags)) {
			hatched.add(next);
			ended.remove(next.before);
			for (Ended other : ended) {
				other.fresh.remove(next.tag.id());
				other.otherTags.add(next.tag.id());
			}
		}
		return hatched;
	}

	/** @return the mobs spun into their cocoon at the last look, each once; they may still hatch */
	List<Ended> spun() {
		return spun;
	}

	/** A mob's first cocoon came: it is told unless its end was not seen, or the cocoon is one told already (for another of the party, or before). */
	private void tellSpun(Ended one, Stand stand) {
		if (one.spunTold || !one.placeKnown) {
			return;
		}
		one.spunTold = true;
		for (Stand before : told) {
			if (atCocoon(before, stand.x, stand.y, stand.z) && Math.abs(before.since - stand.since) <= WITH_DEATH_MILLIS) {
				return;
			}
		}
		if (told.size() >= MOST) {
			told.remove(0);
		}
		told.add(stand);
		spun.add(one);
	}

	/** @return the first stand of the mob's cocoon, when it came at this look; else null */
	private static Stand followCocoons(Ended one, List<Stand> stands, List<SharedMobLook.Seen> deaths, long now) {
		IntOpenHashSet here = new IntOpenHashSet();
		Stand first = null;
		for (Stand stand : stands) {
			here.add(stand.id);
			if (!one.cocoons.containsKey(stand.id) && !one.otherStands.contains(stand.id)) {
				if (one.belongs(stand, deaths)) {
					if (one.cocoons.isEmpty()) {
						first = stand;
					}
					one.cocoons.put(stand.id, new Cocoon(stand));
				} else {
					one.otherStands.add(stand.id);
				}
			}
		}
		for (Cocoon cocoon : one.cocoons.values()) {
			if (cocoon.goneAt < 0 && !here.contains(cocoon.stand.id)) {
				cocoon.goneAt = now;
			}
		}
		return first;
	}

	private static void followTags(Ended one, List<SharedMobLook.Seen> tags, IntPredicate known, long now) {
		for (SharedMobLook.Seen tag : tags) {
			if (tag.mob() != one.marker.mob || one.otherTags.contains(tag.id())) {
				continue;
			}
			Fresh fresh = one.fresh.get(tag.id());
			if (fresh == null && !tag.dead() && !known.test(tag.id())) {
				for (Cocoon cocoon : one.cocoons.values()) {
					if (atCocoon(cocoon.stand, tag.x(), tag.y(), tag.z()) && (cocoon.goneAt < 0 || now - cocoon.goneAt <= TAG_AFTER_MILLIS)) {
						fresh = new Fresh(cocoon, now);
						one.fresh.put(tag.id(), fresh);
						break;
					}
				}
			}
			// it first showed elsewhere, or stands beside a cocoon that stays
			if (fresh == null || tag.dead() || known.test(tag.id()) || fresh.cocoon.goneAt < 0 && now - fresh.at > TAG_BEFORE_MILLIS) {
				one.fresh.remove(tag.id());
				one.otherTags.add(tag.id());
			}
		}
	}

	/** @return the new mob at a cocoon that is gone, with the ended one that died nearest to that cocoon; one whose place is known comes first */
	private Hatched nearest(List<SharedMobLook.Seen> tags) {
		Hatched best = null;
		double nearest = Double.MAX_VALUE;
		for (Ended one : ended) {
			for (SharedMobLook.Seen tag : tags) {
				Fresh fresh = one.fresh.get(tag.id());
				if (fresh == null || fresh.cocoon.goneAt < 0) {
					continue;
				}
				Stand stand = fresh.cocoon.stand;
				double distance = one.distanceSq(stand.x, stand.y, stand.z);
				boolean better = best == null || one.placeKnown && !best.before.placeKnown || one.placeKnown == best.before.placeKnown && distance < nearest;
				if (better) {
					best = new Hatched(one, tag);
					nearest = distance;
				}
			}
		}
		return best;
	}
}
