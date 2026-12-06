package dev.tim1337.lumio.skyblock;

import dev.tim1337.lumio.skyblock.dungeon.Dungeon;
import dev.tim1337.lumio.api.ChatListener;
import dev.tim1337.lumio.api.experimental.util.TextColors;
import dev.tim1337.lumio.skyblock.chat.LearnedCommands;
import dev.tim1337.lumio.skyblock.data.ChatGuard;
import dev.tim1337.lumio.skyblock.data.OutsideText;
import dev.tim1337.lumio.skyblock.data.HotmTree;
import dev.tim1337.lumio.skyblock.data.ItemGains;
import dev.tim1337.lumio.skyblock.data.PartyList;
import dev.tim1337.lumio.skyblock.data.PetTracker;
import dev.tim1337.lumio.skyblock.data.PlayedProfile;
import dev.tim1337.lumio.skyblock.data.RecentChatNames;
import dev.tim1337.lumio.skyblock.hud.RareDropToast;
import dev.tim1337.lumio.skyblock.slayer.SlayerBosses;

import net.minecraft.network.chat.Component;

/**
 * The SkyBlock trackers' chat readers. Only the corpse waypoints (party shares) and the party commands (requests) read player messages, and the dungeon score the fixed party lines for the Mimic, the Prince and bats, and the command suggestions and the party list the name of who wrote one; everything else reacts to the server's
 * messages only (see {@link ChatGuard}), and every reader runs guarded, so one that fails can never interrupt the game's handling of a message.
 */
final class SkyBlockChatListener implements ChatListener {
	/** The longest chat message the readers take ({@link OutsideText#MOST_CHAT}); a longer one is left to the chat alone. */
	static final int MOST_READ = OutsideText.MOST_CHAT;

	/** @return whether a line is short enough for the readers */
	static boolean readable(Component message) {
		return message.getString().length() <= MOST_READ;
	}

	@Override
	public void onActionBar(Component message) {
		if (message.getString().length() > OutsideText.MOST_LINE) {
			return;
		}
		// the room's secret count, for the dungeon waypoints of found secrets
		ChatGuard.read("dungeon secrets", () -> SkyBlockFeatures.DUNGEON_WAYPOINTS.actionBar(TextColors.noColors(message.getString())));
		ChatGuard.read("dungeon map secrets", () -> SkyBlockFeatures.DUNGEON_MAP.actionBar(TextColors.noColors(message.getString())));
	}

