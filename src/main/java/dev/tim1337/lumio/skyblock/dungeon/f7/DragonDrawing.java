package dev.tim1337.lumio.skyblock.dungeon.f7;

import dev.tim1337.lumio.api.experimental.waypoint.WaypointLook;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the Wither Dragons in the world, all depth tested (never through walls): the outline of each live dragon the player sees and its health
 * above it, and at the statue of a dragon on its way a beam and the seconds to its spawn. The feature says once a tick what to show; this draws
 * it every frame where the dragons are now, without allocating.
 */
final class DragonDrawing {
	private static final WitherDragon[] ALL = WitherDragon.values();
	private static final int DRAGONS = ALL.length;
	private static final float REFERENCE_LINES = 1080f;
	private static final float OUTLINE_PIXELS = 2f;
	private static final float OUTLINE_OPACITY = 0.9f;
	private static final float BEAM_OPACITY = 0.6f;
	/** The texts as bright as in full light, outlined dark. */
	private static final int FULL_LIGHT = 0xF000F0;
	private static final int TEXT_OUTLINE = 0xFF0C0C0E;
	private static final float TEXT_MIDDLE = 4f;
	/** A text's size in blocks per font pixel up to this distance, then growing with it, so it stays readable across the boss room. */
	private static final float BASE_SCALE = 0.04f;
	private static final double STEADY_FROM_BLOCKS = 12.0;
	private static final double MOST_DISTANCE = 160.0;
	/** The health stands this far above the dragon's box. */
	private static final double HEALTH_ABOVE_BLOCKS = 1.0;
	/** The middle of the statue's block. */
	private static final double BLOCK_MIDDLE = 0.5;

	private final EnderDragon[] bodies = new EnderDragon[DRAGONS];
	private final int[] bodyRgb = new int[DRAGONS];
	private final String[] healthTexts = new String[DRAGONS];
	private final FormattedCharSequence[] healthLines = new FormattedCharSequence[DRAGONS];
	private final int[] healthRgb = new int[DRAGONS];
	private final boolean[] beams = new boolean[DRAGONS];
	private final String[] timerTexts = new String[DRAGONS];
	private final FormattedCharSequence[] timerLines = new FormattedCharSequence[DRAGONS];
	/** The boxes of this frame, relative to the camera: min x, y, z, max x, y, z per dragon. */
	private final float[] boxes = new float[DRAGONS * 6];
	private final boolean[] boxShown = new boolean[DRAGONS];
	private final SubmitNodeCollector.CustomGeometryRenderer drawGeometry = this::drawGeometry;
	private Vec3 frameCamera = Vec3.ZERO;
	private float pixelAngle;

	/** Nothing to draw: the phase is over or the feature off. */
	void clear() {
		for (int i = 0; i < DRAGONS; i++) {
			bodies[i] = null;
			beams[i] = false;
			timerTexts[i] = null;
			timerLines[i] = null;
		}
	}

	/** A dragon the player sees, with its outline color and its health; or null for none. */
	void body(WitherDragon dragon, EnderDragon body, String health, int rgb) {
		int i = dragon.ordinal();
		bodies[i] = body;
		bodyRgb[i] = dragon.rgb();
		if (body != null && !health.equals(healthTexts[i])) {
			healthTexts[i] = health;
			healthLines[i] = FormattedCharSequence.forward(health, Style.EMPTY);
		}
		healthRgb[i] = rgb;
	}

	/** A statue: its beam, and the seconds to the spawn (null for none). */
	void statue(WitherDragon dragon, boolean beam, String timer) {
		int i = dragon.ordinal();
		beams[i] = beam;
		if (timer == null) {
			timerTexts[i] = null;
			timerLines[i] = null;
		} else if (!timer.equals(timerTexts[i])) {
			timerTexts[i] = timer;
			timerLines[i] = FormattedCharSequence.forward(timer, Style.EMPTY);
		}
	}

