package dev.tim1337.lumio.skyblock.dungeon;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntSet;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The blood room's mobs on their way. The server keeps each mob's skull on an armor stand until the Watcher sends it: he comes to the stand (or
 * the stand is put down at him), and it flies out from there in a straight line; the mob appears where it stops, a fixed distance from where it
 * rested, a fixed number of server ticks after its first move, farther and later in the first wave (before "Let's see how you can handle this.")
 * than after it. The same stand can be sent again for a later mob.
 * <p>
 * So a stand is followed as a row of flights: a jump (the server putting the stand somewhere else) ends a flight and starts the next one at the
 * new place. A flight's way and clock start where the stand rested and at its first move, and nothing moves them later: the Watcher floats along
 * with a skull for its first ticks, which once restarted the flight two to six ticks late (the run of 2026-11-30 22:49). It counts as one of his
 * throws once it rested close to him and has flown away from him; no skull texture is needed. Each flight is followed by the positions the server
 * sends, on the server's ticks, never the client's smoothed place: its way is the sum of all its moves, so the landing gets more exact with every
 * move. A skull that falls behind its usual pace (the server's entity updates coming slower than its tick pings) moves its spawn later by as much.
 * Plain logic, so it is tested without the game.
 */
public final class BloodCamp {
	/**
	 * How far a mob flies before it lands, in blocks: in the first wave and later. These two, the spawn tick 38 with its range 35 to 41 and the first
	 * wave's 40 more ticks are Odin's tuned set (Odin's BloodCamp.kt, BSD-3-Clause, Copyright (c) 2025, odtheking; credited in CREDITS.md).
	 */
	static final double FIRST_WAVE_FLIGHT = 16.1;
	static final double LATER_FLIGHT = 11.9;
	/** The first wave waits this much longer, in server ticks. */
	static final int FIRST_WAVE_WAIT_TICKS = 40;
	/** The spawn tick, counted from a mob's first move: the default and the range the setting allows. */
	public static final int SPAWN_TICK = 38;
	public static final int LEAST_SPAWN_TICK = 35;
	public static final int MOST_SPAWN_TICK = 41;
	/**
	 * How fast a skull flies, in blocks per server tick, in the first wave and later: measured in the run of 2026-11-30 22:49 (0.200 and 0.302 over
	 * 104 and 92 updates of eleven throws). Only used to tell how far a skull fell behind its clock.
	 */
	static final double FIRST_WAVE_PACE = 0.2;
	static final double LATER_PACE = 0.3;
	/** A skull this many ticks behind its pace, or less, is on time: a look a tick or two late is no lag. */
	static final double ON_TIME_TICKS = 2;
	/** A move shorter than this (in blocks) is not a move: the server sends the same place again. */
	private static final double STILL = 1e-4;
	/**
	 * A step longer than this between two looks, in blocks, is no flight but a jump: the server put the stand somewhere else (from the wall to the
	 * Watcher, or back). A thrown skull flies under a block per update; a few updates of lag together stay under this.
	 */
	static final double JUMP_BLOCKS = 3.0;
	/** A flight that rested this close to the Watcher (across, in blocks) when it first moved comes from him. */
	static final double THROWN_FROM_BLOCKS = 5;
	/** A flight from the Watcher counts once it is this much farther from him than where it rested, in blocks across. */
	static final double AWAY_BLOCKS = 0.5;
	/**
	 * Or once it has flown this far from where it rested, in blocks: he often floats a block in front of the skull, so it flies through his place
	 * before it gets farther from him (the run of 2026-11-30 22:49: up to 16 ticks).
	 */
	static final double STRAIGHT_BLOCKS = 2.0;
	/** A skull still there this many ticks after its spawn tick is let go: its stand may be thrown again later. */
	static final int LINGER_TICKS = 100;
	/** A mob that appears this close (across, in blocks) to a skull's last place within {@link #MOB_WAIT_TICKS} of its end is the mob it brought. */
	static final double MOB_NEAR_BLOCKS = 3.0;
	static final int MOB_WAIT_TICKS = 20;
	private static final int MOST_MOBS = 64;
	private static final int MOST_REPORTS = 64;
	private static final int MOST_ENDINGS = 64;
	static final long MILLIS_PER_TICK = 50;

	/**
	 * The player's adjustments: the spawn tick, an offset of the shown time in milliseconds, and the player's ping in milliseconds where the
	 * countdown is shifted by it, 0 otherwise. The default has no offset: the clock is the server's ticks as they reach the client, which is when
	 * the mob shows (the old 40 ms default made every countdown end late).
	 */
	public record Settings(int spawnTick, int offsetMillis, int pingMillis) {
		public static final Settings DEFAULT = new Settings(SPAWN_TICK, 0);

		public Settings(int spawnTick, int offsetMillis) {
			this(spawnTick, offsetMillis, 0);
		}
	}

	/**
	 * What became of one flight, for the debug probe: the stand, which of its flights, its texture, the wave; where and when it started (the server
	 * tick of its first move) and how far from the Watcher; the spawn tick and point predicted; the tick its marker was first on screen (-1:
	 * never); where its skull was last seen and how the flight ended; and the mob that appeared there (tick -1: none seen).
	 */
	public record Report(int id, int flight, String texture, boolean firstWave, long startTick, double startX, double startY, double startZ,
		double startAcross, long predictedTick, double predictedX, double predictedY, double predictedZ, long shownTick, long endTick, double endX,
		double endY, double endZ, String how, long mobTick, double mobX, double mobY, double mobZ) {
		/** @return how many ticks the skull was there past the predicted spawn tick (below 0: gone before it) */
		public long ticksOff() {
			return endTick - predictedTick;
		}

		/** @return how far the skull's last place was from the predicted spawn point, across, in blocks */
		public double blocksOff() {
			return Math.hypot(endX - predictedX, endZ - predictedZ);
		}

		/** @return whether the mob this skull brought was seen appearing */
		public boolean mobSeen() {
			return mobTick >= 0;
		}

		/** @return how many ticks after the predicted spawn tick the mob appeared (below 0: before it) */
		public long spawnTicksOff() {
			return mobTick - predictedTick;
		}

		/** @return how far the mob appeared from the predicted spawn point, across, in blocks */
		public double spawnBlocksOff() {
			return Math.hypot(mobX - predictedX, mobZ - predictedZ);
		}

		/** @return how many ticks before the predicted spawn the marker was first on screen (-1 when it never was) */
		public long markerLeadTicks() {
			return shownTick < 0 ? -1 : predictedTick - shownTick;
		}
	}

	/**
	 * Where a mob lands and when: the stand and which of its flights, the landing, the server tick its mob appears on (with a fraction when the
	 * skull fell behind), the time left in milliseconds at the given tick (below 0 when it is due), the skull's own place now (as the server last
	 * sent it) and how far it moves per server tick, for drawing it a little ahead.
	 */
	public record Landing(int id, int flight, double x, double y, double z, double spawnTick, long millisLeft, double nowX, double nowY, double nowZ,
		double stepX, double stepY, double stepZ) {
	}

	/** A flight that is over, for the debug view: the stand, which of its flights, the server tick and why. */
	public record Ending(int id, int flight, long tick, String how) {
	}

	private static final class Flight {
		final int number;
		final String texture;
		double startX;
		double startY;
		double startZ;
		/** How far from the Watcher (across) it rests; frozen at its first move. */
		double startAcross;
		boolean firstWave;
		long firstMoveTick = -1;
		/** How far its first move took it from where it rested: the server's first update covers some ticks of flight already. */
		double firstStep;
		/** How many server ticks it is behind its pace, past {@link #ON_TIME_TICKS}; never goes down. */
		double behindTicks;
		long lastMoveTick = -1;
		/** Whether it is one of his throws: it rested by him and flew away from him. Until then it has no box. */
		boolean confirmed;
		/** Whether its spawn tick has come: its prediction is kept as it was then, for the report. */
		boolean landed;
		long shownTick = -1;
		long predictedTick;
		double predictedX;
		double predictedY;
		double predictedZ;
		long lastSeenTick;
		double x;
		double y;
		double z;
		double stepX;
		double stepY;
		double stepZ;
		long endTick = -1;
		String how = "";
		long mobTick = -1;
		double mobX;
		double mobY;
		double mobZ;

		Flight(int number, String texture, double x, double y, double z, double across, long tick) {
			this.number = number;
			this.texture = texture;
			this.x = x;
			this.y = y;
			this.z = z;
			lastSeenTick = tick;
			startAt(x, y, z, across);
		}

		void startAt(double atX, double atY, double atZ, double across) {
			startX = atX;
			startY = atY;
			startZ = atZ;
			startAcross = across;
			firstMoveTick = -1;
			lastMoveTick = -1;
			behindTicks = 0;
		}

		boolean flew() {
			return confirmed && firstMoveTick >= 0;
		}

		/** @return how far it is from where it rested, in blocks */
		double flown() {
			double dx = x - startX;
			double dy = y - startY;
			double dz = z - startZ;
			return Math.sqrt(dx * dx + dy * dy + dz * dz);
		}

		/** @return the server tick its mob appears on: its clock from the first move, and as much later as it fell behind */
		double spawnTick(int spawnTick) {
			return firstMoveTick + spawnTick + (firstWave ? FIRST_WAVE_WAIT_TICKS : 0) + behindTicks;
		}
	}

	private final Map<Integer, Flight> flights = new HashMap<>();
	/** How many flights each stand made this run. */
	private final Int2IntOpenHashMap flown = new Int2IntOpenHashMap();
	/** Flights that ended and wait a moment for their mob to appear before they are told. */
	private final List<Flight> ended = new ArrayList<>();
	/** The ids of the flights in {@link #ended}, in the same order. */
	private final List<Integer> endedIds = new ArrayList<>();
	/** What became of the flights told since the last {@link #drainReports}. */
	private final List<Report> reports = new ArrayList<>();
	/** The flights that ended since the last {@link #drainEndings}, with why. */
	private final List<Ending> endings = new ArrayList<>();
	private boolean laterWaves;
	private boolean active;
	private long openedAt = -1;
	private double watcherX = Double.NaN;
	private double watcherZ = Double.NaN;
	private int spawnTick = SPAWN_TICK;

	/** The first Watcher line of the run: mobs are watched, and his move is counted from now. */
	public void opened(long tick) {
		if (openedAt < 0) {
			openedAt = tick;
			active = true;
		}
	}

	/** "Let's see how you can handle this.": mobs from now on fly the shorter way. */
	public void wavesStarted() {
		laterWaves = true;
	}

	/** "That will be enough for now." or "You have proven yourself.": no more mobs come. */
	public void ended() {
		active = false;
		flights.clear();
		flown.clear();
		ended.clear();
		endedIds.clear();
		reports.clear();
	}

	/** @return whether mobs are watched: between the first Watcher line and his last */
	public boolean active() {
		return active;
	}

	/** @return the server tick of the first Watcher line, or -1 */
	public long openedAt() {
		return openedAt;
	}

	public boolean laterWaves() {
		return laterWaves;
	}

	/** Where the Watcher is now (across, as the server last sent it); called each tick before the skulls are looked at. */
	public void watcherAt(double x, double z) {
		watcherX = x;
		watcherZ = z;
	}

	private double across(double x, double z) {
		return Double.isNaN(watcherX) ? Double.MAX_VALUE : Math.hypot(x - watcherX, z - watcherZ);
	}

	/** A skull stand at the place the server last sent for it, with no texture known (tests). */
	public void seen(int id, double x, double y, double z, long tick) {
		seen(id, x, y, z, tick, "");
	}

	/**
	 * A skull stand near the Watcher at the place the server last sent for it. One seen for the first time, or after a jump, rests there until it
	 * moves; its first move starts its clock and its way from where it rested; it is one of his throws once it rested by him and flew away from him.
	 */
	public void seen(int id, double x, double y, double z, long tick, String texture) {
		Flight flight = flights.get(id);
		double across = across(x, z);
		if (flight == null) {
			if (active && flights.size() < MOST_MOBS) {
				flights.put(id, new Flight(next(id), texture, x, y, z, across, tick));
			}
			return;
		}
		double dx = x - flight.x;
		double dy = y - flight.y;
		double dz = z - flight.z;
		double step = dx * dx + dy * dy + dz * dz;
		if (step > JUMP_BLOCKS * JUMP_BLOCKS) {
			// put somewhere else by the server: what flew so far is over, and a new flight may start here
			end(id, flight, "skull jumped away", tick);
			flights.put(id, new Flight(next(id), texture, x, y, z, across, tick));
			return;
		}
		boolean moved = step > STILL * STILL;
		if (!moved) {
			if (flight.firstMoveTick < 0) {
				// still resting: the Watcher may be on his way to it
				flight.startAcross = across;
			} else if (!flight.confirmed && flight.startAcross > THROWN_FROM_BLOCKS) {
				// it moved but did not come from him (brought in from the wall): it rests here now, and may be thrown from here. A throw is never
				// restarted, even where the skull passes right through his place (as it often does: he floats a block in front of it)
				flight.startAt(x, y, z, across);
			}
			flight.lastSeenTick = tick;
			return;
		}
		flight.x = x;
		flight.y = y;
		flight.z = z;
		if (flight.firstMoveTick < 0) {
			// the throw: its clock and its way start here, from where it rested, as far from him as he is now
			flight.firstMoveTick = tick;
			flight.firstWave = !laterWaves;
			flight.startAcross = across(flight.startX, flight.startZ);
			flight.firstStep = flight.flown();
		} else {
			behind(flight, tick);
		}
		long ticks = flight.lastMoveTick < 0 ? 1 : Math.max(1, tick - flight.lastMoveTick);
		flight.stepX = dx / ticks;
		flight.stepY = dy / ticks;
		flight.stepZ = dz / ticks;
		flight.lastMoveTick = tick;
		flight.lastSeenTick = tick;
		if (!flight.confirmed && flight.startAcross <= THROWN_FROM_BLOCKS
			&& (across - flight.startAcross >= AWAY_BLOCKS || flight.flown() >= STRAIGHT_BLOCKS)) {
			flight.confirmed = true;
		}
	}

	/** How far a skull is behind its pace now: it may only push its spawn later, never sooner. */
	private static void behind(Flight flight, long tick) {
		double pace = flight.firstWave ? FIRST_WAVE_PACE : LATER_PACE;
		double late = tick - flight.firstMoveTick - (flight.flown() - flight.firstStep) / pace - ON_TIME_TICKS;
		if (late > flight.behindTicks) {
			flight.behindTicks = late;
		}
	}

	/** The marker of a stand's flight is on screen now: the first time is kept for the debug probe. */
	public void shown(int id, long tick) {
		Flight flight = flights.get(id);
		if (flight != null && flight.shownTick < 0 && flight.flew() && flight.mobTick < 0) {
			flight.shownTick = tick;
		}
	}

	/** Ends the flights whose stand is no longer there: the mob has appeared in its place, or the skull left the Watcher's reach. */
	public void keepOnly(IntSet there, long tick) {
		for (Iterator<Map.Entry<Integer, Flight>> it = flights.entrySet().iterator(); it.hasNext();) {
			Map.Entry<Integer, Flight> entry = it.next();
			if (!there.contains(entry.getKey())) {
				Flight flight = entry.getValue();
				end(entry.getKey(), flight, flight.landed ? "skull gone after its spawn tick" : "skull gone before its spawn tick", tick);
				it.remove();
			}
		}
	}

	/** A mob (not a stand) just appeared at this place: when a skull ended there a moment ago, or is about to, it is the mob it brought. */
	public boolean mobAppeared(double x, double y, double z, long tick) {
		Flight best = null;
		double bestDistance = MOB_NEAR_BLOCKS;
		for (Flight flight : flights.values()) {
			double distance = Math.hypot(x - flight.x, z - flight.z);
			if (flight.flew() && flight.mobTick < 0 && distance <= bestDistance) {
				best = flight;
				bestDistance = distance;
			}
		}
		for (Flight flight : ended) {
			double distance = Math.hypot(x - flight.x, z - flight.z);
			if (flight.mobTick < 0 && tick - flight.endTick <= MOB_WAIT_TICKS && distance <= bestDistance) {
				best = flight;
				bestDistance = distance;
			}
		}
		if (best == null) {
			return false;
		}
		best.mobTick = tick;
		best.mobX = x;
		best.mobY = y;
		best.mobZ = z;
		return true;
	}

	/** A flight is over: one that flew is kept a moment for its mob, then told. */
	private void end(int id, Flight flight, String how, long tick) {
		if (!flight.flew()) {
			return;
		}
		if (endings.size() < MOST_ENDINGS) {
			endings.add(new Ending(id, flight.number, tick, how));
		}
		if (ended.size() >= MOST_REPORTS) {
			return;
		}
		if (!flight.landed) {
			predict(flight, spawnTick);
		}
		flight.endTick = flight.lastSeenTick;
		flight.how = how;
		ended.add(flight);
		endedIds.add(id);
	}

	/** Works out a flight's spawn tick and point from its way so far. */
	private static void predict(Flight flight, int spawnTick) {
		double dx = flight.x - flight.startX;
		double dy = flight.y - flight.startY;
		double dz = flight.z - flight.startZ;
		double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
		double reach = length < STILL ? 0 : (flight.firstWave ? FIRST_WAVE_FLIGHT : LATER_FLIGHT) / length;
		flight.predictedTick = Math.round(flight.spawnTick(spawnTick));
		flight.predictedX = flight.startX + dx * reach;
		flight.predictedY = flight.startY + dy * reach;
		flight.predictedZ = flight.startZ + dz * reach;
	}

	/** @return what became of the flights told since the last call (those whose mob appeared, or whose wait for it is over); the list is emptied */
	public List<Report> drainReports(long tick) {
		for (int i = 0; i < ended.size();) {
			Flight flight = ended.get(i);
			if (flight.mobTick >= 0 || tick - flight.endTick > MOB_WAIT_TICKS) {
				reports.add(report(endedIds.get(i), flight));
				ended.remove(i);
				endedIds.remove(i);
			} else {
				i++;
			}
		}
		if (reports.isEmpty()) {
			return List.of();
		}
		List<Report> out = List.copyOf(reports);
		reports.clear();
		return out;
	}

	/** @return the flights that ended since the last call, with why (for the debug view); the list is emptied */
	public List<Ending> drainEndings() {
		if (endings.isEmpty()) {
			return List.of();
		}
		List<Ending> out = List.copyOf(endings);
		endings.clear();
		return out;
	}

	private static Report report(int id, Flight flight) {
		return new Report(id, flight.number, flight.texture, flight.firstWave, flight.firstMoveTick, flight.startX, flight.startY, flight.startZ,
			flight.startAcross, flight.predictedTick, flight.predictedX, flight.predictedY, flight.predictedZ, flight.shownTick, flight.endTick,
			flight.x, flight.y, flight.z, flight.how, flight.mobTick, flight.mobX, flight.mobY, flight.mobZ);
	}

	/**
	 * @return where the flying mobs land and when: every flight known to be his, from its first move until its mob has appeared (also past its
	 *         spawn tick while its skull is still there); one not known to be his, or not moved yet, is left out
	 */
	public List<Landing> landings(long tick, Settings settings) {
		List<Landing> landings = new ArrayList<>(flights.size());
		for (Map.Entry<Integer, Flight> entry : flights.entrySet()) {
			Flight flight = entry.getValue();
			if (!flight.flew() || flight.mobTick >= 0) {
				continue;
			}
			// the way: every move since it started, added up, which is where it is now from where it started
			double dx = flight.x - flight.startX;
			double dy = flight.y - flight.startY;
			double dz = flight.z - flight.startZ;
			double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (length < STILL) {
				continue;
			}
			double reach = (flight.firstWave ? FIRST_WAVE_FLIGHT : LATER_FLIGHT) / length;
			double spawnAt = flight.spawnTick(settings.spawnTick());
			landings.add(new Landing(entry.getKey(), flight.number, flight.startX + dx * reach, flight.startY + dy * reach, flight.startZ + dz * reach,
				spawnAt, millisLeft(spawnAt, tick, 0, settings), flight.x, flight.y, flight.z, flight.stepX, flight.stepY, flight.stepZ));
		}
		return landings;
	}

	/**
	 * @return the milliseconds left until a spawn tick: the server ticks still to come, less the time since the last one came (at most a tick, so a
	 *         late tick holds the countdown rather than letting it run past the server), shifted by the player's offset and ping
	 */
	public static long millisLeft(double spawnTick, long tick, long millisSinceTick, Settings settings) {
		double ticks = spawnTick - tick;
		return Math.round(ticks * MILLIS_PER_TICK) - Math.min(MILLIS_PER_TICK, Math.max(0, millisSinceTick)) + settings.offsetMillis()
			- settings.pingMillis();
	}

	/** How close a mob's spawn is: more than 1.5 s away, 0.5 s to 1.5 s, or less than 0.5 s. */
	public enum Urgency { CALM, SOON, NOW }

	private static final long CALM_ABOVE_MILLIS = 1500;
	private static final long NOW_BELOW_MILLIS = 500;
	private static final long MILLIS_PER_SECOND = 1000;
	private static final long MILLIS_PER_TENTH = 100;
	private static final long TENTHS = 10;

	/** @return how close a spawn is by the time left on its countdown */
	public static Urgency urgency(long millisLeft) {
		return millisLeft > CALM_ABOVE_MILLIS ? Urgency.CALM : millisLeft >= NOW_BELOW_MILLIS ? Urgency.SOON : Urgency.NOW;
	}

	/** @return a mob's countdown as shown, in tenths of a second: "1.4s"; never below "0.0s" */
	public static String countdownText(long millisLeft) {
		long shown = Math.max(0, millisLeft);
		return shown / MILLIS_PER_SECOND + "." + shown / MILLIS_PER_TENTH % TENTHS + "s";
	}

	/** @return the shortest countdown of the mobs in flight, or {@link Long#MAX_VALUE} without one: what the "Kill mobs" title goes by */
	public static long soonest(List<Landing> landings) {
		long soonest = Long.MAX_VALUE;
		for (Landing each : landings) {
			soonest = Math.min(soonest, each.millisLeft());
		}
		return soonest;
	}

	/** A stand died: its flight is over and told. */
	public void died(int id, long tick) {
		Flight flight = flights.remove(id);
		if (flight != null) {
			end(id, flight, "died", tick);
		}
	}

	/**
	 * Notes the flights whose spawn tick has come (their prediction is kept as it was then, for the report; the marker stays until the mob is
	 * there), and lets go of a skull that stays long past it: it is told and may start a new flight from where it stands. Called every tick before
	 * {@link #landings}.
	 */
	public void settle(long tick, Settings settings) {
		spawnTick = settings.spawnTick();
		for (Map.Entry<Integer, Flight> entry : flights.entrySet()) {
			Flight flight = entry.getValue();
			if (flight.flew() && !flight.landed && tick >= flight.spawnTick(settings.spawnTick())) {
				predict(flight, settings.spawnTick());
				flight.landed = true;
			} else if (flight.landed && tick - flight.predictedTick > LINGER_TICKS) {
				end(entry.getKey(), flight, "skull still there", tick);
				entry.setValue(new Flight(next(entry.getKey()), flight.texture, flight.x, flight.y, flight.z, across(flight.x, flight.z), tick));
			}
		}
	}

	/** @return the number of a stand's next flight; a stand that comes back (it left the Watcher's reach) goes on counting */
	private int next(int id) {
		int number = flown.getOrDefault(id, 0) + 1;
		if (flown.size() < MOST_MOBS * 4 || flown.containsKey(id)) {
			flown.put(id, number);
		}
		return number;
	}

	/** @return how many mobs are followed now: on one of his throws, not landed or dead */
	public int tracked() {
		int flying = 0;
		for (Flight flight : flights.values()) {
			flying += flight.flew() && !flight.landed ? 1 : 0;
		}
		return flying;
	}

	/** @return how many skull stands near the Watcher wait away from him (by the walls), for the debug log */
	public int waiting() {
		int waiting = 0;
		for (Flight flight : flights.values()) {
			waiting += !flight.confirmed && flight.startAcross > THROWN_FROM_BLOCKS ? 1 : 0;
		}
		return waiting;
	}

	/** The run ended or the world changed: nothing is known any more. */
	public void reset() {
		flights.clear();
		flown.clear();
		ended.clear();
		endedIds.clear();
		reports.clear();
		endings.clear();
		laterWaves = false;
		active = false;
		openedAt = -1;
		watcherX = Double.NaN;
		watcherZ = Double.NaN;
	}
}
