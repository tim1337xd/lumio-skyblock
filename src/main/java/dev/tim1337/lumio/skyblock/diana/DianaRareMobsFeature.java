package dev.tim1337.lumio.skyblock.diana;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.ui.SettingRows;
import dev.tim1337.lumio.api.experimental.util.TextColors;
import dev.tim1337.lumio.api.experimental.waypoint.AddonWaypoints;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.ColorChoice;
import dev.tim1337.lumio.api.setting.Slider;
import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.api.setting.MultiToggle;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import dev.tim1337.lumio.api.setting.Toggle;
import dev.tim1337.lumio.skyblock.SkyBlockAddon;
import dev.tim1337.lumio.skyblock.data.ChatGuard;
import dev.tim1337.lumio.skyblock.dungeon.DungeonHighlightsFeature;
import dev.tim1337.lumio.skyblock.hud.TitleEffect;
import dev.tim1337.lumio.skyblock.hud.TitleEffects;
import dev.tim1337.lumio.skyblock.hud.TitleOrder;
import dev.tim1337.lumio.skyblock.hud.TitleQueue;
import dev.tim1337.lumio.skyblock.misc.CocoonFeature;
import dev.tim1337.lumio.skyblock.world.MobOutlines;
import dev.tim1337.lumio.skyblock.world.TagBodies;
import dev.tim1337.lumio.skyblock.world.TeleportWatch;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Diana › Rare mobs, its sheet's sections under each other: Sharing (a table with a tick per mob: the party's as markers, and one party message for the
 * player's own, none at first; and one alert for another player's nearby, off at first); Highlight (the outline, hidden by the world, never through walls, red until a Shuriken is on
 * one); Loot share (its range and a chat line; the panel is switched with the panels); Alerts (one selection of mobs and drops for their titles and
 * sounds, each with its own switch); Sphinx, the riddle's right answer, with its own switch ({@link SphinxHelper}). Off at first.
 */
public final class DianaRareMobsFeature extends AddonFeature {
	private static final String SHARED_KEY = SkyBlockAddon.ID + ":diana_shared_";
	/** Who a picked line's mob is shown as when Lumio could not tell who wrote it. */
	private static final String PICKED_SENDER = "Chat";
	/** The sections of the sheet, in this order. */
	private static final String SHARING = "Sharing";
	private static final String HIGHLIGHT = "Highlight";
	private static final String LOOT_SHARE = "Loot share";
	private static final String ALERTS = "Alerts";
	private static final String SPHINX = "Sphinx";
	/** "Stays for" at first, in seconds. */
	private static final float TITLE_SECONDS = 3f;

	/** The table's two columns: which mobs a party message gives a marker for, all at first, and which of the player's own are posted, none at first. */
	private final Map<DianaMob, Toggle> showFor = new EnumMap<>(DianaMob.class);
	private final Map<DianaMob, Toggle> shareFor = new EnumMap<>(DianaMob.class);
	/** One alert for another player's rare mob the client has (2026-12-02, SBO's "Scan World for Rare-Mob" without its waypoint); off at first. */
	private final Toggle findAround = make().toggle("find_around", Component.literal("Find rare mobs around me"), false);
	private final Toggle highlight = make().toggle("highlight", Component.literal("Highlight"), true);
	private final Choice<DungeonHighlightsFeature.Look> look = make().choice("look", Component.literal("Style"), DungeonHighlightsFeature.Look.OUTLINE,
		value -> Component.literal(value.label));
	private final ColorChoice color = make().color("color", Component.literal("Color"), OUTLINE_RGB);
	/** "Red until Shuriken": the outline a light red until one is on the mob; the key is that of the "No Shuriken" tag it replaced. */
	private final Toggle redUntilShuriken = make().toggle("shuriken_tag", Component.literal("Red until Shuriken"), true);
	/** The loot share panel's range, and its one chat line, which comes with the panel off too. */
	private final Slider lootRange = make().slider(DianaSettingsMove.LOOT_RANGE, Component.literal("Range"), (float) LootShareRule.DEATH_REACH, 10f, 60f, 0)
		.step(5f).unit(" m");
	private final Toggle lootTell = make().toggle(DianaSettingsMove.LOOT_TELL, Component.literal("Tell me when I have it"), false);
	/** The one selection of the alerts: the rare mobs (the player's own, shared ones, another's found nearby) and the rare drops; all at first. */
	private final Map<DianaMob, Toggle> alertForMob = new EnumMap<>(DianaMob.class);
	private final Map<DianaDrop, Toggle> alertForDrop = new EnumMap<>(DianaDrop.class);
	private final Toggle sharedAlert = make().toggle("shared_title", Component.literal("Shared mobs too"), true);
	/** The titles of the selection, and their look (2026-12-01, DianaTitles.png). */
	private final Toggle titles = make().toggle(DianaSettingsMove.TITLES, Component.literal("Titles"), true);
	private final Choice<TitleEffect> titleEffect = make().choice("title_effect", Component.literal("Effect"), TitleEffect.SHIMMER,
		value -> Component.literal(value.label), Choice.Style.SEGMENTED);
	private final Slider titleStays = make().slider("title_seconds", Component.literal("Stays for"), TITLE_SECONDS, 2f, 8f, 0).step(1f).unit(" s");
	/** "Second line": its parts. A back-to-back streak has no switch: it is always in it. */
	private final Toggle lineSince = make().toggle("line_since", Component.literal("Since"), true, Toggle.Style.CHECKBOX);
	private final Toggle lineMagicFind = make().toggle("line_magic_find", Component.literal("Magic Find"), true, Toggle.Style.CHECKBOX);
	private final Toggle lineValue = make().toggle("line_value", Component.literal("Value"), false, Toggle.Style.CHECKBOX);
	/** The sounds of the selection, with their switch: they play with the titles off too. */
	private final DianaSounds sounds = new DianaSounds();
	private final Toggle sphinxOn = make().toggle(DianaSettingsMove.SPHINX_ON, Component.literal("Sphinx"), false);
	private final Toggle sphinxClick = make().toggle(DianaSettingsMove.SPHINX_CLICK, Component.literal("Answer with a click"), false);
	private final SphinxHelper sphinx = new SphinxHelper(() -> isEnabled() && sphinxOn.get(), sphinxClick::get);

