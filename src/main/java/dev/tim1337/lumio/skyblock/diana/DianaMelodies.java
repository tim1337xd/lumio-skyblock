package dev.tim1337.lumio.skyblock.diana;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;

/**
 * The sounds offered for the Diana alerts (2026-12-02): each a melody of one to a few of the game's own sounds, started together or a few ticks
 * apart, pitched; a common one and a grander one for the rarest. No sound file of its own. Each note's volume is the one at
 * "Volume" 100 %, set by how loud the game's files are (measured: a common melody's loudest fifth of a second lies around -21 to -27 dB, a grand one's around
 * -15 to -20 dB), and never above what the game can still turn up, so the slider works evenly over its whole way.
 */
final class DianaMelodies {
	/** One sound of a melody: which, at which pitch, how loud at 100 %, and how many ticks after the melody's start. */
	record Note(SoundEvent sound, float pitch, float volume, int tick) {
	}

	/** A choice of the sheet: its name and its melodies. */
	interface Melody {
		String label();

		/** @return the notes, in their order; none for "Off" */
		List<Note> notes(boolean grand);
	}

	/**
	 * The amethyst chime's and the bell's volumes make up for those in the game's sound list: 0.2 for the one (so quiet that it takes 5 to play its file as
	 * it is) and 12 for the other.
	 */
	private static final float CHIME_FULL = 5f;
	private static final float BELL_FULL = 1f / 12f;
	/** The goat horns by their place in the game's list. */
	private static final int HORN_SING = 1;
	private static final int HORN_FEEL = 3;
	/** The steps of a rising major chord, as pitch factors. */
	private static final float THIRD = 1.26f;
	private static final float FIFTH = 1.5f;
	private static final float OCTAVE = 2f;
	/** The flourish of a streak: three quick bells up, this long after the melody's last note began. */
	private static final int FLOURISH_AFTER_TICKS = 4;
	private static final int FLOURISH_STEP_TICKS = 2;
	private static final float FLOURISH_VOLUME = 0.7f;
	private static final float[] FLOURISH_PITCHES = {THIRD, FIFTH, OCTAVE};

	private DianaMelodies() {
	}

	/** "Rare mob spawns". */
	enum Spawn implements Melody {
		OFF("Off"), CHIME("Chime"), BELL("Bell"), PLING("Pling"), LEVEL_UP("Level up"), GOAT_HORN("Goat horn"), GROWL("Dragon growl");

		private final String label;

		Spawn(String label) {
			this.label = label;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public List<Note> notes(boolean grand) {
			return switch (this) {
				case OFF -> List.of();
				case CHIME -> grand
					? List.of(chime(1f, 0), ice(1f, 0), ice(THIRD, 3), ice(FIFTH, 6), chime(OCTAVE, 9), ice(OCTAVE, 9),
						new Note(SoundEvents.BEACON_POWER_SELECT, 1.2f, 0.9f, 9))
					: List.of(chime(1.3f, 0), ice(1.3f, 0));
				case BELL -> grand
					? List.of(bell(1f, 0), bell(1f, 8), new Note(SoundEvents.BELL_RESONATE, 1f, 1f, 8))
					: List.of(bell(1f, 0));
				case PLING -> grand
					? List.of(pling(1f, 0.6f, 0), pling(THIRD, 0.6f, 3), pling(FIFTH, 0.6f, 6), pling(OCTAVE, 0.8f, 9), pling(1f, 0.5f, 9))
					: List.of(pling(1f, 0.4f, 0), pling(FIFTH, 0.4f, 3));
				case LEVEL_UP -> grand
					? List.of(levelUp(0.75f, 0.8f, 0), levelUp(1f, 0.8f, 6), new Note(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1f, 0.4f, 12))
					: List.of(levelUp(1f, 0.5f, 0));
				case GOAT_HORN -> grand ? List.of(horn(HORN_FEEL, 0.6f)) : List.of(horn(HORN_SING, 0.45f));
				case GROWL -> grand
					? List.of(new Note(SoundEvents.ENDER_DRAGON_GROWL, 0.8f, 0.45f, 0), new Note(SoundEvents.BELL_RESONATE, 0.8f, 0.8f, 4))
					: List.of(new Note(SoundEvents.ENDER_DRAGON_GROWL, 1.2f, 0.2f, 0));
			};
		}
	}

	/** "Rare drop falls". */
	enum Drop implements Melody {
		OFF("Off"), CHIME("Chime"), BELLS("Bells"), ORBS("Orbs"), LEVEL_UP("Level up"), FANFARE("Fanfare"), TOTEM("Totem");

		private final String label;

