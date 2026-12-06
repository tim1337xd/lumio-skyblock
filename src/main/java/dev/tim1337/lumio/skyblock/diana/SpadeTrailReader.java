package dev.tim1337.lumio.skyblock.diana;

import java.util.List;

/**
 * Reads the Ancestral Spade's trail into a burrow guess (2026-11-28; taken out of {@link DianaGuessFeature} on 2026-12-01 so recorded uses can be
 * played through it): a right-click notes where the player looks, the trail's first point one block ahead of the eyes starts the curve
 * ({@link SpadeCurve}), every next point refines it. From the third point the curve places the burrow, the nearest block that can hold one; with two
 * points the blocks it allows ({@link BurrowCandidates}), ordered by the notes ({@link TrailNotes}); a three-point trail that stops gets the short
 * search. Since 2026-12-01 (audit "diana-burrow-removal", section 9) a block the points fit exactly comes first ({@link SpadeExact}, SBO's
 * method), and a use never shows nothing while its trail leads into the Hub: where nothing fits and no block can hold a burrow, its best estimate
 * shows, marked rough. Plain logic, tested without the game.
 */
final class SpadeTrailReader {
	/** A click waits this long for its trail's first point; a trail with no new point for this long has ended (the points come every 0.1 s; SBO waits 0.3 s). */
	static final long FIRST_POINT_MILLIS = 3_000L;
	static final long TRAIL_GAP_MILLIS = 400L;
	/** The first point lies near one block ahead of the eyes at the click; the next ones close to the one before (never at the same place, the game repeats them). */
	static final double FIRST_NEAR = 2.5;
	static final double NEXT_NEAR = 3.0;
	static final double SAME_POINT = 0.01;
	/**
	 * A point after which the fit scores worse than this does not belong to the trail and is left out: the Alpha uses fit below 1.4, the spoiled
	 * ones scored thousands from their third point on.
	 */
	static final double OUTLIER_SCORE = 25.0;
	/** Where a burrow block can lie around the curve's end, to find the grass block it is. */
	static final int SNAP_SIDE = 2;
	static final int SNAP_UP = 2;
	/** The note at each trail point: heard at the point's block (its middle, so within this far) at most this long before the point. */
	static final double NOTE_NEAR = 1.5;
	static final long NOTE_MILLIS = 300L;
	static final int MOST_NOTES = 16;
	/** A line's ends lie no lower than this. */
	static final int BURROW_LOWEST = 51;
	/** The clicks kept while no trail has begun: their trail's first point lies this near one block ahead of the eyes (rounding; else not told). */
	static final int MOST_CLICKS = 8;
	static final double OWN_FIRST_POINT = 0.002;
	/** The clicks' looks are tried on a trail whose first point does not tell its look only for this many points (two or three were enough). */
	static final int LOOK_POINTS = 6;
	private static final double SAME_LOOK = 0.0000001;
	/** Where nothing near a trail's end can hold a burrow: the nearest block that can, this far around it. */
	static final int WIDE_SIDE = 10;
	static final int WIDE_UP_DOWN = 10;

	/** What the reader knows of the world: whether a block's place is known (loaded, or on the Hub's list), and whether it can hold a burrow. */
	interface World {
		boolean known(int x, int y, int z);

		/** @return whether the block can hold a burrow and lies inside the Hub */
		boolean burrowable(int x, int y, int z);

		/** @return whether a place lies inside the Hub */
		boolean inHub(double x, double z);

		/** @return whether a burrow can be there at all: in the Hub at a height burrows lie at, and a known column has ground a burrow can be on */
		default boolean possible(int x, int y, int z) {
			return inHub(x, z) && (!known(x, y, z) || burrowable(x, y, z));
		}
	}

	/** Where the guesses go. */
	interface Guesses {
		/**
		 * A guess of a use: its block, and for an unsure one the stretch's ends and the blocks it can be (empty for a sure one); rough when it is only
		 * the best estimate (nothing fits exactly and no block near the curve's end can hold a burrow, or its terrain is not known).
		 */
		void show(long use, int[] block, int[] near, int[] far, List<int[]> candidates, double score, int points, boolean rough);

		/** A guess shown as a line while its terrain is not known: placed again once it is ({@link #placeUnsure}). */
		void waitForTerrain(long use, SpadeCurve curve, int firstNote, int secondNote);

		/** A use with nothing to show (any line it had goes too). */
		void nothing(long use);

