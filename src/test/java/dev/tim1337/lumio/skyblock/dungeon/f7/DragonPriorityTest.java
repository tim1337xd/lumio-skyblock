package dev.tim1337.lumio.skyblock.dungeon.f7;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.tim1337.lumio.skyblock.dungeon.DungeonClass;
import dev.tim1337.lumio.skyblock.dungeon.f7.DragonPriority.TeamSplit;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The spawn priority: every class with every team split, for every pair of dragons in both orders of their particles, and the single spawns. */
class DragonPriorityTest {
	private static final WitherDragon[] ALL = WitherDragon.values();
	/** Each class, null standing for a class not known yet. */
	private static final DungeonClass[] CLASSES = {DungeonClass.ARCHER, DungeonClass.BERSERK, DungeonClass.HEALER, DungeonClass.MAGE, DungeonClass.TANK,
		DungeonClass.NONE, null};

	/** The order written out by hand, apart from the code's own lists. */
	private static List<WitherDragon> expectedOrder(DungeonClass dungeonClass, TeamSplit split) {
		if (split == TeamSplit.CLASS_SPLIT && (dungeonClass == DungeonClass.BERSERK || dungeonClass == DungeonClass.MAGE)) {
			return List.of(WitherDragon.ORANGE, WitherDragon.GREEN, WitherDragon.RED, WitherDragon.BLUE, WitherDragon.PURPLE);
		}
		if (split == TeamSplit.CLASS_SPLIT && (dungeonClass == DungeonClass.ARCHER || dungeonClass == DungeonClass.TANK
			|| dungeonClass == DungeonClass.HEALER)) {
			return List.of(WitherDragon.PURPLE, WitherDragon.BLUE, WitherDragon.RED, WitherDragon.GREEN, WitherDragon.ORANGE);
		}
		return List.of(WitherDragon.RED, WitherDragon.ORANGE, WitherDragon.BLUE, WitherDragon.PURPLE, WitherDragon.GREEN);
	}

	@Test
	void everyPairInBothOrdersForEveryClassAndSplit() {
		int checked = 0;
		for (DungeonClass dungeonClass : CLASSES) {
			for (TeamSplit split : TeamSplit.values()) {
				List<WitherDragon> order = expectedOrder(dungeonClass, split);
				for (WitherDragon first : ALL) {
					for (WitherDragon second : ALL) {
						if (first == second) {
							continue;
						}
						// the particles of the pair in this order: the pick does not depend on which came first
						Set<WitherDragon> spawning = new LinkedHashSet<>(List.of(first, second));
						WitherDragon pick = DragonPriority.pick(spawning, 0, dungeonClass, split);
						String what = dungeonClass + " " + split + " " + first + " then " + second;
						if (split == TeamSplit.ANNOUNCE_ONLY) {
							assertNull(pick, what);
						} else {
							WitherDragon expected = order.indexOf(first) < order.indexOf(second) ? first : second;
							assertEquals(expected, pick, what);
						}
						checked++;
					}
				}
			}
		}
		assertEquals(CLASSES.length * TeamSplit.values().length * ALL.length * (ALL.length - 1), checked);
	}

	@Test
	void aSingleSpawnHasNoPickBeforeTheFirstPairAndIsThePickAfterIt() {
		for (DungeonClass dungeonClass : CLASSES) {
			for (WitherDragon dragon : ALL) {
				Set<WitherDragon> alone = Set.of(dragon);
				assertNull(DragonPriority.pick(alone, 0, dungeonClass, TeamSplit.CLASS_SPLIT));
				assertNull(DragonPriority.pick(alone, 1, dungeonClass, TeamSplit.TOGETHER));
				assertEquals(dragon, DragonPriority.pick(alone, 2, dungeonClass, TeamSplit.CLASS_SPLIT));
				assertEquals(dragon, DragonPriority.pick(alone, 4, dungeonClass, TeamSplit.TOGETHER));
				assertNull(DragonPriority.pick(alone, 4, dungeonClass, TeamSplit.ANNOUNCE_ONLY));
			}
		}
	}

	@Test
	void nothingSpawningNoPick() {
		assertNull(DragonPriority.pick(new ArrayList<>(), 3, DungeonClass.MAGE, TeamSplit.CLASS_SPLIT));
	}

	@Test
	void theTwoClassGroupsNeverGoToTheSameDragonOfAPair() {
		// the split's point: the two orders are each other turned around, so the front and the back never pick the same of two
		for (WitherDragon first : ALL) {
			for (WitherDragon second : ALL) {
				if (first.ordinal() < second.ordinal()) {
					Set<WitherDragon> pair = Set.of(first, second);
					WitherDragon front = DragonPriority.pick(pair, 0, DungeonClass.MAGE, TeamSplit.CLASS_SPLIT);
					WitherDragon back = DragonPriority.pick(pair, 0, DungeonClass.ARCHER, TeamSplit.CLASS_SPLIT);
					assertNotEquals(front, back, first + " " + second);
				}
			}
		}
	}
}
