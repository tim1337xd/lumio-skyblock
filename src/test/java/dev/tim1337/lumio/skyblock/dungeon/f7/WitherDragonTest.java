package dev.tim1337.lumio.skyblock.dungeon.f7;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** Which dragon a spawn particle and a new dragon entity belong to, by the statues' squares and the dragons' areas. */
class WitherDragonTest {
	private static WitherDragon spawnParticle(double x, double y, double z) {
		return WitherDragon.ofSpawnParticle(true, x, y, z, 2f, 3f, 2f, 0f, 20);
	}

	@Test
	void eachStatuesParticlesNameItsDragon() {
		assertEquals(WitherDragon.RED, spawnParticle(27, 19, 59));
		assertEquals(WitherDragon.ORANGE, spawnParticle(85, 19, 56));
		assertEquals(WitherDragon.GREEN, spawnParticle(27, 19, 94));
		assertEquals(WitherDragon.BLUE, spawnParticle(84, 19, 94));
		assertEquals(WitherDragon.PURPLE, spawnParticle(56, 19, 125));
		// the corners of the squares count, one block beyond does not
		assertEquals(WitherDragon.RED, spawnParticle(24, 19, 56));
		assertEquals(WitherDragon.RED, spawnParticle(30, 19, 62));
		assertNull(spawnParticle(31, 19, 59));
		assertEquals(WitherDragon.PURPLE, spawnParticle(53, 19, 128));
		assertNull(spawnParticle(56, 19, 129));
		assertNull(spawnParticle(56, 19, 100));
	}

	@Test
	void onlyTheSpawnSignatureCounts() {
		assertNull(WitherDragon.ofSpawnParticle(false, 27, 19, 59, 2f, 3f, 2f, 0f, 20));
		assertNull(WitherDragon.ofSpawnParticle(true, 27, 19, 59, 2f, 3f, 2f, 0f, 19));
		assertNull(WitherDragon.ofSpawnParticle(true, 27, 18.5, 59, 2f, 3f, 2f, 0f, 20));
		assertNull(WitherDragon.ofSpawnParticle(true, 27, 19, 59, 1f, 3f, 2f, 0f, 20));
		assertNull(WitherDragon.ofSpawnParticle(true, 27, 19, 59, 2f, 2f, 2f, 0f, 20));
		assertNull(WitherDragon.ofSpawnParticle(true, 27, 19, 59, 2f, 3f, 2f, 0.1f, 20));
		assertNull(WitherDragon.ofSpawnParticle(true, 27.5, 19, 59, 2f, 3f, 2f, 0f, 20));
		assertNull(WitherDragon.ofSpawnParticle(true, 27, 19, 59.25, 2f, 3f, 2f, 0f, 20));
	}

	@Test
	void aNewDragonBelongsToTheAreaItIsIn() {
		assertEquals(WitherDragon.RED, WitherDragon.ofPlace(27, 59));
		assertEquals(WitherDragon.RED, WitherDragon.ofPlace(14.5, 45.5));
		assertEquals(WitherDragon.ORANGE, WitherDragon.ofPlace(101.9, 76.9));
		assertEquals(WitherDragon.GREEN, WitherDragon.ofPlace(7.2, 100));
		assertEquals(WitherDragon.BLUE, WitherDragon.ofPlace(90, 100));
		assertEquals(WitherDragon.PURPLE, WitherDragon.ofPlace(56, 125));
		assertNull(WitherDragon.ofPlace(55, 75));
		assertNull(WitherDragon.ofPlace(-10, 59));
		// every statue lies in its own dragon's area
		for (WitherDragon dragon : WitherDragon.values()) {
			WitherDragon.Spot statue = dragon.statue();
			assertEquals(dragon, WitherDragon.ofPlace(statue.x(), statue.z()), dragon.label());
		}
	}

	@Test
	void theDistanceToAnAreaIsZeroInsideIt() {
		assertEquals(0.0, WitherDragon.RED.distanceToArea(27, 20, 59));
		assertEquals(10.5, WitherDragon.RED.distanceToArea(50, 20, 59), 1e-9);
		assertEquals(5.0, WitherDragon.RED.distanceToArea(42.5, 32, 59), 1e-9);
	}
}