		/** A use whose trail ended without any block a burrow can be on: the player is told to use the spade again, at the trail's last point. */
		default void failed(long use, double x, double y, double z) {
		}
	}

	/**
	 * The looks of the last ticks a click may have been drawn with: the server can be a few ticks behind a turning player (2026-12-04 17:04:55: the look of two
	 * ticks before the click, which then was neither its own nor the last tick's; only two of 13 points counted and a guess stood in the farm).
	 */
	static final int MOST_LOOKS_BEFORE = 6;
	/** At most this many looks are tried on a trail, the likeliest: the first point then lies one block ahead of the eyes' height. */
	static final int MOST_LOOKS = 12;
	private static final double ASIDE_WEIGHT = 0.1;

	/** A right-click with the spade that may have begun a trail: where from, where to (and where to in the ticks before, the latest first), when. */
	private record Click(double[] eyes, double[] look, List<double[]> before, long at) {
		/** @return whether a point lies one block from the eyes, whatever the look: then it tells the look the trail is drawn with */
		boolean oneAhead(double x, double y, double z) {
			return Math.abs(Math.sqrt(square(eyes[0] - x) + square(eyes[1] - y) + square(eyes[2] - z)) - 1.0) < SpadeExact.EYE_ERROR;
		}

		/** @return how far a point is from one block ahead of the eyes */
		double off(double x, double y, double z) {
			return Math.sqrt(square(eyes[0] + look[0] - x) + square(eyes[1] + look[1] - y) + square(eyes[2] + look[2] - z));
		}
	}

	/**
	 * What happened to a use, for the debug tools and the replay: "first" (its trail began), "outlier", "no block", "no candidates", "no line",
	 * "short outlier", "rough" (its best estimate shown), "out of the Hub".
	 */
	interface Trace {
		void step(long use, String what);
	}

	private final World world;
	private final Guesses guesses;
	private final double fits;
	private Trace trace = (use, what) -> {
	};
	private SpadeCurve curve;
	private long curveLast;
	/** The clicks since the last trail began, oldest first (2026-12-02: a second click before the trail took the first one's place, see {@link #begins}). */
	private final java.util.ArrayDeque<Click> clicks = new java.util.ArrayDeque<>();
	/** The looks of the last ticks, the latest first: what the server knows when the player clicks while turning. */
	private final java.util.ArrayDeque<double[]> sentLooks = new java.util.ArrayDeque<>();
	/**
	 * The looks the present trail may have been drawn with, where its first point does not tell; empty when it does. A stray trail begins near none of
	 * the clicks (a teleport the client did not know of yet): it shows only a block its points fit.
	 */
	private List<double[]> looks = List.of();
	private boolean stray;
	/** The block the present trail fits exactly, or null: kept while its next points fit it too, whatever the world shows there meanwhile. */
	private int[] exactBlock;
	private long uses;
	private final double[][] notes = new double[MOST_NOTES][5];
	private int nextNote;
	private final int[] curveNotes = {-1, -1};
	/** The third point of a trail that may be a short one, until the trail has stopped. */
	private double[] shortThird;
	/** The latest use that showed a guess, and the latest whose end was looked at. */
	private long shownUse = -1;
	private long endedUse;

	SpadeTrailReader(World world, Guesses guesses) {
		this(world, guesses, SpadeExact.FITS);
	}

	/** @param fits how far the points may be from a block's curve ({@link SpadeExact#FITS}; the tests allow for the recordings' rounding) */
	SpadeTrailReader(World world, Guesses guesses, double fits) {
		this.world = world;
		this.guesses = guesses;
		this.fits = fits;
	}

	void trace(Trace trace) {
		this.trace = trace;
	}

	/** @return the number of the latest use whose trail began */
	long uses() {
		return uses;
	}

	/** @return the trail being read, or null */
	SpadeCurve curve() {
		return curve;
	}

	long curveLast() {
		return curveLast;
	}

	/** Every tick: where the player looks. */
	void looked(double[] look) {
		sentLooks.addFirst(look);
		if (sentLooks.size() > MOST_LOOKS_BEFORE) {
			sentLooks.removeLast();
		}
	}

	/** A right-click with a spade: only where the player looks is noted. */
	void used(double[] eyes, double[] look, long now) {
		clicks.addLast(new Click(eyes, look, List.copyOf(sentLooks), now));
		if (clicks.size() > MOST_CLICKS) {
			clicks.removeFirst();
		}
	}

