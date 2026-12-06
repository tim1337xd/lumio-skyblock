package dev.tim1337.lumio.skyblock.dungeon.f7;

import java.util.EnumSet;
import java.util.Set;

/**
 * The five dragons of the Wither King's phase in server ticks: each spawns 100 ticks (5 seconds) after the first of its spawn particles, and a
 * dragon not there 20 ticks after its timer ran out counts as gone, so a stray timer never stays. A spawned dragon is alive until it dies (its
 * health at 0 or its entity gone); meanwhile Ice Spray runs 100 ticks from its latest spray and the player's own arrow hits on it are counted.
 * Plain ticks and counts, tested without the game.
 */
public final class DragonFight {
	/** From the first spawn particle to the dragon. */
	static final long SPAWN_TICKS = 100;
	/** How long after its timer ran out a dragon that did not come counts as gone. */
	static final long LATE_TICKS = 20;
	/** How long Ice Spray slows a dragon. */
	static final long ICE_SPRAY_TICKS = 100;
	public static final long NONE = Long.MIN_VALUE / 2;
	private static final int TICKS_PER_SECOND = 20;
	private static final int TENTHS_PER_SECOND = 10;
	private static final WitherDragon[] ALL = WitherDragon.values();
	private static final int DRAGONS = ALL.length;

	/** The first spawn particle of the spawn on its way, NONE while none is. */
	private final long[] particleTick = new long[DRAGONS];
	/** When the dragon spawned, NONE before. */
	private final long[] spawnedTick = new long[DRAGONS];
	private final boolean[] alive = new boolean[DRAGONS];
	private final long[] iceUntil = new long[DRAGONS];
	private final int[] arrows = new int[DRAGONS];
	private final float[] health = new float[DRAGONS];
	private int spawnsStarted;
	private int killed;
	private long phaseStart = NONE;

	public DragonFight() {
		reset();
	}

	/** Everything back to before the phase: the run ended or the world changed. */
	public void reset() {
		for (int i = 0; i < DRAGONS; i++) {
			particleTick[i] = NONE;
			spawnedTick[i] = NONE;
			alive[i] = false;
			iceUntil[i] = NONE;
			arrows[i] = 0;
			health[i] = 0f;
		}
		spawnsStarted = 0;
		killed = 0;
		phaseStart = NONE;
	}

	/** @return whether this starts the phase: true once, at its first tick */
	public boolean startPhase(long tick) {
		if (phaseStart != NONE) {
			return false;
		}
		phaseStart = tick;
		return true;
	}

	public boolean phaseStarted() {
		return phaseStart != NONE;
	}

	/** @return the ticks since the phase started, or -1 before */
	public long phaseTicks(long tick) {
		return phaseStart == NONE ? -1 : tick - phaseStart;
	}

	/**
	 * A spawn particle of a dragon. Only the first of a spawn starts its timer: the server sends them again and again until the dragon is there.
	 *
	 * @return whether it started a spawn
	 */
	public boolean particle(WitherDragon dragon, long tick) {
		int i = dragon.ordinal();
		expire(i, tick);
		if (alive[i] || particleTick[i] != NONE) {
			return false;
		}
		particleTick[i] = tick;
		spawnsStarted++;
		return true;
	}

	/** Once a tick: drops the timers of dragons that did not come. */
	public void tick(long tick) {
		for (int i = 0; i < DRAGONS; i++) {
			expire(i, tick);
		}
	}

	private void expire(int i, long tick) {
		if (particleTick[i] != NONE && tick > particleTick[i] + SPAWN_TICKS + LATE_TICKS) {
			particleTick[i] = NONE;
		}
	}

	/** @return whether the dragon's spawn timer runs (also in the short time after it ran out, until the dragon comes or counts as gone) */
	public boolean spawning(WitherDragon dragon, long tick) {
		int i = dragon.ordinal();
		return particleTick[i] != NONE && !alive[i] && tick <= particleTick[i] + SPAWN_TICKS + LATE_TICKS;
	}

