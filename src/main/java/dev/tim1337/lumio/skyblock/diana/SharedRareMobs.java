package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.api.experimental.waypoint.AddonWaypoints;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The rare mobs of the party that are alive, and what ended each: the one state for the waypoints and for whatever else shows them (2026-12-02), so two
 * never disagree. Those party members shared are one per sender and mob: a new line for the same mob from the same sender moves it; each is a marker
 * while it is shown, a few at most, the oldest going first. The player's own has no marker.
 *
 * <p>Each goes when the sender's line says the mob died (by mob, or any of the sender's for a line that names none), when the client itself gets the mob's
 * death ({@link SharedMobLook}), when the loot share line names its finder and the client has no living mob for it, when the player stands at the spot and
 * no such mob is in sight for a few seconds, or after {@link #STAY_MILLIS}, unless he has the mob in sight then. Plain logic, unit tested; the feature
 * shows and removes the waypoints it is told to. One that hatches from a cocoon is back with its marker ({@link CocoonedMobs}).
 */
final class SharedRareMobs {
	/** What shows a marker and takes it away: Lumio's waypoints in the game, a list in the tests. */
	interface Shower {
		void show(String key, Marker marker);

		void remove(String key);

		/** A mob of the party, the player's own too, was spun into a cocoon: once per cocoon, never when it hatches. */
		default void cocooned(Marker marker) {
		}
	}

	/** What ended a marker, for the recording. */
	enum End {
		REPORTED("the sender's line says it died", true), DIED("the client got the mob's death", true), LOOT_SHARE("the loot share line names its finder", true),
		EMPTY("its spot is empty", true), TIME("its time is up", false), REPLACED("the oldest, gone for a new one", false),
		LEFT("the Hub, the ritual or the server left, or the waypoints off", false);

		final String text;
		/** Whether a cocoon can be behind it: the mob died, or its spot is empty while it is in its cocoon. */
		final boolean mayHatch;

		End(String text, boolean mayHatch) {
			this.text = text;
			this.mayHatch = mayHatch;
		}
	}

	/** One mob: who shared it (empty for the player's own), which, where (the block the sender gave), when the last line for it came, and since when its spot is empty. */
	static final class Marker {
		final String sender;
		final DianaMob mob;
		int x;
		int y;
		int z;
		long since;
		long emptySince = -1;
		/** Whether its label names its metres now: only farther than SBO's 50 blocks ({@link DianaMarkerPlan#metres}). */
		boolean metres = true;
		/** Whether it is a marker in the world; the player's own never is. */
		boolean shown;
		/** Whether the player took it from a chat line himself ("+ Waypoint"): it may be no mob of the party. */
		boolean picked;
		/** The tag of its living mob as the client has it now, or {@link #NO_TAG}; whether the client ever had the mob, and where last. */
		int matchedTag = NO_TAG;
		boolean seen;
		double mobX;
		double mobY;
		double mobZ;
		/** The player's own mob: its tag, once found; a hatched one's is known from the start. */
		int ownTag = NO_TAG;
		/** When the life before this one ended, for a mob that hatched from its cocoon; -1 for any other. */
		long hatchedAfter = -1;
		/** When the mob was in the player's line of sight last. */
		long inSightAt = NEVER;
		/** What ended it, or null while it is alive as far as known. */
		End end;

		Marker(String sender, DianaMob mob) {
			this.sender = sender;
			this.mob = mob;
		}

		/** Its title in Lumio's queue, to take it back with the marker; null without one. */
		Component title;

		/** @return the height of the block it stands on: the sender's place is the mob's, over it */
		int blockY() {
			return y - 1;
		}

		/** @return whether it is the player's own mob */
		boolean own() {
			return sender.isEmpty();
		}

		/** @return whether it hatched from a cocoon: the mob of a marker that ended */
		boolean hatched() {
			return hatchedAfter >= 0;
		}

		/** @return how far a point is from the posted place, squared */
		double distanceSq(double px, double py, double pz) {
			return SharedRareMobs.distanceSq(px - (x + 0.5), py - y, pz - (z + 0.5));
		}
	}

	/** A mob's death ends its marker only within this far of the posted place, in blocks: SBO's. The farthest recorded was 23 (2026-12-02). */
	static final double DEATH_NEAR_SPOT_BLOCKS = 32.0;

	static final int NO_TAG = -1;
	private static final long NEVER = Long.MIN_VALUE / 2;
	/** A mob the player had in sight this short ago is alive: its time does not end it. */
	static final long SIGHT_MILLIS = 3_000L;
	/** A sender's next post of the kind this soon after the one before, this near it, is the same mob (SBO and Lumio post it twice with places a few blocks apart). */
	private static final long SAME_POST_MILLIS = 10_000L;
	/** The most markers at once, and the most mobs known, shown or not; the oldest goes for a new one. */
	static final int MOST = 4;
	private static final int MOST_KNOWN = 8;
	/** The player counts as at the spot this near it, in blocks; there, no such mob for this long takes the marker away. */
	static final double AT_SPOT_BLOCKS = 6.0;
	static final long EMPTY_SPOT_MILLIS = 3_000L;
	/** The longest a marker stays, unless the player has the mob in sight then (2026-12-03 fixed, before a slider). */
	static final long STAY_MILLIS = 30_000L;
	/**
	 * How a marker is drawn: the whole block under the posted place with the beam, through terrain, with its label (2026-12-01); since 2026-12-02 the
	 * strongest add-on look (a larger label with the mob's name in its color, a thicker beam with a glow, a stronger block), and its label placed
	 * before every other, the line's target too.
	 */
	static final AddonWaypoints.Look LOOK = AddonWaypoints.Look.SHARED;
	static final AddonWaypoints.Rank RANK = AddonWaypoints.Rank.SHARED;
	/** The line leads to the newest marker only farther than this, in blocks (SBO's "Rare Mob Line"). */
	static final double LINE_FROM_BLOCKS = 8.0;
	static final boolean LABELLED = true;
	/** A mob of the marker's kind counts as in sight of the spot within this far of it, in blocks. */
	static final double MOB_NEAR_SPOT_BLOCKS = 16.0;

	/** Whether nothing solid stands between the player's eyes and a point: the game's raycast in the game, a list in the tests. */
	interface LineOfSight {
		boolean clear(double x, double y, double z);
	}

	/**
	 * @param tags  the places of the name tags of the marker's kind of mob the client has, three numbers each (x, y, z of the tag)
	 * @param count how many places the array holds
	 * @return whether such a mob is in sight near the marker's spot: its tag within {@link #MOB_NEAR_SPOT_BLOCKS} of the spot and nothing solid
	 *         between the player's eyes and the tag or the mob under it. Where the player looks does not matter: turning away keeps the marker.
	 */
	static boolean mobInSight(Marker marker, double[] tags, int count, double bodyBelowTag, LineOfSight sight) {
		for (int i = 0; i < count; i++) {
			double x = tags[i * 3];
			double y = tags[i * 3 + 1];
			double z = tags[i * 3 + 2];
			double dx = x - (marker.x + 0.5);
			double dy = y - marker.y;
			double dz = z - (marker.z + 0.5);
			if (dx * dx + dy * dy + dz * dz > MOB_NEAR_SPOT_BLOCKS * MOB_NEAR_SPOT_BLOCKS) {
				continue;
			}
			if (sight.clear(x, y, z) || sight.clear(x, y - bodyBelowTag, z)) {
				return true;
			}
		}
		return false;
	}

	/** @return whether the markers stay this tick: in the Hub during the ritual, the same world, with the party waypoints on; else all go */
	static boolean keptHere(boolean hubRitual, boolean newWorld, boolean waypointsOn) {
		return hubRitual && !newWorld && waypointsOn;
	}

	private final Map<String, Marker> markers = new LinkedHashMap<>();
	private final CocoonedMobs cocooned = new CocoonedMobs();
	/** Whether a mob of this kind is a marker now, for one that hatches: the waypoints on and the mob chosen. */
	private Predicate<DianaMob> wanted = mob -> true;
	private final Shower shower;
	private final String keyPrefix;
	/** Counts the player's own mobs, for their keys: two of a kind can live at once. */
	private int ownMobs;
	/** Where the player's feet were at the last tick ({@link #metres}), null before the first. */
	private double[] player;

	SharedRareMobs(String keyPrefix, Shower shower) {
		this.keyPrefix = keyPrefix;
		this.shower = shower;
	}

	/** Shows a shared mob's marker, or moves it. @return whether it is new: no mob of this sender and kind yet */
	boolean add(PartyShare.Shared share, long now) {
		return add(share, now, true);
	}

	/**
	 * A party member shared a mob, or moved the one known of this sender and kind.
	 *
	 * @param show whether it is a marker; else only known
	 * @return whether it is new: no mob of this sender and kind yet
	 */
	boolean add(PartyShare.Shared share, long now, boolean show) {
		String key = key(share.sender(), share.mob());
		cocooned.forget(key);
		Marker before = markers.remove(key);
		Marker marker = before;
		if (before == null) {
			makeRoom(show);
		} else if (!sameMob(before, share, now)) {
			// the next mob of the same sender and kind: the marker moves, the mob is another
			before.end = End.REPLACED;
			marker = null;
		}
		if (marker == null) {
			marker = new Marker(share.sender(), share.mob());
		}
		marker.x = share.x();
		marker.y = share.y();
		marker.z = share.z();
		marker.since = now;
		marker.emptySince = -1;
		marker.shown = show;
		marker.picked = false;
		if (player != null) {
			// shown with its metres as they are now, so a near one never shows them for a moment
			marker.metres = DianaMarkerPlan.metres(marker.metres, blocks(marker, player[0], player[1], player[2]));
		}
		// kept in the order the lines came: the oldest first
		markers.put(key, marker);
		if (show) {
			shower.show(key, marker);
		} else if (before != null) {
			shower.remove(key);
		}
		return before == null;
	}

	private static boolean sameMob(Marker before, PartyShare.Shared share, long now) {
		return before.distanceSq(share.x() + 0.5, share.y(), share.z() + 0.5) <= DEATH_NEAR_SPOT_BLOCKS * DEATH_NEAR_SPOT_BLOCKS
			&& (now - before.since <= SAME_POST_MILLIS || before.matchedTag != NO_TAG);
	}

	/** The oldest goes where a new one finds no room: the oldest marker for a marker, else the oldest of all. */
	private void makeRoom(boolean show) {
		int shown = 0;
		String oldestShown = null;
		for (Map.Entry<String, Marker> entry : markers.entrySet()) {
			if (entry.getValue().shown) {
				shown++;
				oldestShown = oldestShown == null ? entry.getKey() : oldestShown;
			}
		}
		if (show && shown >= MOST) {
			end(oldestShown, End.REPLACED);
		} else if (markers.size() >= MOST_KNOWN) {
			end(markers.keySet().iterator().next(), End.REPLACED);
		}
	}

	/** The player dug out a rare mob, standing here: known like a shared one, never a marker. */
	void own(DianaMob mob, double x, double y, double z, long now) {
		makeRoom(false);
		Marker marker = new Marker("", mob);
		marker.x = (int) Math.floor(x);
		marker.y = (int) Math.floor(y);
		marker.z = (int) Math.floor(z);
		marker.since = now;
		markers.put(key("", mob) + "_" + ++ownMobs, marker);
	}

	/** A mob ends: every way goes through here. */
	private void end(String key, End why) {
		Marker marker = markers.remove(key);
		if (marker == null) {
			return;
		}
		marker.end = why;
		if (marker.shown) {
			shower.remove(key);
		}
		if (why.mayHatch) {
			cocooned.remember(key, marker);
		}
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.DIANA, "Diana shared: {} at {} {} {}{} ends: {}", marker.mob.title(), marker.x, marker.y, marker.z,
				marker.own() ? " (the player's own)" : marker.shown ? "" : " (no waypoint)", why.text);
		}
	}

	/** Which kinds are a marker now; asked when a mob hatches. */
	void wantedWhen(Predicate<DianaMob> now) {
		wanted = now;
	}

	/** @return whether a mob that ended may still hatch from a cocoon, so the client's stands are worth a look */
	boolean awaitsHatch() {
		return !cocooned.isEmpty();
	}

	CocoonedMobs cocooned() {
		return cocooned;
	}

	/** A mob that ended was spun into its cocoon. */
	void spun(CocoonedMobs.Ended one) {
		Marker marker = one.marker;
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.DIANA, "Diana shared: {} at {} {} {}{} is in a cocoon (it ended: {})", marker.mob.title(), marker.x, marker.y,
				marker.z, marker.own() ? " (the player's own)" : "", marker.end.text);
		}
		shower.cocooned(marker);
	}

	/**
	 * A mob of the party hatched from its cocoon: it lives again under its sender, its kind and its posted place, a marker where it was one and still may
	 * be. It is no new mob, so nothing is told, and the line keeps leading to a mob posted meanwhile.
	 */
	void hatched(CocoonedMobs.Ended before, int tag, double x, double y, double z, long now) {
		Marker old = before.marker;
		boolean show = old.shown && wanted.test(old.mob);
		makeRoom(show);
		Marker marker = new Marker(old.sender, old.mob);
		marker.x = old.x;
		marker.y = old.y;
		marker.z = old.z;
		marker.since = now;
		marker.hatchedAfter = before.at();
		marker.shown = show;
		marker.picked = old.picked;
		marker.metres = player == null ? old.metres : DianaMarkerPlan.metres(old.metres, blocks(old, player[0], player[1], player[2]));
		marker.ownTag = tag;
		marker.matchedTag = tag;
		marker.seen = true;
		marker.mobX = x;
		marker.mobY = y;
		marker.mobZ = z;
		Map<String, Marker> newer = new LinkedHashMap<>(markers);
		markers.clear();
		markers.put(before.key, marker);
		markers.putAll(newer);
		if (show) {
			shower.show(before.key, marker);
		}
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.DIANA, "Diana shared: {} at {} {} {}{} hatched {} ms after it ended ({}): tag {} at {} {} {}", marker.mob.title(), marker.x,
				marker.y, marker.z, marker.own() ? " (the player's own)" : show ? "" : " (no waypoint)", now - before.at(), old.end.text, tag, Math.round(x),
				Math.round(y), Math.round(z));
		}
	}

	/** Ends every mob the condition holds for. */
	private void endWhere(Predicate<Marker> which, End why) {
		for (Map.Entry<String, Marker> entry : new ArrayList<>(markers.entrySet())) {
			if (which.test(entry.getValue())) {
				end(entry.getKey(), why);
			}
		}
	}

	/** A line says a mob died: the sender's of that kind ends, or all of the sender's when the line names no mob. */
	void dead(PartyShare.Dead dead) {
		endWhere(marker -> marker.sender.equalsIgnoreCase(dead.sender()) && (dead.mob() == null || dead.mob() == marker.mob), End.REPORTED);
	}

	/** The client got this mob's death. */
	void died(Marker marker) {
		endWhere(each -> each == marker, End.DIED);
	}

	/**
	 * The server's loot share line names a finder: his mob died, where he has only one and the client has no living mob for it (one it has goes by its own
	 * name tag).
	 */
	void lootShare(String finder) {
		Marker its = null;
		for (Marker marker : markers.values()) {
			if (!marker.own() && marker.sender.equalsIgnoreCase(finder)) {
				if (its != null) {
					return;
				}
				its = marker;
			}
		}
		if (its != null && its.matchedTag == NO_TAG) {
			Marker dead = its;
			endWhere(marker -> marker == dead, End.LOOT_SHARE);
		}
	}

	static double distanceSq(double dx, double dy, double dz) {
		return dx * dx + dy * dy + dz * dz;
	}

	/** @return the party's living rare mobs, shown as markers or not, the oldest first */
	Collection<Marker> all() {
		return markers.values();
	}

	/** Ends the mobs older than the time they stay, except one the player had in sight just now. */
	void expire(long now, long stayMillis) {
		if (!markers.isEmpty()) {
			endWhere(marker -> now - marker.since >= stayMillis && now - marker.inSightAt > SIGHT_MILLIS, End.TIME);
		}
	}

	/**
	 * The player took a marker away by hand ({@link MarkerClick}): the mob stays known for as long as it lives, without it, also when it is seen again or
	 * hatches. Only a new line about it makes a new one.
	 */
	void dismiss(Marker marker) {
		if (!marker.shown) {
			return;
		}
		marker.shown = false;
		shower.remove(key(marker));
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.DIANA, "Diana shared: {} at {} {} {} taken away by a click", marker.mob.title(), marker.x, marker.y, marker.z);
		}
	}

	/** Takes away the markers of the kinds that have none any more (cleared in the settings): the mobs stay known. */
	void hideUnless(Predicate<DianaMob> shows) {
		if (markers.isEmpty()) {
			return;
		}
		for (Map.Entry<String, Marker> entry : markers.entrySet()) {
			if (entry.getValue().shown && !shows.test(entry.getValue().mob)) {
				entry.getValue().shown = false;
				shower.remove(entry.getKey());
			}
		}
	}

	/** @return the markers whose spot the player stands at now (within {@link #AT_SPOT_BLOCKS}), to look there for their mob */
	List<Marker> atSpot(double px, double py, double pz, List<Marker> into) {
		into.clear();
		for (Marker marker : markers.values()) {
			double dx = marker.x + 0.5 - px;
			double dy = marker.y - py;
			double dz = marker.z + 0.5 - pz;
			// a Sphinx of the player's own shows its tag only some seconds after the dig: his own are never looked for at their spot
			if (!marker.own() && dx * dx + dy * dy + dz * dz <= AT_SPOT_BLOCKS * AT_SPOT_BLOCKS) {
				into.add(marker);
			}
		}
		return into;
	}

	/**
	 * The player stands at a marker's spot: with its mob there the marker stays, without it for {@link #EMPTY_SPOT_MILLIS} it goes. Spots the
	 * player has left start their wait again.
	 */
	void spotLooked(Marker marker, boolean mobThere, long now) {
		if (mobThere) {
			marker.emptySince = -1;
			return;
		}
		if (marker.emptySince < 0) {
			marker.emptySince = now;
		} else if (now - marker.emptySince >= EMPTY_SPOT_MILLIS) {
			endWhere(each -> each == marker, End.EMPTY);
		}
	}

	/** The player left the spots: their waits start again when the player is back. */
	void leftSpots(List<Marker> stillAt) {
		for (Marker marker : markers.values()) {
			if (!stillAt.contains(marker)) {
				marker.emptySince = -1;
			}
		}
	}

	/** Ends all: leaving the Hub or the ritual, another server, or nothing that shows them. */
	void clear() {
		endWhere(marker -> true, End.LEFT);
		cocooned.clear();
	}

	boolean isEmpty() {
		return markers.isEmpty();
	}

	/**
	 * @return the marker of the newest line (a line that moves a marker makes it the newest), or null: the line and the warp hint lead to it while it
	 *         shows, as SBO's "Rare Mob Line" and its general warp key lead to the newest rare mob
	 */
	Marker newest() {
		Marker last = null;
		for (Marker marker : markers.values()) {
			last = marker.shown ? marker : last;
		}
		return last;
	}

	/** @return the waypoint key of a marker */
	String key(Marker marker) {
		return key(marker.sender, marker.mob);
	}

	int size() {
		return markers.size();
	}

	/**
	 * Every tick: each marker's label names its metres only farther than SBO's 50 blocks, and again only from 53 ({@link DianaMarkerPlan#metres});
	 * one that changes is shown again with or without them.
	 */
	void metres(double px, double py, double pz) {
		if (player == null) {
			player = new double[3];
		}
		player[0] = px;
		player[1] = py;
		player[2] = pz;
		for (Map.Entry<String, Marker> entry : markers.entrySet()) {
			Marker marker = entry.getValue();
			if (!marker.shown) {
				continue;
			}
			boolean named = DianaMarkerPlan.metres(marker.metres, blocks(marker, px, py, pz));
			if (named != marker.metres) {
				marker.metres = named;
				shower.show(entry.getKey(), marker);
			}
		}
	}

	/** @return how far a marker is from the player's feet, to the place the sender gave, in blocks */
	private static double blocks(Marker marker, double px, double py, double pz) {
		double dx = marker.x + 0.5 - px;
		double dy = marker.y - py;
		double dz = marker.z + 0.5 - pz;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	/** @return a marker's label, the renderer putting a dot and the distance after it: "Sphinx · Name" reads "Sphinx · Name · 84 m" */
	static String label(DianaMob mob, String sender) {
		return mob.title() + " · " + sender;
	}

	/** @return the waypoint key of a sender's mob: one per sender and mob */
	String key(String sender, DianaMob mob) {
		return keyPrefix + sender.toLowerCase(Locale.ROOT) + "_" + mob.name().toLowerCase(Locale.ROOT);
	}
}