	/**
	 * Which click a trail's first point belongs to: the latest one it lies exactly one block ahead of. The game may have taken an earlier click than the
	 * last (2026-12-02, 21:45:18: two clicks 0.3 s apart from different places; read with the second one's look the trail led into the void). Else the
	 * click it lies nearest to one block ahead of, when it is near one (the game's look can be a little off the client's).
	 */
	private Click begins(double x, double y, double z, long now) {
		clicks.removeIf(click -> now - click.at() > FIRST_POINT_MILLIS);
		for (java.util.Iterator<Click> it = clicks.descendingIterator(); it.hasNext();) {
			Click click = it.next();
			if (click.off(x, y, z) <= OWN_FIRST_POINT) {
				return click;
			}
		}
		Click nearest = null;
		double best = FIRST_NEAR;
		for (Click click : clicks) {
			if (click.off(x, y, z) <= best) {
				best = click.off(x, y, z);
				nearest = click;
			}
		}
		return nearest;
	}

	/** A harp note from the server: the note at each trail point comes a moment before it. */
	void note(double x, double y, double z, float pitch, long now) {
		double[] note = notes[nextNote];
		note[0] = x;
		note[1] = y;
		note[2] = z;
		note[3] = TrailNotes.note(pitch);
		note[4] = now;
		nextNote = (nextNote + 1) % notes.length;
	}

	/** A point of a spade trail: the trail still coming takes it first; else it may be the first point of the trail of the last click. */
	void point(double x, double y, double z, long now) {
		if (curve != null && now - curveLast < TRAIL_GAP_MILLIS) {
			double distance = Math.sqrt(square(x - curve.lastX()) + square(y - curve.lastY()) + square(z - curve.lastZ()));
			if (distance <= NEXT_NEAR && distance >= SAME_POINT) {
				curveLast = now;
				take(x, y, z, now);
				return;
			}
		}
		Click click = begins(x, y, z, now);
		stray = click == null;
		if (stray) {
			if (clicks.isEmpty() || curve != null && now - curveLast < TRAIL_GAP_MILLIS) {
				stray = false;
				return;
			}
			click = clicks.getLast();
		}
		looks = click.oneAhead(x, y, z) ? List.of() : looks(clicks, x, y, z);
		curve = new SpadeCurve(click.eyes()[0], click.eyes()[1], click.eyes()[2], click.look()[0], click.look()[1], click.look()[2]);
		curveLast = now;
		if (!stray) {
			clicks.clear();
		}
		exactBlock = null;
		uses++;
		trace.step(uses, "first");
		curve.add(x, y, z);
		curveNotes[0] = noteAt(x, y, z, now);
		curveNotes[1] = -1;
		shortThird = null;
	}

	/**
	 * @return the different looks of the clicks, each with the one of the tick before it, the latest first; then those of the ticks before that, the likeliest
	 *         first: from the trail's first point back along the look is where the server had the eyes, mostly at the client's height
	 */
	private static List<double[]> looks(java.util.Deque<Click> clicks, double x, double y, double z) {
		List<double[]> looks = new java.util.ArrayList<>();
		for (java.util.Iterator<Click> it = clicks.descendingIterator(); it.hasNext();) {
			Click click = it.next();
			addNew(looks, click.look());
			addNew(looks, click.before().isEmpty() ? null : click.before().getFirst());
		}
		List<double[]> earlier = new java.util.ArrayList<>();
		java.util.Map<double[], Double> off = new java.util.IdentityHashMap<>();
		for (Click click : clicks) {
			for (double[] look : click.before()) {
				int known = earlier.size();
				addNew(earlier, look);
				if (earlier.size() > known) {
					off.put(look, Math.abs(y - look[1] - click.eyes()[1])
						+ ASIDE_WEIGHT * Math.sqrt(square(x - look[0] - click.eyes()[0]) + square(z - look[2] - click.eyes()[2])));
				}
			}
		}
		earlier.sort(java.util.Comparator.comparingDouble(off::get));
		for (double[] look : earlier) {
			if (looks.size() >= MOST_LOOKS) {
				break;
			}
			addNew(looks, look);
		}
		return looks;
	}

	private static void addNew(List<double[]> looks, double[] look) {
		if (look == null) {
			return;
		}
		for (double[] known : looks) {
			if (Math.abs(known[0] - look[0]) + Math.abs(known[1] - look[1]) + Math.abs(known[2] - look[2]) < SAME_LOOK) {
				return;
			}
		}
		looks.add(look);
	}

