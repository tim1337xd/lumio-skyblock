package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** The Diana alerts' sounds: which of the game's sounds each choice plays, the rarest's grander ones, and the flourish of a streak. */
class DianaMelodiesTest {
	/** The sounds the game's list turns up or down itself: the most their note's volume may be, so that the slider works over its whole way. */
	private static final java.util.Map<String, Float> MOST_VOLUME = java.util.Map.of("minecraft:block.amethyst_block.chime", 5f,
		"minecraft:block.bell.use", 1f / 12f);

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static List<String> ids(List<DianaMelodies.Note> notes) {
		return notes.stream().map(note -> note.sound().location().toString()).toList();
	}

	private static List<DianaMelodies.Melody> all() {
		List<DianaMelodies.Melody> all = new ArrayList<>(List.of(DianaMelodies.Spawn.values()));
		all.addAll(List.of(DianaMelodies.Drop.values()));
		return all;
	}

	@Test
	void theChimesOfSpawnAndDropStayApartByTheirPitch() {
		List<DianaMelodies.Note> spawn = DianaMelodies.Spawn.CHIME.notes(false);
		List<DianaMelodies.Note> drop = DianaMelodies.Drop.CHIME.notes(false);
		assertEquals(List.of("minecraft:block.amethyst_block.chime", "minecraft:block.note_block.chime"), ids(spawn));
		assertEquals(ids(spawn), ids(drop));
		assertEquals(1.3f, spawn.get(0).pitch());
		assertEquals(1f, drop.get(0).pitch());
	}

	@Test
	void everyNoteIsTheGamesOwnAndWithinWhatItCanPlay() {
		for (DianaMelodies.Melody melody : all()) {
			for (boolean grand : new boolean[] {false, true}) {
				List<DianaMelodies.Note> notes = DianaMelodies.notes(melody, grand, true);
				assertEquals(((Enum<?>) melody).name().equals("OFF"), notes.isEmpty(), melody + " has notes, Off none, with a streak too");
				for (DianaMelodies.Note note : notes) {
					String id = note.sound().location().toString();
					assertTrue(id.startsWith("minecraft:") && BuiltInRegistries.SOUND_EVENT.containsKey(note.sound().location()), id);
					assertTrue(note.pitch() >= 0.5f && note.pitch() <= 2f, melody + " " + id + " pitch " + note.pitch());
					assertTrue(note.volume() > 0f && note.volume() <= MOST_VOLUME.getOrDefault(id, 1f), melody + " " + id + " volume " + note.volume());
					assertTrue(note.tick() >= 0 && note.tick() <= 30, melody + " " + id + " tick " + note.tick());
				}
			}
		}
	}

	@Test
	void theRarestHaveAGranderSound() {
		for (DianaMelodies.Melody melody : all()) {
			if (melody.notes(false).isEmpty()) {
				continue;
			}
			assertFalse(melody.notes(false).equals(melody.notes(true)), melody.toString());
		}
		for (DianaMob mob : DianaMob.all()) {
			assertEquals(mob == DianaMob.KING_MINOS || mob == DianaMob.MANTICORE, DianaMelodies.grand(mob), mob.title());
		}
		for (DianaDrop drop : List.of(DianaDrop.CHIMERA, DianaDrop.SHIMMERING_WOOL, DianaDrop.MANTI_CORE, DianaDrop.CROWN_OF_GREED, DianaDrop.FATEFUL_STINGER,
			DianaDrop.MYTHOLOGICAL_DYE)) {
			assertTrue(DianaMelodies.grand(drop), drop.title());
		}
		for (DianaDrop drop : List.of(DianaDrop.DAEDALUS_STICK, DianaDrop.MINOS_RELIC, DianaDrop.BRAIN_FOOD, DianaDrop.LOOTING_VII,
			DianaDrop.BRAIDED_GRIFFIN_FEATHER)) {
			assertFalse(DianaMelodies.grand(drop), drop.title());
		}
	}

	@Test
	void aStreakAddsThreeQuickBellsAfterTheMelody() {
		List<DianaMelodies.Note> plain = DianaMelodies.notes(DianaMelodies.Drop.CHIME, false, false);
		List<DianaMelodies.Note> streak = DianaMelodies.notes(DianaMelodies.Drop.CHIME, false, true);
		assertEquals(plain, streak.subList(0, plain.size()));
		List<DianaMelodies.Note> flourish = streak.subList(plain.size(), streak.size());
		assertEquals(java.util.Collections.nCopies(3, "minecraft:block.note_block.bell"), ids(flourish));
		assertEquals(List.of(4, 6, 8), flourish.stream().map(DianaMelodies.Note::tick).toList());
	}
}
