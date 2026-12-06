package dev.tim1337.lumio.skyblock.slayer;

import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.ColorChoice;
import dev.tim1337.lumio.api.setting.Toggle;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;

import net.minecraft.network.chat.Component;

/**
 * Helpers for slayers: the Gummy Polar Bear reminder, shown in the slayer profit tracker or as a notification, the Voidgloom's beacon
 * ({@link VoidgloomHelper}) and the Tarantula's egg sacs ({@link TarantulaHelper}). The two bosses had entries of their own until 2026-12-04; their
 * settings kept their keys ({@link SlayerHelpersUpgrade}).
 */
public class SlayerHelpersFeature extends AddonFeature {
	/** Where the Gummy Polar Bear reminder is shown. */
	public enum GummyStyle {
		TRACKER("Profit tracker"),
		NOTIFICATION("Notification"),
		BOTH("Both");

		private final String label;

		GummyStyle(String label) {
			this.label = label;
		}

		public Component displayName() {
			return Component.literal(label);
		}
	}

	private static final String GUMMY = "Gummy Polar Bear";
	private static final String VOIDGLOOM = "Voidgloom";
	private static final String TARANTULA = "Tarantula";

	private final Toggle gummyReminder = add(make().toggle("gummy_reminder", Component.literal("Reminder"), true), GUMMY,
		"When you hit a mob without it");
	private final Choice<GummyStyle> gummyStyle = add(make().choice("gummy_style", Component.literal("Show in"), GummyStyle.TRACKER,
		GummyStyle::displayName, Choice.Style.SEGMENTED), GUMMY);
	private final Toggle beaconAlert = add(make().toggle("beacon_alert", Component.literal("Beacon alert"), true), VOIDGLOOM,
		"For your boss and the one you carry");
	private final Toggle beaconHighlight = add(make().toggle("beacon_highlight", Component.literal("Beacon highlight"), true), VOIDGLOOM);
	private final ColorChoice beaconColor = add(make().color("beacon_color", Component.literal("Beacon color"), SystemColors.RED_RGB), VOIDGLOOM);
	private final Toggle highlightEggs = add(make().toggle("highlight_eggs", Component.literal("Egg sac highlight"), true), TARANTULA);
	private final ColorChoice eggColor = add(make().color("egg_color", Component.literal("Egg sac color"), SystemColors.RED_RGB), TARANTULA);

	private final VoidgloomHelper voidgloom = new VoidgloomHelper(this, beaconAlert, beaconHighlight, beaconColor);
	private final TarantulaHelper tarantula = new TarantulaHelper(this, highlightEggs, eggColor);

	public SlayerHelpersFeature() {
		super("slayer_helpers", "Slayer helpers", "Gummy Polar Bear, Voidgloom and Tarantula.", false);
		iconRgb(SystemColors.RED_RGB);
		iconName("sword");
		summary("Gummy bear, Voidgloom beacon, egg sacs");
		searchWords("voidgloom tarantula helper beacon egg sacs");
		gummyStyle.under(gummyReminder);
		beaconColor.under(beaconHighlight);
		eggColor.under(highlightEggs);
	}

	public void register() {
		tarantula.register();
		voidgloom.register();
	}

	public VoidgloomHelper voidgloom() {
		return voidgloom;
	}

	public TarantulaHelper tarantula() {
		return tarantula;
	}

	/** @return whether the slayer bosses must be read, for the beacon or the egg sacs */
	public boolean wantsBosses() {
		return voidgloom.beaconWanted() || tarantula.on();
	}

	/** @return whether the Gummy Polar Bear reminder is enabled at all */
	public boolean gummyReminder() {
		return isEnabled() && gummyReminder.get();
	}

	/** @return whether the reminder is shown in the slayer profit tracker */
	public boolean gummyInTracker() {
		return gummyReminder() && gummyStyle.get() != GummyStyle.NOTIFICATION;
	}

	/** @return whether the reminder is shown as a notification */
	public boolean gummyAsNotification() {
		return gummyReminder() && gummyStyle.get() != GummyStyle.TRACKER;
	}
}
