package dev.tim1337.lumio.skyblock;

import dev.tim1337.lumio.api.AddonContext;
import dev.tim1337.lumio.api.LumioAddon;
import dev.tim1337.lumio.api.LumioApi;
import dev.tim1337.lumio.api.experimental.debug.DebugNames;
import dev.tim1337.lumio.api.experimental.util.HudCover;
import dev.tim1337.lumio.api.setting.SettingFactory;
import dev.tim1337.lumio.skyblock.data.PartyList;
import dev.tim1337.lumio.skyblock.data.RecentChatNames;
import dev.tim1337.lumio.skyblock.hud.StorageOverlay;
import dev.tim1337.lumio.skyblock.hud.WardrobeOverlay;

/**
 * Lumio: Hypixel SkyBlock (mod id {@value #ID}), the add-on with everything made for Hypixel SkyBlock. It registers itself
 * through the add-on API of Lumio; its name, version, description and the API versions it works with come from its fabric.mod.json.
 */
public final class SkyBlockAddon implements LumioAddon {
	/** The add-on's id, also the name of its settings file. */
	public static final String ID = "lumio-skyblock";

	/** @return the factory of settings for the add-on's features (static, so feature fields and unit tests can use it too) */
	public static SettingFactory make() {
		return LumioApi.settings();
	}

	/** Whether the add-on was initialized; its mixins, which load either way, do nothing while it is switched off. */
	private static volatile boolean active;

	/** @return whether the add-on runs (it was found, switched on, and initialized) */
	public static boolean active() {
		return active;
	}

	@Override
	public void onInitialize(AddonContext context) {
		SkyBlockRegistration.register(context);
		// no overlay hides the HUD as a whole: each says where it draws (ScreenRoom), and only the HUD elements under it step back
		HudCover.addReplaced(StorageOverlay::active);
		HudCover.addReplaced(WardrobeOverlay::active);
		// where the add-on's smaller overlays lie on a menu: HUD elements behind the menu fade there
		HudCover.addAreas(dev.tim1337.lumio.skyblock.hud.ScreenRoom::lastTaken);
		// the names the debug tools leave out of what they write: the party, and who wrote in chat lately
		DebugNames.source("skyblock party", PartyList.INSTANCE::members);
		DebugNames.source("skyblock chat", () -> RecentChatNames.INSTANCE.newestFirst(""));
		// a public line with nothing before the name is a player's when the name is one of the lobby's players
		dev.tim1337.lumio.skyblock.data.ChatGuard.knowPlayersBy(name -> {
			var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
			return connection != null && connection.getPlayerInfo(name) != null;
		});
		// last: while the add-on did not start, its mixins do nothing
		active = true;
	}
}
