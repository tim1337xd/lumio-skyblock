package dev.tim1337.lumio.skyblock.dungeon.f7;

import static dev.tim1337.lumio.skyblock.dungeon.f7.WitherDragon.BLUE;
import static dev.tim1337.lumio.skyblock.dungeon.f7.WitherDragon.GREEN;
import static dev.tim1337.lumio.skyblock.dungeon.f7.WitherDragon.ORANGE;
import static dev.tim1337.lumio.skyblock.dungeon.f7.WitherDragon.PURPLE;
import static dev.tim1337.lumio.skyblock.dungeon.f7.WitherDragon.RED;

import dev.tim1337.lumio.skyblock.dungeon.DungeonClass;

import java.util.Collection;
import java.util.List;

/**
 * Which dragon the player should go to when dragons spawn. It only picks while two dragons spawn together, as the first two do, and for every
 * dragon after those two (then the one spawning is the pick). With the class split, Berserk and Mage take the first of Orange, Green, Red,
 * Blue, Purple that spawns, and Archer, Tank and Healer the first of Purple, Blue, Red, Green, Orange; played together (or with the class not
 * known yet) everyone takes the first of Red, Orange, Blue, Purple, Green. Only announced, nobody gets a pick. Plain rules, tested without the game.
 */
public final class DragonPriority {
	/** How the team splits up when two dragons spawn together. */
	public enum TeamSplit {
		CLASS_SPLIT("Class split"), TOGETHER("Everyone together"), ANNOUNCE_ONLY("Announce only");

		private final String label;

		TeamSplit(String label) {
			this.label = label;
		}

		public String label() {
			return label;
		}
	}

	/** The order of Berserk and Mage in the class split. */
	static final List<WitherDragon> FRONT = List.of(ORANGE, GREEN, RED, BLUE, PURPLE);
	/** The order of Archer, Tank and Healer in the class split. */
	static final List<WitherDragon> BACK = List.of(PURPLE, BLUE, RED, GREEN, ORANGE);
	/** The order when everyone goes to the same dragon. */
	static final List<WitherDragon> TOGETHER = List.of(RED, ORANGE, BLUE, PURPLE, GREEN);
	/** After this many dragons started spawning, every later one is a pick of its own. */
	static final int FIRST_PAIR = 2;

	private DragonPriority() {
	}

	/**
	 * @param spawning      the dragons spawning now
	 * @param spawnedBefore how many dragons started spawning earlier in the phase, these not counted
	 * @return the dragon to go to, or null when there is no pick: only announced, nothing spawning, or one dragon alone before the first pair
	 */
	public static WitherDragon pick(Collection<WitherDragon> spawning, int spawnedBefore, DungeonClass dungeonClass, TeamSplit split) {
		if (split == TeamSplit.ANNOUNCE_ONLY || spawning.isEmpty() || spawning.size() < FIRST_PAIR && spawnedBefore < FIRST_PAIR) {
			return null;
		}
		for (WitherDragon dragon : order(dungeonClass, split)) {
			if (spawning.contains(dragon)) {
				return dragon;
			}
		}
		return null;
	}

	/** @return the order the player takes the dragons in */
	static List<WitherDragon> order(DungeonClass dungeonClass, TeamSplit split) {
		if (split != TeamSplit.CLASS_SPLIT || dungeonClass == null) {
			return TOGETHER;
		}
		return switch (dungeonClass) {
			case BERSERK, MAGE -> FRONT;
			case ARCHER, TANK, HEALER -> BACK;
			case NONE -> TOGETHER;
		};
	}
}