	@Override
	public void onServerMessage(Component message) {
		if (!readable(message)) {
			return;
		}
		// corpses shared by party members, as waypoints: the only reader of player messages
		ChatGuard.read("corpse waypoints", () -> SkyBlockFeatures.CORPSES.onMessage(message));
		// in a dungeon, the Mimic, the Prince and bats that party members post (fixed words their mods send), for the score
		ChatGuard.read("dungeon party", () -> Dungeon.partyLine(TextColors.noColors(message.getString()).strip()));
		// party commands: requests in party chat (and guild and private messages if allowed), friends online from the server's lines
		boolean fromServer = !ChatGuard.fromPlayer(message);
		ChatGuard.read("party commands", () -> SkyBlockFeatures.PARTY_COMMANDS.onMessage(message, fromServer));
		if (!fromServer) {
			// who writes in party chat is in the party: only the sender, never what the line says
			ChatGuard.read("party list members", () -> PartyList.INSTANCE.partyLine(TextColors.noColors(message.getString()).strip()));
			// a rare Diana mob a party member shares with its place, as a waypoint
			ChatGuard.read("diana party waypoints", () -> SkyBlockFeatures.DIANA.onPlayerLine(message));
			// a rare sea creature someone shares in chat, for the fishing alerts
			ChatGuard.read("fishing alerts from chat", () -> SkyBlockFeatures.FISHING_ALERTS.onPlayerLine(message));
			// the party's words for the requeue (dt, undt, stop, rq): party chat only
			ChatGuard.read("auto requeue", () -> SkyBlockFeatures.DUNGEON_AUTO_REQUEUE.onPartyLine(TextColors.noColors(message.getString()).strip()));
		}
		// everything else reacts to the server's messages only: a player typing the same words must not change the trackers
		if (!fromServer) {
			// but who wrote is kept for the command suggestions: only the sender in front of the line, never what it says
			// coordinates players share in the Crystal Hollows, for its map (party and public chat only)
			ChatGuard.read("crystal hollows map chat", () -> SkyBlockFeatures.HOLLOWS_MAP.onPlayerLine(TextColors.noColors(message.getString()).stripLeading()));
			ChatGuard.read("recent chat names", () -> RecentChatNames.INSTANCE.read(TextColors.noColors(message.getString()).stripLeading()));
			return;
		}
		// which profile is played, before anything that counts for it
		ChatGuard.read("profile", () -> PlayedProfile.onMessage(message));
		// the dungeon run: its start, phases, deaths, keys, the Prince, bats and leaps
		ChatGuard.read("dungeon", () -> Dungeon.serverLine(TextColors.noColors(message.getString()).strip()));
		// the masks and the Phoenix saving the player, anywhere
		ChatGuard.read("invincibility", () -> SkyBlockFeatures.DUNGEON_INVINCIBILITY.onServerLine(TextColors.noColors(message.getString()).strip()));
		// arrows: how many are left, as the server says
		ChatGuard.read("arrows", () -> SkyBlockFeatures.ARROWS.onMessage(message));
		// the party's members, for the command suggestions: learned from the server's party messages only
		ChatGuard.read("party list", () -> PartyList.INSTANCE.onMessage(message));
		// subcommands from help messages and the names seen, for the command suggestions
		ChatGuard.read("learned commands", () -> LearnedCommands.onMessage(message));
		// pets: summoned, despawned, or changed by an autopet rule
		ChatGuard.read("pet tracker", () -> PetTracker.onMessage(message));
		// the player's own rare Diana drops, for their title and the trackers
		ChatGuard.read("diana drops", () -> SkyBlockFeatures.DIANA.onServerMessage(message));
		// rare drops, for their toast
		ChatGuard.read("rare drop toast", () -> RareDropToast.onMessage(message));
		ChatGuard.read("experiment rewards", () -> SkyBlockFeatures.EXPERIMENT_REWARDS.onMessage(message));
		ChatGuard.read("dragon tracker", () -> SkyBlockFeatures.DRAGON_REWARDS.onMessage(message));
		ChatGuard.read("grappling hook", () -> SkyBlockFeatures.GRAPPLING_HOOK.onMessage(message));
		// corpses opened in a mineshaft, for their spots' markers
		ChatGuard.read("corpse spots", () -> SkyBlockFeatures.CORPSE_SPOTS.onServerLine(TextColors.noColors(message.getString()).strip()));
		// sacks: items added to them, for the profit trackers
		ChatGuard.read("sack tracker", () -> ItemGains.onMessage(message));
		// Heart of the Mountain tree changes
		ChatGuard.read("HotM tree", () -> HotmTree.onMessage(message));
		// mineshaft found, for the pity counter
		ChatGuard.read("mineshaft pity", () -> SkyBlockFeatures.MINESHAFT_PITY.onMessage(message));
		// pest spawns, for the time between them
		ChatGuard.read("pest tracker", () -> SkyBlockFeatures.PESTS.onMessage(message));
		// Pesthunter Phillip's fortune bonus
		ChatGuard.read("farming panel", () -> SkyBlockFeatures.FARMING_HUD.onMessage(message));
		// sea creature catches and double hooks
		ChatGuard.read("sea creature tracker", () -> SkyBlockFeatures.SEA_CREATURES.onMessage(message));
		ChatGuard.read("fishing alerts", () -> SkyBlockFeatures.FISHING_ALERTS.onServerLine(message));
		// for the debug log: the raw lines around a catch
		ChatGuard.read("fishing log", () -> dev.tim1337.lumio.skyblock.fishing.FishingLog.onServerLine(TextColors.noColors(message.getString()).strip()));
		// pickaxe ability: used, expired, ready
		// Crystal Hollows: structures by their characters and crystals
		ChatGuard.read("crystal hollows map", () -> SkyBlockFeatures.HOLLOWS_MAP.onServerLine(TextColors.noColors(message.getString()).strip()));
		// Crystal Hollows treasure chests: uncovered and opened
		ChatGuard.read("powder chests", () -> SkyBlockFeatures.POWDER_HELPER.onServerLine(TextColors.noColors(message.getString()).strip()));
		ChatGuard.read("pickaxe ability timer", () -> SkyBlockFeatures.MINING_ABILITY.onMessage(message));
		// slayer boss kills, for bosses per hour
		ChatGuard.read("slayer tracker", () -> SkyBlockFeatures.SLAYER_PROFIT.onMessage(message));
		ChatGuard.read("slayer bosses", () -> SlayerBosses.onMessage(message));
		ChatGuard.read("boss drops", () -> SkyBlockFeatures.MINIBOSSES.onMessage(message));
		ChatGuard.read("cocoons", () -> SkyBlockFeatures.COCOONS.onMessage(message));
		ChatGuard.read("mouse lock", () -> SkyBlockFeatures.MOUSE_LOCK.onMessage(message));
		ChatGuard.read("slayer panel", () -> SkyBlockFeatures.SLAYER_PHASE.onMessage(message));
	}

	@Override
	public void onChatLine(Component message) {
		// pet messages and the profile are also read where they enter the chat, so the trackers see exactly what the chat shows
		if (readable(message) && !ChatGuard.fromPlayer(message)) {
			ChatGuard.read("profile", () -> PlayedProfile.onMessage(message));
			ChatGuard.read("pet tracker", () -> PetTracker.onMessage(message));
		}
	}
}