		Drop(String label) {
			this.label = label;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public List<Note> notes(boolean grand) {
			return switch (this) {
				case OFF -> List.of();
				case CHIME -> grand
					? List.of(chime(1f, 0), ice(1f, 0), ice(THIRD, 2), ice(FIFTH, 4), chime(OCTAVE, 6), ice(OCTAVE, 6), levelUp(1f, 0.7f, 8),
						new Note(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1f, 0.4f, 14))
					: List.of(chime(1f, 0), ice(1f, 0));
				case BELLS -> grand
					? List.of(smallBell(1f, 1f, 0), smallBell(THIRD, 1f, 2), smallBell(FIFTH, 1f, 4), smallBell(OCTAVE, 1f, 6), bell(1.2f, 8),
						new Note(SoundEvents.BELL_RESONATE, 1.2f, 1f, 8))
					: List.of(smallBell(1f, 0.7f, 0), smallBell(THIRD, 0.7f, 2), smallBell(FIFTH, 0.7f, 4));
				case ORBS -> grand
					? List.of(orb(0.8f, 0.6f, 0), orb(1f, 0.6f, 2), orb(THIRD, 0.6f, 4), orb(FIFTH, 0.6f, 6), orb(OCTAVE, 0.6f, 8), levelUp(1.2f, 0.8f, 10))
					: List.of(orb(1f, 0.4f, 0), orb(THIRD, 0.4f, 2), orb(FIFTH, 0.4f, 4));
				case LEVEL_UP -> grand
					? List.of(levelUp(1f, 0.8f, 0), levelUp(FIFTH, 0.7f, 5), new Note(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1f, 0.45f, 10))
					: List.of(levelUp(1f, 0.5f, 0));
				case FANFARE -> List.of(new Note(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, grand ? 1f : 1.4f, grand ? 0.8f : 0.4f, 0));
				case TOTEM -> List.of(new Note(SoundEvents.TOTEM_USE, grand ? 1f : 1.4f, grand ? 0.3f : 0.14f, 0));
			};
		}
	}

	/**
	 * @param streak whether it came back to back: the melody gets its flourish, as part of the one sound
	 * @return the notes to play; none for "Off", with a streak too
	 */
	static List<Note> notes(Melody melody, boolean grand, boolean streak) {
		List<Note> notes = melody.notes(grand);
		if (!streak || notes.isEmpty()) {
			return notes;
		}
		List<Note> longer = new ArrayList<>(notes);
		int tick = lastTick(notes) + FLOURISH_AFTER_TICKS;
		for (float pitch : FLOURISH_PITCHES) {
			longer.add(new Note(SoundEvents.NOTE_BLOCK_BELL.value(), pitch, FLOURISH_VOLUME, tick));
			tick += FLOURISH_STEP_TICKS;
		}
		return longer;
	}

	/** @return the tick the last note starts at */
	static int lastTick(List<Note> notes) {
		int last = 0;
		for (Note note : notes) {
			last = Math.max(last, note.tick());
		}
		return last;
	}

	/** @return whether a mob's spawn gets the grander melody: the Manticore and King Minos, as their title gets the stronger effect */
	static boolean grand(DianaMob mob) {
		return RareMobTitles.rarest(mob);
	}

	/** @return whether a drop gets the grander melody: those of the Manticore and King Minos, the Chimera, and the dye any mob may drop */
	static boolean grand(DianaDrop drop) {
		return RareMobTitles.rarest(drop) || drop == DianaDrop.CHIMERA || drop == DianaDrop.MYTHOLOGICAL_DYE;
	}

	private static Note chime(float pitch, int tick) {
		return new Note(SoundEvents.AMETHYST_BLOCK_CHIME, pitch, CHIME_FULL, tick);
	}

	/** The note block's chime: the amethyst's tone, but to be heard over the game. */
	private static Note ice(float pitch, int tick) {
		return new Note(SoundEvents.NOTE_BLOCK_CHIME.value(), pitch, 1f, tick);
	}

	private static Note bell(float pitch, int tick) {
		return new Note(SoundEvents.BELL_BLOCK, pitch, BELL_FULL, tick);
	}

	private static Note smallBell(float pitch, float volume, int tick) {
		return new Note(SoundEvents.NOTE_BLOCK_BELL.value(), pitch, volume, tick);
	}

	private static Note pling(float pitch, float volume, int tick) {
		return new Note(SoundEvents.NOTE_BLOCK_PLING.value(), pitch, volume, tick);
	}

	private static Note orb(float pitch, float volume, int tick) {
		return new Note(SoundEvents.EXPERIENCE_ORB_PICKUP, pitch, volume, tick);
	}

	private static Note levelUp(float pitch, float volume, int tick) {
		return new Note(SoundEvents.PLAYER_LEVELUP, pitch, volume, tick);
	}

	private static Note horn(int variant, float volume) {
		return new Note(SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(variant).value(), 1f, volume, 0);
	}
}
