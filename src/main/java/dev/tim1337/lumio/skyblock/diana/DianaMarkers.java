package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.waypoint.AddonWaypoints;
import dev.tim1337.lumio.api.experimental.waypoint.WaypointLook;
import dev.tim1337.lumio.skyblock.SkyBlockAddon;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The markers of the open targets ({@link DianaTargets}), seen through walls: a flat marker per sure guess and per burrow seen; for an unsure guess
 * its main candidate with the label and the next ones smaller and dimmer without one (2026-11-28); for a guess whose terrain is not loaded yet a
 * thin line over the stretch with "too far to place". The main guess marker may have a beam ("Beam"). Guesses show while Burrow guess is on;
 * burrows while Burrows near you is on, and a burrow a guess led to also while only Burrow guess is. Redrawn when the list changes, and now and
 * then for changed colors; what they are comes from {@link DianaMarkerPlan}. Where labels would meet on the screen, the guess the line points to keeps its text first, a burrow seen before a
 * guess, then the nearer (AddonWaypoints.Rank).
 */
final class DianaMarkers {
	private static final String KEY = SkyBlockAddon.ID + ":diana_target_";
	private static final String TOO_FAR_NAME = "Guess · too far to place";
	/** The line's label stands this far above the line's middle, in blocks. */
	private static final double LABEL_ABOVE_BLOCKS = 0.6;
	/** The warp hint under a line's label: this many pixels below its place. */
	private static final int NOTE_BELOW = 7;
	private final float[] place = new float[dev.tim1337.lumio.api.experimental.draw.WorldLabel.PLACE_VALUES];
	/** Colors may change in the settings: the markers are given them again this often, in ticks. */
	private static final int REFRESH_TICKS = 20;
	/** The line over a stretch: as thin as the tracer, the same on the screen at any distance. */
	private static final float LINE_PIXELS = 1.5f;
	private static final float LINE_OPACITY = 0.9f;
	private static final float REFERENCE_LINES = 1080f;
	private static final RenderType SEE_THROUGH = RenderTypes.textSeeThrough(Identifier.fromNamespaceAndPath("lumio", "textures/white.png"));

	private final Set<String> shown = new HashSet<>();
	private final Set<String> now = new HashSet<>();
	private final List<DianaMarkerPlan.Line> lines = new ArrayList<>();
	private final List<DianaMarkerPlan.Marker> planned = new ArrayList<>();
	/** The planned markers' waypoint keys, and whether each one's label names its metres now (SBO's 50 blocks, {@link DianaMarkerPlan#metres}). */
	private final List<String> plannedKeys = new ArrayList<>();
	private final java.util.Map<String, Boolean> metresShown = new java.util.HashMap<>();
	private final SubmitNodeCollector.CustomGeometryRenderer drawLines = this::drawLines;
	/** The markers dimmed while a dying mob leaves nothing of their block to hit. */
	private final CoveredMarkers covered = new CoveredMarkers();
	private Vec3 camera = Vec3.ZERO;
	private float pixelAngle;
	private int drawnChanges = -1;
	/** Where "use the spade again" shows, or null. */
	private double[] againAt;
	private int againRgb;
	private boolean drawnBeam;
	/** The target the line leads to (DianaFeature's), whose label is placed first and keeps its text; -1 for none. */
	private int targetId = -1;
	private int drawnTarget = -1;
	private int ticks;

	/** Every tick while the ritual runs: the markers follow the list ({@link DianaMarkerPlan}). */
	void sync(DianaTargets targets, DianaMarkerPlan.Style style, double[] player) {
		againAt = style.useAgainAt();
		againRgb = againAt == null ? 0 : style.rgb(DianaTargets.Kind.GUESS);
		boolean beam = style.beam();
		if (targets.changes() == drawnChanges && beam == drawnBeam && targetId == drawnTarget && ++ticks % REFRESH_TICKS != 0) {
			metres(player);
			return;
		}
		drawnChanges = targets.changes();
		drawnBeam = beam;
		drawnTarget = targetId;
		now.clear();
		DianaMarkerPlan.plan(targets.all(), style, targetId, player, planned, lines);
		plannedKeys.clear();
		for (DianaMarkerPlan.Marker marker : planned) {
			String key = KEY + marker.key();
			plannedKeys.add(key);
			show(key, marker);
			if (key.equals(noteKey)) {
				// the warp hint may have come in this tick before its target's marker was made: given again, it is not lost
				AddonWaypoints.note(key, noteText);
			}
			AddonWaypoints.rank(key, marker.rank());
			now.add(key);
		}
		for (String key : shown) {
			if (!now.contains(key)) {
				AddonWaypoints.remove(key);
				metresShown.remove(key);
				covered.forget(key);
			}
		}
		shown.clear();
		shown.addAll(now);
		metres(player);
	}

	private void show(String key, DianaMarkerPlan.Marker marker) {
		int[] block = marker.block();
		boolean dimmed = covered.dimmed(key);
		AddonWaypoints.show(key, marker.name(), block[0], block[1], block[2], DianaMarkerPlan.rgb(marker.rgb(), dimmed),
			marker.look() != AddonWaypoints.Look.BLOCK_DIM, DianaMarkerPlan.look(marker.look(), dimmed));
	}

	/** Every tick: dims the markers a dying mob leaves nothing to hit of, and shows them as always once a part opens, the mob goes or the switch is off. */
	void dim(DianaOpenParts parts) {
		if (parts.isEmpty() && covered.isEmpty()) {
			return;
		}
		for (int i = 0; i < planned.size(); i++) {
			String key = plannedKeys.get(i);
			if (covered.step(key, parts.covered(planned.get(i).key()))) {
				show(key, planned.get(i));
			}
		}
	}

