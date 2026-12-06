package dev.tim1337.lumio.skyblock.hud;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.experimental.ui.SettingRows;
import dev.tim1337.lumio.api.setting.MultiToggle;
import dev.tim1337.lumio.api.setting.Toggle;

import net.minecraft.network.chat.Component;

import java.util.Collection;
import java.util.List;

/**
 * A row of chips over switches a feature already has and goes on saving under their own keys, so nothing that was saved has to move. The switches
 * themselves have no row of their own any more: the search finds the chips by their names.
 */
public final class SavedChips {
	private SavedChips() {
	}

	/**
	 * @param key   the row's own key, for the page's outline; nothing is saved under it
	 * @param saved switches added to the same feature; they are hidden here
	 */
	public static MultiToggle of(String key, String label, Collection<Toggle> saved) {
		MultiToggle chips = make().multi(key, Component.literal(label), List.copyOf(saved)).asChips();
		SettingRows.viewOnly(chips);
		saved.forEach(toggle -> toggle.visibleWhen(() -> false));
		return chips;
	}
}
