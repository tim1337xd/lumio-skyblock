package dev.tim1337.lumio.skyblock.diana;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The open targets of the ritual, side by side (2026-11-28): the burrow guesses (from the spade or the arrow) and the burrows the player sees by
 * their particles, with no limit on either (2026-11-28). A guess stays until it is dug, proven empty (the player stood at it a while and no burrow
 * showed) or too old; a new guess replaces an old one only when both point to the same burrow. A guess on a burrow that shows becomes that burrow.
 *
 * <p>A burrow goes as SBO and SkyHanni take theirs away (2026-12-01, audit "diana-burrow-removal"), never by a rule of our own: the game's lines
 * are about the target the player last clicked with the spade, while the player is within 9 blocks of it (the click itself takes nothing
 * away). "You dug out a Griffin Burrow! (n/m)" and the
 * chain's last line take it away; a mob or a treasure dug out leaves it until that line; the player's death takes a mob burrow whose mob is out. A
 * smoke puff on a block, the game's answer to a spade click where no burrow is, takes whatever stands there. Particles on a block whose burrow just
 * went are left out for a second, so late ones do not bring it back. Every target goes after 30 minutes, as the game takes its burrows away; a
 * lobby change or leaving the Hub keeps them (they are the player's own, in every lobby), the ritual's end clears all. Plain logic, tested without
 * the game.
 */
final class DianaTargets {
	/** A guess this near another (across the ground) points to the same burrow. */
	static final double SAME_BURROW = 5.0;
	/** Two sure places are the same burrow only in the same column (the height of one may have been corrected to the ground). */
	static final double SAME_COLUMN = 0.5;
	/** A guess this near a burrow that shows is that burrow. */
	static final double ON_BURROW = 4.0;
	/**
	 * A guess is empty when no burrow showed on it this long while the player stood within {@link #REACHED} of it, or held the spade within
	 * {@link #PARTICLE_RANGE} of it (the game sends a burrow's particles only to a player holding the spade, from about 30 blocks; SBO and
	 * SkyHanni judge the same way). A stretch is too long to judge from afar.
	 */
	static final long EMPTY_MILLIS = 2_000L;
	static final double REACHED = 4.0;
	static final double PARTICLE_RANGE = 30.0;
	/** The spade counts as held once held this long: the burrows' particles need a moment to come. */
	static final long HELD_MILLIS = 1_000L;
	/** Every target goes this long after it came: the game takes a burrow away after 30 minutes (SBO's and SkyHanni's value). */
	static final long TARGET_MILLIS = 30 * 60_000L;
	/**
	 * The most burrows kept from particles at once. The game shows a player a few at a time; particles are the server's to send, so a list it
	 * could grow with them has an end (each new particle is compared with every burrow kept).
	 */
	static final int MOST_BURROWS = 64;
	/**
	 * Particles on a block whose burrow just went are left out this long (SBO's value; in the recordings the last ones came at most 0.8 s after the
	 * dig line).
	 */
	static final long RECENTLY_GONE_MILLIS = 1_000L;
	/**
	 * No guess comes back on a block dug out or found empty this long (a trail still arriving for it, or the arrow of its own dig); a new burrow on the
	 * same block came 5 minutes later at the soonest.
	 */
	static final long NOT_AGAIN_MILLIS = 30_000L;
	/**
	 * A line about the target last clicked counts only while the player is this near the block clicked (SkyHanni's value, from the block to the
	 * feet): a dig line from farther is about a burrow the player dug without a marker. SBO has no such limit; in the replay of the recordings it
	 * kept one marker from going wrongly and lost no dig.
	 */
	static final double LINE_REACH = 9.0;
	/** An arrow guess read this soon after a dig line is the next step of that dig's chain (SBO's value). */
	static final long ARROW_LINK_MILLIS = 5_000L;

	/**
	 * After a dig line the chain's next guess comes within this long: the arrow is read 1.5 s after the dig, a spade use is often quicker (the session
	 * of 2026-12-02: 482 of 496 within 1.6 s, the other 14 only from 2.6 s on, after a later spade use).
	 */
	static final long NEXT_GUESS_MILLIS = 2_000L;

	/** After a dig line whose chain goes on the arrow is read within this long (2026-12-04: 24 ms after it, 99 of 100 within 91): the line waits for it. */
	static final long ARROW_WAIT_MILLIS = 150L;

	/** A spade use this soon after an arrow was read is about the arrow's burrow. */
	static final long ARROW_KNOWS_MILLIS = 10_000L;

	enum Kind {
		GUESS, START, MOB, TREASURE;

		static Kind of(DianaBurrow burrow) {
			return switch (burrow) {
				case START -> START;
				case MOB -> MOB;
				case TREASURE -> TREASURE;
			};
		}
	}

	/** One target: where, what, and for a guess its source, its use and the stretch's ends while it is one. */
	static final class Target {
		final int id;
		int[] block;
		Kind kind;
		String source;
		long use;
		int[] near;
		int[] far;
		final long createdAt;
		/** Whether a guess led to this burrow (it shows even while "Burrows near you" is off), and whether it was dug once (its mob or treasure came out). */
		boolean guessed;
		boolean dugOnce;
		/** Whether a guess is only the best estimate of its trail (nothing fits it exactly and no block there can hold a burrow): shown, marked rough. */
		boolean rough;
		/** The guess that turned into this burrow (its id), or -1: what the debug tools score the next target against. */
		int fromGuess = -1;
		/** Its place in its chain and the chain's length, from the dig before the arrow or spade guess that led to it; 0 while not known. */
		int chainStep;
		int chainMax;
		long reachedSince = -1;
		/**
		 * A guess's height ({@link BurrowGround}): the block as the trail or the arrow gave it, whether that fits exactly, and whether the marker still
		 * waits for its column to load.
		 */
		int[] computed;
		boolean exact;
		boolean waitsForGround;
		/**
		 * An unsure guess's blocks, best first (the first is {@link #block}); empty for a sure guess and a burrow. One the player stood at without a
		 * burrow showing goes, and the next becomes the main one; those gone stay out when the same use refines the guess.
		 */
		final List<Candidate> candidates = new ArrayList<>();
		final Set<Long> emptied = new HashSet<>();

		Target(int id, int[] block, Kind kind, long now) {
			this.id = id;
			this.block = block;
			this.kind = kind;
			createdAt = now;
		}

		boolean guess() {
			return kind == Kind.GUESS;
		}

		/** @return whether the guess is one block the trail or the arrow fits exactly */
		boolean sure() {
			return guess() && exact && near == null && candidates.size() <= 1;
		}

		/** @return whether the guess is a line: the trail allows a stretch whose terrain is not loaded, so no block can be told yet */
		boolean stretch() {
			return near != null && far != null && candidates.isEmpty();
		}
	}

	/** One block an unsure guess can be, and since when the player watches it without a burrow showing. */
	static final class Candidate {
		final int[] block;
		long watchedSince = -1;

		Candidate(int[] block) {
			this.block = block;
		}
	}

	private final List<Target> targets = new ArrayList<>();
	private final Map<Long, Long> recentlyGone = new HashMap<>();
	private int nextId;
	private int changes;
	/** The guess of the newest spade use or arrow ({@link #chainGuess}), open or not any more; null when that use led to a burrow already seen. */
	private Target newestGuess;
	/** Since when the next guess of the chain just dug is awaited, or -1. */
	private long awaitedSince = -1;
	/** Since when the arrow of the dig just now is awaited, or -1: a spade's guess does not end it. */
	private long arrowAwaitedSince = -1;
	/** The target the player last clicked with the spade, and the block clicked (one of an unsure guess's blocks): what the game's lines are about. */
	private Target clicked;
	private int[] clickedBlock;
	private long clickedAt;
	/** The blocks dug out or found empty lately ({@link #NOT_AGAIN_MILLIS}). */
	private final Map<Long, Long> dugOut = new HashMap<>();
	/** The step the next guess is, after a dig line "(n/m)": n + 1 of m, since that line (-1: none, or the chain was done). */
	private int nextStep;
	private int nextMax;
	private long nextStepAt = -1;
	private Closing closing = (guess, why) -> {
	};

	/** Told of every guess that goes, and why: a probe of the debug tools (2026-11-28). */
	interface Closing {
		/**
		 * @param why "burrow" (its burrow showed), "dug", "replaced" (a newer guess), "emptied" (every block found empty), "empty" (stood at it with no
		 *            burrow), "smoke" (a click on it found no burrow), "old", "dropped" (its terrain loaded with no block), "off", "cleared" or "left"
		 */
		void closed(Target guess, String why);
	}

	void onClose(Closing closing) {
		this.closing = closing;
	}

	private void closed(Target target, String why) {
		if (target.guess()) {
			closing.closed(target, why);
		}
	}

	/** @return the open target with this id, or null */
	Target byId(int id) {
		for (Target target : targets) {
			if (target.id == id) {
				return target;
			}
		}
		return null;
	}

	/** @return the targets, oldest first */
	List<Target> all() {
		return targets;
	}

	/** @return a number that changes whenever the list does, to redraw only then */
	int changes() {
		return changes;
	}

	/**
	 * A guess shown or refined.
	 *
	 * @param use     which use it comes from: a spade use's or a dig's number; the same use refines its own guess
	 * @param several whether several guesses stay side by side; without, a new use's guess replaces every other guess
	 * @return the guess's target, or the burrow it turned out to be
	 */
	Target guess(String source, long use, int[] block, int[] near, int[] far, long now, boolean several) {
		return guess(source, use, block, near, far, List.of(), now, several);
	}

	/**
	 * As {@link #guess(String, long, int[], int[], int[], long, boolean)}, for an unsure guess with the blocks it can be.
	 *
	 * @param candidates the blocks, best first, {@code block} the first; empty for a sure guess or a line
	 * @return the guess's target, the burrow it turned out to be, or null when its block was dug out just now or every candidate found empty
	 */
	Target guess(String source, long use, int[] block, int[] near, int[] far, List<int[]> candidates, long now, boolean several) {
		return guess(source, use, block, near, far, candidates, now, several, false);
	}

	/**
	 * As {@link #guess(String, long, int[], int[], int[], List, long, boolean)}, for a guess whose trail or arrow fits its very block.
	 *
	 * @param exact whether it does; with one block left the guess is sure: then only that column is its burrow, for two chains' next burrows lay within 5
	 *              blocks of each other 9 times in an evening of 706 (2026-12-02), and it settles an unsure guess that names its block
	 */
	Target guess(String source, long use, int[] block, int[] near, int[] far, List<int[]> candidates, long now, boolean several, boolean exact) {
		Target own = find(source, use);
		arrowRead(source, own);
		List<int[]> open = new ArrayList<>();
		for (int[] candidate : candidates) {
			if ((own == null || !own.emptied.contains(key(candidate))) && !dugLately(candidate, now)) {
				open.add(candidate);
			}
		}
		if (!candidates.isEmpty()) {
			if (open.isEmpty()) {
				if (own != null) {
					closed(own, "emptied");
					remove(own);
				}
				return null;
			}
			block = open.getFirst();
		} else if (own == null && near == null && dugLately(block, now)) {
			return null;
		}
		boolean sure = exact && near == null && open.size() <= 1;
		Target burrow = burrowNear(block, sure ? SAME_COLUMN : ON_BURROW);
		for (int i = 1; burrow == null && i < open.size(); i++) {
			burrow = burrowNear(open.get(i), ON_BURROW);
		}
		if (burrow != null) {
			if (own == null) {
				stepOf(burrow, source, now);
				newestGuess = null;
				awaitedSince = -1;
			}
			if (own != null) {
				closed(own, "burrow");
				became(own, burrow);
				remove(own);
			}
			if (!burrow.guessed) {
				burrow.guessed = true;
				changes++;
			}
			return burrow;
		}
		Target added = own == null ? new Target(nextId++, block, Kind.GUESS, now) : null;
		Iterator<Target> it = targets.iterator();
		while (it.hasNext()) {
			Target other = it.next();
			// one burrow, one guess: the new one is the sharper (it came later or from a nearer place); a sure one settles one that was not
			if (other != own && other.guess() && (added != null && (!several || flat(other.block, block) <= (sure && other.sure() ? SAME_COLUMN : SAME_BURROW))
				|| sure && "spade".equals(source) && names(other, block))) {
				closed(other, "replaced");
				if (clicked == other && same(clickedBlock, block)) {
					clicked = own == null ? added : own;
				}
				it.remove();
				changes++;
			}
		}
		if (added != null) {
			own = added;
			own.source = source;
			own.use = use;
			stepOf(own, source, now);
			targets.add(own);
			newestGuess = own;
			awaitedSince = -1;
		}
		own.block = block;
		own.near = near;
		own.far = far;
		own.reachedSince = -1;
		own.exact = exact;
		own.candidates.clear();
		for (int[] candidate : open) {
			own.candidates.add(new Candidate(candidate));
		}
		changes++;
		return own;
	}

	/**
	 * The running chain's guess (2026-12-02), the one the warp key is for: the guess the newest spade use or arrow made. Once it is gone (dug, its
	 * burrow showed, found empty) there is none until the next use or arrow; an older guess still open never takes its place.
	 *
	 * @return its id while it is open, or -1
	 */
	int chainGuess() {
		return newestGuess != null && targets.contains(newestGuess) ? newestGuess.id : -1;
	}

	/**
	 * Whether the arrow of a dig just now told its next burrow for sure and it is still open: a spade used right after leads to the same one, so a guess of
	 * that use which is not sure itself has nothing to add (2026-12-04: twice it stood somewhere else).
	 */
	boolean arrowKnows(long now) {
		for (Target target : targets) {
			if ("arrow".equals(target.source) && target.sure() && now - target.createdAt <= ARROW_KNOWS_MILLIS) {
				return true;
			}
		}
		return false;
	}

	/** @return whether a burrow was just dug whose chain goes on and the chain's next guess has not come yet ({@link #NEXT_GUESS_MILLIS}) */
	boolean nextGuessComing(long now) {
		return awaitedSince >= 0 && now >= awaitedSince && now - awaitedSince < NEXT_GUESS_MILLIS;
	}

	/**
	 * @return whether a burrow was just dug whose chain goes on and its arrow was not read yet, for {@link #ARROW_WAIT_MILLIS} at most: the line chooses no
	 *         other target until then ({@link DianaNextTarget})
	 */
	boolean arrowComing(long now) {
		return arrowAwaitedSince >= 0 && now >= arrowAwaitedSince && now - arrowAwaitedSince < ARROW_WAIT_MILLIS;
	}

	/** A guess or its end came from a source: the awaited arrow was read when it is an arrow's with no guess yet (an older one is only placed anew). */
	private void arrowRead(String source, Target own) {
		if (own == null && "arrow".equals(source)) {
			arrowAwaitedSince = -1;
		}
	}

	/** @return whether a burrow was dug out on this block, or a click found it empty, so lately that a guess on it is about that one */
	private boolean dugLately(int[] block, long now) {
		Long at = dugOut.get(key(block));
		return at != null && now - at <= NOT_AGAIN_MILLIS;
	}

	/** A guess's column loaded: its marker goes to the ground there, once. */
	void settle(Target guess, int[] block) {
		guess.waitsForGround = false;
		if (!same(guess.block, block)) {
			guess.block = block;
			changes++;
		}
	}

	/** @return the guess of a use, or null */
	Target find(String source, long use) {
		for (Target target : targets) {
			if (target.guess() && target.source.equals(source) && target.use == use) {
				return target;
			}
		}
		return null;
	}

	/** @return whether a burrow at this block is what a guess points to: its main block or any of its candidates lies this near */
	private static boolean pointsTo(Target guess, int[] block, double most) {
		double within = guess.sure() ? Math.min(most, SAME_COLUMN) : most;
		if (flat(guess.block, block) <= within) {
			return true;
		}
		for (Candidate candidate : guess.candidates) {
			if (flat(candidate.block, block) <= within) {
				return true;
			}
		}
		return false;
	}

	/** @return whether an unsure guess names a block as one of those it can be */
	private static boolean names(Target guess, int[] block) {
		for (Candidate candidate : guess.candidates) {
			if (guess.candidates.size() > 1 && flat(candidate.block, block) <= SAME_COLUMN) {
				return true;
			}
		}
		return false;
	}

	/** A burrow's particles show over a block: it is kept (a more telling kind wins over the start's), guesses on it become it. */
	void seen(int[] block, DianaBurrow burrow, long now) {
		Long goneAt = recentlyGone.get(key(block));
		if (goneAt != null) {
			if (now - goneAt <= RECENTLY_GONE_MILLIS) {
				return;
			}
			recentlyGone.remove(key(block));
		}
		Kind kind = Kind.of(burrow);
		Target known = null;
		for (Target target : targets) {
			if (!target.guess() && same(target.block, block)) {
				known = target;
				break;
			}
		}
		if (known == null) {
			if (burrows() >= MOST_BURROWS) {
				return;
			}
			known = new Target(nextId++, block, kind, now);
			targets.add(known);
			changes++;
		} else if (known.kind != kind && !(known.kind != Kind.START && kind == Kind.START)) {
			known.kind = kind;
			changes++;
		}
		Iterator<Target> it = targets.iterator();
		while (it.hasNext()) {
			Target guess = it.next();
			if (guess.guess() && pointsTo(guess, block, ON_BURROW)) {
				closed(guess, "burrow");
				became(guess, known);
				it.remove();
				known.guessed = true;
				changes++;
			}
		}
	}

	/**
	 * The player clicked a block with the spade. When a target stands on it (a burrow on that block, a guess on it or one of its blocks), the
	 * game's next lines are about that target, however long they take and wherever the player is by then (as SBO keeps the last marker clicked);
	 * a click elsewhere leaves the one clicked before. The click itself takes nothing away.
	 */
	void clicked(int[] block, long now) {
		Target on = burrowOn(block);
		if (on == null) {
			for (Target target : targets) {
				if (target.guess() && onGuess(target, block)) {
					on = target;
					break;
				}
			}
		}
		if (on != null) {
			clicked = on;
			clickedBlock = block;
			clickedAt = now;
		}
	}

	/** @return whether a guess stands on a block: its main block or one of its candidates */
	private static boolean onGuess(Target guess, int[] block) {
		if (same(guess.block, block)) {
			return true;
		}
		for (Candidate candidate : guess.candidates) {
			if (same(candidate.block, block)) {
				return true;
			}
		}
		return false;
	}

	/** @return the target last clicked with the spade while it still shows, or null */
	Target lastClicked() {
		return clicked != null && targets.contains(clicked) ? clicked : null;
	}

	/**
	 * A line of the game about the target last clicked: "dug" (a burrow dug out, or the chain's last) takes it away, with the guesses on it; "mob"
	 * and "treasure" (the first dig of such a burrow) keep it, now known as that kind and dug once; "died" takes a mob burrow whose mob is out (the
	 * player's death ends that mob).
	 *
	 * @param player the player's feet
	 * @return the burrow the line was about (the one taken away for "dug"), or null when no target was clicked or it lies too far ({@link #LINE_REACH})
	 */
	Target line(DianaChat.Kind kind, double[] player, long now) {
		Target target = lastClicked();
		if (target == null || kind != DianaChat.Kind.DIED && !nearClicked(player)) {
			return null;
		}
		switch (kind) {
			case BURROW, CHAIN_DONE -> {
				take(target, "dug", now);
				clicked = null;
			}
			case MOB, TREASURE -> {
				Kind dug = kind == DianaChat.Kind.MOB ? Kind.MOB : Kind.TREASURE;
				if (target.guess()) {
					// dug before its particles showed: it is that burrow now
					Target burrow = new Target(nextId++, clickedBlock, dug, now);
					became(target, burrow);
					burrow.guessed = true;
					closed(target, "burrow");
					targets.remove(target);
					targets.add(burrow);
					target = burrow;
					clicked = burrow;
				} else if (kind == DianaChat.Kind.MOB) {
					// a mob line is sure of its kind; a treasure line can also come with a mob burrow's reward
					target.kind = Kind.MOB;
				}
				target.dugOnce = true;
				changes++;
			}
			case DIED -> {
				if (target.guess() || target.kind != Kind.MOB || !target.dugOnce) {
					return null;
				}
				take(target, "dug", now);
				clicked = null;
			}
			default -> {
				return null;
			}
		}
		return target;
	}

	/** A smoke puff over a block, the game's answer to a spade click where no burrow is: what stands there goes. */
	void gone(int[] block, long now) {
		Target burrow = burrowOn(block);
		if (burrow != null) {
			take(burrow, "smoke", now);
		}
		Iterator<Target> it = targets.iterator();
		while (it.hasNext()) {
			Target guess = it.next();
			if (!guess.guess()) {
				continue;
			}
			if (guess.candidates.isEmpty() ? same(guess.block, block) : dropCandidate(guess, block)) {
				closed(guess, "smoke");
				it.remove();
				changes++;
			}
		}
		recentlyGone.put(key(block), now);
		dugOut.put(key(block), now);
	}

	/** Takes one candidate block from an unsure guess; the next best becomes its main one. @return whether none is left */
	private boolean dropCandidate(Target guess, int[] block) {
		boolean removed = guess.candidates.removeIf(candidate -> same(candidate.block, block));
		if (!removed) {
			return false;
		}
		guess.emptied.add(key(block));
		changes++;
		if (guess.candidates.isEmpty()) {
			return true;
		}
		guess.block = guess.candidates.getFirst().block;
		return false;
	}

	/** A burrow goes: with the guesses on it; its block's late particles are left out a moment. */
	private void take(Target burrow, String why, long now) {
		closed(burrow, why);
		remove(burrow);
		Iterator<Target> it = targets.iterator();
		while (it.hasNext()) {
			Target guess = it.next();
			if (guess.guess() && pointsTo(guess, burrow.block, ON_BURROW)) {
				closed(guess, why);
				it.remove();
				changes++;
			}
		}
		recentlyGone.put(key(burrow.block), now);
		dugOut.put(key(burrow.block), now);
	}

	/**
	 * A dig line's place in its chain ("(n/m)"): the next guess (the arrow that comes now, or a spade use before the next dig) is step n + 1, as
	 * SBO reads it; after the chain's last dig nothing is.
	 */
	void chainDug(int step, int max, long now) {
		awaitedSince = step < max ? now : -1;
		arrowAwaitedSince = awaitedSince;
		if (step < max) {
			nextStep = step + 1;
			nextMax = max;
			nextStepAt = now;
		} else {
			nextStepAt = -1;
		}
	}

	/** Gives a new guess (or the burrow it is) its place in the chain: an arrow read within {@link #ARROW_LINK_MILLIS} of the dig, or a spade use. */
	private void stepOf(Target target, String source, long now) {
		if (target.chainMax > 0 || nextStepAt < 0) {
			return;
		}
		if ("arrow".equals(source) && now - nextStepAt <= ARROW_LINK_MILLIS || "spade".equals(source)) {
			target.chainStep = nextStep;
			target.chainMax = nextMax;
		}
	}

	/**
	 * A guess became a burrow: the burrow keeps the guess's place in the chain, and the player's click on its block (the line of that click often
	 * comes after the particles; SBO keeps the place clicked, not the marker). A click on another block of the guess stays with the guess.
	 */
	private void became(Target guess, Target burrow) {
		burrow.fromGuess = guess.id;
		if (clicked == guess && same(clickedBlock, burrow.block)) {
			clicked = burrow;
		}
		if (burrow.chainMax == 0 && guess.chainMax > 0) {
			burrow.chainStep = guess.chainStep;
			burrow.chainMax = guess.chainMax;
		}
	}

	/**
	 * SBO's counter of a burrow (2026-12-01, audit "diana-burrow-removal", section 8): how often it was dug out of the digs it needs, {dug,
	 * needed}. Only a Mob or Treasure burrow has one (a Start goes at its one dig, a guess is no burrow yet): it needs two digs (the mob or the
	 * treasure, then the burrow), a treasure burrow that ends its chain one; it counts one after the mob or treasure line and goes with the burrow at
	 * its dig line.
	 *
	 * @return the counter, or null for a target without one
	 */
	static int[] counter(Target target) {
		if (target.kind != Kind.MOB && target.kind != Kind.TREASURE) {
			return null;
		}
		boolean chainEnd = target.kind == Kind.TREASURE && target.chainMax > 0 && target.chainStep == target.chainMax;
		return new int[] {target.dugOnce ? 1 : 0, chainEnd ? 1 : 2};
	}

	/** "Poof! You have cleared your griffin burrows!" (Diana's own reset): every target goes. */
	void cleared() {
		for (Target target : targets) {
			closed(target, "cleared");
		}
		if (!targets.isEmpty()) {
			changes++;
		}
		targets.clear();
		newestGuess = null;
		awaitedSince = -1;
		arrowAwaitedSince = -1;
		clicked = null;
		nextStepAt = -1;
	}

	/**
	 * Every tick: empty guesses go, and every target after {@link #TARGET_MILLIS}. A burrow whose particles stopped stays: only the game's lines
	 * and smoke take burrows away, as in SBO (also for the one just clicked: its particles stop while its mob is out, 7 to 15 s for a rare one).
	 * Without the spade in hand no particles come, so no guess counts as empty then.
	 *
	 * @param heldMillis how long the player holds a spade now, or -1
	 */
	void tick(double[] player, long now, long heldMillis) {
		boolean held = heldMillis >= HELD_MILLIS;
		Iterator<Target> it = targets.iterator();
		while (it.hasNext()) {
			Target target = it.next();
			boolean old = now - target.createdAt > TARGET_MILLIS;
			boolean gone = old;
			if (!old && target.guess() && !target.candidates.isEmpty()) {
				gone = stepCandidates(target, player, now, held);
			} else if (!old && target.guess()) {
				double distance = Math.hypot(target.block[0] + 0.5 - player[0], target.block[2] + 0.5 - player[2]);
				boolean watched = distance <= REACHED || held && !target.stretch() && distance <= PARTICLE_RANGE;
				// a guess just clicked waits for the game's answer: its line or the smoke puff
				if (watched && !awaitsAnswer(target, target.block, now)) {
					if (target.reachedSince < 0) {
						target.reachedSince = now;
					}
				} else {
					target.reachedSince = -1;
				}
				gone = target.reachedSince >= 0 && now - target.reachedSince >= EMPTY_MILLIS;
			}
			if (gone) {
				closed(target, old ? "old" : "empty");
				it.remove();
				changes++;
			}
		}
		recentlyGone.values().removeIf(at -> now - at > RECENTLY_GONE_MILLIS);
		dugOut.values().removeIf(at -> now - at > NOT_AGAIN_MILLIS);
	}

	private boolean awaitsAnswer(Target guess, int[] block, long now) {
		return guess == clicked && same(block, clickedBlock) && now - clickedAt < EMPTY_MILLIS;
	}

	private boolean nearClicked(double[] player) {
		return Math.sqrt(square(clickedBlock[0] - player[0]) + square(clickedBlock[1] - player[1]) + square(clickedBlock[2] - player[2])) <= LINE_REACH;
	}

	/**
	 * An unsure guess's candidates: one watched a while without a burrow showing (stood at, or within the particles' range with the spade held) is
	 * empty and goes; when the main one goes, the next best becomes it, as the other mods step through an arrow's blocks.
	 *
	 * @return whether no candidate is left
	 */
	private boolean stepCandidates(Target guess, double[] player, long now, boolean held) {
		boolean mainGone = false;
		Iterator<Candidate> it = guess.candidates.iterator();
		boolean first = true;
		while (it.hasNext()) {
			Candidate candidate = it.next();
			double distance = Math.hypot(candidate.block[0] + 0.5 - player[0], candidate.block[2] + 0.5 - player[2]);
			if ((distance <= REACHED || held && distance <= PARTICLE_RANGE) && !awaitsAnswer(guess, candidate.block, now)) {
				if (candidate.watchedSince < 0) {
					candidate.watchedSince = now;
				}
			} else {
				candidate.watchedSince = -1;
			}
			if (candidate.watchedSince >= 0 && now - candidate.watchedSince >= EMPTY_MILLIS) {
				it.remove();
				guess.emptied.add(key(candidate.block));
				mainGone |= first;
				changes++;
			}
			first = false;
		}
		if (guess.candidates.isEmpty()) {
			return true;
		}
		if (mainGone) {
			guess.block = guess.candidates.getFirst().block;
		}
		return false;
	}

	/** @return the open target nearest the player, or null */
	Target nearest(double[] player) {
		return nearest(player, false);
	}

	private Target nearest(double[] player, boolean guessesOnly) {
		Target best = null;
		double bestDistance = Double.MAX_VALUE;
		for (Target target : targets) {
			if (guessesOnly && !target.guess()) {
				continue;
			}
			double distance = Math.hypot(target.block[0] + 0.5 - player[0], target.block[2] + 0.5 - player[2]);
			if (distance < bestDistance) {
				bestDistance = distance;
				best = target;
			}
		}
		return best;
	}

	private int burrows() {
		int count = 0;
		for (Target target : targets) {
			if (!target.guess()) {
				count++;
			}
		}
		return count;
	}

	/** Takes every guess away (the guess turned off); the burrows stay. */
	void clearGuesses() {
		if (targets.removeIf(target -> {
			closed(target, "off");
			return target.guess();
		})) {
			changes++;
		}
	}

	/** The ritual ended (or Diana was turned off): nothing stays. */
	void clear() {
		if (!targets.isEmpty()) {
			changes++;
		}
		for (Target target : targets) {
			closed(target, "left");
		}
		targets.clear();
		newestGuess = null;
		awaitedSince = -1;
		arrowAwaitedSince = -1;
		recentlyGone.clear();
		dugOut.clear();
		clicked = null;
		nextStepAt = -1;
	}

	/** @return the burrow on exactly this block, or null */
	private Target burrowOn(int[] block) {
		for (Target target : targets) {
			if (!target.guess() && same(target.block, block)) {
				return target;
			}
		}
		return null;
	}

	private Target burrowNear(int[] block, double within) {
		Target best = null;
		double bestDistance = within;
		for (Target target : targets) {
			double distance = flat(target.block, block);
			if (!target.guess() && distance <= bestDistance) {
				bestDistance = distance;
				best = target;
			}
		}
		return best;
	}

	/** Takes away the guess of a spade use or an arrow, if it shows: its terrain loaded with no block for it, so nothing stands (2026-11-28). */
	void drop(String source, long use) {
		Target target = find(source, use);
		arrowRead(source, target);
		if (target != null) {
			closed(target, "dropped");
			remove(target);
		}
	}

	private void remove(Target target) {
		if (targets.remove(target)) {
			changes++;
		}
	}

	private static boolean same(int[] a, int[] b) {
		return a[0] == b[0] && a[1] == b[1] && a[2] == b[2];
	}

	private static double square(double value) {
		return value * value;
	}

	private static double flat(int[] a, int[] b) {
		return Math.hypot(a[0] - b[0], a[2] - b[2]);
	}

	private static long key(int[] block) {
		return ((long) block[0] & 0x3FFFFFFL) << 38 | ((long) block[2] & 0x3FFFFFFL) << 12 | (long) block[1] & 0xFFFL;
	}
}