	/**
	 * Where the first point does not tell the look the trail is drawn with (the server had the player at another place, or turned otherwise): the click's
	 * look, or one of the ticks before, that fits a block exactly (all such trails recorded had one).
	 *
	 * @return whether the look is known now; the trail goes on with it
	 */
	private boolean findLook() {
		if (curve.size() > LOOK_POINTS) {
			return false;
		}
		for (double[] look : looks) {
			SpadeExact.Fit fit = SpadeExact.solve(curve.points(), look, SpadeExact.ends(curve.points(), look), holds, fits);
			if (fit != null && fit.exact()) {
				foundLook(look, fit.block());
				return true;
			}
		}
		return false;
	}

	private void foundLook(double[] look, int[] block) {
		double[] first = curve.first();
		SpadeCurve known = new SpadeCurve(first[0] - look[0], first[1] - look[1], first[2] - look[2], look[0], look[1], look[2]);
		for (double[] point : curve.points()) {
			known.add(point[0], point[1], point[2]);
		}
		curve = known;
		exactBlock = block;
		if (stray) {
			stray = false;
			clicks.clear();
		}
	}

	/**
	 * Adds a point to the trail and shows what it now says: a block the points fit exactly (SBO's way, {@link SpadeExact}) first, else the curve's
	 * place; a point that spoils the fit is left out.
	 */
	private void take(double x, double y, double z, long now) {
		if (!curve.add(x, y, z)) {
			return;
		}
		if (exactBlock != null) {
			double error = SpadeExact.error(curve.points(), look(curve), exactBlock);
			if (error <= fits) {
				show(uses, exactBlock, null, null, List.of(), error, curve.size(), false);
				return;
			}
		}
		if (!looks.isEmpty()) {
			if (findLook()) {
				trace.step(uses, "look found");
				show(uses, exactBlock, null, null, List.of(), 0, curve.size(), false);
				return;
			}
			if (stray) {
				return;
			}
		}
		SpadeCurve.Place place = curve.place();
		List<double[]> ends = ends(curve, place);
		SpadeExact.Fit fit = SpadeExact.solve(curve.points(), look(curve), ends, holds, fits);
		if (fit != null && fit.exact()) {
			exactBlock = fit.block();
			show(uses, fit.block(), null, null, List.of(), fit.error(), curve.size(), false);
			return;
		}
		if (place != null) {
			if (place.score() > OUTLIER_SCORE) {
				// a third point the usual search cannot place may end a short trail: kept, tried once the trail has stopped
				if (curve.size() == SpadeCurve.SHORT_POINTS) {
					shortThird = new double[] {x, y, z};
				}
				curve.removeLast();
				trace.step(uses, "outlier");
				return;
			}
			int[] block = snap(place.block());
			if (block == null) {
				trace.step(uses, "no block");
				rough(curve, uses, ends, false);
				return;
			}
			show(uses, block, null, null, List.of(), place.score(), place.points(), false);
			return;
		}
		if (curve.size() == 2) {
			curveNotes[1] = noteAt(x, y, z, now);
		}
		placeUnsure(curve, uses, curveNotes[0], curveNotes[1]);
	}

	/**
	 * A trail that does not pin the burrow down yet: the blocks around the places it allows that can hold a burrow, best first (2026-11-28); a line
	 * over the stretch while its terrain is not known, placed once it is; else the best estimate, rough (never nothing, as SBO).
	 */
	void placeUnsure(SpadeCurve trail, long use, int firstNote, int secondNote) {
		SpadeCurve.Stretch stretch = trail.stretch();
		List<SpadeCurve.Place> places = TrailNotes.order(trail.places(), trail.first(), firstNote, secondNote);
		if (stretch == null || places.isEmpty()) {
			return;
		}
		int[] near = stretch.near().block();
		int[] far = stretch.far().block();
		BurrowCandidates.Found found = BurrowCandidates.find(places, new BurrowCandidates.World() {
			@Override
			public boolean loaded(int x, int y, int z) {
				return world.known(x, y, z);
			}

			@Override
			public boolean burrowable(int x, int y, int z) {
				return world.burrowable(x, y, z);
			}
		}, trail::score);
		if (!found.blocks().isEmpty()) {
			int[] main = found.blocks().getFirst();
			show(use, main, near, far, found.blocks(), trail.score(main), trail.size(), false);
			return;
		}
		if (found.unloaded() && lineAllowed(near, far)) {
			show(use, middle(near, far), near, far, List.of(), stretch.near().score(), trail.size(), false);
			guesses.waitForTerrain(use, trail, firstNote, secondNote);
			return;
		}
		// known, but no block there can hold a burrow (or the line would leave the island): the best estimate instead of nothing
		trace.step(use, found.unloaded() ? "no line" : "no candidates");
		List<double[]> ends = new java.util.ArrayList<>(tops(places));
		ends.addAll(SpadeExact.ends(trail.points(), look(trail)));
		boolean ended = use != uses || endedUse == use;
		if (!rough(trail, use, ends, ended) && ended) {
			trace.step(use, "failed");
			guesses.failed(use, trail.lastX(), trail.lastY(), trail.lastZ());
		}
	}

