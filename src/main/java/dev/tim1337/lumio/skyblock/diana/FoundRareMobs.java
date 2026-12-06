package dev.tim1337.lumio.skyblock.diana;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * "Find rare mobs around me" (2026-12-02): which of the rare mobs the client has is another player's and gets its one title. A mob is known by its name
 * tag's entity; one the server sends anew (another entity of the same kind near where the last one went a moment ago) stays the same mob. The player's
 * own mob is the one that came nearest to where he dug it out; a mob a chat line shared with its place is a shared one, whose marker and title are the
 * share's. Every other one gets its title, and its outline, only once it was in the player's sight. A new mob waits a moment before its title, so a dig
 * line or a party line that comes just after its tag is still heard; a share that comes after the title brings no second one. Plain logic, unit tested;
 * the feature reads the tags, looks, and shows the titles.
 */
final class FoundRareMobs {
	/** How long a new mob waits for the line that says whose it is. */
	static final long SETTLE_MILLIS = 1_000L;
	/** The player's own mob shows within this long after its dig line, this near to where he stood, in blocks. */
	static final long OWN_MILLIS = 10_000L;
	static final double OWN_NEAR_BLOCKS = 12.0;
	/** A share stands for the mob of its kind the client has this near its place, in blocks. */
	static final double SHARED_HERE_BLOCKS = 24.0;
	/** Without one, for the first that comes within this long, this near its place (SBO's 60 blocks): it may have walked meanwhile. */
	static final double SHARED_NEAR_BLOCKS = 60.0;
	static final long SHARED_MILLIS = 120_000L;
	/** A mob sent anew comes within this long and this near to where the one before it was last seen. */
	static final long ANEW_MILLIS = 10_000L;
	static final double ANEW_NEAR_BLOCKS = 16.0;
	/** The most mobs and lines remembered; the longest known goes first. */
	static final int MOST = 64;

	private static final long NEVER = Long.MIN_VALUE;

	private static final class Found {
		final DianaMob mob;
		/** Since when the client has it, in whatever entity. */
		long firstAt;
		double x;
		double y;
		double z;
		long seenAt;
		boolean here = true;
		boolean own;
		boolean shared;
		/** Whether it was in the player's sight. */
		boolean inSight;
		/** Whether it had its title. */
		boolean told;
		boolean dead;

		Found(DianaMob mob, long firstAt) {
			this.mob = mob;
			this.firstAt = firstAt;
		}
	}

	/** A dig line of the player's, or a share (with its sender), whose mob the client does not have yet. */
	private record Line(String sender, DianaMob mob, double x, double y, double z, long at) {
	}

	/** By the name tag's entity id, the longest known first. */
	private final Map<Integer, Found> mobs = new LinkedHashMap<>();
	private final List<Line> digs = new ArrayList<>();
	private final List<Line> shares = new ArrayList<>();

	/** The player dug out a rare mob, standing here. */
	void dug(DianaMob mob, double x, double y, double z, long now) {
		add(digs, new Line("", mob, x, y, z, now));
	}

	/**
	 * Another player's mob was shared with its place: the mob there is a shared one from now on, or the next that comes near it.
	 *
	 * @return whether that mob already had its title here, so the share shows none
	 */
	boolean shared(String sender, DianaMob mob, double x, double y, double z, long now) {
		// a new line of the same sender for the same mob takes the place of the one before
		shares.removeIf(share -> share.mob == mob && share.sender.equalsIgnoreCase(sender));
		Line line = new Line(sender, mob, x, y, z, now);
		Found here = nearest(line, SHARED_HERE_BLOCKS, NEVER, now);
		if (here == null) {
			add(shares, line);
			return false;
		}
		here.shared = true;
		return here.told;
	}

	private static void add(List<Line> lines, Line line) {
		if (lines.size() >= MOST) {
			lines.remove(0);
		}
		lines.add(line);
	}

	/** A look at the tags begins: {@link #seen} for each rare mob's, then {@link #end}. */
	void begin() {
		for (Found found : mobs.values()) {
			found.here = false;
		}
	}

	/** A rare mob's name tag the client has, with where it is and whether it reads no health left. */
	void seen(int tagId, DianaMob mob, boolean dead, double x, double y, double z, long now) {
		Found found = mobs.get(tagId);
		if (found == null || found.mob != mob) {
			found = new Found(mob, now);
			mobs.put(tagId, found);
		}
		found.here = true;
		found.dead |= dead;
		found.x = x;
		found.y = y;
		found.z = z;
		found.seenAt = now;
	}

