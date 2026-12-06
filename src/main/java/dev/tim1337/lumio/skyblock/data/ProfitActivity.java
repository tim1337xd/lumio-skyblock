package dev.tim1337.lumio.skyblock.data;

import dev.tim1337.lumio.api.experimental.util.FeatureGuard;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/**
 * The player's current Hypixel SkyBlock activity, told from the player's own actions only: a block broken, a cast or a reel, a quest mob killed, a
 * crop counted. Holding a tool or carrying items never counts (2026-11-28). Every activity follows one rule for its panels: they show while it
 * happens and for its "Stays after activity" time after the last action, then hide; a world change (a warp, a lobby switch) hides them at once
 * until the next action. Nothing is requested from the server.
 */
public enum ProfitActivity {
	MINING("Mining"),
	FARMING("Farming"),
	SLAYER("Slayers"),
	FISHING("Fishing"),
	/** Glacite Mineshaft corpses: its time is time spent in a mineshaft, and its loot is reported in chat, so it takes nothing from the other activities. */
	CORPSES("Corpse"),
	/** The Experimentation Table: its time is time in its menus, and its rewards come from its summary menu. */
	EXPERIMENTS("Experiments"),
	/** Dragon fights: its time is the fight, and what is picked up during and just after one is its own. */
	DRAGONS("Dragon"),
	/** Diana's Mythological Ritual: hunting burrows in the Hub, told by the Diana module; what lands meanwhile is its own. */
	DIANA("Diana");

	/** Every activity, made once: {@link #values()} copies the array on every call, and the tick asks for it every tick. */
	private static final ProfitActivity[] ALL = values();

	private final String title;
	private long lastSeen;
	private boolean now;

	ProfitActivity(String title) {
		this.title = title;
	}

	public String title() {
		return title;
	}

	/** @return whether the activity is happening right now */
	public boolean now() {
		return now;
	}

	/** @return whether the activity happened within the last given milliseconds */
	public boolean within(long millis) {
		return now || System.currentTimeMillis() - lastSeen < millis;
	}

	public long lastSeen() {
		return lastSeen;
	}

	/** How long its panels stay after its last action: the tracker's "Stays after activity", 1 min until its panel sets it. */
	private java.util.function.LongSupplier stay = () -> 60_000L;
	/** Whether the world changed since its last action: its panels then stay hidden until it happens again. */
	private boolean leftWorld;

	/** Takes how long this activity's panels stay after its last action from its tracker's setting. */
	public void stayAfter(java.util.function.LongSupplier stay) {
		this.stay = stay;
	}

	/**
	 * @return whether this activity's panels should show: while it happens and for its "Stays after activity" time after the last action, not after
	 *         a world change until it happens again. All panels of one activity appear and disappear together.
	 */
	public boolean engaged() {
		return engaged;
	}

	/** {@link #engaged()} as computed in the last tick: many panels query it every frame. */
	private boolean engaged;

	boolean workOutEngaged(long now) {
		return !leftWorld && (this.now || lastSeen > 0 && now - lastSeen < stay.getAsLong());
	}

	// ------------------------------------------------------------------------------------------------ player input

	private static long lastSwing;
	/** When a block was last being broken (the game's own breaking state): what mining is, rather than a swing at the air. */
	private static long lastBreak;
	/** How long mining counts after the last block broken or ability used, so it does not flicker between blocks. */
	private static final long MINING_WINDOW_MILLIS = 15_000L;
	private static long lastMove;
	private static double lastX;
	private static double lastY;
	private static double lastZ;
	private static float lastYaw;
	private static float lastPitch;

	/** @return whether the player did anything in the last two minutes; an AFK player does not count as active */
	public static boolean awake() {
		return System.currentTimeMillis() - lastMove < 120_000L;
	}

	private static String heldId(Minecraft client) {
		ItemStack held = client.player.getMainHandItem();
		String id = ItemGains.idOf(held);
		if (id != null) {
			return id;
		}
		return held.isEmpty() ? "" : held.getHoverName().getString().toUpperCase(Locale.ROOT).replace(' ', '_');
	}

	private static boolean miningTool(String id) {
		return id.contains("PICKAXE") || id.contains("DRILL") || id.contains("GAUNTLET") || id.contains("PICKONIMBUS");
	}

