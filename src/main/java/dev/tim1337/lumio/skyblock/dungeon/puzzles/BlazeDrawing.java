package dev.tim1337.lumio.skyblock.dungeon.puzzles;

import dev.tim1337.lumio.api.experimental.waypoint.WaypointLook;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;

/**
 * Draws Higher or Lower's marks of one frame in the world, depth tested (never through walls): the faint fill of each marked blaze's box, then the
 * line from each marked blaze to the one after it, from the middle of one box to the middle of the next (where NoammAddons ends its line), only
 * between two blazes the player sees. Each piece is in the color of the blaze it leads to, or a gradient from the color it starts at (see
 * {@link BlazeLook}). The marks are laid out by the feature every frame, the next blaze first; nothing is allocated per frame.
 */
public final class BlazeDrawing {
	private static final int BOX_VALUES = 6;
	private static final int FULL_ALPHA = 255;

	private final double[] boxes = new double[BlazeOrder.STEPS * BOX_VALUES];
	private final int[] rgb = new int[BlazeOrder.STEPS];
	private final int[] startRgb = new int[BlazeOrder.STEPS];
	private final float[] fill = new float[BlazeOrder.STEPS];
	private final boolean[] seen = new boolean[BlazeOrder.STEPS];
	private int count;
	private boolean anySeen;
	private final SubmitNodeCollector.CustomGeometryRenderer drawAll = this::drawAll;
	private Vec3 camera = Vec3.ZERO;
	private float pixelAngle;

	/** A new frame: no marks yet. */
	public void clear() {
		count = 0;
		anySeen = false;
	}

	/**
	 * Adds the next marked blaze, in the order to shoot them (the next one first).
	 *
	 * @param rgb      its step's color, as 0xRRGGBB; the piece of line leading to it ends in it
	 * @param startRgb the color the piece of line leading to it starts with (unused for the first)
	 * @param fill     how strongly its box is filled, from 0 to 1
	 * @param seen     whether the player sees it: only then its fill, and a line only between two that are seen
	 */
	public void add(double minX, double minY, double minZ, double maxX, double maxY, double maxZ, int rgb, int startRgb, float fill, boolean seen) {
		if (count == BlazeOrder.STEPS) {
			return;
		}
		int at = count * BOX_VALUES;
		boxes[at] = minX;
		boxes[at + 1] = minY;
		boxes[at + 2] = minZ;
		boxes[at + 3] = maxX;
		boxes[at + 4] = maxY;
		boxes[at + 5] = maxZ;
		this.rgb[count] = rgb;
		this.startRgb[count] = startRgb;
		this.fill[count] = fill;
		this.seen[count] = seen;
		anySeen |= seen;
		count++;
	}

	/** The fills and lines, with the level. */
	public void draw(LevelRenderContext context) {
		if (!anySeen) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		camera = client.gameRenderer.mainCamera().position();
		pixelAngle = (float) (2.0 * Math.tan(Math.toRadians(client.options.fov().get()) / 2.0)) / BlazeLook.REFERENCE_LINES;
		context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.debugQuads(), drawAll);
	}

	private void drawAll(PoseStack.Pose pose, VertexConsumer consumer) {
		Vec3 cam = camera;
		// the fills first, so a line's end inside a box lies under its front faces
		for (int i = 0; i < count; i++) {
			if (seen[i] && fill[i] > 0f) {
				int at = i * BOX_VALUES;
				WaypointLook.boxAt(pose, consumer, (float) (boxes[at] - cam.x), (float) (boxes[at + 1] - cam.y), (float) (boxes[at + 2] - cam.z),
					(float) (boxes[at + 3] - cam.x), (float) (boxes[at + 4] - cam.y), (float) (boxes[at + 5] - cam.z), rgb[i], fill[i]);
			}
		}
		for (int i = 1; i < count; i++) {
			if (!seen[i - 1] || !seen[i]) {
				continue;
			}
			int from = (i - 1) * BOX_VALUES;
			int to = i * BOX_VALUES;
			float ax = (float) ((boxes[from] + boxes[from + 3]) / 2.0 - cam.x);
			float ay = (float) ((boxes[from + 1] + boxes[from + 4]) / 2.0 - cam.y);
			float az = (float) ((boxes[from + 2] + boxes[from + 5]) / 2.0 - cam.z);
			float bx = (float) ((boxes[to] + boxes[to + 3]) / 2.0 - cam.x);
			float by = (float) ((boxes[to + 1] + boxes[to + 4]) / 2.0 - cam.y);
			float bz = (float) ((boxes[to + 2] + boxes[to + 5]) / 2.0 - cam.z);
			if (startRgb[i] == rgb[i]) {
				WaypointLook.line(pose, consumer, ax, ay, az, bx, by, bz, rgb[i], BlazeLook.LINE_OPACITY, pixelAngle, BlazeLook.LINE_PIXELS);
			} else {
				gradientLine(pose, consumer, ax, ay, az, bx, by, bz, argb(startRgb[i]), argb(rgb[i]), pixelAngle * BlazeLook.LINE_PIXELS / 2f);
			}
		}
	}

	/**
	 * One line between two places relative to the camera, turned to the camera and as wide on the screen at both ends, its color going from one end's
	 * to the other's (the quad's corners carry the two colors, so the gradient is smooth in one quad).
	 *
	 * @param half half the line's width at one block from the camera
	 */
	private static void gradientLine(PoseStack.Pose pose, VertexConsumer consumer, float ax, float ay, float az, float bx, float by, float bz, int startArgb,
		int endArgb, float half) {
		float dx = bx - ax;
		float dy = by - ay;
		float dz = bz - az;
		// across the line and across the way to the camera (at 0, 0, 0): the line's side as the camera sees it
		float sx = dy * az - dz * ay;
		float sy = dz * ax - dx * az;
		float sz = dx * ay - dy * ax;
		float side = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
		if (side < 1e-6f) {
			return;
		}
		float sa = half * (float) Math.sqrt(ax * ax + ay * ay + az * az) / side;
		float sb = half * (float) Math.sqrt(bx * bx + by * by + bz * bz) / side;
		// wound to face the camera, as the game's quads may drop their back
		float nx = sy * dz - sz * dy;
		float ny = sz * dx - sx * dz;
		float nz = sx * dy - sy * dx;
		boolean facing = nx * ax + ny * ay + nz * az <= 0;
		float s = facing ? 1f : -1f;
		consumer.addVertex(pose, ax - sx * sa * s, ay - sy * sa * s, az - sz * sa * s).setColor(startArgb);
		consumer.addVertex(pose, ax + sx * sa * s, ay + sy * sa * s, az + sz * sa * s).setColor(startArgb);
		consumer.addVertex(pose, bx + sx * sb * s, by + sy * sb * s, bz + sz * sb * s).setColor(endArgb);
		consumer.addVertex(pose, bx - sx * sb * s, by - sy * sb * s, bz - sz * sb * s).setColor(endArgb);
	}

	private static int argb(int rgb) {
		return Math.round(BlazeLook.LINE_OPACITY * FULL_ALPHA) << 24 | rgb & 0xFFFFFF;
	}
}
