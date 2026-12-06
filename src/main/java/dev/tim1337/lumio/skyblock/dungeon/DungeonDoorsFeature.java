package dev.tim1337.lumio.skyblock.dungeon;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.waypoint.WaypointLook;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.ColorChoice;
import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import dev.tim1337.lumio.skyblock.SkyBlockFeatures;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * The wither and blood doors of the Catacombs: one flat rectangle on the doorway of each door of the room the player is in, on the side facing that
 * room, green while the party has the door's key (a wither key, the blood key) and red while it has none, without text. The doors are found where the dungeon has them (between two tiles, at a fixed height) a few times a second, only in
 * a dungeon, only the doorways of the current room ({@link CurrentRoom#ownsDoor}), and only those the game's own map shows: their outlines may show
 * through walls (a documented exception to the project rules: the doors of the current room, never those of other rooms).
 * <p>
 * The Fairy room's entrance joins them, hidden by terrain, and only while the player is outside the Fairy room ({@link FairyOutline}): a wither
 * door on the game's map into a grey room that stands open in the world ({@link FairyRoute#unopenedEntrances}); it has no door blocks, so the
 * wither doors' own check never finds it. From the moment he stands in the Fairy room this outline shows nothing more in the run.
 */
public class DungeonDoorsFeature extends AddonFeature {
	/** How the doors are marked. */
	public enum Look {
		BOX("Box"), GLOW("Glow");

		final String label;

		Look(String label) {
			this.label = label;
		}
	}

	private static final int SCAN_TICKS = 10;
	/** Doors this far from the player are looked at, in tiles. */
	private static final int NEAR_TILES = 2;
	private static final int DOOR_BOTTOM = 69;
	private static final int DOOR_HEIGHT = 4;
	private static final int MOST_DOORS = 16;
	/** How far the doorway's rectangle stands in front of the door, in blocks. */
	private static final float FACE_GAP = 0.02f;
	private static final float REFERENCE_LINES = 1080f;
	private static final RenderType SEE_THROUGH = RenderTypes.textSeeThrough(Identifier.fromNamespaceAndPath("lumio", "textures/white.png"));

	private final Choice<Look> look = add(make().choice("look", Component.literal("Look"), Look.BOX, value -> Component.literal(value.label)), "General");
	private final ColorChoice keyReady = add(make().color("key_ready", Component.literal("Key ready"), SystemColors.GREEN_RGB).ownColorOnly(), "General");
	private final ColorChoice noKey = add(make().color("no_key", Component.literal("No key"), SystemColors.RED_RGB).ownColorOnly(), "General");

	/** The wither and blood doors found: their middle columns and whether each is the blood door. */
	private final int[] doorX = new int[MOST_DOORS];
	private final int[] doorZ = new int[MOST_DOORS];
	private final boolean[] blood = new boolean[MOST_DOORS];
	/** Whether a door stands between two tiles east and west of it (its doorway faces east or west), else north and south. */
	private final boolean[] acrossX = new boolean[MOST_DOORS];
	private double playerX;
	private double playerZ;
	private int doorCount;
	private int ticks;
	private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
	private Vec3 camera = Vec3.ZERO;
	private float pixelAngle;
	private final SubmitNodeCollector.CustomGeometryRenderer drawDoors = (pose, consumer) -> drawAll(pose, consumer, false);
	/** The Fairy room's entrance: drawn hidden by terrain (rule of 2026-11-30; the legit Odin draws no Fairy doorway at all). */
	private final SubmitNodeCollector.CustomGeometryRenderer drawFairy = (pose, consumer) -> drawAll(pose, consumer, true);
	private static final RenderType DEPTH_TESTED = RenderTypes.debugQuads();
	/** How strong the Fairy doorway's fill is (2026-11-30: the doors' 8 % did not show in an open doorway). */
	private static final float FAIRY_FILL = 0.22f;

	/** The Fairy room's entrance outlined in this frame, as doorway keys ({@link FairyRoute.Doorway#key}). */
	private final int[] fairyKeys = new int[MOST_DOORS];
	private int fairyCount;
	/** Whether the Fairy room's entrance is outlined in a frame, and what the run remembers for it (the doorways seen closed). */
	private final FairyOutline outline = new FairyOutline();
	/** The doorways near the player that are open in the world (air where a door's blocks would be), by key, as the last look found them. */
	private final boolean[] openDoorways = new boolean[FairyRoute.KEYS];

	public DungeonDoorsFeature() {
		super("dungeon_doors", "Doors", "Doors of your room, also through walls.", false);
		iconRgb(SystemColors.RED_RGB);
		iconName("lock");
		summary("Wither and blood doors");
		Dungeon.listen(new Dungeon.Listener() {
			@Override
			public void runStarted(DungeonFloor floor) {
				// doorways looked at before the start may stand shut until it (the Fairy room's entrance in the run of 2026-12-05 19:41)
				outline.runStarted();
				if (DebugHooks.ACTIVE) {
					DebugHooks.log(SkyBlockDebug.DUNGEON, "Doors: the run started: the doorways seen closed before it are forgotten");
				}
			}

			@Override
			public void left() {
				outline.reset();
				fairyCount = 0;
				fairyNoted = "";
				roomDoorsNoted = "";
			}
		});
	}

	/** Looks for the doors around the player a few times a second. */
	public void tick(Minecraft client) {
		if (++ticks % SCAN_TICKS != 0) {
			return;
		}
		doorCount = 0;
		java.util.Arrays.fill(openDoorways, false);
		if (!isEnabled() || !Dungeon.inClear() || client.level == null || client.player == null) {
			return;
		}
		int tileX = (client.player.getBlockX() + 201) >> 5;
		int tileZ = (client.player.getBlockZ() + 201) >> 5;
		for (int tx = tileX - NEAR_TILES; tx <= tileX + NEAR_TILES; tx++) {
			for (int tz = tileZ - NEAR_TILES; tz <= tileZ + NEAR_TILES; tz++) {
				int middleX = CurrentRoom.TILE_ORIGIN + tx * CurrentRoom.TILE;
				int middleZ = CurrentRoom.TILE_ORIGIN + tz * CurrentRoom.TILE;
				// the doors east and south of a tile, half a tile from its middle
				check(client, middleX + CurrentRoom.TILE / 2, middleZ, true);
				check(client, middleX, middleZ + CurrentRoom.TILE / 2, false);
			}
		}
		int nowX = CurrentRoom.tileOf(client.player.getBlockX());
		int nowZ = CurrentRoom.tileOf(client.player.getBlockZ());
		standX = nowX;
		standZ = nowZ;
		if (DebugHooks.ACTIVE) {
			noteRoomDoors(client);
		}
	}

	private void check(Minecraft client, int x, int z, boolean betweenX) {
		at.set(x, DOOR_BOTTOM, z);
		if (!client.level.isLoaded(at)) {
			return;
		}
		Block block = client.level.getBlockState(at).getBlock();
		boolean wither = block == Blocks.COAL_BLOCK;
		boolean bloodDoor = block == Blocks.DYED_TERRACOTTA.pick(DyeColor.RED);
		int key = FairyRoute.keyAt(x, z);
		if (key >= 0) {
			boolean firstSeenClosed = outline.look(key, wither || bloodDoor);
			if (DebugHooks.ACTIVE && firstSeenClosed) {
				DebugHooks.log(SkyBlockDebug.DUNGEON, "Doors: {} {} seen closed ({}), the player on tile {} {}, the run {}", x, z,
					block.getName().getString(), CurrentRoom.tileOf(client.player.getBlockX()), CurrentRoom.tileOf(client.player.getBlockZ()),
					Dungeon.startedAt() > 0 ? "started" : "not started yet");
			}
			openDoorways[key] = block == Blocks.AIR || block == Blocks.CAVE_AIR;
		}
		if (doorCount >= MOST_DOORS) {
			return;
		}
		// only the doors of the room the player is in: never one of the next rooms, even if the map knows it
		if ((wither || bloodDoor) && CurrentRoom.ownsDoor(x, z) && SkyBlockFeatures.DUNGEON_MAP.doorOnMap(x, z)) {
			doorX[doorCount] = x;
			doorZ[doorCount] = z;
			blood[doorCount] = bloodDoor;
			acrossX[doorCount] = betweenX;
			doorCount++;
		}
	}

	/**
	 * The Fairy room's entrance for this frame, from the map panel's data as it draws it in this frame (see {@link DungeonMapFeature#frameForWorld}),
	 * so the panel and the world show it in the same frame; nothing once the player stood in the Fairy room ({@link FairyOutline}).
	 */
	private void fairyFrame(Minecraft client) {
		fairyCount = 0;
		if (!Dungeon.inClear() || client.player == null || client.level == null) {
			return;
		}
		double x = client.player.getX();
		double z = client.player.getZ();
		fairyCount = outline.frame(SkyBlockFeatures.DUNGEON_MAP.fairyMap(), x, z, openDoorways, fairyKeys);
		if (DebugHooks.ACTIVE && outline.enteredNow()) {
			DebugHooks.log(SkyBlockDebug.DUNGEON, "Doors: the player stands in the Fairy room (tile {}): the Fairy outline is done for this run",
				FairyRoute.tileAt(x, z));
		}
		if (DebugHooks.ACTIVE) {
			noteFairy();
		}
	}

	/** The tile the player stands on, for the debug log. */
	private int standX = Integer.MIN_VALUE;
	private int standZ = Integer.MIN_VALUE;
	private static final String[] SIDE_NAMES = {"north", "east", "south", "west"};
	/** Frames the Fairy doorway was drawn in since the debug log last spoke of it. */
	private int fairyFrames;

	/** What the debug log last said about the doorways of the player's tile: said again only when it changes. */
	private String roomDoorsNoted = "";

	/**
	 * For the debug log: the four doorways of the tile the player stands on, as the game's map shows each (its door, the room beyond) and as the
	 * world has it (the block where a door's blocks would be), once per change. What the run of 2026-12-05 lacked to tell the Fairy room's
	 * entrance at 18:17 from the log alone.
	 */
	private void noteRoomDoors(Minecraft client) {
		if (!isEnabled() || !Dungeon.inClear() || client.player == null || client.level == null || standX == Integer.MIN_VALUE) {
			return;
		}
		StringBuilder line = new StringBuilder();
		for (int side = FairyRoute.NORTH; side <= FairyRoute.WEST; side++) {
			int key = FairyRoute.sideDoorway(standX, standZ, side);
			if (key < 0) {
				continue;
			}
			int x = FairyRoute.doorX(key);
			int z = FairyRoute.doorZ(key);
			int beyond = FairyRoute.across(key, standX + standZ * DungeonMapData.GRID);
			at.set(x, DOOR_BOTTOM, z);
			String block = client.level.isLoaded(at) ? client.level.getBlockState(at).getBlock().getName().getString() : "not loaded";
			line.append(line.isEmpty() ? "" : "; ").append(SIDE_NAMES[side]).append(' ').append(x).append(' ').append(z).append(": map ")
				.append(SkyBlockFeatures.DUNGEON_MAP.mapDoorAt(x, z).name().toLowerCase(java.util.Locale.ROOT)).append(", beyond ")
				.append(SkyBlockFeatures.DUNGEON_MAP.mapKindText(beyond)).append(", at 69 ").append(block).append(outline.seenClosed(key) ? ", seen closed" : "");
		}
		String doors = line.toString();
		if (!doors.equals(roomDoorsNoted) && DebugHooks.ACTIVE) {
			roomDoorsNoted = doors;
			DebugHooks.log(SkyBlockDebug.DUNGEON, "Doors: the doorways of the player's tile {} {}: {}", standX, standZ, doors);
		}
	}

	/** What the debug log last said about the Fairy doorway: said again only when it changes. */
	private String fairyNoted = "";
	/** The tick the debug log's text was last made in, and how many doors were outlined then. */
	private int fairyNotedTick;
	private int fairyNotedCount;

	/** For the debug log: whether the Fairy room's entrance is outlined, or why not, once per change. Made only a few times a second. */
	private void noteFairy() {
		if (ticks == fairyNotedTick || ticks % SCAN_TICKS != 0 && fairyCount == fairyNotedCount) {
			return;
		}
		fairyNotedTick = ticks;
		fairyNotedCount = fairyCount;
		String what;
		if (fairyCount > 0) {
			StringBuilder line = new StringBuilder("outlined at ");
			for (int i = 0; i < fairyCount; i++) {
				line.append(i == 0 ? "" : ", ").append(FairyRoute.doorX(fairyKeys[i])).append(' ').append(FairyRoute.doorZ(fairyKeys[i]));
			}
			what = line.append(": the entrance, a wither door on the map into a grey room, open in the world").toString();
		} else if (outline.done()) {
			what = "none: the player stood in the Fairy room, nothing more this run";
		} else if (SkyBlockFeatures.DUNGEON_MAP.fairyMap() == null) {
			what = "none: the map panel is off or the dungeon map is not read yet";
		} else {
			what = "none: no door of the player's room is a wither door on the map into a grey room that stands open and was not seen closed";
		}
		if (!what.equals(fairyNoted) && DebugHooks.ACTIVE) {
			fairyNoted = what;
			DebugHooks.log(SkyBlockDebug.DUNGEON, "Doors: Fairy doorway: {} (drawn in {} frames before)", what, fairyFrames);
			fairyFrames = 0;
		}
	}

	/** Draws the outlines with the world: the wither and blood doors also through walls (the map shows these doors anyway), the Fairy room's entrance hidden by terrain. */
	public void draw(LevelRenderContext context) {
		Minecraft client = Minecraft.getInstance();
		// the map panel's read of this frame, made with the HUD before the world is drawn; read here only where the panel did not
		SkyBlockFeatures.DUNGEON_MAP.frameForWorld(client, isEnabled() && Dungeon.inClear() && client.player != null && client.level != null);
		if (!isEnabled()) {
			fairyCount = 0;
			return;
		}
		fairyFrame(client);
		if (doorCount == 0 && fairyCount == 0) {
			return;
		}
		camera = client.gameRenderer.mainCamera().position();
		if (client.player != null) {
			playerX = client.player.getX();
			playerZ = client.player.getZ();
		}
		pixelAngle = (float) (2.0 * Math.tan(Math.toRadians(client.options.fov().get()) / 2.0)) / REFERENCE_LINES;
		if (doorCount > 0) {
			context.submitNodeCollector().submitCustomGeometry(context.poseStack(), SEE_THROUGH, drawDoors);
		}
		if (fairyCount > 0) {
			fairyFrames++;
			context.submitNodeCollector().submitCustomGeometry(context.poseStack(), DEPTH_TESTED, drawFairy);
		}
	}

	/** @param fairyPass whether this pass draws the Fairy room's doors (hidden by terrain) or the wither and blood doors (through walls) */
	private void drawAll(PoseStack.Pose pose, VertexConsumer consumer, boolean fairyPass) {
		if (fairyPass) {
			int line = keyReady.get() & 0xFFFFFF;
			for (int i = 0; i < fairyCount; i++) {
				int key = fairyKeys[i];
				// the Fairy room's doorways are open, with the sky or the next room behind them, where the doors' faint fill does not show: a fill that does
				drawDoor(pose, consumer, FairyRoute.doorX(key), FairyRoute.doorZ(key), key % 2 == 0, line, FAIRY_FILL);
			}
			return;
		}
		float fill = look.get() == Look.GLOW ? 0.12f : 0.08f;
		for (int i = 0; i < doorCount; i++) {
			int line = doorColor(blood[i], Dungeon.hasWitherKey(), Dungeon.hasBloodKey(), keyReady.get() & 0xFFFFFF, noKey.get() & 0xFFFFFF);
			drawDoor(pose, consumer, doorX[i], doorZ[i], acrossX[i], line, fill);
		}
	}

	/** One doorway: its three blocks wide and four high, as a flat rectangle on its face toward the player. */
	private void drawDoor(PoseStack.Pose pose, VertexConsumer consumer, int x, int z, boolean betweenX, int line, float fill) {
		Vec3 cam = camera;
		float x0 = (float) (x - 1 - cam.x);
		float y0 = (float) (DOOR_BOTTOM - cam.y);
		float z0 = (float) (z - 1 - cam.z);
		float x1 = x0 + 3f;
		float y1 = y0 + DOOR_HEIGHT;
		float z1 = z0 + 3f;
		// only the doorway's face toward the player's room: a flat rectangle just in front of it, not the door's whole box
		if (betweenX) {
			float face = playerX < x + 0.5 ? x0 - FACE_GAP : x1 + FACE_GAP;
			x0 = face - FACE_GAP / 2f;
			x1 = face + FACE_GAP / 2f;
		} else {
			float face = playerZ < z + 0.5 ? z0 - FACE_GAP : z1 + FACE_GAP;
			z0 = face - FACE_GAP / 2f;
			z1 = face + FACE_GAP / 2f;
		}
		WaypointLook.boxAt(pose, consumer, x0, y0, z0, x1, y1, z1, line, fill);
		if (look.get() == Look.GLOW) {
			WaypointLook.outlineAt(pose, consumer, x0, y0, z0, x1, y1, z1, line, 0.18f, pixelAngle, SkyBlockFeatures.DUNGEON_HIGHLIGHTS.glowPixels());
		}
		WaypointLook.outlineAt(pose, consumer, x0, y0, z0, x1, y1, z1, line, 0.95f, pixelAngle, SkyBlockFeatures.DUNGEON_HIGHLIGHTS.lineWidth());
	}

	/** @return a door's color: the key-ready color while the party has its key (the blood key for the blood door, a wither key for a wither door), else the no-key color */
	static int doorColor(boolean bloodDoor, boolean witherKey, boolean bloodKey, int ready, int none) {
		return (bloodDoor ? bloodKey : witherKey) ? ready : none;
	}

	/** @return how many doors are outlined: the wither and blood doors found, and the Fairy room's entrance of this frame */
	public int doors() {
		return doorCount + fairyCount;
	}

	/** @return how many Fairy room entrances are outlined in this frame */
	public int fairyDoors() {
		return fairyCount;
	}
}