	/**
	 * Every tick: a trail that stopped after three points whose third the usual search could not place gets the short search (2026-11-28); a trail
	 * that stopped with nothing shown gets its best estimate, rough, or where no block around it can hold a burrow the word to use the spade again.
	 */
	void tick(long now) {
		if (curve == null || stray || now - curveLast <= TRAIL_GAP_MILLIS) {
			return;
		}
		if (shortThird != null) {
			double[] third = shortThird;
			shortThird = null;
			if (curve.size() == SpadeCurve.SHORT_POINTS - 1) {
				shortTrail(third);
			}
		}
		if (endedUse != uses) {
			endedUse = uses;
			if (shownUse != uses && curve.size() >= 2 && !rough(curve, uses, ends(curve, curve.place()), true)) {
				trace.step(uses, "failed");
				guesses.failed(uses, curve.lastX(), curve.lastY(), curve.lastZ());
			}
		}
	}

	private void shortTrail(double[] third) {
		curve.add(third[0], third[1], third[2]);
		SpadeCurve.Place place = curve.shortPlace();
		if (place != null) {
			SpadeExact.Fit fit = SpadeExact.solve(curve.points(), look(curve), List.of(top(place)), holds, fits);
			if (fit != null && fit.exact()) {
				show(uses, fit.block(), null, null, List.of(), fit.error(), curve.size(), false);
				return;
			}
		}
		if (place == null || place.score() > OUTLIER_SCORE) {
			curve.removeLast();
			trace.step(uses, "short outlier");
			return;
		}
		int[] block = snap(place.block());
		if (block == null) {
			trace.step(uses, "no block");
			rough(curve, uses, List.of(top(place)), false);
			return;
		}
		show(uses, block, null, null, List.of(), place.score(), place.points(), false);
	}

	/**
	 * The best estimate where nothing better shows, marked rough: the block that fits the points best and can hold a burrow (or is not known yet), else
	 * the nearest place the trail allows where a burrow can be, at the trail's end also the nearest block around that can hold one. Never a block
	 * where no burrow can be (2026-12-02: a guess in the void).
	 *
	 * @param wide whether the trail has ended: then the blocks farther around its ends count too
	 * @return whether one showed
	 */
	private boolean rough(SpadeCurve trail, long use, List<double[]> ends, boolean wide) {
		SpadeExact.Fit fit = ends.isEmpty() ? null : SpadeExact.solve(trail.points(), look(trail), ends, holds, fits);
		int[] block = fit != null ? fit.block() : null;
		for (int i = 0; block == null && i < ends.size(); i++) {
			int[] end = block(ends.get(i));
			if (world.possible(end[0], end[1], end[2])) {
				block = end;
			}
		}
		if (block == null && wide) {
			block = around(ends);
		}
		if (block == null) {
			trace.step(use, "no valid block");
			if (shownUse == use) {
				shownUse = -1;
			}
			guesses.nothing(use);
			return false;
		}
		trace.step(use, "rough");
		show(use, block, null, null, List.of(), fit != null ? fit.error() : Double.NaN, trail.size(), true);
		return true;
	}

	private static int[] block(double[] top) {
		return new int[] {(int) Math.floor(top[0]), (int) Math.round(top[1] - 1.0), (int) Math.floor(top[2])};
	}

	/** @return the block that can hold a burrow nearest to one of the ends, or null */
	private int[] around(List<double[]> ends) {
		int[] best = null;
		int bestDistance = Integer.MAX_VALUE;
		for (double[] end : ends) {
			int[] at = block(end);
			for (int dx = -WIDE_SIDE; dx <= WIDE_SIDE; dx++) {
				for (int dz = -WIDE_SIDE; dz <= WIDE_SIDE; dz++) {
					for (int dy = -WIDE_UP_DOWN; dy <= WIDE_UP_DOWN; dy++) {
						int distance = dx * dx + dy * dy + dz * dz;
						if (distance < bestDistance && world.burrowable(at[0] + dx, at[1] + dy, at[2] + dz)) {
							bestDistance = distance;
							best = new int[] {at[0] + dx, at[1] + dy, at[2] + dz};
						}
					}
				}
			}
		}
		return best;
	}