	/** The Diana mobs whose name tag the probe wrote down already in this game. */
	private final java.util.Set<DianaMob> tagLogged = java.util.EnumSet.noneOf(DianaMob.class);
	/** The mark before a legacy color code in a name. */
	private static final char LEGACY_MARK = (char) 0xA7;

	/** The rare mobs party members shared, one marker per sender and mob: through walls with the slim beam, in the mob's color. */
	private final SharedRareMobs shared = new SharedRareMobs(SHARED_KEY, new SharedRareMobs.Shower() {
		@Override
		public void show(String key, SharedRareMobs.Marker marker) {
			// on the ground under the place the sender gave (where the mob stands), with the beam, the label and the distance through terrain: the place
			// comes from the chat line, so nothing hidden is shown; the metres only farther than SBO's 50 blocks
			AddonWaypoints.show(key, SharedRareMobs.label(marker.mob, marker.sender), marker.x, marker.y - 1, marker.z,
				DianaRarity.mob(marker.mob) & 0xFFFFFF, SharedRareMobs.LABELLED, SharedRareMobs.LOOK);
			AddonWaypoints.distance(key, marker.metres);
			// placed before every other label, the line's target too, and never giving way (2026-12-02)
			AddonWaypoints.rank(key, SharedRareMobs.RANK);
		}

		@Override
		public void remove(String key) {
			AddonWaypoints.remove(key);
		}

		@Override
		public void cocooned(SharedRareMobs.Marker marker) {
			cocoonAlert(marker);
		}
	});
	/** Which kinds are markers, for the look every tick. */
	private final java.util.function.Predicate<DianaMob> shownKinds = this::showsShared;
	/** Which of the mobs the client has are the party's, and their deaths; how often it looks, in ticks (a dead mob's tag stays for a second). */
	private final SharedMobLook sharedLook = new SharedMobLook();
	private static final int LOOK_TICKS = 2;
	private int lookTicks;
	/** Whether something besides the waypoints shows the party's rare mobs, so they are known with the waypoints off too. */
	private java.util.function.BooleanSupplier alsoShown = () -> false;
	/** What every mob's name tag ends its health with. */
	private static final char HEALTH_MARK = '❤';
	/** The markers whose spot the player stands at, reused. */
	private final List<SharedRareMobs.Marker> atSpot = new ArrayList<>();
	/** How often the spots the player stands at are looked at for their mob, in ticks. */
	private static final int SPOT_CHECK_TICKS = 10;
	/** The most name tags of a kind looked at for one spot, their places (reused), and how far under its tag a mob's body is looked for, in blocks. */
	private static final int MOST_TAGS_LOOKED_AT = 16;
	private final double[] tagPlaces = new double[MOST_TAGS_LOOKED_AT * 3];
	private static final double BODY_BELOW_TAG_BLOCKS = 1.5;
	private static final long MILLIS_PER_SECOND = 1000L;
	private static final long MILLIS_PER_TICK = 50L;
	private int spotTicks;

