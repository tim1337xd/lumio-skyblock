package dev.tim1337.lumio.skyblock.mining;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One visit to a Glacite Mineshaft for the corpse spots: the spots where a corpse may lie (guesses, from the stored spots of this shaft's code),
 * the corpses the player has seen, and what the "Frozen Corpses" widget says. The guesses narrow as the visit goes on: a guess whose corpse is
 * seen becomes that corpse; one the player sees close enough with no corpse there, or stands at, is dropped (and its spot counts as empty); and once every corpse the widget
 * names is seen or looted, the rest go at once. Plain logic, tested without the game.
 */
public final class CorpseVisit {
	/** The player stands at a guess within this distance across, and this far up or down, in blocks. */
	static final double STAND_ACROSS = 2.5;
	static final double STAND_UPDOWN = 3.0;
	/** A loot line belongs to the nearest seen corpse of its kind within this distance of the player, in blocks. */
	static final double LOOT_REACH = 6.0;

	/** A spot where a corpse may lie: its block, how likely, and whether it is certain (the Vanguard shaft's single spot). */
	public record Guess(int x, int y, int z, double likelihood, boolean certain) {
		boolean near(int bx, int by, int bz) {
			double dx = bx - x;
			double dy = by - y;
			double dz = bz - z;
			return dx * dx + dy * dy + dz * dz <= CorpseSpotStore.MERGE_BLOCKS * CorpseSpotStore.MERGE_BLOCKS;
		}
	}

	/** A corpse the player has seen: its block, kind, and whether it is looted. */
	public static final class Corpse {
		final int x;
		final int y;
		final int z;
		final CorpseKind kind;
		boolean looted;

		Corpse(int x, int y, int z, CorpseKind kind) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.kind = kind;
		}

		public int x() {
			return x;
		}

		public int y() {
			return y;
		}

		public int z() {
			return z;
		}

		public CorpseKind kind() {
			return kind;
		}

		public boolean looted() {
			return looted;
		}
	}

	private final MineshaftCode code;
	private final List<Guess> guesses;
	private final List<Corpse> corpses = new ArrayList<>();
	private FrozenCorpses widget = new FrozenCorpses(false, List.of());

	public CorpseVisit(MineshaftCode code, List<Guess> guesses) {
		this.code = code;
		this.guesses = new ArrayList<>(guesses);
	}

	public MineshaftCode code() {
		return code;
	}

	/**
	 * @return the guesses of a shaft from its spot sources, the own first: spots of several sources within {@link CorpseSpotStore#MERGE_BLOCKS} are
	 *     one, with their counts together; most likely first. The Vanguard shaft has one spot: its best one, certain.
	 */
	public static List<Guess> guessesFrom(MineshaftCode code, List<CorpseSpotSource> sources) {
		List<int[]> blocks = new ArrayList<>();
		List<int[]> counts = new ArrayList<>();
		for (CorpseSpotSource source : sources) {
			for (CorpseSpotStore.Spot spot : source.spots(code.id())) {
				int found = -1;
				for (int i = 0; i < blocks.size() && found < 0; i++) {
					if (spot.near(blocks.get(i)[0], blocks.get(i)[1], blocks.get(i)[2])) {
						found = i;
					}
				}
				if (found < 0) {
					blocks.add(new int[] {spot.x(), spot.y(), spot.z()});
					counts.add(new int[] {spot.seen(), spot.empty()});
				} else {
					counts.get(found)[0] += spot.seen();
					counts.get(found)[1] += spot.empty();
				}
			}
		}
		List<Guess> guesses = new ArrayList<>();
		for (int i = 0; i < blocks.size(); i++) {
			int[] block = blocks.get(i);
			int[] count = counts.get(i);
			guesses.add(new Guess(block[0], block[1], block[2], (count[0] + 1.0) / (count[0] + count[1] + 2.0), false));
		}
		guesses.sort(Comparator.comparingDouble(Guess::likelihood).reversed());
		if (code.vanguard() && !guesses.isEmpty()) {
			Guess only = guesses.getFirst();
			return List.of(new Guess(only.x(), only.y(), only.z(), 1.0, true));
		}
		return guesses;
	}

	/**
	 * A corpse the player sees (in view and in line of sight) at a block.
	 *
	 * @return whether it is new in this visit; a guess on its spot is no guess any more
	 */
	public boolean corpseSeen(int x, int y, int z, CorpseKind kind) {
		for (Corpse corpse : corpses) {
			double dx = corpse.x - x;
			double dy = corpse.y - y;
			double dz = corpse.z - z;
			if (dx * dx + dy * dy + dz * dz <= CorpseSpotStore.MERGE_BLOCKS * CorpseSpotStore.MERGE_BLOCKS) {
				return false;
			}
		}
		corpses.add(new Corpse(x, y, z, kind));
		guesses.removeIf(guess -> guess.near(x, y, z));
		return true;
	}

	/**
	 * A corpse was looted: "LAPIS CORPSE LOOT!" names its kind, "You've already looted this corpse!" none.
	 *
	 * @param kind the kind, or null for any
	 * @return the seen corpse nearest to the player of that kind within {@link #LOOT_REACH} that is now looted, or null
	 */
	public Corpse looted(CorpseKind kind, double px, double py, double pz) {
		return looted(kind, px, py, pz, LOOT_REACH);
	}

	/** @return the seen corpse of a kind nearest to the player within a reach that is now looted, or null */
	private Corpse looted(CorpseKind kind, double px, double py, double pz, double reach) {
		Corpse nearest = null;
		double best = reach * reach;
		for (Corpse corpse : corpses) {
			if (corpse.looted || kind != null && corpse.kind != kind) {
				continue;
			}
			double dx = corpse.x + 0.5 - px;
			double dy = corpse.y - py;
			double dz = corpse.z + 0.5 - pz;
			double distance = dx * dx + dy * dy + dz * dz;
			if (distance <= best) {
				best = distance;
				nearest = corpse;
			}
		}
		if (nearest != null) {
			nearest.looted = true;
		}
		return nearest;
	}

	/**
	 * What the widget says now. Where it names more looted corpses of a kind than are known looted, the seen ones of that kind nearest to the player
	 * are taken as looted, however far: the widget says so a few seconds after the loot, when the player may have walked on.
	 */
	public void widget(FrozenCorpses now, double px, double py, double pz) {
		widget = now;
		for (CorpseKind kind : CorpseKind.values()) {
			int more = now.looted(kind) - count(kind, true);
			for (int i = 0; i < more; i++) {
				if (looted(kind, px, py, pz, Double.MAX_VALUE) == null) {
					break;
				}
			}
		}
	}

	/**
	 * @return how many corpses still wait to be found, from the widget alone: per kind its corpses, minus those seen (looted or not) and those it
	 *         names looted that were never seen, never below none; -1 while the widget is not read
	 */
	public int stillToFind() {
		if (!widget.shown()) {
			return -1;
		}
		int needed = 0;
		for (Map.Entry<CorpseKind, Integer> kind : widget.counts().entrySet()) {
			int corpsesOfKind = kind.getValue();
			int seen = count(kind.getKey(), false);
			int lootedUnseen = Math.max(0, widget.looted(kind.getKey()) - count(kind.getKey(), true));
			needed += Math.max(0, corpsesOfKind - seen - lootedUnseen);
		}
		return needed;
	}

	/** @return how many corpses of a kind were seen in this visit: all of them, or only the looted ones */
	private int count(CorpseKind kind, boolean lootedOnly) {
		int count = 0;
		for (Corpse corpse : corpses) {
			if (corpse.kind == kind && (!lootedOnly || corpse.looted)) {
				count++;
			}
		}
		return count;
	}

	/** @return the guesses that still matter, most likely first: none once every corpse is seen or looted */
	public List<Guess> guesses() {
		return stillToFind() == 0 ? List.of() : List.copyOf(guesses);
	}

	/** @return the seen corpses that are not looted: their markers */
	public List<Corpse> openCorpses() {
		return corpses.stream().filter(corpse -> !corpse.looted).toList();
	}

	/** What the player sees of a guess now: how far it is, whether a corpse stands at it, and whether its place shows on the screen. */
	public interface GuessView {
		double distance(Guess guess);

		boolean corpseNear(Guess guess);

		boolean inSight(Guess guess);
	}

	/**
	 * A guess is settled by seeing it only this close, in blocks, where a corpse there would already be loaded; farther, it is never dropped however
	 * clearly it shows. From the recordings (2026-11-29, 16 shaft visits, 36 corpse stands): a stand there when the shaft loads may be at any
	 * distance (15 to 60 blocks); the 11 that came later, while the player walked, first showed 57.3 to 67.5 blocks away. So within 48 a corpse is
	 * always loaded, with room below the nearest late one.
	 */
	static final double SETTLE_DISTANCE = 48.0;
	/** How long a guess must show without a break before it counts as empty, so a corpse that is just loading is not missed. */
	static final long SETTLE_MILLIS = 500L;
	private final Map<Guess, Long> inSightSince = new HashMap<>();

	/**
	 * The player looks around: a guess in range, in sight for {@link #SETTLE_MILLIS} without a break, with no corpse at it, is dropped for this
	 * visit (and its spot counts as empty). A corpse at it keeps it until the corpse itself is seen ({@link #corpseSeen}).
	 *
	 * @return the guesses dropped as empty now
	 */
	public List<Guess> looked(long nowMillis, GuessView view) {
		List<Guess> dropped = new ArrayList<>();
		for (Guess guess : List.copyOf(guesses)) {
			// the cheap questions first, the line of sight last
			if (view.distance(guess) > SETTLE_DISTANCE || view.corpseNear(guess) || !view.inSight(guess)) {
				inSightSince.remove(guess);
				continue;
			}
			long since = inSightSince.computeIfAbsent(guess, key -> nowMillis);
			if (nowMillis - since >= SETTLE_MILLIS) {
				guesses.remove(guess);
				inSightSince.remove(guess);
				dropped.add(guess);
			}
		}
		return dropped;
	}

	/**
	 * The player stands at a place: a guess there with no corpse on its spot is dropped for this visit.
	 *
	 * @param corpseNear whether a corpse (any armor stand in a corpse's armor) stands within {@link CorpseSpotStore#MERGE_BLOCKS} of the guess the
	 *                   player stands at, which then is not empty
	 * @return the guess dropped as empty, or null
	 */
	public Guess standingAt(double px, double py, double pz, java.util.function.Predicate<Guess> corpseNear) {
		for (Guess guess : guesses) {
			double dx = guess.x() + 0.5 - px;
			double dz = guess.z() + 0.5 - pz;
			if (dx * dx + dz * dz <= STAND_ACROSS * STAND_ACROSS && Math.abs(guess.y() - py) <= STAND_UPDOWN && !corpseNear.test(guess)) {
				guesses.remove(guess);
				return guess;
			}
		}
		return null;
	}
}
