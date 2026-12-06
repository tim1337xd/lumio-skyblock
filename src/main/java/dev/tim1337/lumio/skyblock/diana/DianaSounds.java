package dev.tim1337.lumio.skyblock.diana;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.experimental.ui.SettingRows;
import dev.tim1337.lumio.api.setting.AddonSetting;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.Slider;
import dev.tim1337.lumio.api.setting.Toggle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * The sounds of the Diana alerts (2026-12-02): a rare mob's spawn (own, shared or found nearby) and a rare drop, each with a choice of the game's own
 * sounds ({@link DianaMelodies}), one volume and one switch for all. They play for what the alerts' selection holds, with the titles off too. An event
 * calls {@link #spawn} or {@link #drop}; which one plays when several come together is {@link DianaSoundTurn}'s. Only one is ever heard: the next stops
 * what is left of the one before. They play in the game's "UI" sound category, as every alert of Lumio: under the master volume and the UI slider, not
 * the music's.
 */
final class DianaSounds {
	/** Adds a row to the sheet of the feature that has the sounds. */
	interface Rows {
		void add(AddonSetting<?> setting, String description);
	}

	/** "Volume" at first: the volume the titles' chime had before it could be set. */
	private static final float VOLUME = 0.6f;

	private final Toggle on = make().toggle(DianaSettingsMove.SOUNDS, Component.literal("Sounds"), true);
	private final Choice<DianaMelodies.Spawn> spawn = choice(DianaSettingsMove.SOUND_SPAWN, "Rare mob spawns", DianaMelodies.Spawn.CHIME);
	private final Choice<DianaMelodies.Drop> drop = choice(DianaSettingsMove.SOUND_DROP, "Rare drop falls", DianaMelodies.Drop.CHIME);
	private final Slider volume = make().slider("sound_volume", Component.literal("Volume"), VOLUME, 0f, 1f, 2).percent();

	private final DianaSoundTurn turn = new DianaSoundTurn();
	/** The notes still to start, their ticks counted from {@link #tick}'s start of the melody, and the sounds started of it. */
	private final List<DianaMelodies.Note> waiting = new ArrayList<>();
	private final List<SoundInstance> started = new ArrayList<>();
	private int tick;
	private Object level;

	private static <E extends Enum<E> & DianaMelodies.Melody> Choice<E> choice(String key, String label, E first) {
		return make().choice(key, Component.literal(label), first, value -> Component.literal(value.label()), Choice.Style.DROPDOWN);
	}

	/** Adds the switch, and under it each event's choice, the volume, and one row to hear them. */
	void addTo(Rows rows) {
		rows.add(on, "With the titles off too");
		rows.add(spawn, null);
		rows.add(drop, null);
		rows.add(volume, null);
		AddonSetting<Void> hear = SettingRows.buttons("sound_test", Component.literal("Hear it"), null, false, null, () -> buttons);
		rows.add(hear, null);
		spawn.under(on);
		drop.under(on);
		volume.under(on);
		hear.under(on);
		spawn.setTooltip("King Minos and the Manticore get a grander version. Back to back adds a short flourish. Only one Diana sound plays at a time, the most important.");
		drop.setTooltip("Chimera, the dye and the drops of King Minos and the Manticore get a grander version. Back to back adds a short flourish. Only one Diana sound plays at a "
			+ "time, the most important.");
		volume.setTooltip("Also follows the Master Volume and UI sliders of the game's Music & Sounds, not the Music slider.");
	}

	/** The test buttons: the spawn's and the drop's sound, each with the rarest's grander version beside it. */
	private final List<SettingRows.Button> buttons = List.of(hear("Mob", spawn, false), hear("Rarest mob", spawn, true), hear("Drop", drop, false),
		hear("Rarest drop", drop, true));

	private <E extends Enum<E> & DianaMelodies.Melody> SettingRows.Button hear(String label, Choice<E> choice, boolean grand) {
		return new SettingRows.Button(label, SettingRows.Kind.NORMAL, () -> preview(choice.get(), grand));
	}

	/** @return whether the alerts have sounds */
	boolean on() {
		return on.get();
	}

	/** A rare mob's alert: the player's own, a shared one or one found nearby. */
	void spawn(DianaMob mob, boolean streak) {
		ask(DianaMelodies.grand(mob) ? DianaSoundTurn.Kind.GRAND_SPAWN : DianaSoundTurn.Kind.SPAWN, streak, spawn.get());
	}

	/** A rare drop's alert. */
	void drop(DianaDrop item, boolean streak) {
		ask(DianaMelodies.grand(item) ? DianaSoundTurn.Kind.GRAND_DROP : DianaSoundTurn.Kind.DROP, streak, drop.get());
	}

	/** An event whose sound is off never takes the turn of another. */
	private void ask(DianaSoundTurn.Kind kind, boolean streak, DianaMelodies.Melody melody) {
		if (on.get() && !melody.notes(false).isEmpty() && volume.get() > 0f) {
			turn.ask(new DianaSoundTurn.Ask(kind, streak, melody), System.currentTimeMillis());
		}
	}

	/** Every client tick: the next event's sound starts, and the notes whose time has come. Nothing plays on after the world was left. */
	void tick(Minecraft client) {
		if (client.level != level) {
			level = client.level;
			turn.clear();
			stop(client);
		}
		tick++;
		DianaSoundTurn.Ask next = turn.next(System.currentTimeMillis());
		if (next != null) {
			start(client, DianaMelodies.notes(next.melody(), next.grand(), next.streak()));
		} else if (!waiting.isEmpty()) {
			startDue(client);
		}
	}

	/** The play buttons: the chosen melody at the chosen volume, at once; pressed again it starts over. */
	private void preview(DianaMelodies.Melody melody, boolean grand) {
		start(Minecraft.getInstance(), DianaMelodies.notes(melody, grand, false));
	}

	private void start(Minecraft client, List<DianaMelodies.Note> notes) {
		stop(client);
		tick = 0;
		waiting.addAll(notes);
		startDue(client);
	}

	private void startDue(Minecraft client) {
		for (int i = 0; i < waiting.size(); i++) {
			DianaMelodies.Note note = waiting.get(i);
			if (note.tick() > tick) {
				continue;
			}
			waiting.remove(i--);
			float loud = note.volume() * volume.get();
			if (loud > 0f) {
				SoundInstance sound = SimpleSoundInstance.forUI(note.sound(), note.pitch(), loud);
				started.add(sound);
				client.getSoundManager().play(sound);
			}
		}
	}

	private void stop(Minecraft client) {
		waiting.clear();
		for (int i = 0; i < started.size(); i++) {
			client.getSoundManager().stop(started.get(i));
		}
		started.clear();
	}
}