	/** @return whether a SkyBlock item id is a farming tool: hoes, dicers, knives, the fungi cutter, the coco chopper, the rookie axe */
	public static boolean farmingTool(String id) {
		return id.contains("HOE") || id.contains("DICER") || id.contains("KNIFE") || id.contains("FUNGI_CUTTER") || id.contains("CACTUS_KNIFE")
			|| id.contains("COCO_CHOPPER") || id.contains("AXE") && id.contains("ROOKIE");
	}

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(FeatureGuard.shared("activities").tick(ProfitActivity::tick));
	}

	/** The last level, and until when a level change is in progress. */
	private static Object lastLevel;
	private static long changingUntil;

	/**
	 * @return whether the world just changed (a warp, entering a mineshaft) and the location is not known yet: the scoreboard and player list are
	 *         briefly empty then. Panels keep their previous state meanwhile instead of disappearing for a second and coming back.
	 */
	public static boolean changingWorld() {
		return System.currentTimeMillis() < changingUntil && (SkyBlockArea.island().isEmpty() || !SkyBlock.inSkyBlock());
	}

	private static void tick(Minecraft client) {
		long now = System.currentTimeMillis();
		if (client.level != lastLevel) {
			lastLevel = client.level;
			changingUntil = now + 8000L;
			// a warp, a lobby switch, another server: every tracker's panels hide at once, until its activity happens in the new place
			worldChanged(now);
		}
		// nothing is told until the new world is known
		if (client.level != null && changingWorld()) {
			return;
		}
		if (client.level == null || client.player == null || !SkyBlock.inSkyBlock()) {
			for (ProfitActivity activity : ALL) {
				activity.now = false;
				activity.engaged = false;
			}
			return;
		}
		try {
			see(client, now);
		} finally {
			for (ProfitActivity activity : ALL) {
				activity.engaged = activity.workOutEngaged(now);
			}
		}
	}

	/** When the world last changed: an action before it keeps counting gains for a while, but shows no panel in the new world. */
	private static long worldChangedAt;

	static void worldChanged(long now) {
		worldChangedAt = now;
		// the line stayed in the old world: its going is no reel
		hadLine = false;
		for (ProfitActivity activity : ALL) {
			activity.now = false;
			activity.engaged = false;
			activity.leftWorld = true;
		}
	}

	private static void see(Minecraft client, long now) {
		if (client.options.keyAttack.isDown() || client.gameMode != null && client.gameMode.isDestroying()) {
			lastSwing = now;
		}
		double x = client.player.getX();
		double y = client.player.getY();
		double z = client.player.getZ();
		if (x != lastX || y != lastY || z != lastZ || client.player.getYRot() != lastYaw || client.player.getXRot() != lastPitch || now - lastSwing < 1000) {
			lastMove = now;
			lastX = x;
			lastY = y;
			lastZ = z;
			lastYaw = client.player.getYRot();
			lastPitch = client.player.getXRot();
		}
		String held = heldId(client);
		boolean breaking = client.gameMode != null && client.gameMode.isDestroying();
		boolean mining = mining(held, breaking, client.options.keyUse.isDown(), SkyBlockArea.inMines(), SkyBlockArea.inGarden(), now);
		boolean farming = farming(held, breaking, SkyBlockArea.inGarden(), now);
		boolean slayer = slaying(SkyBlockArea.slayerQuest(), SkyBlockArea.slayerProgressWithin(30_000L) || SkyBlockArea.slayerBossUp(), SkyBlockArea.bossSlain(),
			mining, farming, now);
		boolean fishing = fishing(client.player.fishing != null, FishingRods.holding(client.player.getMainHandItem()), mining, farming, now);
		set(MINING, mining && awake(), now, Math.max(lastBreak, lastAbility));
		set(FARMING, farming && awake(), now, lastCrop);
		set(SLAYER, slayer && awake(), now, now);
		set(FISHING, fishing && awake(), now, lastCast);
		set(CORPSES, SkyBlockArea.inMineshaft() && awake(), now, now);
		set(EXPERIMENTS, experimentsNow && awake(), now, now);
		set(DRAGONS, dragonFightNow, now, now);
		set(DIANA, dianaNow && awake(), now, now);
	}

	/** Told by the trackers that see them: a menu of the table is open, a dragon fight is on. */
	private static boolean experimentsNow;
	private static boolean dragonFightNow;
	private static boolean dianaNow;

	public static void experiments(boolean now) {
		experimentsNow = now;
	}

	public static void dragonFight(boolean now) {
		dragonFightNow = now;
	}

	/** Told by the Diana module: the player hunts burrows in the Hub during the ritual. */
	public static void diana(boolean now) {
		dianaNow = now;
	}

	private static long lastCast;
	private static boolean hadLine;
	/** When the farming tool last counted a crop or broke a block. */
	private static long lastCrop;
	/** How long farming counts after the last crop, so it does not flicker between rows. */
	private static final long FARMING_WINDOW_MILLIS = 15_000L;

	/**
	 * @param breaking whether the game breaks a block now
	 * @param useKey   whether the use key is down: a pickaxe ability (Pickobulus is thrown and breaks blocks without a swing)
	 * @return whether the player mines: blocks broken with a mining tool, or its ability used, within the last moments, on a mining island only;
	 *         holding it, swinging it at the air, or a pickaxe in the Hub, on the private island, in the Garden or in a dungeon is not mining
	 *         (2026-11-28)
	 */
	static boolean mining(String held, boolean breaking, boolean useKey, boolean inMines, boolean inGarden, long now) {
		if (breaking) {
			lastBreak = now;
		}
		if (miningTool(held) && useKey) {
			lastAbility = now;
		}
		return miningTool(held) && (now - lastBreak < MINING_WINDOW_MILLIS || now - lastAbility < MINING_WINDOW_MILLIS) && inMines && !inGarden;
	}

	/**
	 * @param progressing whether a quest mob was killed in the last half minute or the boss is up
	 * @return whether the player slays: an active quest alone is not slaying, only a progressing quest, a spawned boss or one just slain ("Boss
	 *         slain!" stays on the scoreboard until the quest is turned in: only its first minute counts, or it would keep itself active forever);
	 *         and not while breaking blocks with a mining or farming tool
	 */
	static boolean slaying(boolean quest, boolean progressing, boolean slain, boolean mining, boolean farming, long now) {
		if (slain && slainAt == 0) {
			slainAt = now;
		} else if (!slain) {
			slainAt = 0;
		}
		boolean fighting = quest && progressing || slain && now - slainAt < 60_000L;
		return fighting && !mining && !farming && !MINING.within(30_000L) && !FARMING.within(30_000L);
	}

	/**
	 * @return whether the player fishes: a cast or a reel with a real rod (the line appearing or going) within the last half minute; the wait for a
	 *         bite between them still counts. A line left out alone is no action, so an idle player stops fishing
	 */
	static boolean fishing(boolean lineOut, boolean rodHeld, boolean mining, boolean farming, long now) {
		if (lineOut != hadLine && rodHeld) {
			lastCast = now;
		}
		hadLine = lineOut;
		return now - lastCast < 30_000L && !mining && !farming;
	}

	/** The farming tool counted crops: a block broken, which is farming. */
	static void cropCounted(long now) {
		lastCrop = now;
	}

	/**
	 * @param held       the held item's id
	 * @param destroying whether the game breaks a block now (crops break at once, so mostly the tool's counter tells it, see {@link CropCounter})
	 * @return whether the player farms: a farming tool in hand that counted a crop or broke a block within the last moments, in the Garden
	 */
	static boolean farming(String held, boolean destroying, boolean inGarden, long now) {
		if (farmingTool(held) && destroying) {
			lastCrop = now;
		}
		return farmingTool(held) && now - lastCrop < FARMING_WINDOW_MILLIS && inGarden;
	}

	/** @return when a farming tool last counted a crop or broke a block */
	static long lastCrop() {
		return lastCrop;
	}
	/** When "Boss slain!" first appeared on the scoreboard; 0 while it is not shown. */
	private static long slainAt;

	/** @return the most recent activity: gains belong to it alone, not to every activity done shortly before */
	public static ProfitActivity latest() {
		ProfitActivity latest = null;
		for (ProfitActivity activity : ALL) {
			if (activity == CORPSES || activity == EXPERIMENTS || activity == DRAGONS) {
				continue; // their gains are their own, and never arrive as a gain of the latest activity
			}
			if (activity.lastSeen > 0 && (latest == null || activity.lastSeen > latest.lastSeen)) {
				latest = activity;
			}
		}
		return latest;
	}
	/** When a pickaxe ability was last used: a right click with the pickaxe, or the server's usage message. */
	private static long lastAbility;

	/** The server reported a pickaxe ability use ("You used your Pickobulus Pickaxe Ability!"): that counts as mining, like a swing. */
	public static void pickaxeAbilityUsed() {
		lastAbility = System.currentTimeMillis();
	}

	/** Forgets every activity and every action seen, as at the start of the game (for tests). */
	static void forget() {
		for (ProfitActivity activity : ALL) {
			activity.now = false;
			activity.engaged = false;
			activity.leftWorld = false;
			activity.lastSeen = 0;
		}
		worldChangedAt = 0;
		lastSwing = lastBreak = lastAbility = lastCrop = lastCast = slainAt = 0;
		hadLine = false;
	}

	/** @param actedAt when the player last did what makes it happen */
	static void set(ProfitActivity activity, boolean on, long now, long actedAt) {
		activity.now = on;
		if (on) {
			activity.lastSeen = now;
			if (actedAt >= worldChangedAt) {
				activity.leftWorld = false;
			}
		}
	}
}