	/** The look is over: the new mobs are told from ones sent anew, and the lines find their mobs. */
	void end(long now) {
		sentAnew(now);
		if (!digs.isEmpty()) {
			// only one that came with the dig, not one that stood there before
			digs.removeIf(dig -> {
				Found mine = now - dig.at > OWN_MILLIS ? null : nearest(dig, OWN_NEAR_BLOCKS, dig.at - SETTLE_MILLIS, now);
				if (mine != null) {
					mine.own = true;
				}
				return mine != null || now - dig.at > OWN_MILLIS;
			});
		}
		if (!shares.isEmpty()) {
			// only one that came since: those the client had were asked when the line came
			shares.removeIf(share -> {
				Found its = now - share.at > SHARED_MILLIS ? null : nearest(share, SHARED_NEAR_BLOCKS, share.at, now);
				if (its != null) {
					its.shared = true;
				}
				return its != null || now - share.at > SHARED_MILLIS;
			});
		}
		Iterator<Found> oldest = mobs.values().iterator();
		for (int over = mobs.size() - MOST; over > 0 && oldest.hasNext();) {
			if (!oldest.next().here) {
				oldest.remove();
				over--;
			}
		}
	}

	/** A mob that is new in this look takes over what is known of the one of its kind that went near it a moment ago, alive. */
	private void sentAnew(long now) {
		for (Found fresh : mobs.values()) {
			if (fresh.firstAt != now || !fresh.here) {
				continue;
			}
			Found before = null;
			double nearest = ANEW_NEAR_BLOCKS * ANEW_NEAR_BLOCKS;
			for (Found gone : mobs.values()) {
				double distanceSq = distanceSq(gone, fresh.x, fresh.y, fresh.z);
				if (!gone.here && !gone.dead && gone.mob == fresh.mob && now - gone.seenAt <= ANEW_MILLIS && distanceSq <= nearest) {
					before = gone;
					nearest = distanceSq;
				}
			}
			if (before != null) {
				fresh.firstAt = before.firstAt;
				fresh.own = before.own;
				fresh.shared = before.shared;
				fresh.inSight = before.inSight;
				fresh.told = before.told;
				// it lives on in the new one; a second new one is another mob
				before.dead = true;
			}
		}
	}

	/** @return the line's mob: the nearest of its kind within reach that the client has (or had a moment ago), alive, not the player's own, known since then or later */
	private Found nearest(Line line, double reach, long since, long now) {
		Found best = null;
		double nearest = reach * reach;
		for (Found found : mobs.values()) {
			double distanceSq = distanceSq(found, line.x, line.y, line.z);
			if (found.mob == line.mob && !found.own && !found.dead && now - found.seenAt <= ANEW_MILLIS && found.firstAt >= since && distanceSq <= nearest) {
				best = found;
				nearest = distanceSq;
			}
		}
		return best;
	}

	private static double distanceSq(Found found, double x, double y, double z) {
		double dx = found.x - x;
		double dy = found.y - y;
		double dz = found.z - z;
		return dx * dx + dy * dy + dz * dz;
	}

	/** @return whether a mob is one to look for with the player's eyes: another player's, not shared, alive and never in sight yet */
	boolean unseen(int tagId) {
		Found found = mobs.get(tagId);
		return found != null && !found.dead && !shows(tagId);
	}

	/** The player sees the mob: from now on it counts as seen. */
	void inSight(int tagId) {
		Found found = mobs.get(tagId);
		if (found != null) {
			found.inSight = true;
		}
	}

	/** @return whether the mob may be outlined: the player's own, a shared one, or one that was in his sight */
	boolean shows(int tagId) {
		Found found = mobs.get(tagId);
		return found != null && (found.own || found.shared || found.inSight);
	}

	/**
	 * Asked after {@link #end}, for a mob whose title the player wants.
	 *
	 * @return whether it gets its title now: another player's nobody shared, alive, seen, not told yet and known for a moment; from then on it is told
	 */
	boolean tell(int tagId, long now) {
		Found found = mobs.get(tagId);
		if (found == null || !found.here || found.own || found.shared || !found.inSight || found.told || found.dead || now - found.firstAt < SETTLE_MILLIS) {
			return false;
		}
		found.told = true;
		return true;
	}

	/** Another world: its entities are others. */
	void clear() {
		mobs.clear();
		digs.clear();
		shares.clear();
	}

	int size() {
		return mobs.size();
	}
}
