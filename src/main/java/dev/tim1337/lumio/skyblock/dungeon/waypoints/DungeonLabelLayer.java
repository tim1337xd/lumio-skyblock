package dev.tim1337.lumio.skyblock.dungeon.waypoints;

import dev.tim1337.lumio.api.MainSettings;
import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.Draw;
import dev.tim1337.lumio.api.experimental.draw.LabelRoom;
import dev.tim1337.lumio.api.experimental.draw.WorldLabel;
import dev.tim1337.lumio.api.experimental.waypoint.WaypointLook;
import dev.tim1337.lumio.api.experimental.waypoint.WaypointStyle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * The labels above the current room's dungeon points, drawn with the HUD in the look of Lumio's waypoint labels (size and background of All
 * waypoints, or the dungeon waypoints' own). Each label stands centered above its own box, so two boxes side by side keep their texts apart; where
 * the drawn texts of two labels would still really touch on the screen, the nearer keeps its text and the farther shows none until they are clear
 * ({@link LabelRoom}, the rule of Lumio's waypoints, settled so a label at the edge never flickers), and a farther text that would stand on a
 * nearer point's box shows none either. A label shows only while its point does:
 * the world pass marks which points it drew this frame, and a point that walls hide (one not drawn through walls) loses its label too, checked a
 * few points a tick against the blocks between the eye and it.
 */
final class DungeonLabelLayer {
	/** The label stands this far above the top of its point's box, in blocks, so it never lies over the box and still reads as its own. */
	static final double LABEL_ABOVE_BOX = 0.25;
	private static final float SHOWN_OPACITY = 0.01f;
	private static final int SIGHT_CHECKS_PER_TICK = 6;
	/** A wall hit closer than this to the label's place (squared, in blocks) is the point's own block, which does not hide it. */
	private static final double OWN_BLOCK_SQ = 2.25;
	/** The values of a box in the world list: min x, y, z, max x, y, z. */
	private static final int BOX_VALUES = 6;
	private static final int BOX_CORNERS = 8;

	private final float[] place = new float[WorldLabel.PLACE_VALUES];
	private final float[] corner = new float[WorldLabel.PLACE_VALUES];
	private float[] boxes = new float[0];
	/** Where each label stands: x, y and z per point, centered above its box. */
	private double[] anchors = new double[0];
	private String[] texts = new String[0];
	/** With a background: the text beside the number's disc, and the number on it (0 for none). */
	private String[] names = new String[0];
	private int[] discs = new int[0];
	private String[] icons = new String[0];
	private int[] colors = new int[0];
	/** The distance each label last showed, in whole blocks, and its text: made again only when the blocks change. */
	private long[] shownMeters = new long[0];
	private String[] distances = new String[0];
	/** This frame: the distance to each label, and the order they are placed in, the nearer first. */
	private double[] far = new double[0];
	private int[] order = new int[0];
	private LabelRoom room = new LabelRoom(0);
	/** One object per point, the same every frame, by which the room settles its label. */
	private Object[] keys = new Object[0];
	private final float[] drawn = new float[4];
	private WaypointStyle style = WaypointStyle.DEFAULT;
	private boolean showDistance;
	private boolean[] shown = new boolean[0];
	private boolean[] through = new boolean[0];
	private boolean[] blocked = new boolean[0];
	private DungeonPointLabel.Mode mode;
	private int sightTurn;
	/** Whether every label still waits for its first check against walls. */
	private boolean fresh;
	/** Whether this frame's world pass drew the points; the HUD draws the labels only then, once. */
	private boolean drawnThisFrame;

	/**
	 * Takes the room's points in the world (their boxes in {@code worldBoxes}, six values each); remade only when they or the label setting changed.
	 */
	void points(List<DungeonWaypoint> points, float[] worldBoxes, DungeonPointLabel.Mode labelMode) {
		if (worldBoxes == boxes && labelMode == mode) {
			return;
		}
		boolean samePlaces = worldBoxes == boxes;
		boxes = worldBoxes;
		mode = labelMode;
		int count = worldBoxes.length / BOX_VALUES;
		int[] numbers = DungeonPointLabel.numbers(points);
		anchors = new double[count * 3];
		texts = new String[count];
		names = new String[count];
		discs = new int[count];
		icons = new String[count];
		colors = new int[count];
		shownMeters = new long[count];
		distances = new String[count];
		for (int i = 0; i < count; i++) {
			anchor(worldBoxes, i, anchors);
			DungeonWaypoint point = points.get(i);
			texts[i] = DungeonPointLabel.text(labelMode, point.title(), numbers[i]);
			names[i] = DungeonPointLabel.name(labelMode, point.title(), numbers[i]);
			discs[i] = DungeonPointLabel.shownNumber(labelMode, numbers[i]);
			icons[i] = point.type().icon();
			colors[i] = point.argb() & 0xFFFFFF;
			shownMeters[i] = -1;
			distances[i] = "";
		}
		if (!samePlaces) {
			shown = new boolean[count];
			through = new boolean[count];
			blocked = new boolean[count];
			far = new double[count];
			order = new int[count];
			// each point holds its label and its own box on the screen
			room = new LabelRoom(count * 2);
			keys = new Object[count];
			for (int k = 0; k < count; k++) {
				keys[k] = new Object();
			}
			fresh = true;
		}
	}

	/** Puts where point {@code index}'s label stands into {@code out} at {@code index * 3}: the middle of its box across, a little above its top. */
	static void anchor(float[] worldBoxes, int index, double[] out) {
		int at = index * BOX_VALUES;
		out[index * 3] = (worldBoxes[at] + worldBoxes[at + 3]) / 2.0;
		out[index * 3 + 1] = Math.max(worldBoxes[at + 1], worldBoxes[at + 4]) + LABEL_ABOVE_BOX;
		out[index * 3 + 2] = (worldBoxes[at + 2] + worldBoxes[at + 5]) / 2.0;
	}

	/** The look the labels draw by this frame, and whether they have the distance. */
	void look(WaypointStyle look, boolean distance) {
		style = look;
		showDistance = distance;
	}

	/** @return whether labels show at all: where they say something, or mark the point by their icon */
	private boolean labelled() {
		return mode != DungeonPointLabel.Mode.OFF || style.iconLabel();
	}

	/** @return what the labels say now, in the room's order */
	List<String> texts() {
		return List.of(texts);
	}

	/** The world pass of this frame: whether a point shows, and whether it shows through walls. */
	void mark(int index, boolean pointShown, boolean throughWalls) {
		if (index < shown.length) {
			shown[index] = pointShown;
			through[index] = throughWalls;
		}
	}

	void frameDrawn() {
		drawnThisFrame = true;
	}

	/** Checks a few labels against walls, in turn (all of them once after the points changed). */
	void checkSight(Minecraft client) {
		int count = texts.length;
		if (count == 0 || !labelled() || client.player == null || client.level == null) {
			return;
		}
		Vec3 eye = client.player.getEyePosition();
		int checks = fresh ? count : Math.min(SIGHT_CHECKS_PER_TICK, count);
		fresh = false;
		for (int n = 0; n < checks; n++) {
			sightTurn = (sightTurn + 1) % count;
			if (through[sightTurn] || !shown[sightTurn]) {
				blocked[sightTurn] = false;
				continue;
			}
			int at = sightTurn * 3;
			Vec3 target = new Vec3(anchors[at], anchors[at + 1] - LABEL_ABOVE_BOX / 2, anchors[at + 2]);
			HitResult hit = client.level.clip(new ClipContext(eye, target, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player));
			blocked[sightTurn] = hit.getType() == HitResult.Type.BLOCK && hit.getLocation().distanceToSqr(target) > OWN_BLOCK_SQ;
		}
	}

	/** Draws the labels of the points this frame's world pass drew, the nearer first; a HUD layer that stands under every panel. */
	void draw(GuiGraphicsExtractor graphics) {
		if (!drawnThisFrame) {
			return;
		}
		drawnThisFrame = false;
		if (!labelled()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		Vec3 eye = client.gameRenderer.mainCamera().position();
		int placed = 0;
		for (int i = 0; i < texts.length; i++) {
			if (!shown[i] || blocked[i]) {
				continue;
			}
			far[i] = Math.sqrt(eye.distanceToSqr(anchors[i * 3], anchors[i * 3 + 1], anchors[i * 3 + 2]));
			int at = placed++;
			while (at > 0 && LabelRoom.order(false, false, far[order[at - 1]], false, false, far[i]) > 0) {
				order[at] = order[at - 1];
				at--;
			}
			order[at] = i;
		}
		room.clear(client.getWindow().getGuiScale());
		Canvas ui = null;
		for (int n = 0; n < placed; n++) {
			ui = drawLabel(graphics, client, ui, order[n]);
			holdBox(client, order[n]);
		}
	}

	/** Draws one label where its place on the screen is free; @return the canvas, made by the first label drawn */
	private Canvas drawLabel(GuiGraphicsExtractor graphics, Minecraft client, Canvas ui, int i) {
		WaypointStyle look = style;
		boolean iconLabel = look.iconLabel();
		boolean background = !iconLabel && look.textBackground();
		String text = look.showName() ? background ? names[i] : texts[i] : "";
		int disc = background && look.showName() ? discs[i] : 0;
		if (text.isEmpty() && disc == 0 && !showDistance && !iconLabel) {
			return ui;
		}
		int at = i * 3;
		if (WorldLabel.place(client, anchors[at], anchors[at + 1], anchors[at + 2], place) < WorldLabel.NEAR) {
			return ui;
		}
		double distance = far[i];
		float opacity = look.nearOpacity(distance);
		if (opacity <= SHOWN_OPACITY) {
			return ui;
		}
		Canvas canvas = ui != null ? ui : Draw.hudCanvas(graphics, 0xFF000000 | MainSettings.accentRgb(), 0f, false);
		// in the pixel font a whole number of screen pixels per label pixel, so its text stays sharp
		float size = WorldLabel.fontSize(look.labelScale(distance), client.getWindow().getGuiScale());
		place[WorldLabel.SIZE] = size;
		place[WorldLabel.FADE] = 1f;
		String farText = showDistance ? distanceText(i, distance) : "";
		float width;
		float height;
		// measured at the label's size, as it is drawn, so it stands centered on its place in either font
		float zoomBefore = WorldLabel.measuring(place);
		if (iconLabel) {
			width = WaypointLook.iconLabelWidth(canvas, text, farText, look.iconSize());
			height = WaypointLook.iconLabelHeight(look.iconSize());
		} else if (background) {
			width = WaypointLook.labelWidth(canvas, disc, text, farText);
			height = WaypointLook.labelHeight();
		} else {
			width = WaypointLook.plainLabelWidth(canvas, text, farText);
			height = WaypointLook.plainLabelHeight();
		}
		WorldLabel.measured(zoomBefore);
		// standing on its place, centered: where its drawn text would really touch a nearer label's text (or a nearer point's box), it shows none
		WaypointLook.drawnBox(iconLabel ? WaypointLook.INK_ICON : background ? WaypointLook.INK_BOXED : WaypointLook.INK_PLAIN, width, look.iconSize(),
			!text.isEmpty() || !farText.isEmpty(), drawn);
		float left = place[WorldLabel.X] - width * size / 2f;
		float top = place[WorldLabel.Y] - height * size;
		if (room.place(keys[i], false, left + drawn[0] * size, top + drawn[1] * size, left + drawn[2] * size, top + drawn[3] * size)
			== LabelRoom.Fit.NONE) {
			return canvas;
		}
		int rgb = colors[i];
		if (iconLabel) {
			String icon = icons[i];
			WorldLabel.draw(graphics, place, width, height, opacity,
				() -> WaypointLook.iconLabel(canvas, icon, text, farText, rgb, WaypointLook.State.SHOWN, look.textShadow(), look.iconSize()));
		} else if (background) {
			WorldLabel.draw(graphics, place, width, height, opacity, () -> WaypointLook.label(canvas, disc, text, farText, rgb, WaypointLook.State.SHOWN));
		} else {
			WorldLabel.draw(graphics, place, width, height, opacity,
				() -> WaypointLook.plainLabel(canvas, text, farText, WaypointLook.State.SHOWN, look.textShadow()));
		}
		return canvas;
	}

	/**
	 * Holds the part of the screen a point's own box covers, so a farther point's text never stands on it (2026-11-30: from afar a start's
	 * text stood on the item box in front of it). A box partly behind the camera holds nothing.
	 */
	private void holdBox(Minecraft client, int i) {
		int at = i * BOX_VALUES;
		float left = Float.MAX_VALUE;
		float top = Float.MAX_VALUE;
		float right = -Float.MAX_VALUE;
		float bottom = -Float.MAX_VALUE;
		for (int c = 0; c < BOX_CORNERS; c++) {
			double x = boxes[at + ((c & 1) == 0 ? 0 : 3)];
			double y = boxes[at + ((c & 2) == 0 ? 1 : 4)];
			double z = boxes[at + ((c & 4) == 0 ? 2 : 5)];
			if (WorldLabel.place(client, x, y, z, corner) < WorldLabel.NEAR) {
				return;
			}
			left = Math.min(left, corner[WorldLabel.X]);
			right = Math.max(right, corner[WorldLabel.X]);
			top = Math.min(top, corner[WorldLabel.Y]);
			bottom = Math.max(bottom, corner[WorldLabel.Y]);
		}
		room.hold(left, top, right, bottom);
	}

	/** @return a label's distance as it shows, made again only when the whole blocks change */
	private String distanceText(int index, double distance) {
		long meters = Math.round(distance);
		if (meters != shownMeters[index]) {
			shownMeters[index] = meters;
			distances[index] = WaypointLook.distance(distance);
		}
		return distances[index];
	}
}
