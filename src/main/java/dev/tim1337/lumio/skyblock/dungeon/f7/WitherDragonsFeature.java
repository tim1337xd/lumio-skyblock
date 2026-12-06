package dev.tim1337.lumio.skyblock.dungeon.f7;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.LumioChat;
import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.draw.TextScale;
import dev.tim1337.lumio.api.experimental.util.FeatureGuard;
import dev.tim1337.lumio.api.experimental.util.ServerParticles;
import dev.tim1337.lumio.api.experimental.util.ServerSounds;
import dev.tim1337.lumio.api.experimental.util.ServerTicks;
import dev.tim1337.lumio.api.experimental.util.Sight;
import dev.tim1337.lumio.api.feature.AddonPanel;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.Toggle;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import dev.tim1337.lumio.skyblock.dungeon.Dungeon;
import dev.tim1337.lumio.skyblock.dungeon.DungeonFloor;
import dev.tim1337.lumio.skyblock.dungeon.TabularText;
import dev.tim1337.lumio.skyblock.dungeon.f7.DragonPriority.TeamSplit;
import dev.tim1337.lumio.skyblock.hud.PlainFit;
import dev.tim1337.lumio.skyblock.hud.TitleQueue;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * The Wither Dragons of Master Mode 7's last phase (P5), from what the client is shown only: the spawn particles at the statues, the dragons
 * in view, the armor stands of Ice Spray, the player's own arrow-hit sound and the boss's lines. When a dragon is about to spawn, a title says
 * which (and with a priority which one to go to, {@link DragonPriority}), a beam stands at its statue with the seconds to its spawn; each live
 * dragon the player sees gets its outline and its health above it; a panel shows the dragon being fought with its health, Ice Spray and the
 * player's arrows on it; the chat says how long each dragon took and, at the end, the whole phase. It never sends or clicks anything.
 */
