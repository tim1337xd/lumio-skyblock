package dev.tim1337.lumio.skyblock.data;

import dev.tim1337.lumio.api.experimental.util.TextColors;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The members of the player's party, learned passively from the party messages the server sends anyway: someone joining or leaving, the party
 * being disbanded, and the list the server prints when the player runs /p list themselves. Nothing is ever sent to learn it. Only server messages
 * reach it (see {@link ChatGuard}), and the senders of party chat lines; plain strings, so it is unit tested with recorded messages.
 */
public final class PartyList {
	/** Who leads the party, as far as the server told: the player, someone else, or not known (after a start, a restart, a reconnect). */
	public enum Lead {
		SELF, OTHER, UNKNOWN
	}

	/** The party list for the command suggestions. */
	public static final PartyList INSTANCE = new PartyList();
	/** The most members remembered; a Hypixel party has far fewer. */
	private static final int MOST_MEMBERS = 50;
	/** A name with its optional rank in front: "[MVP+] Steve123" or "Steve123". */
	private static final String NAME = "(?:\\[[^\\]]{1,20}\\] )?([A-Za-z0-9_]{1,16})";
	private static final Pattern JOINED = Pattern.compile("^" + NAME + " joined the party\\.$");
	private static final Pattern JOINED_THEIRS = Pattern.compile("^You have joined " + NAME + "'s? party!$");
	private static final Pattern PARTYING_WITH = Pattern.compile("^You'll be partying with: (.+)$");
	private static final Pattern LEFT = Pattern.compile("^" + NAME + " (?:has left the party\\.|has been removed from the party\\.|was removed from your party"
		+ " because they disconnected\\.?)$");
	/** "Kicked [VIP] A because they were offline." or, for several, "Kicked A, B because ...". */
	private static final Pattern KICKED_OFFLINE = Pattern.compile("^Kicked (.{1,200}) because they were offline\\.$");
	private static final Pattern TRANSFERRED = Pattern.compile("^The party was transferred to " + NAME + " by " + NAME + "$");
	private static final Pattern TRANSFERRED_ON_LEAVE = Pattern.compile("^The party was transferred to " + NAME + " because " + NAME + " left\\.?$");
	/** The player is in no party (any more): disbanded, left, kicked, or the answer to a party command without a party. */
	private static final Pattern DISBANDED = Pattern.compile("^(?:" + NAME + " has disbanded the party!|The party was disbanded.*|You left the party\\.|"
		+ "You have been kicked from the party.*|You are not (?:currently )?in a party(?: right now)?\\.)$");
	/** The list from /p list: its header starts a fresh list, then the leader, moderators and members lines. */
	private static final Pattern LIST_HEADER = Pattern.compile("^Party Members \\(\\d{1,3}\\)$");
	private static final Pattern LIST_LINE = Pattern.compile("^Party (?:Leader|Moderators|Members): (.+)$");
	private static final Pattern ANY_NAME = Pattern.compile(NAME);
	private static final Pattern PROMOTED_LEADER = Pattern.compile("^" + NAME + " has promoted " + NAME + " to Party Leader$");
	private static final Pattern LEADER_LINE = Pattern.compile("^Party Leader: " + NAME);
	/** Signs of who leads, from what the server says to the player (2026-11-29, from real lines): only the leader sees its own warp, a member is
	 * summoned by the leader by name, and a leader's command of a member is refused with this line. */
	private static final Pattern SUMMONED = Pattern.compile("^Party Leader, " + NAME + ", summoned you to their server\\.$");
	private static final Pattern OWN_WARP = Pattern.compile("^SkyBlock Party Warp \\(\\d{1,3} players?\\)$");
	private static final Pattern NOT_LEADER = Pattern.compile("^You are not this party's leader!$");
	private static final Pattern INVITED = Pattern.compile("^" + NAME + " invited " + NAME + " to the party! They have \\d{1,3} seconds to accept\\.$");
	/** The leader dropping out of the game and coming back: the server names the leader in both. */
	private static final Pattern LEADER_AWAY = Pattern.compile("^The party leader,? " + NAME + ",? has (?:disconnected, they have \\d{1,2} minutes? to rejoin"
		+ " before the party is disbanded|rejoined)\\.$");
	/** A dungeon run begun by the party: the server names who started it, the leader (2026-11-13: the same name /p list gave as leader). */
	private static final Pattern ENTERED = Pattern.compile("^" + NAME + " entered (?:MM )?The Catacombs, (?:Floor [IVX]{1,4}|Entrance)!$");
	/** Someone joining a group through the Party Finder; when it is the player, the player joined someone else's group. */
	private static final Pattern FINDER_JOINED = Pattern.compile("^Party Finder > " + NAME + " joined the (?:dungeon )?group! \\(.{1,40}\\)$");
	/** A party chat line: who wrote it is in the party. */
	private static final Pattern PARTY_CHAT = Pattern.compile("^Party > " + NAME + "(?: [^:]{0,8})?: ");

