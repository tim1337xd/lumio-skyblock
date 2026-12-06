package dev.tim1337.lumio.skyblock.diana;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.feature.AddonFeature;

import net.minecraft.network.chat.Component;

/**
 * The former "Burrows near you" (2026-11-28: part of Burrows now, as "Burrows near me"): on no page any more; its switch is read once when the
 * features become five ({@link DianaSettingsMove#toFive}). Its three colors are the burrow kinds' colors at first: since 2026-12-01 each has its
 * own setting in Burrows again, so a config of before keeps this look.
 */
public final class DianaNearbyFeature extends AddonFeature {
	/** The three burrow kinds' colors at first: they carry a meaning, so they never follow the menu theme. */
	static final int START_RGB = 0x4BE07A;
	static final int MOB_RGB = 0xFF6257;
	static final int TREASURE_RGB = 0xFFD34D;


	public DianaNearbyFeature() {
		super(DianaSettingsMove.NEARBY, "Burrows near you", "By type, from particles you can see.", false);
		iconRgb(SystemColors.GREEN_RGB);
		iconName("map");
		summary("Start, mob and treasure burrows");
	}

	/** @return a burrow's marker title */
	static String title(DianaTargets.Kind kind) {
		return switch (kind) {
			case START -> "Burrow";
			case MOB -> "Mob burrow";
			case TREASURE -> "Treasure burrow";
			case GUESS -> "Burrow guess";
		};
	}

}
