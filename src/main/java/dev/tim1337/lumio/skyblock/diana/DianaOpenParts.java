package dev.tim1337.lumio.skyblock.diana;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * "Show what you can hit" (2026-12-02, SBO's "Avoid Dead Mob Hitbox", which also only draws): a mob that just died still takes clicks for a second;
 * while one stands before a burrow or guess in reach, the parts of its block a click can still hit are filled in the marker's color, seen through
 * walls as the marker is ({@link OpenFaces} finds them); with nothing left to hit the marker itself is dimmed ({@link CoveredMarkers}). Drawing only: what a click hits stays entirely the game's. What is in the way is read once
 * a tick, only for markers in reach; a frame does nothing while no dying mob is there, and looks again only when the eye moved.
 */
final class DianaOpenParts {
	/** What is in the way is looked for this far around the space between the eye and the block: the eye moves on within the tick. */
	private static final double MARGIN = 1.0;
	private static final float OPACITY = 0.6f;
	private static final int FULL_LIGHT = 0xF000F0;
	private static final RenderType SEE_THROUGH = RenderTypes.textSeeThrough(Identifier.fromNamespaceAndPath("lumio", "textures/white.png"));

	/** A marked block with a dying mob near the way to it. */
	private static final class Spot {
		private String key;
		private int[] block;
		private int rgb;
		private final OpenFaces.Boxes dying = new OpenFaces.Boxes();
		private final OpenFaces.Boxes others = new OpenFaces.Boxes();
		private final OpenFaces faces = new OpenFaces();
		/** Where the eye was when the faces were looked at, null when what is in the way was read anew. */
		private Vec3 eye;

		/** Looks at the faces from an eye, unless they were looked at from there. */
		private void look(Vec3 from, double reach) {
			if (!from.equals(eye)) {
				eye = from;
				faces.look(block, from.x, from.y, from.z, reach, dying, others);
			}
		}
	}

	/** Kept and used again; the first {@link #count} are this tick's. */
	private final List<Spot> spots = new ArrayList<>();
	private int count;
	private final SubmitNodeCollector.CustomGeometryRenderer drawParts = this::drawParts;
	private final Vector3f corner = new Vector3f();
	private final float[] place = new float[3];
	private Vec3 camera = Vec3.ZERO;

	void clear() {
		count = 0;
	}

	/** Every tick while the switch is on: what stands in the way to the markers in reach, where a dying mob does. */
	void tick(Minecraft client, List<DianaMarkerPlan.Marker> markers) {
		count = 0;
		LocalPlayer player = client.player;
		if (player == null || client.level == null) {
			return;
		}
		double reach = player.blockInteractionRange() + MARGIN;
		double eyeX = player.getX();
		double eyeY = player.getEyeY();
		double eyeZ = player.getZ();
		for (int i = 0; i < markers.size(); i++) {
			DianaMarkerPlan.Marker marker = markers.get(i);
			int[] block = marker.block();
			double x = outside(eyeX, block[0]);
			double y = outside(eyeY, block[1]);
			double z = outside(eyeZ, block[2]);
			if (x * x + y * y + z * z < reach * reach) {
				read(client.level, player, marker, new AABB(Math.min(eyeX, block[0]), Math.min(eyeY, block[1]), Math.min(eyeZ, block[2]),
					Math.max(eyeX, block[0] + 1), Math.max(eyeY, block[1] + 1), Math.max(eyeZ, block[2] + 1)).inflate(MARGIN));
			}
		}
	}

	/** @return how far a place is from a block's extent on one axis */
	private static double outside(double at, int block) {
		return Math.max(0, Math.max(block - at, at - block - 1));
	}

	private void read(ClientLevel level, LocalPlayer player, DianaMarkerPlan.Marker marker, AABB area) {
		// as the game's own search for what a click hits
		List<Entity> near = level.getEntities(player, area, EntitySelector.CAN_BE_PICKED);
		boolean anyDying = false;
		for (int i = 0; i < near.size(); i++) {
			anyDying |= dying(near.get(i));
		}
		if (!anyDying) {
			return;
		}
		if (count == spots.size()) {
			spots.add(new Spot());
		}
		Spot spot = spots.get(count++);
		spot.key = marker.key();
		spot.block = marker.block();
		spot.rgb = marker.rgb();
		spot.eye = null;
		spot.dying.clear();
		spot.others.clear();
		for (int i = 0; i < near.size(); i++) {
			Entity entity = near.get(i);
			if (entity.getRootVehicle() == player.getRootVehicle()) {
				continue;
			}
			AABB box = entity.getBoundingBox().inflate(entity.getPickRadius());
			(dying(entity) ? spot.dying : spot.others).add(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
		}
		CollisionContext context = CollisionContext.of(player);
		for (BlockPos at : BlockPos.betweenClosed(BlockPos.containing(area.minX, area.minY, area.minZ), BlockPos.containing(area.maxX, area.maxY, area.maxZ))) {
			if (at.getX() == spot.block[0] && at.getY() == spot.block[1] && at.getZ() == spot.block[2]) {
				continue;
			}
			BlockState state = level.getBlockState(at);
			// a block the held spade breaks at once (grass, a flower) does not keep the player from the burrow: the hit goes on to what is behind it
			if (state.isAir() || state.getDestroyProgress(player, level, at) >= 1f) {
				continue;
			}
			int x = at.getX();
			int y = at.getY();
			int z = at.getZ();
			state.getShape(level, at, context).forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) ->
				spot.others.add(x + minX, y + minY, z + minZ, x + maxX, y + maxY, z + maxZ));
		}
		spot.look(player.getEyePosition(), player.blockInteractionRange());
	}

	/** @return whether no marker has a dying mob near the way to it */
	boolean isEmpty() {
		return count == 0;
	}

	/** @return whether a dying mob leaves nothing to hit of a marker's block, by the marker's key */
	boolean covered(String key) {
		for (int i = 0; i < count; i++) {
			if (spots.get(i).key.equals(key)) {
				return spots.get(i).faces.covered();
			}
		}
		return false;
	}

	private static boolean dying(Entity entity) {
		return entity instanceof LivingEntity living && living.isDeadOrDying();
	}

	/** The open parts, with the level, through walls as the marker. */
	void draw(LevelRenderContext context) {
		if (count == 0) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return;
		}
		// the eye the game takes for this frame's click
		Vec3 eye = client.player.getEyePosition(client.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		boolean any = false;
		for (int i = 0; i < count; i++) {
			Spot spot = spots.get(i);
			spot.look(eye, client.player.blockInteractionRange());
			any |= spot.faces.rectCount() > 0;
		}
		if (any) {
			camera = client.gameRenderer.mainCamera().position();
			context.submitNodeCollector().submitCustomGeometry(context.poseStack(), SEE_THROUGH, drawParts);
		}
	}

	private void drawParts(PoseStack.Pose pose, VertexConsumer consumer) {
		for (int i = 0; i < count; i++) {
			Spot spot = spots.get(i);
			int argb = Math.round(OPACITY * 255f) << 24 | spot.rgb & 0xFFFFFF;
			int[] rects = spot.faces.rects();
			for (int r = 0; r < spot.faces.rectCount(); r++) {
				int at = r * OpenFaces.RECT_VALUES;
				int face = rects[at];
				int top = rects[at + 1];
				int bottom = rects[at + 2];
				// wound to face whoever stands before the face: a face on the low side looks the other way
				int first = OpenFaces.side(face) == 1 ? rects[at + 3] : rects[at + 4];
				int second = OpenFaces.side(face) == 1 ? rects[at + 4] : rects[at + 3];
				vertex(pose, consumer, spot.block, face, top, first, argb);
				vertex(pose, consumer, spot.block, face, top, second, argb);
				vertex(pose, consumer, spot.block, face, bottom, second, argb);
				vertex(pose, consumer, spot.block, face, bottom, first, argb);
			}
		}
	}

	private void vertex(PoseStack.Pose pose, VertexConsumer consumer, int[] block, int face, int row, int column, int argb) {
		place[OpenFaces.axis(face)] = OpenFaces.side(face);
		place[OpenFaces.columnAxis(face)] = column / (float) OpenFaces.CELLS;
		place[OpenFaces.rowAxis(face)] = row / (float) OpenFaces.CELLS;
		pose.pose().transformPosition((float) (block[0] - camera.x) + place[0], (float) (block[1] - camera.y) + place[1],
			(float) (block[2] - camera.z) + place[2], corner);
		consumer.addVertex(corner.x, corner.y, corner.z).setColor(argb).setUv(0.5f, 0.5f).setLight(FULL_LIGHT);
	}
}