	public DianaRareMobsFeature() {
		super(DianaSettingsMove.RARE_MOBS, "Rare mobs", "Sharing, highlight, alerts and the Sphinx", false);
		pageGroup(DianaFeature.HUNT_GROUP);
		iconRgb(SystemColors.ORANGE_RGB);
		iconName("skull");
		summary("Sharing, highlight, alerts and the Sphinx");
		searchWords("party waypoint title spawn drop chimera stick relic shimmer gradient sparks effect second line since magic find nearby scan around other players "
			+ "sounds volume chime bell lootshare ls riddle quiz solver sphinxanswer");
		MultiToggle showShared = mobColumn(DianaSharingUpgrade.SHOW_SHARED, "Show shared", DianaSharingUpgrade.SHOW_PREFIX, true, showFor);
		MultiToggle shareMine = mobColumn(DianaSharingUpgrade.SHARE_MINE, "Share mine", DianaSharingUpgrade.SHARE_PREFIX, false, shareFor);
		add(showShared, SHARING, "A marker for mobs the party posts");
		add(shareMine, SHARING, "One party message when my mob appears");
		add(SettingRows.table("sharing", Component.literal("Tick per mob"), mobColors(), List.of(showShared, shareMine)), SHARING);
		add(findAround, SHARING, "One alert when you see someone else's");
		add(highlight, HIGHLIGHT, "The mob itself, while you can see it");
		add(look, HIGHLIGHT).visibleWhen(highlight::get);
		add(color, HIGHLIGHT).visibleWhen(highlight::get);
		add(redUntilShuriken, HIGHLIGHT, RED_UNTIL_LINE).visibleWhen(highlight::get);
		add(lootRange, LOOT_SHARE, "In the panel, farther away is red");
		add(lootTell, LOOT_SHARE, "A chat line only you see");
		add(alertChoice(), ALERTS, "For the titles and the sounds");
		add(sharedAlert, ALERTS, "Also when the party posts one");
		add(titles, ALERTS);
		add(titleEffect, ALERTS).under(titles);
		add(titleStays, ALERTS).under(titles);
		add(make().multi("line_shows", Component.literal("Second line"), List.of(lineSince, lineMagicFind, lineValue)).asChips(), ALERTS).under(titles);
		sounds.addTo((setting, description) -> add(setting, ALERTS, description));
		add(sphinxOn, SPHINX, "Marks the right answer in the chat");
		add(sphinxClick, SPHINX, "One click with the chat open picks it").under(sphinxOn);
		sphinxClick.setTooltip("Nothing is ever answered without your click. A question Lumio does not know marks nothing and answers nothing.");
		// a mob that hatches from its cocoon gets its marker back only while a party message would make one
		shared.wantedWhen(this::showsShared);
		tagBodies.listen(new TagBodies.Listener<>() {
			@Override
			public void paired(net.minecraft.world.entity.Entity tag, net.minecraft.world.entity.Entity body) {
				if (DebugHooks.ACTIVE) {
					// every pair of a rare mob, with its tag's raw text and what the body is: the recording of a mob that lost its highlight
					DebugHooks.log(SkyBlockDebug.DIANA, "Diana rare mob paired: tag {} \"{}\" over body {} {} invisible {} {} blocks above it", tag.getId(),
						tag.getCustomName() == null ? "" : tag.getCustomName().getString(), body.getId(), body.getType().toShortString(), body.isInvisible(),
						Math.round((tag.getY() - body.getY()) * 100.0) / 100.0);
				}
			}

			@Override
			public void spent(net.minecraft.world.entity.Entity tag, net.minecraft.world.entity.Entity body) {
				if (DebugHooks.ACTIVE) {
					DebugHooks.log(SkyBlockDebug.DIANA, "Diana rare mob died: tag {} body {} {}", tag.getId(), body.getId(), body.getType().toShortString());
				}
			}

			@Override
			public void left(net.minecraft.world.entity.Entity tag, net.minecraft.world.entity.Entity body) {
				if (DebugHooks.ACTIVE) {
					DebugHooks.log(SkyBlockDebug.DIANA, "Diana rare mob body went alive: tag {} body {} {} removed {}, looked for anew", tag.getId(), body.getId(),
						body.getType().toShortString(), body.getRemovalReason());
				}
			}
		});
	}

	/** @return a column of the table: a tick per rare mob, put into the map */
	private MultiToggle mobColumn(String key, String name, String prefix, boolean on, Map<DianaMob, Toggle> ticks) {
		List<Toggle> toggles = new ArrayList<>();
		for (DianaMob mob : DianaMob.all()) {
			if (mob.rare()) {
				Toggle toggle = make().toggle(DianaSharingUpgrade.key(prefix, mob), Component.literal(shortName(mob)), on, Toggle.Style.CHECKBOX);
				ticks.put(mob, toggle);
				toggles.add(toggle);
			}
		}
		return make().multi(key, Component.literal(name), toggles);
	}

	/** @return the colors of the rare mobs' names, in the table's order */
	private static int[] mobColors() {
		return java.util.Arrays.stream(DianaMob.all()).filter(DianaMob::rare).mapToInt(mob -> DianaRarity.mob(mob) & 0xFFFFFF).toArray();
	}

	/** @return the one list of the rare mobs and drops that get an alert, all on at first */
	private MultiToggle alertChoice() {
		List<Toggle> toggles = new ArrayList<>();
		for (DianaMob mob : DianaMob.all()) {
			if (mob.rare()) {
				Toggle toggle = make().toggle(DianaSettingsMove.alertKey(mob), Component.literal(shortName(mob)), true, Toggle.Style.CHECKBOX);
				alertForMob.put(mob, toggle);
				toggles.add(toggle);
			}
		}
		for (DianaDrop drop : DianaDrop.all()) {
			if (drop.rare()) {
				Toggle toggle = make().toggle(DianaSettingsMove.alertKey(drop), Component.literal(drop.title()), true, Toggle.Style.CHECKBOX);
				alertForDrop.put(drop, toggle);
				toggles.add(toggle);
			}
		}
		return make().multi(DianaSettingsMove.ALERTS_FOR, Component.literal("Alerts for"), toggles);
	}

	/** @return a rare mob's name on its chip: "Inquisitor" for the Minos Inquisitor, the others as they are */
	private static String shortName(DianaMob mob) {
		return mob == DianaMob.MINOS_INQUISITOR ? "Inquisitor" : mob.title();
	}

	/** @return whether the player's own mob of this kind goes to the party, in one message */
	boolean sharesMine(DianaMob mob) {
		return isEnabled() && ticked(shareFor, mob);
	}

	/** @return whether a mob of this kind a party member posts gets a marker */
	boolean showsShared(DianaMob mob) {
		return isEnabled() && ticked(showFor, mob);
	}

	/** @return whether any kind gets one: a column with nothing ticked is off */
	boolean showsAnyShared() {
		if (!isEnabled()) {
			return false;
		}
		for (Toggle tick : showFor.values()) {
			if (tick.get()) {
				return true;
			}
		}
		return false;
	}

	private static boolean ticked(Map<DianaMob, Toggle> column, DianaMob mob) {
		Toggle tick = column.get(mob);
		return tick != null && tick.get();
	}

	boolean highlight() {
		return isEnabled() && highlight.get();
	}

	/** @return "Second line": the parts of the titles' second line */
	TitleSecondLine.Shows shows() {
		return new TitleSecondLine.Shows(lineSince.get(), lineMagicFind.get(), lineValue.get());
	}

	/** @return whether this rare drop gets its alert: its title and its sound, each while switched on */
	boolean alertsFor(DianaDrop drop) {
		Toggle wanted = alertForDrop.get(drop);
		return isEnabled() && wanted != null && wanted.get();
	}

