package dev.tim1337.lumio.skyblock.dungeon.f7;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Set;

/** The dragons' spawn timing (particle to spawn in 5 seconds, a late dragon dropped), their deaths, Ice Spray and the arrow count. */
class DragonFightTest {
	@Test
	void aSpawnComesFiveSecondsAfterTheFirstParticle() {
		DragonFight fight = new DragonFight();
		assertTrue(fight.particle(WitherDragon.RED, 1_000));
		// the server sends the particles again and again: only the first counts
		assertFalse(fight.particle(WitherDragon.RED, 1_010));
		assertEquals(100, fight.ticksToSpawn(WitherDragon.RED, 1_000));
		assertEquals(60, fight.ticksToSpawn(WitherDragon.RED, 1_040));
		assertEquals(0, fight.ticksToSpawn(WitherDragon.RED, 1_100));
		assertEquals("5.0 s", DragonFight.secondsLeft(fight.ticksToSpawn(WitherDragon.RED, 1_000)));
		assertEquals("2.1 s", DragonFight.secondsLeft(41));
		assertEquals("0.0 s", DragonFight.secondsLeft(0));
		assertEquals(1, fight.spawnsStarted());
		assertEquals(-1, fight.ticksToSpawn(WitherDragon.ORANGE, 1_000));
	}

	@Test
	void aDragonNotThere20TicksAfterItsTimerCountsAsGone() {
		DragonFight fight = new DragonFight();
		fight.particle(WitherDragon.BLUE, 0);
		assertTrue(fight.spawning(WitherDragon.BLUE, 110));
		assertEquals(0, fight.ticksToSpawn(WitherDragon.BLUE, 110));
		assertTrue(fight.spawning(WitherDragon.BLUE, 120));
		fight.tick(121);
		assertFalse(fight.spawning(WitherDragon.BLUE, 121));
		assertEquals(-1, fight.ticksToSpawn(WitherDragon.BLUE, 121));
		// a later particle starts a new spawn
		assertTrue(fight.particle(WitherDragon.BLUE, 200));
		assertEquals(2, fight.spawnsStarted());
	}

	@Test
	void theFirstTwoSpawnTogether() {
		DragonFight fight = new DragonFight();
		fight.particle(WitherDragon.PURPLE, 500);
		fight.particle(WitherDragon.GREEN, 501);
		assertEquals(Set.of(WitherDragon.PURPLE, WitherDragon.GREEN), fight.spawningNow(504));
		fight.appeared(WitherDragon.PURPLE, 600);
		assertEquals(Set.of(WitherDragon.GREEN), fight.spawningNow(600));
	}

	@Test
	void aKillCountsFromTheSpawn() {
		DragonFight fight = new DragonFight();
		fight.startPhase(0);
		fight.particle(WitherDragon.ORANGE, 100);
		// seen a little late, as an entity: the time still counts from the spawn the particles said
		fight.appeared(WitherDragon.ORANGE, 203);
		assertTrue(fight.alive(WitherDragon.ORANGE));
		assertFalse(fight.spawning(WitherDragon.ORANGE, 203));
		assertEquals(246, fight.died(WitherDragon.ORANGE, 446));
		assertEquals("12.3 s", DragonFight.seconds(246));
		assertEquals(-1, fight.died(WitherDragon.ORANGE, 500));
		assertEquals(1, fight.killed());
		// without particles the time counts from when the dragon was seen
		fight.appeared(WitherDragon.RED, 1_000);
		assertEquals(40, fight.died(WitherDragon.RED, 1_040));
		assertEquals(1_200, fight.phaseTicks(1_200));
		assertFalse(fight.startPhase(1_300));
	}

	@Test
	void iceSprayLastsFiveSecondsAndRestartsOnANewSpray() {
		DragonFight fight = new DragonFight();
		fight.appeared(WitherDragon.BLUE, 0);
		assertEquals(-1, fight.iceSprayLeft(WitherDragon.BLUE, 10));
		fight.iceSpray(WitherDragon.BLUE, 10);
		assertEquals(100, fight.iceSprayLeft(WitherDragon.BLUE, 10));
		assertEquals(36, fight.iceSprayLeft(WitherDragon.BLUE, 74));
		assertEquals("1.8 s", DragonFight.secondsLeft(36));
		fight.iceSpray(WitherDragon.BLUE, 80);
		assertEquals(100, fight.iceSprayLeft(WitherDragon.BLUE, 80));
		assertEquals(1, fight.iceSprayLeft(WitherDragon.BLUE, 179));
		assertEquals(-1, fight.iceSprayLeft(WitherDragon.BLUE, 180));
		// a dead dragon has no spray, and one not there gets none
		fight.iceSpray(WitherDragon.BLUE, 200);
		fight.died(WitherDragon.BLUE, 210);
		assertEquals(-1, fight.iceSprayLeft(WitherDragon.BLUE, 210));
		fight.iceSpray(WitherDragon.RED, 220);
		assertEquals(-1, fight.iceSprayLeft(WitherDragon.RED, 220));
	}

	@Test
	void arrowsCountPerDragonFromItsSpawn() {
		DragonFight fight = new DragonFight();
		fight.arrowHit(WitherDragon.GREEN);
		assertEquals(0, fight.arrows(WitherDragon.GREEN));
		fight.appeared(WitherDragon.GREEN, 0);
		fight.appeared(WitherDragon.RED, 0);
		fight.arrowHit(WitherDragon.GREEN);
		fight.arrowHit(WitherDragon.GREEN);
		fight.arrowHit(WitherDragon.RED);
		assertEquals(2, fight.arrows(WitherDragon.GREEN));
		assertEquals(1, fight.arrows(WitherDragon.RED));
		fight.reset();
		assertEquals(0, fight.arrows(WitherDragon.GREEN));
		assertFalse(fight.phaseStarted());
	}

	@Test
	void healthIsWrittenShortInItsColor() {
		assertEquals("1B", DragonHealth.text(1_000_000_000f));
		assertEquals("497M", DragonHealth.text(497_300_000f));
		assertEquals("200", DragonHealth.text(200f));
		assertEquals("0", DragonHealth.text(-5f));
		assertEquals(DragonHealth.GREEN, DragonHealth.rgb(750_000_000f));
		assertEquals(DragonHealth.YELLOW, DragonHealth.rgb(749_999_000f));
		assertEquals(DragonHealth.YELLOW, DragonHealth.rgb(500_000_000f));
		assertEquals(DragonHealth.GOLD, DragonHealth.rgb(250_000_000f));
		assertEquals(DragonHealth.RED, DragonHealth.rgb(249_000_000f));
	}
}