	/** @return the ticks until the dragon spawns, 0 once its timer ran out, or -1 while it is not spawning */
	public long ticksToSpawn(WitherDragon dragon, long tick) {
		if (!spawning(dragon, tick)) {
			return -1;
		}
		return Math.max(0, particleTick[dragon.ordinal()] + SPAWN_TICKS - tick);
	}

	/** @return the dragons spawning now */
	public Set<WitherDragon> spawningNow(long tick) {
		Set<WitherDragon> now = EnumSet.noneOf(WitherDragon.class);
		for (WitherDragon dragon : ALL) {
			if (spawning(dragon, tick)) {
				now.add(dragon);
			}
		}
		return now;
	}

	/** @return how many spawns started in the phase */
	public int spawnsStarted() {
		return spawnsStarted;
	}

	/**
	 * The dragon is there. Its time counts from when its timer said it would come, or from now when that is earlier or no timer ran (the
	 * particles were missed).
	 */
	public void appeared(WitherDragon dragon, long tick) {
		int i = dragon.ordinal();
		if (alive[i]) {
			return;
		}
		long expected = particleTick[i] == NONE ? NONE : particleTick[i] + SPAWN_TICKS;
		spawnedTick[i] = expected == NONE ? tick : Math.min(expected, tick);
		particleTick[i] = NONE;
		alive[i] = true;
		iceUntil[i] = NONE;
		arrows[i] = 0;
	}

	/** @return the ticks the dragon lived, or -1 when it was not alive */
	public long died(WitherDragon dragon, long tick) {
		int i = dragon.ordinal();
		if (!alive[i]) {
			return -1;
		}
		alive[i] = false;
		iceUntil[i] = NONE;
		killed++;
		return Math.max(0, tick - spawnedTick[i]);
	}

	public boolean alive(WitherDragon dragon) {
		return alive[dragon.ordinal()];
	}

	/** @return how many dragons died in the phase */
	public int killed() {
		return killed;
	}

	public void health(WitherDragon dragon, float value) {
		health[dragon.ordinal()] = value;
	}

	public float health(WitherDragon dragon) {
		return health[dragon.ordinal()];
	}

	/** Ice Spray hit the dragon: it runs again from now, also while an earlier one still ran. */
	public void iceSpray(WitherDragon dragon, long tick) {
		if (alive[dragon.ordinal()]) {
			iceUntil[dragon.ordinal()] = tick + ICE_SPRAY_TICKS;
		}
	}

	/** @return the ticks left of the dragon's Ice Spray, or -1 while none runs */
	public long iceSprayLeft(WitherDragon dragon, long tick) {
		long until = iceUntil[dragon.ordinal()];
		return until == NONE || !alive[dragon.ordinal()] || until <= tick ? -1 : until - tick;
	}

	/** One of the player's arrows hit the dragon. */
	public void arrowHit(WitherDragon dragon) {
		if (alive[dragon.ordinal()]) {
			arrows[dragon.ordinal()]++;
		}
	}

	/** @return the player's arrow hits on the dragon since it spawned */
	public int arrows(WitherDragon dragon) {
		return arrows[dragon.ordinal()];
	}

	/** @return ticks as seconds with one decimal, cut down: "12.3 s", for a time that was */
	public static String seconds(long ticks) {
		long tenths = Math.max(0, ticks) * TENTHS_PER_SECOND / TICKS_PER_SECOND;
		return tenths / TENTHS_PER_SECOND + "." + tenths % TENTHS_PER_SECOND + " s";
	}

	/** @return ticks left as seconds with one decimal, rounded up so it reaches "0.0 s" only when the time is up: for a countdown */
	public static String secondsLeft(long ticks) {
		long tenths = (Math.max(0, ticks) * TENTHS_PER_SECOND + TICKS_PER_SECOND - 1) / TICKS_PER_SECOND;
		return tenths / TENTHS_PER_SECOND + "." + tenths % TENTHS_PER_SECOND + " s";
	}
}