	/** @return whether this rare mob gets its alert */
	private boolean alertsFor(DianaMob mob) {
		Toggle wanted = alertForMob.get(mob);
		return isEnabled() && wanted != null && wanted.get();
	}

	/**
	 * @return whether the rare drops' titles are shown here, so the drop alerts leave out theirs, for a drop not chosen too (the player wants none for
	 *         it); with no drop chosen at all the drop alerts show theirs
	 */
	boolean showsDropTitles() {
		return isEnabled() && titles.get() && alertForDrop.values().stream().anyMatch(Toggle::get);
	}

	/** @return whether a chosen drop's alert has a title or a sound here, so the drop alerts' pop-up for it stays silent */
	boolean soundsDrop(DianaDrop drop) {
		return alertsFor(drop) && (titles.get() || sounds.on());
	}

	/** @return the effect on a title's name in this color, the stronger one for the rarest */
	private TitleEffects.Look look(int rgb, boolean rarest) {
		return new TitleEffects.Look(titleEffect.get(), rarest, rgb & 0xFFFFFF);
	}

	/** @return how long a title shows ("Stays for") */
	private long titleMillis() {
		return Math.round(titleStays.get()) * MILLIS_PER_SECOND;
	}

	/** @return the sounds of the Diana alerts */
	DianaSounds sounds() {
		return sounds;
	}

	/** @return the Sphinx's riddles */
	SphinxHelper sphinx() {
		return sphinx;
	}

	/** @return within how many blocks a player counts as near a rare mob in the loot share panel, also while this feature is off */
	double lootShareRange() {
		return lootRange.get();
	}

	/** @return whether the player is told in his chat once he secured a loot share, with the panel on or off */
	boolean tellsLootShare() {
		return isEnabled() && lootTell.get();
	}

	/**
	 * A party member's line, read whenever the player is in the Hub during the ritual (a spade or not, 2026-12-01): a rare mob shared with its place
	 * becomes a marker, one per sender and mob; a line saying it died takes it away.
	 */
	void onPlayerLine(Component message) {
		if (!tracksShared()) {
			return;
		}
		String line = TextColors.noColors(message.getString()).strip();
		if (!ChatGuard.fromParty(line)) {
			return;
		}
		PartyShare.Dead dead = PartyShare.dead(line);
		if (dead != null) {
			shared.dead(dead);
			return;
		}
		PartyShare.Shared share = PartyShare.read(line);
		Minecraft client = Minecraft.getInstance();
		boolean marker = share != null && showsShared(share.mob());
		if (share == null || !marker && !alsoShown.getAsBoolean() || client.player != null && share.sender().equalsIgnoreCase(client.player.getName().getString())) {
			return;
		}
		if (marker) {
			addShared(client, share);
		} else {
			shared.add(share, System.currentTimeMillis(), false);
		}
	}

	/** @return whether the party's rare mobs are followed: for their markers, for what else shows them, or for the player's own mob's cocoon alert */
	private boolean tracksShared() {
		return showsAnyShared() || alsoShown.getAsBoolean() || alertsCocoons();
	}

	/** @return whether a cocoon of the player's own rare mob can have an alert: a mob ticked, and the titles or the sounds on */
	private boolean alertsCocoons() {
		return isEnabled() && (titles.get() || sounds.on()) && alertForMob.values().stream().anyMatch(Toggle::get);
	}

	/** Something else shows the party's rare mobs too while this holds: then they are known with the waypoints off as well. */
	void alsoShownBy(java.util.function.BooleanSupplier shows) {
		alsoShown = shows;
	}

	/** @return the one state of the party's rare mobs: which live, and what ended each */
	SharedRareMobs sharedMobs() {
		return shared;
	}

	/** The server's loot share line named this player as the mob's finder. */
	void lootShare(String finder) {
		shared.lootShare(finder);
	}

	/**
	 * The player clicked "+ Waypoint" on a line in any chat (public chat too) that names a rare mob: it becomes that mob's marker, as a party member's
	 * share does by itself. Only for a mob ticked under "Show shared"; else Lumio's own temporary waypoint shows it.
	 *
	 * @return whether the marker shows it
	 */
	boolean picked(String sender, String message, int x, int y, int z) {
		DianaMob mob = PartyShare.rareMobNamed(message);
		if (mob == null || !showsShared(mob) || y < PartyShare.LOWEST_Y || y > PartyShare.HIGHEST_Y) {
			return false;
		}
		addShared(Minecraft.getInstance(), new PartyShare.Shared(sender.isEmpty() ? PICKED_SENDER : sender, mob, x, y, z));
		shared.newest().picked = true;
		return true;
	}

	/**
	 * Shows a shared mob's marker (or moves it); a new one gets its title once per sender and mob, a line that only moves it shows none, nor does one for
	 * a mob "Find rare mobs around me" already had a title for.
	 */
	private void addShared(Minecraft client, PartyShare.Shared share) {
		long now = System.currentTimeMillis();
		if (DebugHooks.ACTIVE) {
			DebugHooks.log(SkyBlockDebug.DIANA, "Diana shared: {} posted at {} {} {}", share.mob().title(), share.x(), share.y(), share.z());
		}
		boolean told = found.shared(share.sender(), share.mob(), share.x() + 0.5, share.y(), share.z() + 0.5, now);
		if (shared.add(share, now) && !told && sharedAlert.get() && alertsFor(share.mob())) {
			double distance = client.player == null ? -1 : Math.sqrt(client.player.distanceToSqr(share.x() + 0.5, share.y(), share.z() + 0.5));
			shared.newest().title = alert(share.mob(), RareMobTitles.headline(share.mob()), TitleSecondLine.shared(share.sender(), distance), true,
				RareMobTitles.rank(false));
		}
	}

