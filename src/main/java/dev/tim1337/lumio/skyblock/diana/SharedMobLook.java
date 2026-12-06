package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Which of the rare mobs the client has are the party's ({@link SharedRareMobs}), and which of them died (2026-12-02). Most finders' mods send no line
 * when the mob died, so it ends with the death the client itself gets: its name tag reads no health left, or, where the server sent no tag any more, its
 * body is dead. A death counts once, for one mob of the party of its kind, and only within {@link SharedRareMobs#DEATH_NEAR_SPOT_BLOCKS} of the posted
 * place (or wherever the mob already known as that one walked). A mob that only leaves the client's range is not dead. A marker never follows its mob.
 * Plain logic, unit tested; the feature reads the entities.
 */
final class SharedMobLook {
	/** The player's own mob shows within this long after its dig line, this near to where he stood, in blocks. */
	private static final long OWN_MILLIS = 10_000L;
	private static final double OWN_NEAR_BLOCKS = 12.0;
	/** For this long after the dig line a nearer tag of the kind is taken as the player's own instead: his may come just after another's. */
	private static final long OWN_SETTLE_MILLIS = 1_000L;
	/** A tag and a body this near to each other are one mob, also when one of them shows no more since this long (a dead mob lies for a second). */
	private static final double SAME_MOB_BLOCKS = 4.0;
	private static final long SAME_MOB_MILLIS = 3_000L;

	/** A rare mob's name tag, or a dead body of one, as the client has it at this look. */
	record Seen(int id, DianaMob mob, boolean tag, boolean dead, double x, double y, double z) {
		boolean near(Seen other) {
			return mob == other.mob && SharedRareMobs.distanceSq(x - other.x, y - other.y, z - other.z) <= SAME_MOB_BLOCKS * SAME_MOB_BLOCKS;
		}
	}

	/** A death that counted: its tag and its body, as far as the client had them. */
	private static final class Death {
		int tagId = SharedRareMobs.NO_TAG;
		int bodyId = SharedRareMobs.NO_TAG;
		Seen last;
		long at;

		int id(boolean tag) {
			return tag ? tagId : bodyId;
		}

		void take(Seen seen, long now) {
			if (seen.tag) {
				tagId = seen.id;
			} else {
				bodyId = seen.id;
			}
			last = seen;
			at = now;
		}
	}

	private final List<Seen> tags = new ArrayList<>();
	private final List<Seen> bodies = new ArrayList<>();
	/** The stands with a cocoon's head, read only while a mob may hatch. */
	private final List<CocoonedMobs.Stand> cocoons = new ArrayList<>();
	/** What can be a mob of the party at this look: the living, and the deaths that did not count yet. */
	private final List<Seen> open = new ArrayList<>();
	private final List<Death> deaths = new ArrayList<>();
	/** The name tags of the player's own rare mobs and of hatched ones: no other finder's. */
	private final IntOpenHashSet own = new IntOpenHashSet();

	/**
	 * @return the rare mob whose body has this name, or null. The server sends the rare mobs as players named "Sphinx " or "Minos Inquisitor": only a
	 *         name with a space counts, which no real player can have
	 */
	static DianaMob bodyNamed(String name) {
		if (name.indexOf(' ') < 0) {
			return null;
		}
		DianaMob mob = DianaMob.byTitle(name.strip());
		return mob != null && mob.rare() ? mob : null;
	}

	/** A look begins: {@link #tag} and {@link #deadBody} for each one the client has, then {@link #end}. */
	void begin() {
		tags.clear();
		bodies.clear();
		cocoons.clear();
		open.clear();
	}

	void tag(int id, DianaMob mob, boolean dead, double x, double y, double z) {
		tags.add(new Seen(id, mob, true, dead, x, y, z));
	}

	void deadBody(int id, DianaMob mob, double x, double y, double z) {
		bodies.add(new Seen(id, mob, false, true, x, y, z));
	}

	/** A stand with a cocoon's head, and since when the client has it. */
	void cocoon(int id, double x, double y, double z, long since) {
		cocoons.add(new CocoonedMobs.Stand(id, x, y, z, since));
	}

	/** The mobs that hatched are back before the others look for theirs: a hatched one's tag is its own. */
	private void hatch(long now, SharedRareMobs shared) {
		if (!shared.awaitsHatch()) {
			return;
		}
		List<Seen> died = new ArrayList<>(deaths.size());
		for (Death death : deaths) {
			died.add(death.last);
		}
		List<CocoonedMobs.Hatched> hatched = shared.cocooned().look(now, tags, cocoons, died, own::contains);
		for (CocoonedMobs.Ended one : shared.cocooned().spun()) {
			shared.spun(one);
		}
		for (CocoonedMobs.Hatched back : hatched) {
			own.add(back.tag().id);
			shared.hatched(back.before(), back.tag().id, back.tag().x, back.tag().y, back.tag().z, now);
		}
	}

	/** The look is over: each mob of the party finds its tag, and each new death ends its mob. */
	void end(long now, SharedRareMobs shared) {
		deaths.removeIf(death -> now - death.at > SAME_MOB_MILLIS);
		hatch(now, shared);
		for (Seen tag : tags) {
			if (!tag.dead || !known(tag, now)) {
				open.add(tag);
			}
		}
		for (Seen body : bodies) {
			// a body under a tag waits for what the tag says: that one tells whose mob it is
			if (!known(body, now) && !underTag(body)) {
				open.add(body);
			}
		}
		List<SharedRareMobs.Marker> waiting = new ArrayList<>();
		for (SharedRareMobs.Marker marker : List.copyOf(shared.all())) {
			if (marker.own() || marker.hatched()) {
				Seen its = ownOf(marker, now);
				open.remove(its);
				found(marker, its, now, shared);
			} else {
				waiting.add(marker);
			}
		}
		pair(waiting, now, shared);
		for (Seen seen : open) {
			if (seen.dead) {
				died(seen, null, now);
			}
		}
	}

	/** Each mob gets the nearest of its kind to its posted place, the nearest pair first: two posts beside each other never share one. */
	private void pair(List<SharedRareMobs.Marker> waiting, long now, SharedRareMobs shared) {
		Set<Seen> taken = new HashSet<>();
		while (!waiting.isEmpty()) {
			SharedRareMobs.Marker marker = null;
			Seen its = null;
			double nearest = Double.MAX_VALUE;
			for (SharedRareMobs.Marker each : waiting) {
				for (Seen seen : open) {
					double distance = each.distanceSq(seen.x, seen.y, seen.z);
					boolean reach = distance <= SharedRareMobs.DEATH_NEAR_SPOT_BLOCKS * SharedRareMobs.DEATH_NEAR_SPOT_BLOCKS
						|| seen.tag && seen.id == each.matchedTag;
					if (seen.mob == each.mob && reach && distance < nearest && !taken.contains(seen) && !(seen.tag && own.contains(seen.id))) {
						marker = each;
						its = seen;
						nearest = distance;
					}
				}
			}
			if (marker == null) {
				for (SharedRareMobs.Marker each : waiting) {
					found(each, null, now, shared);
				}
				return;
			}
			waiting.remove(marker);
			taken.add(its);
			found(marker, its, now, shared);
		}
	}

	/** @return what the client has of the player's own mob, or of a hatched one, whose tag is known: the tag nearest to the dig at first, then that tag; its body alone where the tag is gone */
	private Seen ownOf(SharedRareMobs.Marker marker, long now) {
		long age = now - marker.since;
		boolean looks = !marker.hatched() && (marker.seen ? age <= OWN_SETTLE_MILLIS : age <= OWN_MILLIS);
		Seen best = null;
		double nearest = OWN_NEAR_BLOCKS * OWN_NEAR_BLOCKS;
		for (Seen seen : open) {
			if (seen.mob != marker.mob) {
				continue;
			}
			if (!seen.tag) {
				if (best == null && marker.seen
					&& SharedRareMobs.distanceSq(seen.x - marker.mobX, seen.y - marker.mobY, seen.z - marker.mobZ) <= SAME_MOB_BLOCKS * SAME_MOB_BLOCKS) {
					best = seen;
				}
				continue;
			}
			boolean its = seen.id == marker.ownTag;
			double distance = marker.distanceSq(seen.x, seen.y, seen.z);
			if (looks ? distance <= nearest && (its || !own.contains(seen.id)) : its) {
				best = seen;
				nearest = distance;
			}
		}
		if (best != null && best.tag && best.id != marker.ownTag) {
			own.remove(marker.ownTag);
			marker.ownTag = best.id;
			own.add(best.id);
		}
		return best;
	}

	/** What the client has of a mob of the party now: alive, dead, or nothing. */
	private void found(SharedRareMobs.Marker marker, Seen its, long now, SharedRareMobs shared) {
		int tag = its != null && its.tag && !its.dead ? its.id : SharedRareMobs.NO_TAG;
		if (DebugHooks.ACTIVE && tag != marker.matchedTag && (its == null || !its.dead)) {
			DebugHooks.log(SkyBlockDebug.DIANA, "Diana shared: {} at {} {} {} {}", marker.mob.title(), marker.x, marker.y, marker.z, its == null
				? "has no living mob now" : "is tag " + tag + ", " + Math.round(Math.sqrt(marker.distanceSq(its.x, its.y, its.z))) + " blocks from its place");
		}
		marker.matchedTag = tag;
		if (its == null) {
			return;
		}
		marker.seen = true;
		marker.mobX = its.x;
		marker.mobY = its.y;
		marker.mobZ = its.z;
		if (its.dead) {
			died(its, marker, now);
			shared.died(marker);
		}
	}

	/** @return whether a tag is the player's own mob's or a hatched one's: "Find rare mobs around me" has no title for it */
	boolean claimed(int tagId) {
		return own.contains(tagId);
	}

	private boolean underTag(Seen body) {
		for (Seen tag : tags) {
			if (tag.near(body)) {
				return true;
			}
		}
		return false;
	}

	/** @return whether this is a death that counted already: the same tag or body, or the other half of it */
	private boolean known(Seen seen, long now) {
		for (Death death : deaths) {
			if (death.id(seen.tag) == seen.id) {
				death.take(seen, now);
				return true;
			}
		}
		for (Death death : deaths) {
			if (death.id(seen.tag) == SharedRareMobs.NO_TAG && death.last.near(seen)) {
				death.take(seen, now);
				return true;
			}
		}
		return false;
	}

	/** A new death counts, for a mob of the party or (null) for none. */
	private void died(Seen seen, SharedRareMobs.Marker marker, long now) {
		// its body and its tag can both be new at this look: one death
		if (known(seen, now)) {
			return;
		}
		Death death = new Death();
		death.take(seen, now);
		deaths.add(death);
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.DIANA, "Diana shared: {} {} {} dead at {} {} {}, {}", seen.mob.title(), seen.tag ? "tag" : "body", seen.id,
				Math.round(seen.x), Math.round(seen.y), Math.round(seen.z),
				marker == null ? "no mob of the party" : marker.own() ? "the player's own" : "posted at " + marker.x + " " + marker.y + " " + marker.z);
		}
	}

	/** Another world: its entities are others. */
	void clear() {
		begin();
		deaths.clear();
		own.clear();
	}
}
