package dev.tim1337.lumio.skyblock.diana;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.skyblock.data.PartyList;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;

/**
 * The loot share panel (2026-12-02, DianaAdditions.png 1): a module of its own on the Diana page, off at first. It shows only while a rare mob of the
 * party is alive, and a moment longer: the player's own, or one a party member posted. The mob's name in the head, a row per party member with a dot (green: counts for
 * loot share, yellow: near, red: too far away) and a short note, and how many can share. What each row can know is in {@link LootShareWatch}; it only
 * reads the name tags, the damage numbers and the party chat the client has, and sends nothing.
 */
public final class DianaLootSharePanel extends DianaPanel {
	private static final int[] TILE = {0xFF8CF5A0, 0xFF4FCB74};
	private static final int RED = 0xFFFF6B5E;
	private static final int YELLOW = 0xFFFFD24D;
	/** The default place: at the left, under the Mobs panel's head room. */
	private static final Place LOOT_SHARE_PLACE = new Place(Anchor.LEFT, true, 8f, 120f);
	/** How often the name tags are read, in ticks, and how long a new tag may take to get its damage number, in milliseconds. */
	private static final int SCAN_TICKS = 2;
	private static final long TAG_NAME_MILLIS = 1_000L;
	private static final int MOST_NEW_TAGS = 64;
	/** A row: the dot's size and glow, and where the name starts after it. */
	private static final float DOT = 4.5f;
	private static final float DOT_GLOW = 5f;
	private static final float DOT_GLOW_OPACITY = 0.45f;
	private static final float NAME_AFTER_DOT = 9f;
	private static final int MOST_ROWS = 10;
	private static final float HEAD_TITLE_GAP = 5f;
	private static final float HEAD_LIFT = 3.4f;

	private static final List<LootShareWatch.Row> SAMPLE = List.of(new LootShareWatch.Row("Player One", LootShareWatch.State.COUNTS, "hit it", true),
		new LootShareWatch.Row("Player Two", LootShareWatch.State.COUNTS, "hit it", true),
		new LootShareWatch.Row("Player Three", LootShareWatch.State.NEAR, "no hit yet", true),
		new LootShareWatch.Row("Player Four", LootShareWatch.State.FAR, "184 m", true));

	/** Rare mobs has the range and the chat line ("Loot share"), which comes with this panel off too. */
	private final DoubleSupplier range;
	private final BooleanSupplier tells;
	private final LootShareWatch watch = new LootShareWatch();
	/** The name tags that appeared while a hit waits for its damage number: they get their name a moment later. */
	private final Map<Entity, Long> newTags = new HashMap<>();
	private List<LootShareWatch.Row> rows = List.of();
	private String canShare = "";
	private DianaMob mob;
	/** The mob the rows are of. */
	private LootShareWatch.Target shownTarget;
	private int ticks;

	DianaLootSharePanel(DianaStats stats, DianaStats sample, DianaPanelsFeature panels, BooleanSupplier active,
		DianaRareMobsFeature rareMobs) {
		super("diana_lootshare", "Loot share", "Who counts for loot share on a rare mob.", LOOT_SHARE_PLACE, stats, sample,
			() -> active.getAsBoolean() && mobAlive(), null, panels);
		range = rareMobs::lootShareRange;
		tells = rareMobs::tellsLootShare;
		defaultPlaceOn(Screen.MEDIUM, Anchor.LEFT, false, 4f, 190f, 0.75f);
		defaultPlaceOn(Screen.SMALL, Anchor.RIGHT, false, 2f, 4f, 0.6f);
		summary("Who counts for loot share on a rare mob");
		iconName("people");
		searchWords("lootshare party inquisitor king minos manticore sphinx damage range ls");
		// why the foot can read "2–3 of 4" (2026-12-02)
		add(make().info("can_share_note", Component.literal("Can share"), () -> "2–3 of 4"), GENERAL, "A range: others' hits can be unknown");
		sharedRows();
	}

	/** Asked by the panel's base through {@code wanted}, which is made before this object's fields are: so through the feature. */
	private static boolean mobAlive() {
		DianaLootSharePanel panel = dev.tim1337.lumio.skyblock.SkyBlockFeatures.DIANA_LOOT_SHARE;
		return panel != null && panel.mob != null;
	}

	/** @return whether the rare mobs are watched: for the panel, for the chat line, or both */
	boolean watches() {
		return isEnabled() || tells.getAsBoolean();
	}