	/**
	 * The alert of a rare mob: its title, the name large in its color with the chosen effect, under it one calm white line (a back-to-back streak there in
	 * gold), above every title of a lower rank; and its sound. Each comes while it is switched on, with the other off too.
	 *
	 * @param urgent whether it takes the place of one of its own rank, rather than wait for it
	 * @return the title's name line, to take it back by; null with the titles off
	 */
	private Component alert(DianaMob mob, String headline, List<TitleSecondLine.Part> line, boolean urgent, TitleOrder.Rank rank) {
		Component name = titles.get() ? showTitle(mob, headline, line, urgent, rank) : null;
		sounds.spawn(mob, TitleSecondLine.streak(line));
		return name;
	}

	/** @return the title of a rare mob, shown: the name line large in its color with the chosen effect, under it the calm white line */
	private Component showTitle(DianaMob mob, String headline, List<TitleSecondLine.Part> line, boolean urgent, TitleOrder.Rank rank) {
		int rgb = DianaRarity.mob(mob) & 0xFFFFFF;
		Component name = Component.literal(headline).withColor(rgb);
		TitleQueue.show(name, RareMobTitles.secondLine(line), titleMillis(), urgent, rank, look(rgb, RareMobTitles.rarest(mob)));
		return name;
	}

	/**
	 * A rare mob of the party was spun into a cocoon: its alert as {@link CocoonedAlert} says. Not urgent, so it never cuts off a mob's title of its
	 * rank; when the mob hatches nothing more is told, its marker alone comes back.
	 */
	private void cocoonAlert(SharedRareMobs.Marker marker) {
		CocoonedAlert alert = CocoonedAlert.of(marker.mob, marker.sender, alertsFor(marker.mob), sharedAlert.get(), titles.get(), sounds.on());
		if (alert == null) {
			return;
		}
		if (alert.title()) {
			showTitle(alert.mob(), alert.headline(), alert.line(), false, alert.rank());
		}
		if (alert.sound()) {
			sounds.spawn(alert.mob(), false);
		}
	}