public class WitherDragonsFeature extends AddonPanel {
	/** Necron's last line: the Wither King's phase starts. */
	static final String PHASE_START = "[BOSS] Necron: All this, for nothing...";
	/** The sound the game plays to the player whose arrow hit. */
	static final String ARROW_HIT_SOUND = "minecraft:entity.arrow.hit_player";
	/** An Ice Spray stand this close to a live dragon sprays it. */
	static final double ICE_SPRAY_REACH = 8.0;
	/** An arrow hit counts for a dragon while the player is this close to its area. */
	static final double ARROW_REACH = 25.0;
	/** Two dragons whose particles come this close together spawn together: the title waits that long for the second. */
	static final long PAIR_WAIT_TICKS = 4;
	/** How often whether the player sees each dragon is looked at again. */
	private static final int SIGHT_EVERY_TICKS = 4;
	private static final int TITLE_FADE_IN_TICKS = 2;
	private static final int TITLE_STAY_TICKS = 40;
	private static final int TITLE_FADE_OUT_TICKS = 8;
	/** The detections the debug view keeps. */
	private static final int RECENT_DETECTIONS = 16;
	private static final EquipmentSlot[] ICE_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.CHEST};
	private static final WitherDragon[] ALL = WitherDragon.values();
	private static final int DRAGONS = ALL.length;

	private static final int WIDTH = 150;
	private static final int PAD = PanelKit.PAD;
	private static final int HEADER = 16;
	private static final int ROW = 13;
	private static final int ROWS = 3;
	private static final String HEADER_TEXT = "DRAGON";
	private static final String HEALTH = "Health";
	/** The first row's label while the dragon is not there yet: its countdown instead of its health. */
	private static final String SPAWNS = "Spawns in";
	private final String[] labels = {HEALTH, "Ice Spray", "Arrows"};
	private static final String QUIET = "—";
	/** The widest values, measured for the width of a Plain panel so it does not change as they count. */
	private static final String[] WIDEST = {"in 0.0 s", "0.0 s", "000"};
	/** About how much wider a section label's spaced capitals are than the same word in bold, for the width of a Plain panel. */
	private static final float LABEL_TRACKING = 1.2f;

	private final Toggle spawnAlert = add(make().toggle("spawn_alert", Component.literal("Spawn alert"), true), "Spawns", "A title and a beam at the statue");
	private final Choice<TeamSplit> teamSplit = add(make().choice("team_split", Component.literal("Team split"), TeamSplit.CLASS_SPLIT,
		value -> Component.literal(value.label()), Choice.Style.RADIO), "Spawns", "When two dragons spawn together");
	private final Toggle statueTimers = add(make().toggle("statue_timers", Component.literal("Statue timers"), true), "Spawns");
	private final Toggle dragonBoxes = add(make().toggle("dragon_boxes", Component.literal("Dragon boxes"), true), "Dragons", "With their health");
	private final Toggle debuffPanel = add(make().toggle("debuff_panel", Component.literal("Debuff panel"), true), "Dragons");
	private final Toggle killTimes = add(make().toggle("kill_times", Component.literal("Kill times"), true), "Dragons", "In the chat, only for you");

	private final DragonFight fight = new DragonFight();
	private final DragonDrawing drawing = new DragonDrawing();
	/** The live dragons the client has, by color; null where none is. */
	private final EnderDragon[] bodies = new EnderDragon[DRAGONS];
	private final boolean[] seen = new boolean[DRAGONS];
	/** The armor stands in packed ice near a live dragon last tick, by entity id: a stand new to it is a new spray. */
	private IntOpenHashSet iced = new IntOpenHashSet();
	private IntOpenHashSet icedNow = new IntOpenHashSet();
	/** Whether the Wither King's phase is on in an M7 run. */
	private boolean phase;
	private boolean phaseDone;
	private ClientLevel level;
	/** When the spawn title is due, NONE while none waits. */
	private long alertAt = DragonFight.NONE;
	/** The dragon the priority picked last, null without one. */
	private WitherDragon priority;
	/** The dragon the panel shows: the one being fought, or the next one spawning. */
	private WitherDragon target;
	private int sightTicks;
	private final List<String> detections = new ArrayList<>();

	/** The panel's texts, made once a tick. */
	private String nameText = "";
	private int nameRgb;
	private final String[] values = {QUIET, QUIET, QUIET};
	private final int[] valueRgb = new int[ROWS];
	private final PlainFit fit = new PlainFit();

	public WitherDragonsFeature() {
		super("wither_dragons", "Wither Dragons", "M7: dragon spawns, priority, health, debuffs.", false, Anchor.LEFT, false, 8f, 150f);
		defaultPlaceOn(Screen.MEDIUM, Anchor.LEFT, false, 8f, 178f);
		defaultPlaceOn(Screen.SMALL, Anchor.LEFT, false, 4f, 224f, 0.6f);
		iconRgb(SystemColors.PURPLE_RGB);
		iconName("skull");
		summary("Spawns, priority, health, Ice Spray");
		lookIn("Look");
		badge("M7 · P5");
		offerNoBackground();
		teamSplit.under(spawnAlert);
	}

	/** The particles, sounds, lines, ticks and drawing it follows; once while the add-on starts. */
	public void register() {
		ServerParticles.listenInDetail(this::particle);
		ServerSounds.listen(this::sound);
		Dungeon.listen(new Dungeon.Listener() {
			@Override
			public void serverLine(String line) {
				if (line.equals(PHASE_START)) {
					startPhase();
				}
			}

			@Override
			public void phaseChanged(Dungeon.Phase now) {
				if (now == Dungeon.Phase.DONE) {
					finishPhase();
				}
			}

			@Override
			public void runEnded() {
				finishPhase();
			}

			@Override
			public void left() {
				reset();
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(FeatureGuard.of(id()).tick(this::tick));
		LevelRenderEvents.COLLECT_SUBMITS.register(FeatureGuard.of(id()).world(this::draw));
	}

	/** @return whether the module works now: on, in the boss of an M7 run */
	private boolean here() {
		return isEnabled() && Dungeon.inBoss() && Dungeon.floor() == DungeonFloor.M7;
	}

	private boolean active() {
		return phase && here();
	}

	private void startPhase() {
		if (!here() || phase) {
			return;
		}
		phase = true;
		phaseDone = false;
		fight.startPhase(ServerTicks.count());
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.DUNGEON, "Wither Dragons: phase 5 started at tick {}", ServerTicks.count());
		}
	}

	/** The phase is over: the whole phase's time in the chat, once. */
	private void finishPhase() {
		if (!phase || phaseDone) {
			return;
		}
		phaseDone = true;
		long ticks = fight.phaseTicks(ServerTicks.count());
		if (killTimes.get() && isEnabled() && ticks >= 0) {
			LumioChat.info(Component.literal("Phase 5 took " + DragonFight.seconds(ticks) + ", " + fight.killed() + " of " + DRAGONS + " dragons"));
		}
	}

	private void reset() {
		phase = false;
		phaseDone = false;
		fight.reset();
		drawing.clear();
		Arrays.fill(bodies, null);
		Arrays.fill(seen, false);
		iced.clear();
		alertAt = DragonFight.NONE;
		priority = null;
		target = null;
		detections.clear();
	}

	/** A packet of the server's particles: a dragon's spawn particles start its timer. Called for every packet, so it leaves at once outside the phase. */
	private void particle(ParticleOptions particle, double x, double y, double z, float spreadX, float spreadY, float spreadZ, float speed, int count) {
		if (!phase) {
			return;
		}
		WitherDragon dragon = WitherDragon.ofSpawnParticle(particle.getType() == ParticleTypes.FLAME, x, y, z, spreadX, spreadY, spreadZ, speed, count);
		if (dragon == null || !active()) {
			return;
		}
		long tick = ServerTicks.count();
		if (fight.particle(dragon, tick)) {
			spawnSeen(dragon, tick, x, y, z);
		}
	}

	/** A dragon's spawn began: the title waits a moment for a second dragon spawning together with it. */
	void spawnSeen(WitherDragon dragon, long tick, double x, double y, double z) {
		if (alertAt == DragonFight.NONE) {
			alertAt = tick + PAIR_WAIT_TICKS;
		}
		if (detections.size() >= RECENT_DETECTIONS) {
			detections.remove(0);
		}
		detections.add("tick " + tick + ": " + dragon.label() + " spawning, particle at " + x + " " + y + " " + z);
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.DUNGEON, "Wither Dragons: {} spawn particle at {} {} {}, tick {}", dragon.label(), x, y, z, tick);
		}
	}

	/** A sound of the server: the player's own arrow hit counts for the dragon being fought nearby. */
	private void sound(String id, double x, double y, double z, float volume, float pitch) {
		if (!phase || !ARROW_HIT_SOUND.equals(id) || !active()) {
			return;
		}
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return;
		}
		WitherDragon hit = target != null && fight.alive(target) && target.distanceToArea(player.getX(), player.getY(), player.getZ()) <= ARROW_REACH ? target : null;
		if (hit == null) {
			double nearest = ARROW_REACH;
			for (WitherDragon dragon : ALL) {
				double distance = dragon.distanceToArea(player.getX(), player.getY(), player.getZ());
				if (fight.alive(dragon) && distance <= nearest) {
					nearest = distance;
					hit = dragon;
				}
			}
		}
		if (hit != null) {
			fight.arrowHit(hit);
		}
	}

	/** Once a client tick: the phase, the dragons, Ice Spray, the title when due, and what to show. */
	public void tick(Minecraft client) {
		if (client.level != level) {
			level = client.level;
			reset();
		}
		if (!here() || client.level == null || client.player == null) {
			if (phase || target != null) {
				reset();
			}
			return;
		}
		if (!phase && F7State.phase() == F7Progress.Phase.WITHER_KING) {
			// switched on in the middle of the phase, or Necron's line was missed: the boss's own lines say it is on
			startPhase();
		}
		if (!phase) {
			return;
		}
		long tick = ServerTicks.count();
		fight.tick(tick);
		scan(client, tick);
		follow(tick);
		if (++sightTicks >= SIGHT_EVERY_TICKS) {
			sightTicks = 0;
			for (int i = 0; i < DRAGONS; i++) {
				seen[i] = bodies[i] != null && Sight.partlyVisible(client, bodies[i].getBoundingBox());
			}
		}
		if (alertAt != DragonFight.NONE && tick >= alertAt) {
			alertAt = DragonFight.NONE;
			alert(tick);
		}
		target = target(client.player, tick);
		refreshTexts(tick);
		show(tick);
	}

	/** Looks once through the entities: new dragons in their areas, and armor stands that turned to packed ice near a live dragon. */
	private void scan(Minecraft client, long tick) {
		icedNow.clear();
		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity instanceof EnderDragon body) {
				if (body.isRemoved() || body.getHealth() <= 0f || tracked(body)) {
					continue;
				}
				WitherDragon dragon = WitherDragon.ofPlace(body.getX(), body.getZ());
				if (dragon != null && bodies[dragon.ordinal()] == null) {
					bodies[dragon.ordinal()] = body;
					fight.appeared(dragon, tick);
					fight.health(dragon, body.getHealth());
					if (DebugHooks.ACTIVE) {
						DebugHooks.log(SkyBlockDebug.DUNGEON, "Wither Dragons: {} appeared at {} {} {}, tick {}, health {}", dragon.label(), body.getX(), body.getY(),
							body.getZ(), tick, body.getHealth());
					}
				}
			} else if (entity instanceof ArmorStand stand && wearsIce(stand)) {
				WitherDragon sprayed = nearestLive(stand, ICE_SPRAY_REACH);
				if (sprayed != null) {
					icedNow.add(stand.getId());
					if (!iced.contains(stand.getId())) {
						fight.iceSpray(sprayed, tick);
					}
				}
			}
		}
		IntOpenHashSet before = iced;
		iced = icedNow;
		icedNow = before;
	}

	private boolean tracked(EnderDragon body) {
		for (EnderDragon each : bodies) {
			if (each == body) {
				return true;
			}
		}
		return false;
	}

	private static boolean wearsIce(ArmorStand stand) {
		for (EquipmentSlot slot : ICE_SLOTS) {
			if (stand.getItemBySlot(slot).is(Items.PACKED_ICE)) {
				return true;
			}
		}
		return false;
	}

	/** @return the live dragon nearest to an entity within a reach, or null */
	private WitherDragon nearestLive(Entity entity, double reach) {
		WitherDragon nearest = null;
		double best = reach * reach;
		for (int i = 0; i < DRAGONS; i++) {
			EnderDragon body = bodies[i];
			if (body != null) {
				double distance = body.distanceToSqr(entity);
				if (distance <= best) {
					best = distance;
					nearest = ALL[i];
				}
			}
		}
		return nearest;
	}

	/** The live dragons' health; a dragon at 0 or gone from the world died. */
	private void follow(long tick) {
		for (int i = 0; i < DRAGONS; i++) {
			EnderDragon body = bodies[i];
			if (body == null) {
				continue;
			}
			WitherDragon dragon = ALL[i];
			float health = body.isRemoved() ? 0f : body.getHealth();
			fight.health(dragon, health);
			if (health > 0f) {
				continue;
			}
			bodies[i] = null;
			seen[i] = false;
			long lived = fight.died(dragon, tick);
			if (DebugHooks.ACTIVE) {
				DebugHooks.log(SkyBlockDebug.DUNGEON, "Wither Dragons: {} died at tick {} ({}), lived {} ticks", dragon.label(), tick,
					body.isRemoved() ? "removed" : "health 0", lived);
			}
			if (lived >= 0 && killTimes.get()) {
				LumioChat.info(colored(dragon).append(Component.literal(" dead in " + DragonFight.seconds(lived))));
			}
		}
	}

	/** The title for the dragons spawning now: which ones, and with a priority, which one to go to. */
	private void alert(long tick) {
		Set<WitherDragon> spawning = fight.spawningNow(tick);
		if (spawning.isEmpty()) {
			return;
		}
		WitherDragon pick = DragonPriority.pick(spawning, fight.spawnsStarted() - spawning.size(), Dungeon.selfClass(), teamSplit.get());
		if (pick != null) {
			priority = pick;
		}
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.DUNGEON, "Wither Dragons: spawning {}, class {}, split {}, pick {}", spawning, Dungeon.selfClass(), teamSplit.get(), pick);
		}
		if (!spawnAlert.get()) {
			return;
		}
		MutableComponent names = Component.empty();
		int i = 0;
		for (WitherDragon dragon : spawning) {
			if (i > 0) {
				names.append(Component.literal(i == spawning.size() - 1 ? " and " : ", "));
			}
			names.append(colored(dragon));
			i++;
		}
		names.append(Component.literal(spawning.size() == 1 ? " is spawning" : " are spawning"));
		if (pick == null) {
			TitleQueue.show(names, Component.empty(), TITLE_FADE_IN_TICKS, TITLE_STAY_TICKS, TITLE_FADE_OUT_TICKS, true);
		} else {
			TitleQueue.show(Component.literal("Go: " + pick.label()).withColor(pick.rgb()), names, TITLE_FADE_IN_TICKS, TITLE_STAY_TICKS, TITLE_FADE_OUT_TICKS,
				true);
		}
	}

	private static MutableComponent colored(WitherDragon dragon) {
		return Component.literal(dragon.label()).withColor(dragon.rgb());
	}

	/**
	 * @return the dragon the panel shows: the nearest live one the player sees, else the priority's pick while alive, else the nearest live one;
	 *         with none alive, the pick or the first one spawning; null with none
	 */
	private WitherDragon target(LocalPlayer player, long tick) {
		WitherDragon nearestSeen = null;
		WitherDragon nearestLive = null;
		double bestSeen = Double.MAX_VALUE;
		double bestLive = Double.MAX_VALUE;
		for (int i = 0; i < DRAGONS; i++) {
			if (bodies[i] == null) {
				continue;
			}
			double distance = bodies[i].distanceToSqr(player);
			if (seen[i] && distance < bestSeen) {
				bestSeen = distance;
				nearestSeen = ALL[i];
			}
			if (distance < bestLive) {
				bestLive = distance;
				nearestLive = ALL[i];
			}
		}
		if (nearestSeen != null) {
			return nearestSeen;
		}
		if (priority != null && fight.alive(priority)) {
			return priority;
		}
		if (nearestLive != null) {
			return nearestLive;
		}
		if (priority != null && fight.spawning(priority, tick)) {
			return priority;
		}
		for (WitherDragon dragon : ALL) {
			if (fight.spawning(dragon, tick)) {
				return dragon;
			}
		}
		return null;
	}

	/** The panel's texts for this tick. */
	private void refreshTexts(long tick) {
		if (target == null) {
			return;
		}
		nameText = target.label();
		nameRgb = target.rgb();
		if (fight.alive(target)) {
			labels[0] = HEALTH;
			float health = fight.health(target);
			values[0] = DragonHealth.text(health);
			valueRgb[0] = DragonHealth.rgb(health);
		} else {
			labels[0] = SPAWNS;
			values[0] = DragonFight.secondsLeft(fight.ticksToSpawn(target, tick));
			valueRgb[0] = target.rgb();
		}
		long ice = fight.iceSprayLeft(target, tick);
		values[1] = ice < 0 ? QUIET : DragonFight.secondsLeft(ice);
		valueRgb[1] = ice < 0 ? 0 : WitherDragon.BLUE.rgb();
		values[2] = Integer.toString(fight.arrows(target));
		valueRgb[2] = HudTheme.text();
	}

	/** What the world shows this tick: the boxes and health of the dragons seen, the beams and timers at the statues. */
	private void show(long tick) {
		for (int i = 0; i < DRAGONS; i++) {
			WitherDragon dragon = ALL[i];
			EnderDragon body = dragonBoxes.get() && seen[i] ? bodies[i] : null;
			float health = fight.health(dragon);
			drawing.body(dragon, body, DragonHealth.text(health), DragonHealth.rgb(health));
			long left = fight.ticksToSpawn(dragon, tick);
			drawing.statue(dragon, left >= 0 && spawnAlert.get(), left >= 0 && statueTimers.get() ? DragonFight.secondsLeft(left) : null);
		}
	}

	private void draw(LevelRenderContext context) {
		if (active()) {
			drawing.draw(context);
		}
	}

	private boolean shownNow() {
		return active() && debuffPanel.get() && target != null;
	}

	@Override
	public boolean shown(Minecraft client) {
		return shownNow() || simulated() && debuffPanel.get();
	}

	@Override
	public boolean inEditorWhenHidden() {
		return true;
	}

	@Override
	public int panelWidth() {
		return fit.width(WIDTH, !hasBackground());
	}

	@Override
	public int panelHeight() {
		return PAD + HEADER + ROWS * ROW + PAD;
	}

	@Override
	public void drawPanel(Canvas ui, GuiGraphicsExtractor graphics, Minecraft client) {
		int width = panelWidth();
		drawGlass(ui, width, panelHeight(), PanelKit.RADIUS);
		boolean sample = !shownNow();
		String name = sample ? WitherDragon.RED.label() : nameText;
		int rgb = sample ? WitherDragon.RED.rgb() : nameRgb;
		PanelKit.sectionLabel(ui, HEADER_TEXT, PAD, PAD);
		ui.textAtScaledBold(name, width - PAD - ui.boldWidthScaled(name, TextScale.BODY), PAD, TextScale.BODY, 0xFF000000 | rgb);
		fit.begin();
		fit.row(PAD + ui.boldWidthScaled(HEADER_TEXT, TextScale.SMALL) * LABEL_TRACKING, ui.boldWidthScaled(name, TextScale.BODY));
		int y = PAD + HEADER;
		for (int i = 0; i < ROWS; i++) {
			String value = sample ? sampleValue(i) : values[i];
			int color = sample ? sampleColor(i) : valueRgb[i] == 0 ? HudTheme.secondary() : 0xFF000000 | valueRgb[i];
			ui.textAtScaled(labels[i], PAD, y, TextScale.SMALL, HudTheme.secondary());
			TabularText.drawRight(ui, value, width - PAD, y, TextScale.SMALL, true, color);
			fit.row(PAD + ui.widthScaled(labels[i], TextScale.SMALL),
				Math.max(TabularText.width(ui, WIDEST[i], TextScale.SMALL, true), TabularText.width(ui, value, TextScale.SMALL, true)));
			y += ROW;
		}
		fit.end();
	}

	/** The HUD editor's example: a dragon at 497M under Ice Spray, with 14 arrows on it. */
	private static String sampleValue(int row) {
		return switch (row) {
			case 0 -> "497M";
			case 1 -> "3.2 s";
			default -> "14";
		};
	}

	private static int sampleColor(int row) {
		return switch (row) {
			case 0 -> 0xFF000000 | DragonHealth.YELLOW;
			case 1 -> 0xFF000000 | WitherDragon.BLUE.rgb();
			default -> HudTheme.text();
		};
	}

	/** The state for a debug tool's view ("skyblock.dragons"): the phase, each dragon, the priority and the last spawn detections. */
	public List<String> debugLines() {
		List<String> lines = new ArrayList<>();
		long tick = ServerTicks.count();
		lines.add("phase5: " + (phase ? "yes" : "no") + (phaseDone ? " (done)" : "") + ", here: " + here() + ", tick " + tick + ", phase ticks "
			+ fight.phaseTicks(tick));
		lines.add("spawns started: " + fight.spawnsStarted() + ", killed: " + fight.killed() + ", priority: " + priority + ", target: " + target + ", class: "
			+ Dungeon.selfClass() + ", split: " + teamSplit.get());
		for (WitherDragon dragon : ALL) {
			int i = dragon.ordinal();
			lines.add(dragon.label() + ": alive " + fight.alive(dragon) + ", seen " + seen[i] + ", spawn in " + fight.ticksToSpawn(dragon, tick) + " ticks, health "
				+ fight.health(dragon) + ", ice " + fight.iceSprayLeft(dragon, tick) + ", arrows " + fight.arrows(dragon) + ", entity "
				+ (bodies[i] == null ? "none" : bodies[i].getId()));
		}
		lines.addAll(detections);
		return lines;
	}
}