	/** Registers its one look at new entities: only while it watches and a hit of the player's waits for its damage number. */
	void register() {
		ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof ArmorStand && watches() && !watch.isEmpty() && newTags.size() < MOST_NEW_TAGS && watch.awaitsSplash(System.currentTimeMillis())) {
				newTags.put(entity, System.currentTimeMillis());
			}
		});
	}

	/** A party chat line, colors off: a member's message that they secured a loot share. */
	void onPartyLine(String line, long now) {
		if (watches()) {
			watch.partyLine(line, now);
		}
	}

	/** The player hit an entity; only looked at. */
	void attacked(Entity target) {
		if (watches() && !watch.isEmpty()) {
			watch.hit(target.getX(), target.getY(), target.getZ(), System.currentTimeMillis());
		}
	}

	/** Every tick while Diana is active: which rare mobs of the party live (the waypoints' state), the damage numbers of the player's hits, and the rows. */
	void tick(Minecraft client, long now, SharedRareMobs party) {
		if (!watches()) {
			leave();
			return;
		}
		watch.follow(party.all(), now);
		if (watch.isEmpty() || client.player == null || client.level == null) {
			mob = null;
			shownTarget = null;
			newTags.clear();
			return;
		}
		readNewTags(now);
		if (++ticks % SCAN_TICKS != 0) {
			return;
		}
		for (Entity tag : client.level.entitiesForRendering()) {
			if (!tag.hasCustomName()) {
				continue;
			}
			String text = tag.getCustomName().getString();
			if (DianaMob.rareInTag(text) != null) {
				watch.health(tag.getId(), text);
			}
		}
		DianaMob secured = watch.newlySecured();
		if (secured != null && tells.getAsBoolean()) {
			dev.tim1337.lumio.skyblock.chat.AfterBlock.line(Component.literal("Loot share secured: " + secured.title()).withColor(DianaRarity.mob(secured) & 0xFFFFFF));
		}
		LootShareWatch.Target target = watch.current();
		mob = target == null ? null : target.mob;
		// an ended mob keeps the states it had
		if (target != null && !(target.ended() && target == shownTarget)) {
			List<LootShareWatch.Row> next = watch.rows(target, client.player.getName().getString(), PartyList.INSTANCE.members(),
				(name, at) -> distance(client, name, at), range.getAsDouble());
			rows = next.size() > MOST_ROWS ? next.subList(0, MOST_ROWS) : next;
			canShare = LootShareWatch.canShare(next);
		}
		shownTarget = target;
	}

	private void readNewTags(long now) {
		for (Iterator<Map.Entry<Entity, Long>> each = newTags.entrySet().iterator(); each.hasNext();) {
			Map.Entry<Entity, Long> next = each.next();
			Entity tag = next.getKey();
			if (tag.isRemoved() || now - next.getValue() > TAG_NAME_MILLIS) {
				each.remove();
			} else if (tag.hasCustomName()) {
				// its time is when it appeared: the number belongs to the hit before that, however late its name came
				watch.splash(tag.getCustomName().getString(), tag.getX(), tag.getY(), tag.getZ(), next.getValue());
				each.remove();
			}
		}
	}

	/** @return how far a player the client has is from the mob, or -1 for one it does not have */
	private static double distance(Minecraft client, String name, LootShareWatch.Target target) {
		for (Player player : client.level.players()) {
			if (player.getName().getString().equalsIgnoreCase(name)) {
				return Math.sqrt(player.distanceToSqr(target.x(), target.y(), target.z()));
			}
		}
		return -1;
	}

	/** The ritual, the Hub or the lobby left. */
	void leave() {
		watch.clear();
		newTags.clear();
		rows = List.of();
		mob = null;
		shownTarget = null;
	}

	@Override
	int[] tile() {
		return TILE;
	}

	@Override
	String icon() {
		return "people";
	}

	@Override
	boolean showsRange() {
		return false;
	}

	@Override
	boolean hasOnlyMine() {
		return false;
	}

	/** As wide as the names and notes need. */
	@Override
	boolean hugs() {
		return true;
	}

	private boolean useSample() {
		return simulated() && mob == null;
	}

	private List<LootShareWatch.Row> shownRows() {
		return useSample() ? SAMPLE : rows;
	}

	@Override
	float bodyHeight() {
		return (shownRows().size() + 1) * ROW + LINE_HEIGHT;
	}

	private static final float LINE_HEIGHT = 7f;

	@Override
	void drawRows(Canvas ui, float top) {
		DianaMob shown = useSample() ? DianaMob.MINOS_INQUISITOR : mob;
		float right = panelWidth() - PanelKit.PAD;
		if (shown != null) {
			float nameWidth = ui.boldWidthScaled(shown.title(), PanelKit.META);
			ui.textAtScaledBold(shown.title(), right - nameWidth, PanelKit.TOP + PanelKit.TILE / 2f - HEAD_LIFT, PanelKit.META, DianaRarity.mob(shown));
			float titleX = Draw.plain() ? PanelKit.PAD : PanelKit.PAD + PanelKit.TILE + HEAD_TITLE_GAP;
			fit.row(titleX + ui.boldWidthScaled(nameText(), PanelKit.TITLE), nameWidth);
		}
		float y = top;
		for (LootShareWatch.Row row : shownRows()) {
			int color = switch (row.state()) {
				case COUNTS -> PanelKit.GREEN;
				case NEAR -> YELLOW;
				case FAR -> RED;
			};
			float middle = y + ROW / 2f;
			ui.softLight(PanelKit.PAD + DOT / 2f, middle, DOT_GLOW, Draw.withOpacity(color, DOT_GLOW_OPACITY));
			ui.discAt(PanelKit.PAD + DOT / 2f, middle, DOT, color);
			float nameX = PanelKit.PAD + NAME_AFTER_DOT;
			ui.textAtScaledBold(row.name(), nameX, y + 1.5f, PanelKit.META, HudTheme.text());
			float noteWidth = ui.widthScaled(row.note(), PanelKit.SMALL);
			ui.textAtScaled(row.note(), right - noteWidth, y + 2f, PanelKit.SMALL, HudTheme.secondary());
			fit.row(nameX + ui.boldWidthScaled(row.name(), PanelKit.META), noteWidth);
			y += ROW;
		}
		y += line(ui, panelWidth(), y);
		footRow(ui, y, "Can share", useSample() ? LootShareWatch.canShare(SAMPLE) : canShare, HudTheme.text(), "");
	}
}