	/**
	 * The player left-clicked in the world: a shared mob's marker he clicked goes, with its title; the line and the warp hint follow the marker. Only looked at:
	 * the click goes on to the game as it is, and nothing is sent.
	 */
	void clicked(Minecraft client) {
		if (client.player == null || client.level == null || shared.newest() == null) {
			return;
		}
		Vec3 eye = client.player.getEyePosition();
		Vec3 look = client.player.getViewVector(1f);
		double reach = client.player.blockInteractionRange();
		// up to the first block, whatever mob stands before it
		BlockHitResult first = client.level.clip(new ClipContext(eye, eye.add(look.scale(reach)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, client.player));
		double free = first.getType() == HitResult.Type.MISS ? reach : first.getLocation().distanceTo(eye);
		SharedRareMobs.Marker marker = MarkerClick.of(shared.all(), new MarkerClick.View() {
			@Override
			public boolean onBlock(int x, int y, int z) {
				return client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(new BlockPos(x, y, z));
			}

			@Override
			public boolean empty(int x, int y, int z) {
				BlockPos pos = new BlockPos(x, y, z);
				return client.level.getBlockState(pos).getShape(client.level, pos).isEmpty();
			}
		}, new double[] {eye.x, eye.y, eye.z}, new double[] {look.x, look.y, look.z}, free);
		if (marker == null) {
			return;
		}
		shared.dismiss(marker);
		if (marker.title != null) {
			TitleQueue.withdraw(marker.title);
		}
	}

	/**
	 * The alert of a rare drop, while the drop is chosen: its title, the name large in the item's color with the titles' effect, under it one calm white
	 * line, "after 3 Inquisitors · b2b · 312 % MF", or the player's own text; and its sound.
	 *
	 * @param since   the chances at it up to this one since the last of its kind ({@link DianaStats#lastDropSince()}), or -1
	 * @param inRow   its streak, this one counted
	 * @param ownText the player's own text for the drop ("My own text" of Chat messages), or null for Lumio's wording
	 */
	void dropAlert(DianaDrop drop, String item, double value, int magicFind, boolean lootShare, long since, long inRow, Component ownText) {
		if (!alertsFor(drop)) {
			return;
		}
		List<TitleSecondLine.Part> line = TitleSecondLine.drop(drop, lootShare, since, inRow, magicFind, value, shows());
		if (titles.get()) {
			int rgb = RareMobTitles.dropRgb(drop);
			Component name = Component.literal(drop == DianaDrop.CHIMERA ? drop.title().toUpperCase(Locale.ROOT) : item).withColor(rgb);
			TitleQueue.show(name, ownText == null ? RareMobTitles.secondLine(line) : ownText, titleMillis(), false, TitleOrder.Rank.NORMAL,
				look(rgb, RareMobTitles.rarest(drop)));
		}
		sounds.drop(drop, TitleSecondLine.streak(line));
	}

	/** @return the color of the part of a name that holds the mob's name: a legacy code in the text, else its style's color, else "none" */
	private static String nameColor(Component name, DianaMob mob) {
		for (Component part : name.toFlatList()) {
			String text = part.getString();
			int at = text.indexOf(mob.title());
			if (at >= 0) {
				int code = text.lastIndexOf(LEGACY_MARK, at);
				if (code >= 0 && code + 1 < text.length()) {
					return String.valueOf(LEGACY_MARK) + text.charAt(code + 1);
				}
				return part.getStyle().getColor() == null ? "none" : part.getStyle().getColor().serialize();
			}
		}
		return "none";
	}

	/**
	 * @return the shared mob the line and the warp hint lead to instead of a burrow, or null: the newest marker (SBO's "Rare Mob Line"; its switch is
	 *         with the other lines, in Burrows). Only mobs other players posted; the player's own rare mob keeps its own highlight and title, and one found by
	 *         "Find rare mobs around me" gets a title alone, never a line, a marker or a warp.
	 */
	SharedRareMobs.Marker sharedTarget() {
		return showsAnyShared() ? shared.newest() : null;
	}

	/** @return the waypoint key of a shared marker, for the warp hint's line under its label */
	String sharedKey(SharedRareMobs.Marker marker) {
		return shared.key(marker);
	}

	/**
	 * The party's rare mobs, every tick whatever the spade: all end on leaving the Hub or the ritual, on another server, or with nothing that shows them;
	 * else each as {@link SharedRareMobs} says.
	 */
	void sharedTick(Minecraft client, long now, boolean hubRitual, boolean newWorld) {
		noteColor();
		if (newWorld) {
			found.clear();
		}
		if (client.player != null) {
			// where the player stands, also for a marker that comes before the next tick: its metres from the start
			shared.metres(client.player.getX(), client.player.getY(), client.player.getZ());
		}
		if (shared.isEmpty() && !shared.awaitsHatch() && !newWorld) {
			return;
		}
		if (!SharedRareMobs.keptHere(hubRitual, newWorld, tracksShared()) || client.player == null || client.level == null) {
			shared.clear();
			sharedLook.clear();
			return;
		}
		shared.hideUnless(shownKinds);
		if (++lookTicks % LOOK_TICKS == 0) {
			lookForShared(client, now);
		}
		boolean checkSight = ++spotTicks % SPOT_CHECK_TICKS == 0;
		if (checkSight) {
			for (SharedRareMobs.Marker marker : shared.all()) {
				if (marker.matchedTag != SharedRareMobs.NO_TAG && (clear(client, marker.mobX, marker.mobY, marker.mobZ)
					|| clear(client, marker.mobX, marker.mobY - BODY_BELOW_TAG_BLOCKS, marker.mobZ))) {
					marker.inSightAt = now;
				}
			}
		}
		shared.expire(now, SharedRareMobs.STAY_MILLIS);
		if (!checkSight || shared.isEmpty()) {
			return;
		}
		shared.atSpot(client.player.getX(), client.player.getY(), client.player.getZ(), atSpot);
		shared.leftSpots(atSpot);
		for (int i = 0; i < atSpot.size(); i++) {
			SharedRareMobs.Marker marker = atSpot.get(i);
			shared.spotLooked(marker, marker.inSightAt == now || mobInSight(client, marker), now);
		}
	}

	/** Reads the rare mobs' name tags and dead bodies the client has: which are the party's, and which died, whoever killed them. */
	private void lookForShared(Minecraft client, long now) {
		sharedLook.begin();
		boolean cocoons = shared.awaitsHatch();
		for (net.minecraft.world.entity.Entity entity : client.level.entitiesForRendering()) {
			if (entity.hasCustomName()) {
				String text = entity.getCustomName().getString();
				DianaMob mob = text.indexOf(HEALTH_MARK) < 0 ? null : DianaMob.rareInTag(text);
				if (mob != null) {
					sharedLook.tag(entity.getId(), mob, LootShareRule.deadTag(text), entity.getX(), entity.getY(), entity.getZ());
				}
			} else if (entity instanceof net.minecraft.world.entity.player.Player body && body.isDeadOrDying()) {
				DianaMob mob = SharedMobLook.bodyNamed(body.getName().getString());
				if (mob != null) {
					sharedLook.deadBody(body.getId(), mob, body.getX(), body.getY(), body.getZ());
				}
			} else if (cocoons && CocoonFeature.wearsCocoon(entity)) {
				sharedLook.cocoon(entity.getId(), entity.getX(), entity.getY(), entity.getZ(), now - entity.tickCount * MILLIS_PER_TICK);
			}
		}
		sharedLook.end(now, shared);
	}

	/**
	 * @return whether a mob of the marker's kind is in sight near its spot (E3, 2026-12-01: "the player is there and no such mob is in sight"): its
	 *         name tag near the spot, and nothing solid between the player's eyes and the tag or the mob under it. A mob behind a hill no longer
	 *         keeps the marker; where the player looks does not matter, so turning away does not take it
	 */
	private boolean mobInSight(Minecraft client, SharedRareMobs.Marker marker) {
		int count = 0;
		double nearSq = SharedRareMobs.MOB_NEAR_SPOT_BLOCKS * SharedRareMobs.MOB_NEAR_SPOT_BLOCKS;
		for (net.minecraft.world.entity.Entity tag : client.level.entitiesForRendering()) {
			if (count < MOST_TAGS_LOOKED_AT && tag.hasCustomName() && tag.distanceToSqr(marker.x + 0.5, marker.y, marker.z + 0.5) <= nearSq
				&& DianaMob.in(TextColors.noColors(tag.getCustomName().getString())) == marker.mob) {
				tagPlaces[count * 3] = tag.getX();
				tagPlaces[count * 3 + 1] = tag.getY();
				tagPlaces[count * 3 + 2] = tag.getZ();
				count++;
			}
		}
		return SharedRareMobs.mobInSight(marker, tagPlaces, count, BODY_BELOW_TAG_BLOCKS, (x, y, z) -> clear(client, x, y, z));
	}

	/** @return whether nothing solid stands between the player's eyes and a point */
	private static boolean clear(Minecraft client, double x, double y, double z) {
		return client.level.clip(new net.minecraft.world.level.ClipContext(client.player.getEyePosition(), new net.minecraft.world.phys.Vec3(x, y, z),
			net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, client.player)).getType()
			== net.minecraft.world.phys.HitResult.Type.MISS;
	}

	/** How often the name tags are read, how far (a teleport of the player reads them at once). */
	private static final int SCAN_TICKS = 2;
	private static final double SCAN_REACH = 48.0;
	/** The line of "Red until Shuriken", and the one while the chosen color is too close to its red to tell the two apart. */
	private static final String RED_UNTIL_LINE = "Then your color";
	private static final String RED_CLOSE_LINE = "Your color is too close to the red";
	/** The player's own rare mob is shared once it shows within this long after the dig line, this near. */
	private static final long OWN_MOB_MILLIS = FoundRareMobs.OWN_MILLIS;
	private static final double OWN_MOB_NEAR = FoundRareMobs.OWN_NEAR_BLOCKS;
	private static final int OUTLINE_RGB = 0xFF8A3D;
	/** The outline's width in pixels at the GUI scale it is given for, as for the dungeon highlight; with the glow's medium size the one look (2026-12-03). */
	private static final float LINE_PIXELS = 2f;
	private static final float REFERENCE_GUI_SCALE = 2f;

	/**
	 * The rare mobs outlined, by entity id: every one the client has near (the outline is drawn with the mob in each frame the game draws it, hidden by the
	 * world pixel by pixel, never through walls; no sight check).
	 */
	private final IntOpenHashSet outlined = new IntOpenHashSet();
	/**
	 * The rare mobs' name tags with their mobs, kept from pass to pass. The match is the tag's text and the mob under it, never the mob's look: a body
	 * the server takes away alive and sends anew under the same tag (the Inquisitor and King Minos, players to the client, 2026-12-01: outlined for two
	 * ticks after they showed, then never again) is paired again; only a body that died spends its tag.
	 */
	private final TagBodies<net.minecraft.world.entity.Entity> tagBodies = new TagBodies<>(MobOutlines.READER).pairAgainWhenRemoved();
	private final TeleportWatch teleports = new TeleportWatch();
	/** Each outlined rare mob's name tag, by the mob's id: its color is read from the tag in every frame, so it turns the moment a Shuriken shows. */
	private final it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<net.minecraft.world.entity.Entity> tagOf = new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>();
	/** The tag names read for the color, by tag id, and what each says: a name is read anew only when the game gives the tag a new one. */
	private final it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<Component> readNames = new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>();
	private final it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<RareMobHighlight.Tag> readTags = new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>();
	/** The chosen color the setting's line was last written for. */
	private int lineColor = -1;
	/** Tag names kept for the outline color at most; past it they are read again. */
	private static final int MOST_READ_NAMES = 32;
	/** "Find rare mobs around me": whose each rare mob is, which were in sight and which had a title; kept while the world is the same, whatever the spade. */
	private final FoundRareMobs found = new FoundRareMobs();
	/** The rare mobs' name tags of the last look, reused. */
	private final List<net.minecraft.world.entity.Entity> rareTags = new ArrayList<>();
	private int ticks;
	private DianaMob ownMob;
	private long ownMobAt;

	/**
	 * The player dug out a mob: a rare one gets its title at once, and is shared once it shows, if the player chose to.
	 *
	 * @param inRow     how many of it came back to back, this one counted ({@link DianaStats#streak(DianaMob)})
	 * @param mobsSince the mobs since the last one of it, before this one ({@link DianaCounts#mobsSince(DianaMob)}, all time), or -1
	 */
	void dugOut(DianaMob mob, long now, long inRow, long mobsSince) {
		if (mob.rare()) {
			ownMob = mob;
			ownMobAt = now;
			net.minecraft.world.entity.player.Player player = Minecraft.getInstance().player;
			if (player != null) {
				found.dug(mob, player.getX(), player.getY(), player.getZ(), now);
				if (tracksShared()) {
					shared.own(mob, player.getX(), player.getY(), player.getZ(), now);
				}
			}
			if (alertsFor(mob)) {
				alert(mob, RareMobTitles.headline(mob), TitleSecondLine.spawn(mobsSince, inRow, shows()), true, RareMobTitles.rank(true));
			}
		}
	}

	/**
	 * "Find rare mobs around me", while it is on: another player's mob nobody shared is looked for with the corpses' sight check until it was in sight
	 * once; then it gets its one alert, the title with the distance. Nothing but the mob's outline is drawn in the world, nothing is sent.
	 *
	 * @return whether the mob may be outlined: always the player's own and a shared one, another only once it was in sight
	 */
	private boolean find(Minecraft client, long now, net.minecraft.world.entity.Entity tag, net.minecraft.world.entity.Entity body, DianaMob mob, String text) {
		int id = tag.getId();
		if (found.unseen(id) && dev.tim1337.lumio.api.experimental.util.Sight.partlyVisible(client, body.getBoundingBox())) {
			found.inSight(id);
		}
		// a name with its health is a mob's; a sign of the Hub that names one is none; a mob of the party that hatched from its cocoon had its title
		if (alertsFor(mob) && RareMobHealth.share(text) >= 0 && !sharedLook.claimed(id) && found.tell(id, now)) {
			double distance = tag.distanceTo(client.player);
			if (DebugHooks.ACTIVE) {
				DebugHooks.log(SkyBlockDebug.DIANA, "Diana rare mob found: {} of another player, tag {}, {} blocks away", mob.title(), id, Math.round(distance));
			}
			// not urgent: several at once show one after the other, and a shared mob's title is never cut off by one
			alert(mob, RareMobTitles.nearbyHeadline(mob), TitleSecondLine.nearby(distance), false, RareMobTitles.rank(false));
		}
		return found.shows(id);
	}

	/** @return whether an entity is a rare mob to be outlined (hidden by the world, never through walls) */
	public boolean glows(net.minecraft.world.entity.Entity entity) {
		return highlight() && outlined.contains(entity.getId());
	}

	/** @return the outline's color of a rare mob as 0xRRGGBB, read in every frame from its name tag as it is now ({@link RareMobHighlight}) */
	public int outlineColor(net.minecraft.world.entity.Entity body) {
		return RareMobHighlight.rgb(redUntilShuriken.get() ? tagNow(tagOf.get(body.getId())) : null, redUntilShuriken.get(), color.get());
	}

	/** @return what a name tag says now, or null when it is gone or has no name; its text is read again only when the game gave the tag a new name */
	private RareMobHighlight.Tag tagNow(net.minecraft.world.entity.Entity tag) {
		Component name = tag == null || tag.isRemoved() ? null : tag.getCustomName();
		if (name == null) {
			return null;
		}
		int id = tag.getId();
		if (readNames.get(id) != name) {
			readNames.put(id, name);
			readTags.put(id, RareMobHighlight.Tag.read(name.getString()));
		}
		return readTags.get(id);
	}

	/** The line of "Red until Shuriken" says when the chosen color is too close to its red; written again only when the color changes. */
	private void noteColor() {
		int chosen = color.get() & 0xFFFFFF;
		if (chosen != lineColor) {
			lineColor = chosen;
			redUntilShuriken.setDescription(RareMobHighlight.closeToRed(chosen) ? RED_CLOSE_LINE : RED_UNTIL_LINE);
		}
	}

	/** @return the outline's width in screen pixels, as the dungeon highlight draws it: only where the mob is seen, hidden by the world pixel by pixel */
	public float lineWidth() {
		return LINE_PIXELS * (float) Minecraft.getInstance().getWindow().getGuiScale() / REFERENCE_GUI_SCALE;
	}

	/** @return the glow's reach in screen pixels, or 0 for the outline style */
	public float glowPixels() {
		return look.get() == DungeonHighlightsFeature.Look.GLOW ? DungeonHighlightsFeature.glowPixels(Minecraft.getInstance().getWindow().getGuiScale()) : 0f;
	}

	/** Reads the rare mobs' name tags nearby a few times a second: which mob each one names (its outline, and its color from the tag), which is the player's own. */
	void tick(Minecraft client, long now, dev.tim1337.lumio.skyblock.data.CommandSender sender) {
		boolean teleported = client.player != null && teleports.jumped(client.player.getX(), client.player.getY(), client.player.getZ());
		if (++ticks % SCAN_TICKS != 0 && !teleported || client.level == null || client.player == null) {
			return;
		}
		tagOf.clear();
		outlined.clear();
		if (readNames.size() > MOST_READ_NAMES) {
			readNames.clear();
			readTags.clear();
		}
		if (isEnabled()) {
			tagBodies.begin();
			found.begin();
			rareTags.clear();
			for (net.minecraft.world.entity.Entity tag : client.level.entitiesForRendering()) {
				if (!tag.hasCustomName()) {
					continue;
				}
				// the outline's reach; "Find rare mobs around me" takes every tag the client has
				if (tag.distanceTo(client.player) > SCAN_REACH && !findAround.get()) {
					continue;
				}
				String text = tag.getCustomName().getString();
				if (DebugHooks.ACTIVE) {
					DianaMob any = DianaMob.in(TextColors.noColors(text));
					if (any != null && tagLogged.add(any)) {
						// the color the game gives the mob's name in its own tag, once per mob and game: the panels' colors come from it
						DebugHooks.log(SkyBlockDebug.DIANA, "Diana mob tag: {} as \"{}\", name color {}", any.title(), text, nameColor(tag.getCustomName(), any));
					}
				}
				DianaMob mob = DianaMob.rareInTag(text);
				if (mob == null) {
					continue;
				}
				found.seen(tag.getId(), mob, LootShareRule.deadTag(text), tag.getX(), tag.getY(), tag.getZ(), now);
				rareTags.add(tag);
			}
			// whose each one is, before any is outlined: the player's own never waits for a look
			found.end(now);
			for (int i = 0; i < rareTags.size(); i++) {
				net.minecraft.world.entity.Entity tag = rareTags.get(i);
				String text = tag.getCustomName().getString();
				DianaMob mob = DianaMob.rareInTag(text);
				net.minecraft.world.entity.Entity body = tagBodies.bodyOf(tag, MobOutlines.UNDER_TAG);
				if (body == null) {
					continue;
				}
				boolean shows = !findAround.get() || find(client, now, tag, body, mob, text);
				if (tag.distanceTo(client.player) > SCAN_REACH) {
					continue;
				}
				if (shows) {
					outlined.add(body.getId());
					tagOf.put(body.getId(), tag);
				}
				// the party share only for a mob the player sees
				if (!dev.tim1337.lumio.api.experimental.util.Sight.visible(client, body)) {
					continue;
				}
				if (ownMob == mob && now - ownMobAt < OWN_MOB_MILLIS && body.distanceTo(client.player) < OWN_MOB_NEAR) {
					ownMob = null;
					if (sharesMine(mob)) {
						sender.send("pc " + PartyShare.message(mob, (int) Math.floor(body.getX()), (int) Math.floor(body.getY()), (int) Math.floor(body.getZ())));
					}
				}
			}
			tagBodies.end();
			rareTags.clear();
		} else {
			tagBodies.clear();
		}
	}

	/** Diana stops (no spade, the Hub or the ritual left): nothing seen stays; the shared markers follow the Hub and the ritual alone ({@link #sharedTick}). */
	void leave() {
		tagOf.clear();
		readNames.clear();
		readTags.clear();
		outlined.clear();
		tagBodies.clear();
		ownMob = null;
	}
}
