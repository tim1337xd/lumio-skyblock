package dev.tim1337.lumio.skyblock.dungeon;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.LumioChat;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.util.FeatureGuard;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.Slider;
import dev.tim1337.lumio.api.setting.Toggle;
import dev.tim1337.lumio.skyblock.SkyBlockFeatures;
import dev.tim1337.lumio.skyblock.hud.ShowAs;
import dev.tim1337.lumio.skyblock.hud.TitleQueue;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.function.Supplier;
import java.util.regex.Matcher;

/**
 * Local alerts in a dungeon run, nothing sent: "Room cleared" when the room the player is in gets its check on the game's map (once per room, the
 * entrance, fairy and blood rooms only when wanted; "All secrets" when it turns green, if wanted), and "Wither Key" / "Blood Key" with who picked it
 * up, from Hypixel's own line (the same line the door colors follow, so both agree). Each alert as a title, a pop-up or a chat line (or several of them), with a sound.
 */
public final class DungeonAlertsFeature extends AddonFeature {
	/** The sound an alert plays: a few of the game's own, or none. */
	public enum Sound {
		OFF("Off", () -> null), PLING("Pling", () -> SoundEvents.NOTE_BLOCK_PLING.value()), BELL("Bell", () -> SoundEvents.NOTE_BLOCK_BELL.value()),
		CHIME("Chime", () -> SoundEvents.NOTE_BLOCK_CHIME.value()), LEVEL_UP("Level up", () -> SoundEvents.PLAYER_LEVELUP),
		ORB("Orb", () -> SoundEvents.EXPERIENCE_ORB_PICKUP);

		final String label;
		final Supplier<SoundEvent> event;

		Sound(String label, Supplier<SoundEvent> event) {
			this.label = label;
			this.event = event;
		}
	}

	static final String WITHER = "Wither";
	private static final int WITHER_KEY_COLOR = 0xFF8E8E93;
	/** How long the pop-up and the title stay. */
	private static final long SHOW_MILLIS = 1_500;
	private static final int TITLE_STAY_TICKS = 30;
	private static final int TITLE_FADE_TICKS = 3;
	private static final float PITCH = 1.2f;
	private static final String WHEN = "Tell me when";
	private static final String HOW = "How";

	private final Toggle roomCleared = add(make().toggle("room_cleared", Component.literal("Room cleared"), true), WHEN);
	private final Toggle allSecrets = add(make().toggle("all_secrets", Component.literal("All secrets found"), false), WHEN);
	private final Toggle specialRooms = add(make().toggle("special_rooms", Component.literal("Special rooms too"), false), WHEN, "Entrance, fairy and blood rooms");
	private final Toggle keyPicked = add(make().toggle("key_picked", Component.literal("Key picked up"), true), WHEN);
	/** How every alert shows and sounds: the same chips as the Drop alerts, any of them together. */
	private final ShowAs look = new ShowAs("show_as", true, false, false);
	private final Choice<Sound> sound;
	private final Slider volume;
	private final RoomAlerts rooms = new RoomAlerts();

	public DungeonAlertsFeature() {
		super("dungeon_alerts", "Alerts", "Room and key alerts, just for you.",
			false);
		iconRgb(SystemColors.YELLOW_RGB);
		iconName("bell");
		summary("Room cleared, keys");
		allSecrets.visibleWhen(roomCleared::get);
		specialRooms.visibleWhen(roomCleared::get);
		add(look.setting(), HOW);
		sound = add(make().choice("sound", Component.literal("Sound"), Sound.PLING, value -> Component.literal(value.label), Choice.Style.DROPDOWN), HOW);
		volume = add(make().slider("volume", Component.literal("Volume"), 0.7f, 0.05f, 1f, 2).percent(), HOW);
		look.setting().visibleWhen(this::anyAlert);
		sound.visibleWhen(this::anyAlert);
		volume.visibleWhen(() -> anyAlert() && sound.get() != Sound.OFF);
	}

	private boolean anyAlert() {
		return roomCleared.get() || keyPicked.get();
	}

	/** Watches the map and the chat; once, while the add-on starts. */
	public void register() {
		ClientTickEvents.END_CLIENT_TICK.register(FeatureGuard.of(id()).tick(this::tick));
		Dungeon.listen(new Dungeon.Listener() {
			@Override
			public void serverLine(String line) {
				keyLine(line);
			}

			@Override
			public void left() {
				rooms.reset();
			}
		});
	}

	private void tick(Minecraft client) {
		if (!isEnabled() || !roomCleared.get() || !Dungeon.inClear() || client.player == null) {
			return;
		}
		DungeonMapFeature map = SkyBlockFeatures.DUNGEON_MAP;
		int room = map.roomTileAt(client.player.getX(), client.player.getZ());
		if (room < 0) {
			return;
		}
		int alerts = rooms.update(room, map.kindOf(room), map.checkOf(room), specialRooms.get(), allSecrets.get());
		String name = map.roomAt(client.player.getX(), client.player.getZ());
		if ((alerts & RoomAlerts.CLEARED) != 0) {
			alert("Room cleared", name, SystemColors.GREEN);
		}
		if ((alerts & RoomAlerts.ALL_SECRETS) != 0) {
			alert("All secrets", name, SystemColors.GREEN);
		}
	}

	private void keyLine(String line) {
		if (!isEnabled() || !keyPicked.get()) {
			return;
		}
		String[] key = keyOf(line);
		if (key != null) {
			alert(key[0] + " Key", key[1], WITHER.equals(key[0]) ? WITHER_KEY_COLOR : SystemColors.RED);
		}
	}

	/** @return the key a line of the server says was picked up and by whom ("Wither", "Kiwi"; "" when it names nobody), or null */
	static String[] keyOf(String line) {
		Matcher matcher = DungeonParse.KEY_PICKED.matcher(line);
		if (!matcher.matches()) {
			return null;
		}
		return matcher.group(2) != null ? new String[] {matcher.group(2), matcher.group(1)} : new String[] {matcher.group(3), ""};
	}

	/** Shows an alert as chosen: "Room cleared · Redstone Crypt", only here. */
	private void alert(String title, String detail, int color) {
		ShowAs.Chosen shows = look.chosen();
		if (shows.title()) {
			TitleQueue.show(Component.literal(title).withColor(color & 0xFFFFFF), Component.literal(detail), TITLE_FADE_TICKS, TITLE_STAY_TICKS, TITLE_FADE_TICKS, true);
		}
		if (shows.popup()) {
			DungeonAlert.toast(title, detail, color, SHOW_MILLIS);
		}
		if (shows.chat()) {
			LumioChat.info(Component.literal(detail.isEmpty() ? title : title + " · " + detail).withColor(color & 0xFFFFFF));
		}
		if (sound.get() != Sound.OFF) {
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound.get().event.get(), PITCH, volume.get()));
		}
	}
}
