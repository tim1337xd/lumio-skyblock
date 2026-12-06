package dev.tim1337.lumio.skyblock.dungeon;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.util.FeatureGuard;
import dev.tim1337.lumio.api.experimental.util.TextColors;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.ColorChoice;
import dev.tim1337.lumio.api.setting.Toggle;

import dev.tim1337.lumio.api.experimental.draw.WorldLabel;

import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import dev.tim1337.lumio.skyblock.data.NameChars;
import dev.tim1337.lumio.skyblock.world.MobOutlines;
import dev.tim1337.lumio.skyblock.world.TagBodies;
import dev.tim1337.lumio.skyblock.world.TeleportWatch;

import java.util.ArrayList;
import java.util.List;

/**
 * Outlines in the Catacombs: starred mobs (the mob under a nametag with ✯), bats, the mini bosses (Shadow Assassin, the Adventurers, the Angry
 * Archaeologist, King Midas) and the teammates. Every such mob the client has is outlined, without a sight check (rule of 2026-11-30): the outline is
 * Lumio's own, drawn with the mob in each frame the game draws it, from the same render state, and tested against the world's depth pixel by pixel,
 * so anything in front hides it, never through walls; no outline for a mob the frame does not draw. It goes in the frame the mob dies or goes
 * ({@link MobOutlines#shows}). The teammates' names, drawn over the world, show only for those in sight. A nametag keeps its mob from pass to
 * pass ({@link TagBodies}): a new mob is outlined within two ticks, and the tag of a dead mob never passes its outline on to a neighbor. The mobs are
 * looked for only while in a dungeon.
 */
public class DungeonHighlightsFeature extends AddonFeature {
	/** How the starred mobs are marked. */
	public enum Look {
		OUTLINE("Outline"), GLOW("Glow");

		public final String label;

		Look(String label) {
			this.label = label;
		}
	}

	/** Every how many ticks the mobs, their tags and what the player sees are looked at; a teleport of the player looks at once. */
	private static final int SCAN_TICKS = 2;
	private static final List<String> MINIBOSSES = List.of("Shadow Assassin", "Lost Adventurer", "Frozen Adventurer", "Angry Archaeologist", "King Midas");
	private static final int MOST_MARKED = 256;
	/** The GUI scale the widths are chosen at. */
	private static final float REFERENCE_GUI_SCALE = 2f;
	/** The outlines' width and how far the glow reaches, in screen pixels at GUI scale 2; the door outlines use them too. */
	private static final float LINE_PIXELS = 2f;
	private static final float GLOW_PIXELS = 8f;
	/** How far past the room's walls a mob still counts, in blocks: its doorways. */
	private static final double DOORWAY_BLOCKS = 4.0;
	/** How far above a teammate's head its name stands, in blocks. */
	private static final double NAME_LIFT_BLOCKS = 0.6;

	private final Toggle starred = add(make().toggle("starred", Component.literal("Starred mobs"), true), "Mobs");
	private final Choice<Look> starredLook = add(make().choice("starred_look", Component.literal("Style"), Look.OUTLINE,
		value -> Component.literal(value.label)), "Look");
	private final ColorChoice starredColor = add(make().color("starred_color", Component.literal("Starred color"), 0xFFD60A), "Mobs");
	private final Toggle bats = add(make().toggle("bats", Component.literal("Bats"), false), "Mobs");
	private final ColorChoice batColor = add(make().color("bat_color", Component.literal("Bat color"), 0xFF6EC7), "Mobs");
	private final Toggle minibosses = add(make().toggle("minibosses", Component.literal("Mini bosses"), false), "Mobs");
	private final ColorChoice minibossColor = add(make().color("miniboss_color", Component.literal("Mini boss color"), SystemColors.ORANGE_RGB), "Mobs");
	private final Toggle hideUnstarred = add(make().toggle("hide_unstarred_tags", Component.literal("Hide plain nametags"), false), "Mobs",
		"Mobs without ✯; the rest keep theirs");
	private final Toggle teammates = add(make().toggle("teammates", Component.literal("Teammates"), false), "Teammates", "In class color, only while seen");
	private final Toggle teammateNames = add(make().toggle("teammate_names", Component.literal("Names in class color"), false), "Teammates");
	private final Toggle hideGameNames = add(make().toggle("hide_game_names", Component.literal("Hide the game's name tags"), false), "Teammates",
		"Only your teammates' tags, in a dungeon");

	/** The marked entities in sight, by id, with their colors (-1 for none); the teammates in sight, for their names. */
	private final Int2IntOpenHashMap marked = new Int2IntOpenHashMap();
	/** Every teammate near, seen or not, for hiding the game's name tags (which the game draws through walls). */
	private final IntOpenHashSet teammateIds = new IntOpenHashSet();
	/** The name tags of mobs without ✯ in the room, hidden while the player chose so. */
	private final IntOpenHashSet hiddenTags = new IntOpenHashSet();
	private final List<Player> teammatesSeen = new ArrayList<>();
	private final List<DungeonPlayer> teammateNamesSeen = new ArrayList<>();
	private final float[] place = new float[WorldLabel.PLACE_VALUES];
	/** The starred tags with their mobs, kept from pass to pass. */
	private final TagBodies<Entity> tagBodies = new TagBodies<>(MobOutlines.READER);
	private final TeleportWatch teleports = new TeleportWatch();
	/** The starred mobs outlined, by id, with the id of their tag; for the debug view. */
	private final Int2IntOpenHashMap tagOfMarked = new Int2IntOpenHashMap();
	private Object level;
	private int ticks;

