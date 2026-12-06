package dev.tim1337.lumio.skyblock.chat;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.LumioChat;
import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.util.ServerPing;
import dev.tim1337.lumio.api.experimental.util.ServerTicks;
import dev.tim1337.lumio.api.experimental.util.TextColors;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.TextInput;
import dev.tim1337.lumio.api.setting.Toggle;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import dev.tim1337.lumio.skyblock.data.PartyList;
import dev.tim1337.lumio.skyblock.data.SkyBlockArea;
import dev.tim1337.lumio.skyblock.diana.DianaCommand;
import dev.tim1337.lumio.skyblock.dungeon.AnnouncementQueue;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Party commands: party members write "!warp" and the like, and Lumio runs the one party command the player would type for it, or answers with
 * the info asked for (see {@link PartyCommands}). Off by default. Only commands the player switched on, only from party members (and, if the
 * player wants, the guild and private messages), one command per request with a cooldown per person, the leader's commands only while the player
 * is known to lead (also on the player's own line), the Diana answers also to the player's own line; every message goes through the same slow queue as the dungeon announcements. Nothing is ever sent
 * without a request, also not to learn who leads.
 */
public class PartyCommandsFeature extends AddonFeature {
	/** Who may use the commands. */
	public enum Allowed {
		PARTY("Party"), FRIENDS("Friends"), WHITELIST("Whitelist");

		final String label;

		Allowed(String label) {
			this.label = label;
		}
	}

	/** How long one person waits between two requests. */
	public enum Cooldown {
		SHORT(2), MEDIUM(5), LONG(10);

		final int seconds;

		Cooldown(int seconds) {
			this.seconds = seconds;
		}
	}

	private static final String LEADER = "Leader commands";
	private static final String INFO = "Info commands";
	private static final String WHO = "Who may ask";
	private static final String DIANA = "Diana";
	private static final Pattern FRIEND_ONLINE = Pattern.compile("^Friend > (\\w{1,16}) (?:joined|left)\\.$");
	private static final Pattern NAMES = Pattern.compile("[\\s,;]+");
	private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
	/**
	 * How long the answer to the player's own line waits after that line came back, so the server does not get two messages at once. SBO keeps
	 * 200 ms between any two messages the player sends.
	 */
	static final long OWN_LINE_WAIT_MILLIS = 200;
	/** The answers to the player's own lines that wait now: their events in the queue, each with the island it was asked on. */
	private final Map<String, String> ownAnswers = new HashMap<>();
	private final Supplier<String> island;
	private static final int MOST_FRIENDS = 300;
	private static final long MILLIS_PER_SECOND = 1_000;
	/** How the server's tick rate is measured: over ten seconds, sampled once a second. */
	private static final int TPS_SAMPLES = 10;
	private static final int TICKS_PER_SECOND = 20;

	private final Map<PartyCommands.Command, Toggle> switches = new EnumMap<>(PartyCommands.Command.class);
	private final TextInput prefix;
	private final Choice<Allowed> allowed;
	private final TextInput whitelist;
	private final Choice<Cooldown> cooldown;
	private final TextInput blocked;
	private final Toggle guildAndMessages;

	/** The world the waiting replies belong to. */
	private net.minecraft.client.multiplayer.ClientLevel queueLevel;
	private final Supplier<String> self;
	private final LongSupplier clock;
	private final AnnouncementQueue queue;
	private final PartyCommands.Gate gate = new PartyCommands.Gate();
	/** The gate's key of a command answered once per cooldown whoever asks; no player name starts like this. */
	private static final String COMMAND_KEY = "!";
	/** When "ping" was asked while no ping was known, so the answer waits for the one measurement; how long it waits, and how old a ping may be. */
	private static final long NOT_ASKED = Long.MIN_VALUE;
	private static final long PING_WAIT_MILLIS = 10_000L;
	private static final long PING_FRESH_MILLIS = 30_000L;
	private long pingAskedAt = NOT_ASKED;
	private final Set<String> friends = new HashSet<>();
	private long requestNumber;
	/** The party list's count of leader changes when the player was last told that the leader is not known; nothing told yet at first. */
	private int toldLeaderUnknownAt = -1;
	private final long[] tickSamples = new long[TPS_SAMPLES];
	private final long[] timeSamples = new long[TPS_SAMPLES];
	private int sampleCount;
	private long lastSampleAt;

	private final Toggle dianaAnswers;
	private final Map<DianaCommand, Toggle> dianaSwitches = new EnumMap<>(DianaCommand.class);

	public PartyCommandsFeature() {
		this(PartyCommandsFeature::playerName, System::currentTimeMillis, AnnouncementQueue.SHARED_GAP, SkyBlockArea::island);
	}

	/** The module with the player's name, the clock, the gap of the sent messages and the island given to it, as the tests do. */
	PartyCommandsFeature(Supplier<String> self, LongSupplier clock, AnnouncementQueue.Gap gap, Supplier<String> island) {
		super("party_commands", "Party commands", "Answers to party commands like !warp.", false);
		this.self = self;
		this.clock = clock;
		this.island = island;
		queue = new AnnouncementQueue(clock, span -> ThreadLocalRandom.current().nextLong(span + 1), gap);
		pageGroup("Chat and party");
		iconRgb(SystemColors.TEAL_RGB);
		iconName("bubble");
		summary("!warp, !pt, !ping and more");
		prefix = add(make().text("prefix", Component.literal("Prefix"), "!", false), WHO);
		allowed = add(make().choice("allowed", Component.literal("Allowed from"), Allowed.PARTY, value -> Component.literal(value.label), Choice.Style.SEGMENTED),
			WHO, "Party members only, in any case");
		whitelist = add(make().text("whitelist", Component.literal("Whitelist"), "", false), WHO);
		cooldown = add(make().choice("cooldown", Component.literal("Cooldown per person"), Cooldown.MEDIUM, value -> Component.literal(value.seconds + " s"),
			Choice.Style.SEGMENTED), WHO);
		blocked = add(make().text("blocked", Component.literal("Blocked players"), "", false), WHO);
		guildAndMessages = add(make().toggle("guild_and_messages", Component.literal("Also in guild and messages"), false), WHO,
			"Info only; leader commands: party chat");
		for (PartyCommands.Command command : PartyCommands.Command.values()) {
			String label = command == PartyCommands.Command.FLOOR ? "!f1 – !m7 (queue a floor)" : "!" + String.join(" / !", command.names());
			Toggle toggle = add(make().toggle("command_" + command.name().toLowerCase(Locale.ROOT), Component.literal(label),
				command != PartyCommands.Command.DICE), command.leaderOnly() ? LEADER : INFO);
			switches.put(command, toggle);
		}
		// the Diana answers (moved here from the Diana module, 2026-11-28): only during the ritual's counts, off at first
		dianaAnswers = add(make().toggle("diana_answers", Component.literal("Answer Diana commands"), false), DIANA, "Burrows, mobs, profit of the ritual");
		java.util.List<Toggle> dianaList = new java.util.ArrayList<>();
		for (DianaCommand command : DianaCommand.all()) {
			Toggle toggle = make().toggle("command_" + command.word(), Component.literal("!" + command.word()), true, Toggle.Style.CHECKBOX);
			dianaSwitches.put(command, toggle);
			dianaList.add(toggle);
		}
		add(make().multi("diana_commands", Component.literal("Diana commands"), dianaList).asChips(), DIANA).under(dianaAnswers);
		// "!since" alone answers nothing
		add(make().info("diana_since_words", Component.literal("Words for !since"), DianaCommand::sinceWords), DIANA).under(dianaAnswers);
		whitelist.visibleWhen(() -> allowed.get() == Allowed.WHITELIST);
	}

	/**
	 * Reads a chat message: requests from party chat (and guild and private messages if allowed), and friends coming online from the server's lines.
	 *
	 * @param fromServer whether the server wrote it rather than a player
	 */
	public void onMessage(Component message, boolean fromServer) {
		if (!isEnabled()) {
			if (DebugHooks.ACTIVE && !fromServer) {
				probe(PartyCommands.said(TextColors.noColors(message.getString()).strip(), prefix()), "refused: the Party commands module is off");
			}
			return;
		}
		String line = TextColors.noColors(message.getString()).strip();
		if (fromServer) {
			Matcher friend = FRIEND_ONLINE.matcher(line);
			if (friend.matches() && friends.size() < MOST_FRIENDS) {
				friends.add(friend.group(1).toLowerCase(Locale.ROOT));
			}
			return;
		}
		PartyCommands.Request request = PartyCommands.read(line, prefix.get().strip());
		if (request == null) {
			answerMore(line);
			return;
		}
		PartyCommands.Said said = new PartyCommands.Said(request.source(), request.sender(), request.name(), request.argument());
		if (!mayAsk(request)) {
			probe(said, "refused: this sender or chat may not ask");
			return;
		}
		long now = clock.getAsLong();
		long cooldownMillis = cooldown.get().seconds * MILLIS_PER_SECOND;
		Set<String> blockedNames = names(blocked.get());
		if (PartyCommands.ownNumbers(request.command())) {
			// the ping and the frame rate: once per cooldown each, whoever asks; both asked close together are both answered
			if (!switchedOn(request.command()) || request.source() != PartyCommands.Source.PARTY || blockedNames.contains(request.sender().toLowerCase(Locale.ROOT))
				|| !gate.take(COMMAND_KEY + request.command().mainName(), now, cooldownMillis, Set.of())) {
				probe(said, "refused: switched off, not from party chat, blocked or on cooldown");
				return;
			}
		} else if (!gate.take(request.sender(), now, cooldownMillis, blockedNames)) {
			probe(said, "refused: blocked or on cooldown");
			return;
		}
		String command = PartyCommands.answer(request, context, this::switchedOn);
		if (command == null && PartyCommands.waitsForLeader(request, context, this::switchedOn)) {
			probe(said, "refused: who leads is not known");
			tellLeaderUnknown(request);
			return;
		}
		if (command == null) {
			probe(said, "no answer (switched off, the own line, not leading, or no value yet)");
			if (request.command() == PartyCommands.Command.PING && context.ping() < 0) {
				// no ping measured yet (the info bar does not show it): one measurement, and the answer when it is there
				ServerPing.ask();
				pingAskedAt = now;
			}
			return;
		}
		enqueue(said, command, 0);
	}

	/** Puts the one command a request leads to into the send queue. */
	private void enqueue(PartyCommands.Said said, String command, long waitMillis) {
		probe(said, queue.add("request " + requestNumber++, command, waitMillis) ? "queued" : "not queued: the same text waits already, or the queue is full");
	}

	/** The debug line of one request: the word, where it was said, whether the player said it, and what became of it; never who asked. */
	private void probe(PartyCommands.Said said, String decision) {
		if (DebugHooks.ACTIVE && said != null) {
			DebugHooks.log(SkyBlockDebug.PARTY, "Party command \"{}\" ({}, {}): {}", said.word(), said.source(),
				said.sender().equalsIgnoreCase(context.self()) ? "own line" : "another player", decision);
		}
	}

	/**
	 * A word that is none of the party commands may be one of another module's (the Diana answers): only from party chat, also the player's own
	 * line (its answer after a short wait), filtered like every request (who may ask, the blocked list) and on the same cooldown per person, one
	 * line in party chat.
	 */
	private void answerMore(String line) {
		PartyCommands.Said said = PartyCommands.said(line, prefix());
		if (said == null || DianaCommand.of(said.word()) == null) {
			return;
		}
		if (said.source() != PartyCommands.Source.PARTY) {
			probe(said, "refused: not from party chat");
			return;
		}
		if (!dianaAnswers.get()) {
			probe(said, "refused: \"Answer Diana commands\" is off");
			return;
		}
		String reply = dev.tim1337.lumio.skyblock.SkyBlockFeatures.DIANA.answer(said.word(), said.argument(), command -> dianaSwitches.get(command).get());
		if (reply == null) {
			probe(said, "no answer: this command is off, its numbers are not known, or !since was not told of what");
			return;
		}
		if (!mayAsk(new PartyCommands.Request(said.source(), said.sender(), PartyCommands.Command.HELP, said.word(), said.argument()))) {
			probe(said, "refused: this sender may not ask");
			return;
		}
		if (!gate.take(said.sender(), clock.getAsLong(), cooldown.get().seconds * MILLIS_PER_SECOND, names(blocked.get()))) {
			probe(said, "refused: blocked or on cooldown");
			return;
		}
		boolean own = said.sender().equalsIgnoreCase(context.self());
		if (own) {
			ownAnswers.put("request " + requestNumber, island.get());
		}
		enqueue(said, "pc " + reply, own ? OWN_LINE_WAIT_MILLIS : 0);
	}

	/**
	 * A leader's command came while who leads is not known (after a start, a restart or a reconnect): nothing is sent, and the player is told once
	 * per stretch of not knowing how it becomes known, without Lumio sending anything to find out. Only the player sees it.
	 */
	private void tellLeaderUnknown(PartyCommands.Request request) {
		int changes = PartyList.INSTANCE.leadChanges();
		if (changes == toldLeaderUnknownAt) {
			return;
		}
		toldLeaderUnknownAt = changes;
		LumioChat.info(Component.literal("Party commands: who leads this party is not known yet, so !" + request.name() + " was not done. Type ")
			.append(Component.literal("/p list").withStyle(style -> style.withColor(ChatFormatting.AQUA)
				.withClickEvent(new ClickEvent.SuggestCommand("/p list"))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("Puts /p list in the chat input")))))
			.append(Component.literal(" once, or the next party warp, transfer or dungeon start tells it.")));
	}

	/** @return the prefix requests start with ("!"), for the features that listen to the party's words too */
	public String prefix() {
		return prefix.get().strip();
	}

	private boolean switchedOn(PartyCommands.Command command) {
		Toggle toggle = switches.get(command);
		return toggle != null && toggle.get();
	}

	/** Party members only (and the guild and private messages when allowed), then the player's choice of who; the player's own party line always. */
	private boolean mayAsk(PartyCommands.Request request) {
		String sender = request.sender().toLowerCase(Locale.ROOT);
		if (request.source() != PartyCommands.Source.PARTY && !guildAndMessages.get()) {
			return false;
		}
		if (request.source() == PartyCommands.Source.PARTY && PartyCommands.own(request, context)) {
			return true;
		}
		if (request.source() == PartyCommands.Source.DIRECT && !isPartyMember(sender)) {
			return false;
		}
		return switch (allowed.get()) {
			case PARTY -> true;
			case FRIENDS -> friends.contains(sender);
			case WHITELIST -> names(whitelist.get()).contains(sender);
		};
	}

	private static boolean isPartyMember(String lowerName) {
		for (String member : PartyList.INSTANCE.members()) {
			if (member.equalsIgnoreCase(lowerName)) {
				return true;
			}
		}
		return false;
	}

	/** @return the names in a list the player typed, lower case */
	private static Set<String> names(String text) {
		Set<String> names = new HashSet<>();
		for (String name : NAMES.split(text.strip())) {
			if (!name.isEmpty()) {
				names.add(name.toLowerCase(Locale.ROOT));
			}
		}
		return names;
	}

	/** Lets the next waiting message out, and samples the server's tick rate. */
	public void tick(Minecraft client) {
		sampleTicks();
		// a reply waiting for one world is not sent into the next
		if (client.level != queueLevel) {
			queueLevel = client.level;
			queue.clear();
		}
		if (!isEnabled() || client.player == null || client.getConnection() == null) {
			if (queue.waiting() > 0) {
				queue.clear();
			}
			return;
		}
		if (pingAskedAt != NOT_ASKED) {
			int ping = context.ping();
			if (ping >= 0) {
				queue.add("request " + requestNumber++, PartyCommands.pingReply(ping));
				pingAskedAt = NOT_ASKED;
			} else if (clock.getAsLong() - pingAskedAt > PING_WAIT_MILLIS) {
				// no answer from the server: nothing is said
				pingAskedAt = NOT_ASKED;
			}
		}
		String next = nextToSend();
		if (next != null) {
			client.getConnection().sendCommand(next);
		}
	}

	/** @return the command that goes out now, taken from the queue, or null */
	String nextToSend() {
		// the player left the party or the island while the answer to an own line waited: it is not sent any more
		ownAnswers.entrySet().removeIf(each -> {
			boolean left = PartyList.INSTANCE.knownAlone() || !Objects.equals(each.getValue(), island.get());
			if (left && queue.drop(each.getKey()) && DebugHooks.ACTIVE) {
				DebugHooks.log(SkyBlockDebug.PARTY, "Party command answer to the own line dropped: the party or the island was left");
			}
			return left;
		});
		AnnouncementQueue.Waiting next = queue.poll();
		if (next != null) {
			ownAnswers.remove(next.event());
		}
		if (queue.waiting() == 0) {
			ownAnswers.clear();
		}
		if (queue.waiting() == 0) {
			queue.forgetEvents();
		}
		if (next == null) {
			return null;
		}
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.PARTY, "Party command answer sent: /{}", next.text());
		}
		return next.text();
	}

	/** @return the player's own name, or "" outside a world */
	private static String playerName() {
		Minecraft client = Minecraft.getInstance();
		return client == null || client.player == null ? "" : client.player.getName().getString();
	}

	private void sampleTicks() {
		long now = System.currentTimeMillis();
		if (now - lastSampleAt < MILLIS_PER_SECOND) {
			return;
		}
		lastSampleAt = now;
		int slot = sampleCount++ % TPS_SAMPLES;
		tickSamples[slot] = ServerTicks.count();
		timeSamples[slot] = now;
	}

	/** @return the server's ticks per second over the last ten seconds, "19.8", or "?" before there are enough */
	private String tps() {
		if (sampleCount < 2) {
			return "?";
		}
		int newest = (sampleCount - 1) % TPS_SAMPLES;
		int oldest = sampleCount < TPS_SAMPLES ? 0 : sampleCount % TPS_SAMPLES;
		long ticks = tickSamples[newest] - tickSamples[oldest];
		long millis = timeSamples[newest] - timeSamples[oldest];
		if (millis <= 0) {
			return "?";
		}
		double rate = Math.min(TICKS_PER_SECOND, ticks * (double) MILLIS_PER_SECOND / millis);
		return String.valueOf(Math.round(rate * 10) / 10.0);
	}

	private final PartyCommands.Context context = new PartyCommands.Context() {
		@Override
		public String self() {
			return self.get();
		}

		@Override
		public PartyList.Lead lead() {
			return PartyList.INSTANCE.lead();
		}

		@Override
		public String lastLeft() {
			return PartyList.INSTANCE.lastLeft();
		}

		@Override
		public String coords() {
			Minecraft client = Minecraft.getInstance();
			if (client.player == null) {
				return "?";
			}
			BlockPos pos = client.player.blockPosition();
			return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
		}

		@Override
		public int ping() {
			// the ping Lumio measures, the info bar's value: the latency in the player list is a fixed number on Hypixel
			return ServerPing.millis(System.currentTimeMillis(), PING_FRESH_MILLIS);
		}

		@Override
		public String tps() {
			return PartyCommandsFeature.this.tps();
		}

		@Override
		public int fps() {
			// as the info bar shows it
			return dev.tim1337.lumio.api.experimental.util.ShownFps.now();
		}

		@Override
		public String time() {
			return LocalTime.now().format(CLOCK);
		}

		@Override
		public int roll(int most) {
			return ThreadLocalRandom.current().nextInt(most) + 1;
		}
	};
}
