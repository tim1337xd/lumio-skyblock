package dev.tim1337.lumio.skyblock.diana;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.LumioApi;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.api.setting.Toggle;

import net.minecraft.network.chat.Component;

/**
 * What the Diana panels share, not listed on its own: "Only what I have", one value for Diana mobs and Diana loot, shown in each of their sheets.
 * It keeps the id of the former Panels feature (2026-11-28 to 2026-12-01), which switched the three panels on together: since each panel is a
 * feature of its own in the Diana page's PANELS section (2026-12-01), its stored switches are read once for theirs ({@link DianaSettingsMove#panelSwitches})
 * and kept as they were, unshown.
 */
public final class DianaPanelsFeature extends AddonFeature {
	/** The former switches of the three panels, read by {@link DianaSettingsUpgrade} alone and kept as saved; never shown. */
	private final Toggle mobs = add(make().toggle("mobs", Component.literal("Mobs"), true));
	private final Toggle loot = add(make().toggle("loot", Component.literal("Loot"), true));
	private final Toggle stats = add(make().toggle("stats", Component.literal("Stats"), true));
	private final Toggle onlyMine = add(make().toggle("only_mine", Component.literal("Only what I have"), true));

	public DianaPanelsFeature() {
		super(DianaSettingsMove.PANELS, "Diana panels", "What the Diana panels share.", false);
	}

	/** @return whether only what occurred in a panel's range shows */
	boolean onlyMine() {
		return onlyMine.get();
	}

	/** Sets "Only what I have" for both panels, from either sheet's row. */
	void setOnlyMine(boolean on) {
		onlyMine.set(on);
		LumioApi.saveSoon();
	}
}