	private final Set<String> members = new LinkedHashSet<>();
	/** Who leads the party, or "" while not known; the one who left last, for a re-invite. */
	private String leader = "";
	/** Whether someone else is known to lead while the name is not (the player joined a Party Finder group, or was refused a leader's command). */
	private boolean othersLead;
	private String lastLeft = "";
	/** Whether the player is known to be in no party: then an invite of the player's own, or someone joining, starts a party the player leads. */
	private boolean inNoParty;
	/** Counts every change of who leads, so a note about an unknown leader is given once per stretch of not knowing. */
	private int leadChanges;
	private final Supplier<String> self;

	public PartyList() {
		this(PartyList::playerName);
	}

	/** @param self the player's own name, as the tests give it */
	PartyList(Supplier<String> self) {
		this.self = self;
	}

	/** Told who left the party, was removed or kicked for being offline. */
	private Consumer<String> onLeft;

	/** Sets who hears of a member leaving the party; one listener, set while the add-on starts. */
	public void onLeft(Consumer<String> listener) {
		onLeft = listener;
	}

	/** Reads a server message, without its colors, line by line: an invite or a dungeon's start comes framed by lines of dashes in one message. */
	public void onMessage(Component message) {
		for (String line : TextColors.noColors(message.getString()).split("\n")) {
			read(line.strip());
		}
	}

	/** Reads a party chat line (a player's message, colors off): its sender is in the party. What it says is never read here. */
	public void partyLine(String line) {
		Matcher matcher = PARTY_CHAT.matcher(line);
		if (matcher.find()) {
			add(matcher.group(1));
			inNoParty = false;
		}
	}

	/**
	 * Reads one plain line of a server message. Who leads is taken only from what the server says (2026-11-29, 2026-11-30): the party joined, the
	 * leader who summons the player, the player's own warp, a transfer or promotion, /p list, the leader leaving the game or coming back, the
	 * dungeon run the leader started, and, while the player is known to be in no party, the player's own invite or someone joining (which start the
	 * player's party). It is never guessed: before, someone joining a party whose leader was not known made the player its leader, and a member
	 * then sent the leader's commands (seen on 2026-11-25: "You are not this party's leader!"). An invite by someone else names no leader either:
	 * with All Invite on any member invites (2026-11-29), and "Your party has been queued" comes to every member (2026-11-13).
	 */
	public void read(String line) {
		if (line.isEmpty() || !line.contains("arty") && !line.startsWith("Kicked ") && !line.contains(" entered ")) {
			return;
		}
		Matcher matcher;
		if ((matcher = JOINED_THEIRS.matcher(line)).matches()) {
			members.clear();
			add(matcher.group(1));
			lead(matcher.group(1));
		} else if ((matcher = JOINED.matcher(line)).matches()) {
			joined(matcher.group(1));
		} else if ((matcher = FINDER_JOINED.matcher(line)).matches()) {
			if (matcher.group(1).equalsIgnoreCase(self.get())) {
				// the player joined a listed group: someone else's party, its leader not named
				members.clear();
				forgetLead();
				othersLead = true;
				inNoParty = false;
			} else {
				joined(matcher.group(1));
			}
		} else if ((matcher = SUMMONED.matcher(line)).matches()) {
			add(matcher.group(1));
			lead(matcher.group(1));
		} else if (OWN_WARP.matcher(line).matches()) {
			lead(self.get());
		} else if (NOT_LEADER.matcher(line).matches()) {
			if (lead() != Lead.OTHER) {
				forgetLead();
				othersLead = true;
			}
		} else if ((matcher = INVITED.matcher(line)).matches()) {
			// the player's own invite starts a party only while the player is known to be in none; else a member may invite too
			if (inNoParty && matcher.group(1).equalsIgnoreCase(self.get())) {
				lead(self.get());
			}
		} else if ((matcher = PARTYING_WITH.matcher(line)).matches()) {
			addAll(matcher.group(1));
		} else if ((matcher = LEFT.matcher(line)).matches()) {
			left(matcher.group(1));
		} else if ((matcher = KICKED_OFFLINE.matcher(line)).matches()) {
			Matcher each = ANY_NAME.matcher(matcher.group(1));
			while (each.find()) {
				left(each.group(1));
			}
		} else if ((matcher = TRANSFERRED.matcher(line)).matches()) {
			add(matcher.group(1));
			add(matcher.group(2));
			lead(matcher.group(1));
		} else if ((matcher = TRANSFERRED_ON_LEAVE.matcher(line)).matches()) {
			add(matcher.group(1));
			lead(matcher.group(1));
			left(matcher.group(2));
		} else if ((matcher = PROMOTED_LEADER.matcher(line)).matches()) {
			lead(matcher.group(2));
		} else if ((matcher = LEADER_AWAY.matcher(line)).matches()) {
			lead(matcher.group(1));
		} else if ((matcher = ENTERED.matcher(line)).matches()) {
			lead(matcher.group(1));
		} else if (DISBANDED.matcher(line).matches()) {
			members.clear();
			forgetLead();
			inNoParty = true;
		} else if (LIST_HEADER.matcher(line).matches()) {
			members.clear();
			inNoParty = false;
		} else if ((matcher = LIST_LINE.matcher(line)).matches()) {
			addAll(matcher.group(1));
			inNoParty = false;
			Matcher lead = LEADER_LINE.matcher(line);
			if (lead.find()) {
				lead(lead.group(1));
			}
		}
	}