	/**
	 * Every tick: each marker's label names its metres only farther than SBO's 50 blocks, and again only from 53, so it never flickers at the edge;
	 * Lumio is told only when that changes (a new or re-shown marker starts with them).
	 */
	private void metres(double[] player) {
		for (int i = 0; i < planned.size(); i++) {
			String key = plannedKeys.get(i);
			Boolean before = metresShown.get(key);
			boolean named = DianaMarkerPlan.metres(before == null || before, DianaMarkerPlan.blocks(planned.get(i).block(), player));
			if (before == null || before != named) {
				metresShown.put(key, named);
				AddonWaypoints.distance(key, named);
			}
		}
	}

	/**
	 * The target the line leads to, or -1: its label is placed first and always keeps its text, before a seen burrow's and
	 * before every other guess's (set every tick; the markers are ranked again when it changes).
	 */
	void target(int id) {
		targetId = id;
	}

	/** The marker the warp hint is for and its note ("Warp: Castle · Press R"), or -1 with none: the second line under that label. */
	private int noteId = -1;
	private String noteText = "";

	/** Puts the warp hint under the label of the marker it is for, and takes it from the one that had it; -1 takes it away. */
	void hint(int id, String text) {
		String key = id < 0 ? null : noteKey(id);
		if (id == noteId && text.equals(noteText) && java.util.Objects.equals(key, noteKey)) {
			return;
		}
		if (noteKey != null && !noteKey.equals(key)) {
			AddonWaypoints.note(noteKey, "");
		}
		noteId = id;
		noteKey = key;
		noteText = id < 0 ? "" : text;
		if (key != null) {
			AddonWaypoints.note(key, noteText);
		}
	}

	/** The key of the waypoint the hint's note goes under: a shared rare mob's marker for {@link DianaNextTarget#SHARED_ID}, else the target's own. */
	private String noteKey(int id) {
		return id == DianaNextTarget.SHARED_ID && sharedKey != null ? sharedKey : KEY + id;
	}

	/** The key of the waypoint of the shared rare mob the line leads to, or null with none (2026-12-02). */
	private String sharedKey;
	private String noteKey;

	void shared(String key) {
		sharedKey = key;
	}

	/** @return the markers shown now, as last planned */
	List<DianaMarkerPlan.Marker> shown() {
		return planned;
	}

	/** Takes every marker away. */
	void clear() {
		for (String key : shown) {
			AddonWaypoints.remove(key);
		}
		shown.clear();
		againAt = null;
		lines.clear();
		planned.clear();
		plannedKeys.clear();
		metresShown.clear();
		covered.clear();
		drawnChanges = -1;
	}

	/** The stretches' lines, with the level, through walls. */
	void draw(LevelRenderContext context) {
		if (lines.isEmpty()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		camera = client.gameRenderer.mainCamera().position();
		pixelAngle = (float) (2.0 * Math.tan(Math.toRadians(client.options.fov().get()) / 2.0)) / REFERENCE_LINES;
		context.submitNodeCollector().submitCustomGeometry(context.poseStack(), SEE_THROUGH, drawLines);
	}

	private void drawLines(PoseStack.Pose pose, VertexConsumer consumer) {
		for (DianaMarkerPlan.Line line : lines) {
			WaypointLook.line(pose, consumer, x(line.near()), y(line.near()), z(line.near()), x(line.far()), y(line.far()), z(line.far()), line.rgb(),
				LINE_OPACITY, pixelAngle, LINE_PIXELS);
		}
	}

	/** The label of each line whose terrain is not loaded, at its middle, with the HUD: "Guess · too far to place"; and "use the spade again". */
	void drawLabels(net.minecraft.client.gui.GuiGraphicsExtractor graphics, net.minecraft.client.DeltaTracker tracker) {
		Minecraft client = Minecraft.getInstance();
		if (againAt != null && dev.tim1337.lumio.api.experimental.draw.WorldLabel.place(client, againAt[0], againAt[1], againAt[2], place)
			>= dev.tim1337.lumio.api.experimental.draw.WorldLabel.NEAR) {
			graphics.text(client.font, DianaMarkerPlan.AGAIN_TEXT, Math.round(place[0] - client.font.width(DianaMarkerPlan.AGAIN_TEXT) / 2f),
				Math.round(place[1]) - 4, 0xFF000000 | againRgb, true);
		}
		if (lines.isEmpty()) {
			return;
		}
		int width = client.font.width(TOO_FAR_NAME);
		for (DianaMarkerPlan.Line line : lines) {
			double x = (line.near()[0] + line.far()[0]) / 2.0 + 0.5;
			double y = (line.near()[1] + line.far()[1]) / 2.0 + 1.0 + LABEL_ABOVE_BLOCKS;
			double z = (line.near()[2] + line.far()[2]) / 2.0 + 0.5;
			if (dev.tim1337.lumio.api.experimental.draw.WorldLabel.place(client, x, y, z, place) < dev.tim1337.lumio.api.experimental.draw.WorldLabel.NEAR) {
				continue;
			}
			graphics.text(client.font, TOO_FAR_NAME, Math.round(place[0] - width / 2f), Math.round(place[1]) - 4, 0xFF000000 | line.rgb(), true);
			if (line.id() == noteId) {
				int noteWidth = client.font.width(noteText);
				graphics.text(client.font, noteText, Math.round(place[0] - noteWidth / 2f), Math.round(place[1]) + NOTE_BELOW, 0xFFFFFFFF, true);
			}
		}
	}

	private float x(int[] block) {
		return (float) (block[0] + 0.5 - camera.x);
	}

	private float y(int[] block) {
		return (float) (block[1] + 1.0 - camera.y);
	}

	private float z(int[] block) {
		return (float) (block[2] + 0.5 - camera.z);
	}
}