	public DungeonHighlightsFeature() {
		super("dungeon_highlights", "Highlights", "Mobs and teammates outlined while seen.",
			true);
		iconRgb(SystemColors.YELLOW_RGB);
		iconName("eye");
		summary("Only what you can see");
		marked.defaultReturnValue(-1);
		starredColor.visibleWhen(starred::get);
		batColor.visibleWhen(bats::get);
		minibossColor.visibleWhen(minibosses::get);
		tagBodies.listen(new TagBodies.Listener<>() {
			@Override
			public void paired(Entity tag, Entity body) {
				if (DebugHooks.wants(SkyBlockDebug.HIGHLIGHTS)) {
					// the tag's age: how long after the client got the tag its mob was found
					DebugHooks.log(SkyBlockDebug.HIGHLIGHTS, "Highlights: tag {} paired with mob {} ({}) {} ticks after the tag came", tag.getId(), body.getId(),
						body.getType().toShortString(), tag.tickCount);
				}
			}

			@Override
			public void spent(Entity tag, Entity body) {
				if (DebugHooks.wants(SkyBlockDebug.HIGHLIGHTS)) {
					// its outline went in the frame the mob died; the death time says how many ticks before this pass that was
					DebugHooks.log(SkyBlockDebug.HIGHLIGHTS, "Highlights: mob {} of tag {} is gone ({}), death time {} ticks; its tag lingers: {}", body.getId(),
						tag.getId(), body.isRemoved() ? "removed" : "dead", body instanceof LivingEntity living ? living.deathTime : 0, !tag.isRemoved());
				}
			}
		});
	}

	/** Nothing stays marked once the tick is off ({@link FeatureGuard}). */
	public void clear() {
		marked.clear();
		tagOfMarked.clear();
		hiddenTags.clear();
		teammateIds.clear();
		teammatesSeen.clear();
		teammateNamesSeen.clear();
	}

	/** Looks for the mobs every other tick and in the tick of a teleport, in a dungeon only; the teammates also in the boss room. */
	public void tick(Minecraft client) {
		if (client.level != level) {
			level = client.level;
			tagBodies.clear();
			teleports.reset();
		}
		boolean teleported = client.player != null && teleports.jumped(client.player.getX(), client.player.getY(), client.player.getZ());
		if (++ticks % SCAN_TICKS != 0 && !teleported) {
			return;
		}
		if (teleported && DebugHooks.wants(SkyBlockDebug.HIGHLIGHTS) && Dungeon.in()) {
			DebugHooks.log(SkyBlockDebug.HIGHLIGHTS, "Highlights: the player teleported; what he sees is looked at in this tick ({} outlined before)", marked.size());
		}
		marked.clear();
		tagOfMarked.clear();
		teammatesSeen.clear();
		teammateIds.clear();
		hiddenTags.clear();
		teammateNamesSeen.clear();
		if (!isEnabled() || !Dungeon.in() || client.level == null || client.player == null) {
			tagBodies.clear();
			return;
		}
		boolean clearing = Dungeon.inClear();
		boolean starredOn = starred.get();
		boolean hidePlain = hideUnstarred.get();
		boolean tags = starredOn || hidePlain;
		boolean batsOn = bats.get();
		boolean minibossesOn = minibosses.get();
		tagBodies.begin();
		for (Entity entity : client.level.entitiesForRendering()) {
			if (marked.size() >= MOST_MARKED) {
				break;
			}
			if (entity instanceof Player player && player != client.player) {
				DungeonPlayer teammate = Dungeon.player(player.getName().getString());
				if (teammate != null) {
					teammateIds.add(player.getId());
					if (teammate.dungeonClass() != null && !player.isInvisible()) {
						// the outline is drawn with the teammate wherever the game draws him, hidden by the world; his name (drawn over the world) only in sight
						if (teammates.get()) {
							marked.put(player.getId(), teammate.dungeonClass().rgb());
						}
						if (teammateNames.get() && sees(client, player)) {
							teammatesSeen.add(player);
							teammateNamesSeen.add(teammate);
						}
					}
					continue;
				}
			}
			// only what a rule below asks about: name tags, bats, players; any other mob is left before its place is even read
			if (!clearing || !(entity instanceof ArmorStand ? tags : entity instanceof Bat ? batsOn : entity instanceof Player && minibossesOn)) {
				continue;
			}
			// a tag without the heart has none without its colors either, and is never hidden: its text is only put together for one with it; only the
			// room the player is in and its doorways
			if (hidePlain && entity instanceof ArmorStand tag && tag.hasCustomName() && NameChars.HEART.in(tag.getCustomName())
				&& CurrentRoom.inRoom(entity.getX(), entity.getZ(), DOORWAY_BLOCKS) && MobNameTags.hides(TextColors.noColors(tag.getCustomName().getString()))) {
				hiddenTags.add(tag.getId());
				continue;
			}
			// the outlines: every such mob the client has, no sight check; drawn with the mob in each frame the game draws it, hidden by the world
			if (starredOn && entity instanceof ArmorStand stand && stand.hasCustomName() && NameChars.STAR.in(stand.getCustomName())) {
				Entity body = tagBodies.bodyOf(stand, MobOutlines.UNDER_TAG);
				if (body != null) {
					marked.put(body.getId(), starredColor.get() & 0xFFFFFF);
					tagOfMarked.put(body.getId(), stand.getId());
				}
			} else if (batsOn && entity instanceof Bat bat && !bat.isInvisible()) {
				marked.put(bat.getId(), batColor.get() & 0xFFFFFF);
			} else if (minibossesOn && entity instanceof Player player && player != client.player && miniboss(player.getName().getString())) {
				marked.put(player.getId(), minibossColor.get() & 0xFFFFFF);
			}
		}
		tagBodies.end();
	}

