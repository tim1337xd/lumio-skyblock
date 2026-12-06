package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

/** Every Diana mob and drop takes its name from the one data file, not from its id. */
class DianaNamesTest {
	@Test
	void everyMobAndDropIsInTheFile() {
		for (DianaMob mob : DianaMob.all()) {
			assertNotEquals("", mob.title(), mob.name());
			assertEquals(mob, DianaMob.byTitle(mob.title()));
		}
		for (DianaDrop drop : DianaDrop.all()) {
			assertEquals(drop, DianaDrop.of(drop.title()));
		}
		// the file's name, which may differ from one made from the id
		assertEquals("Minos Inquisitor", DianaMob.MINOS_INQUISITOR.title());
		assertEquals(DianaDrop.CHIMERA, DianaDrop.of("Chimera I"));
		assertEquals(DianaMob.MINOS_INQUISITOR, DianaMob.in("Minos Inquisitor 28.4M"));
		assertEquals("Gaia Construct", DianaNames.fromId("GAIA_CONSTRUCT"));
	}
}
