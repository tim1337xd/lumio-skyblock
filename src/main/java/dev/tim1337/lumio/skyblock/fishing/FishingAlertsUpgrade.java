package dev.tim1337.lumio.skyblock.fishing;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * Brings saved Fishing alerts to the one sheet of 2026-12-04: "Seen in chat" had a switch over its four channels, now none of them chosen means off; a sound
 * had a switch beside the choice, now "Off" is one of the choices. Where a switch was on, what it stood over stays as it is. A switch found is taken out,
 * so the step finds nothing the next time.
 */
public final class FishingAlertsUpgrade {
	private static final String ID = "fishing_alerts";
	private static final String FROM_CHAT = "from_chat";
	private static final String[] CHANNELS = {"chat_party", "chat_coop", "chat_guild", "chat_public"};
	/** Each former switch of a sound, and the choice that has "Off" now. */
	private static final String[][] SOUNDS = {{"sound", "sound_which"}, {"others_sound", "others_sound_which"}};
	private static final String OFF = "OFF";

	private FishingAlertsUpgrade() {
	}

	/** @param all the add-on's saved settings, a section per feature id; changed in place */
	public static void apply(JsonObject all) {
		if (!(all.get(ID) instanceof JsonObject alerts)) {
			return;
		}
		if (wasOff(alerts, FROM_CHAT)) {
			for (String channel : CHANNELS) {
				alerts.addProperty(channel, false);
			}
		}
		for (String[] sound : SOUNDS) {
			if (wasOff(alerts, sound[0])) {
				alerts.addProperty(sound[1], OFF);
			}
		}
	}

	/** Takes a former switch out. @return whether it was saved as off */
	private static boolean wasOff(JsonObject section, String key) {
		return section.remove(key) instanceof JsonPrimitive saved && saved.isBoolean() && !saved.getAsBoolean();
	}
}