	private static boolean sees(Minecraft client, Entity entity) {
		return dev.tim1337.lumio.api.experimental.util.Sight.visible(client, entity);
	}

	static boolean miniboss(String name) {
		for (String boss : MINIBOSSES) {
			if (name.contains(boss)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * @return for the debug tools: one line per outlined starred mob, "mob &lt;id&gt; tag &lt;id&gt; shows &lt;0|1&gt;", where shows is what the frame draws now
	 *         (0 from the frame the mob died or went)
	 */
	public List<String> debugLines() {
		List<String> lines = new ArrayList<>();
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return lines;
		}
		for (Int2IntMap.Entry entry : tagOfMarked.int2IntEntrySet()) {
			Entity body = client.level.getEntity(entry.getIntKey());
			lines.add("mob " + entry.getIntKey() + " tag " + entry.getIntValue() + " shows " + (body != null && MobOutlines.shows(body) ? 1 : 0));
		}
		return lines;
	}

	/** @return whether the entity is outlined now; asked for every entity in every frame */
	public boolean glows(Entity entity) {
		return !marked.isEmpty() && marked.containsKey(entity.getId());
	}

	/** @return the outline color, or -1 */
	public int color(Entity entity) {
		return marked.get(entity.getId());
	}

	/** Teammates' names above their heads in their class color, only for those in sight. */
	public void drawNames(GuiGraphicsExtractor graphics, DeltaTracker tracker) {
		if (teammatesSeen.isEmpty() || !teammateNames.get() || !isEnabled()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		float partial = tracker.getGameTimeDeltaPartialTick(false);
		for (int i = 0; i < teammatesSeen.size(); i++) {
			Player player = teammatesSeen.get(i);
			if (player.isRemoved()) {
				continue;
			}
			double x = player.xOld + (player.getX() - player.xOld) * partial;
			double y = player.yOld + (player.getY() - player.yOld) * partial + player.getBbHeight() + NAME_LIFT_BLOCKS;
			double z = player.zOld + (player.getZ() - player.zOld) * partial;
			if (WorldLabel.place(client, x, y, z, place) < WorldLabel.NEAR) {
				continue;
			}
			DungeonPlayer teammate = teammateNamesSeen.get(i);
			String name = teammate.name();
			graphics.text(client.font, name, Math.round(place[WorldLabel.X] - client.font.width(name) / 2f), Math.round(place[WorldLabel.Y]) - 4,
				0xFF000000 | teammate.dungeonClass().rgb(), true);
		}
	}

	/** @return whether the name tag of an armor stand is hidden: a mob's without ✯ in the room, when the player chose so; asked per stand per frame */
	public boolean hidesTag(Entity stand) {
		return !hiddenTags.isEmpty() && hiddenTags.contains(stand.getId());
	}

	/** @return whether the game's name tag above a player is hidden: a teammate's, in a dungeon, when the player chose so; asked per player per frame */
	public boolean hidesGameName(Entity entity) {
		return !teammateIds.isEmpty() && teammateIds.contains(entity.getId()) && hideGameNames.get();
	}

	/** @return the outline width in screen pixels at GUI scale 2, scaled to look the same at every scale */
	public float lineWidth() {
		return LINE_PIXELS * Minecraft.getInstance().getWindow().getGuiScale() / REFERENCE_GUI_SCALE;
	}

	/** @return the glow's reach in pixels, scaled like the line */
	public float glowPixels() {
		return glowPixels(Minecraft.getInstance().getWindow().getGuiScale());
	}

	/** @return how far the glow reaches at a GUI scale, in screen pixels; the rare mobs of Diana glow as far */
	public static float glowPixels(double guiScale) {
		return GLOW_PIXELS * (float) guiScale / REFERENCE_GUI_SCALE;
	}

	public Look starredLook() {
		return starredLook.get();
	}
}