	private void show(long use, int[] block, int[] near, int[] far, List<int[]> candidates, double score, int points, boolean rough) {
		shownUse = use;
		guesses.show(use, block, near, far, candidates, score, points, rough);
	}

	/** Whether a burrow can be on a block as the exact fit asks: one that can hold it, or a possible one whose terrain is not known yet (as SBO). */
	private final SpadeExact.Holds holds = new SpadeExact.Holds() {
		@Override
		public boolean burrow(int x, int y, int z) {
			return world.burrowable(x, y, z) || !world.known(x, y, z) && world.possible(x, y, z);
		}

		@Override
		public boolean possible(int x, int y, int z) {
			return world.possible(x, y, z);
		}
	};

	private static double[] look(SpadeCurve trail) {
		return SpadeExact.look(trail.eyes(), trail.clickLook(), trail.first());
	}

	/** @return where the trail can end: the curve's place (or with two points its places), and the ends SBO's way finds */
	private static List<double[]> ends(SpadeCurve trail, SpadeCurve.Place place) {
		List<double[]> ends = new java.util.ArrayList<>(place != null ? List.of(top(place)) : tops(trail.places()));
		ends.addAll(SpadeExact.ends(trail.points(), look(trail)));
		return ends;
	}

	private static double[] top(SpadeCurve.Place place) {
		return new double[] {place.x(), place.y(), place.z()};
	}

	private static List<double[]> tops(List<SpadeCurve.Place> places) {
		List<double[]> tops = new java.util.ArrayList<>(places.size());
		for (SpadeCurve.Place place : places) {
			tops.add(top(place));
		}
		return tops;
	}

	/** Leaving: no trail is read on. */
	void clear() {
		curve = null;
		clicks.clear();
		exactBlock = null;
		shortThird = null;
		looks = List.of();
		stray = false;
		sentLooks.clear();
	}

	/**
	 * @return whether a stretch may show as a line: both ends inside the Hub and no lower than a burrow can lie; one pointing below the island, into
	 *         the void or out of the Hub never shows, loaded or not (2026-11-28)
	 */
	boolean lineAllowed(int[] near, int[] far) {
		return world.inHub(near[0], near[2]) && world.inHub(far[0], far[2]) && near[1] >= BURROW_LOWEST && far[1] >= BURROW_LOWEST;
	}

	/** @return the note heard at a trail point's block just before it (matched by place, as a note of another trail may be about), or -1 */
	int noteAt(double x, double y, double z, long now) {
		int found = -1;
		double nearest = NOTE_NEAR;
		for (double[] note : notes) {
			double age = now - note[4];
			double distance = Math.sqrt(square(note[0] - x) + square(note[1] - y) + square(note[2] - z));
			if (age >= 0 && age <= NOTE_MILLIS && distance <= nearest) {
				nearest = distance;
				found = (int) note[3];
			}
		}
		return found;
	}

	/**
	 * @return the block that can hold a burrow nearest the curve's end, inside the Hub, or null when there is none near it or its terrain is not
	 *         known: then no marker shows until more of the trail comes (2026-11-28: a marker never stands in the air)
	 */
	int[] snap(int[] end) {
		if (!world.known(end[0], end[1], end[2])) {
			return null;
		}
		int[] best = null;
		int bestDistance = Integer.MAX_VALUE;
		for (int dx = -SNAP_SIDE; dx <= SNAP_SIDE; dx++) {
			for (int dz = -SNAP_SIDE; dz <= SNAP_SIDE; dz++) {
				for (int dy = -SNAP_UP; dy <= SNAP_UP; dy++) {
					int distance = dx * dx + dy * dy + dz * dz;
					if (distance < bestDistance && world.burrowable(end[0] + dx, end[1] + dy, end[2] + dz)) {
						bestDistance = distance;
						best = new int[] {end[0] + dx, end[1] + dy, end[2] + dz};
					}
				}
			}
		}
		return best;
	}

	static int[] middle(int[] near, int[] far) {
		return new int[] {(near[0] + far[0]) / 2, (near[1] + far[1]) / 2, (near[2] + far[2]) / 2};
	}

	private static double square(double value) {
		return value * value;
	}
}