	/** Someone joined the party; while the player is known to be in none, the party is the player's own. */
	private void joined(String name) {
		add(name);
		if (inNoParty) {
			lead(self.get());
		}
		inNoParty = false;
	}

	private void left(String gone) {
		members.removeIf(member -> member.equalsIgnoreCase(gone));
		lastLeft = gone;
		if (onLeft != null) {
			onLeft.accept(gone);
		}
	}

	/** The server named who leads: the player is in a party then. */
	private void lead(String name) {
		if (name.isEmpty()) {
			return;
		}
		if (!name.equals(leader) || othersLead) {
			leadChanges++;
		}
		leader = name;
		othersLead = false;
		inNoParty = false;
	}

	private void forgetLead() {
		if (!leader.isEmpty() || othersLead) {
			leadChanges++;
		}
		leader = "";
		othersLead = false;
	}

	/** Adds every name of a list like "[VIP] A ● [MVP+] B ●" or "[VIP] A, B". */
	private void addAll(String names) {
		Matcher each = ANY_NAME.matcher(names);
		while (each.find()) {
			add(each.group(1));
		}
	}

	private void add(String name) {
		if (members.size() < MOST_MEMBERS && members.stream().noneMatch(member -> member.equalsIgnoreCase(name))) {
			members.add(name);
		}
	}

	/** @return the members known now, in the order they were learned */
	public List<String> members() {
		return new ArrayList<>(members);
	}

	/** @return whether the player is in a party with someone else, as far as known; the list holds the player's own name only where the server said it */
	public boolean withOthers() {
		return members.stream().anyMatch(member -> !member.equalsIgnoreCase(self.get()));
	}

	/** @return whether the server said that the player is in no party (left, kicked, disbanded), and nothing since that they are in one */
	public boolean knownAlone() {
		return inNoParty;
	}

	/** @return who leads the party, or "" while not known */
	public String leader() {
		return leader;
	}

	/** @return the one who left the party last, or "" */
	public String lastLeft() {
		return lastLeft;
	}

	/** @return who leads, as far as the server told: unknown until a party line, the summons, a warp or /p list names the leader */
	public Lead lead() {
		if (!leader.isEmpty()) {
			return leader.equalsIgnoreCase(self.get()) ? Lead.SELF : Lead.OTHER;
		}
		return othersLead ? Lead.OTHER : Lead.UNKNOWN;
	}

	/** @return whether the player leads the party, as far as the server told; false while that is not known */
	public boolean selfLeads() {
		return lead() == Lead.SELF;
	}

	/** @return a number that changes whenever who leads changes or is forgotten */
	public int leadChanges() {
		return leadChanges;
	}

	/** @return the player's own name, or "" outside a world */
	private static String playerName() {
		var client = net.minecraft.client.Minecraft.getInstance();
		return client == null || client.player == null ? "" : client.player.getName().getString();
	}

	/** Forgets the party: the player left the network (a server change within it keeps the party). Who leads is not known until the server says. */
	public void clear() {
		members.clear();
		forgetLead();
		// a new connection is a new stretch of not knowing, also when nothing was known before
		leadChanges++;
		inNoParty = false;
	}
}