	void draw(LevelRenderContext context) {
		Minecraft client = Minecraft.getInstance();
		Camera camera = client.gameRenderer.mainCamera();
		Vec3 cam = camera.position();
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		boolean anyGeometry = false;
		for (int i = 0; i < DRAGONS; i++) {
			EnderDragon body = bodies[i];
			boxShown[i] = body != null && !body.isRemoved();
			if (boxShown[i]) {
				// where the dragon is in this frame, between its last two ticks
				Vec3 now = body.getPosition(partial);
				AABB box = body.getBoundingBox();
				double shiftX = now.x - body.getX();
				double shiftY = now.y - body.getY();
				double shiftZ = now.z - body.getZ();
				int at = i * 6;
				boxes[at] = (float) (box.minX + shiftX - cam.x);
				boxes[at + 1] = (float) (box.minY + shiftY - cam.y);
				boxes[at + 2] = (float) (box.minZ + shiftZ - cam.z);
				boxes[at + 3] = (float) (box.maxX + shiftX - cam.x);
				boxes[at + 4] = (float) (box.maxY + shiftY - cam.y);
				boxes[at + 5] = (float) (box.maxZ + shiftZ - cam.z);
				anyGeometry = true;
			}
			anyGeometry |= beams[i];
		}
		if (anyGeometry) {
			frameCamera = cam;
			pixelAngle = (float) (2.0 * Math.tan(Math.toRadians(client.options.fov().get()) / 2.0)) / REFERENCE_LINES;
			context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.debugQuads(), drawGeometry);
		}
		for (int i = 0; i < DRAGONS; i++) {
			if (boxShown[i] && healthLines[i] != null) {
				int at = i * 6;
				double x = cam.x + (boxes[at] + boxes[at + 3]) / 2.0;
				double y = cam.y + boxes[at + 4] + HEALTH_ABOVE_BLOCKS;
				double z = cam.z + (boxes[at + 2] + boxes[at + 5]) / 2.0;
				text(context, client, camera, cam, x, y, z, healthLines[i], healthRgb[i]);
			}
			if (timerLines[i] != null) {
				WitherDragon.Spot spot = ALL[i].statue();
				text(context, client, camera, cam, spot.x() + BLOCK_MIDDLE, spot.y() + BLOCK_MIDDLE, spot.z() + BLOCK_MIDDLE, timerLines[i],
					ALL[i].rgb());
			}
		}
	}

	private void drawGeometry(PoseStack.Pose pose, VertexConsumer consumer) {
		Vec3 cam = frameCamera;
		for (int i = 0; i < DRAGONS; i++) {
			if (boxShown[i]) {
				int at = i * 6;
				WaypointLook.outlineAt(pose, consumer, boxes[at], boxes[at + 1], boxes[at + 2], boxes[at + 3], boxes[at + 4], boxes[at + 5], bodyRgb[i],
					OUTLINE_OPACITY, pixelAngle, OUTLINE_PIXELS);
			}
			if (beams[i]) {
				WitherDragon.Spot spot = ALL[i].statue();
				WaypointLook.beam(pose, consumer, (float) (spot.x() + BLOCK_MIDDLE - cam.x), (float) (spot.y() - cam.y), (float) (spot.z() + BLOCK_MIDDLE - cam.z),
					ALL[i].rgb(), BEAM_OPACITY);
			}
		}
	}

	/** A text standing in the world, turned to the camera, hidden by what stands in front of it. */
	private static void text(LevelRenderContext context, Minecraft client, Camera camera, Vec3 cam, double x, double y, double z, FormattedCharSequence text,
		int rgb) {
		double dx = x - cam.x;
		double dy = y - cam.y;
		double dz = z - cam.z;
		double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (distance > MOST_DISTANCE) {
			return;
		}
		float scale = (float) (BASE_SCALE * Math.max(1.0, distance / STEADY_FROM_BLOCKS));
		PoseStack pose = context.poseStack();
		pose.pushPose();
		pose.translate(dx, dy, dz);
		pose.mulPose(camera.rotation());
		pose.scale(scale, -scale, scale);
		context.submitNodeCollector().submitText(pose, -client.font.width(text) / 2f, -TEXT_MIDDLE, text, false, Font.DisplayMode.NORMAL, FULL_LIGHT,
			0xFF000000 | rgb, 0, TEXT_OUTLINE);
		pose.popPose();
	}
}
