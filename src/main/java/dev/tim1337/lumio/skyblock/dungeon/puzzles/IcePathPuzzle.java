package dev.tim1337.lumio.skyblock.dungeon.puzzles;

import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import dev.tim1337.lumio.skyblock.dungeon.CurrentRoom;
import dev.tim1337.lumio.skyblock.dungeon.ServerPlace;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Ice Path: the shortest way to slide the silverfish out, drawn as a line over the ice. The ice and its slides are {@link SlideBoard}; the way
 * found at the start is kept while the silverfish slides; once it rests, the part already done is drawn fainter, and only where it rests off the
 * way is a new one read from the board (see {@link IcePathRoute}). Its block is read from where the server put it. Nothing is pushed for the player.
 */
final class IcePathPuzzle implements RoomPuzzle {
	/** The one line said on screen, over the silverfish, when no way out is left from where it rests. */
	static final String NO_ROUTE = "No route from here";
	/** How far above and below the ice a silverfish still counts as on it, in blocks. */
	private static final int SEARCH_HEIGHT = 2;
	private static final int LINE_RGB = 0xFF453A;
	private static final double LINE_LIFT = 0.5;
	/** The part of the way already done: drawn fainter and thinner. */
	private static final float DONE_WEIGHT = 0f;
	/** How high over the silverfish's block the line without a way out stands, in blocks. */
	private static final double LABEL_LIFT = 1.4;

	private final SlideBoard ice = new SlideBoard();
	private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
	private final IcePathRoute route = new IcePathRoute();
	private final IcePathRoute.Board board = (x, z) -> {
		readIce(Minecraft.getInstance());
		return ice.wayOut(x, z);
	};
	/** The silverfish found last, by its id, so it is not searched for on every look; -1 while none is known. */
	private int fishId = -1;

	@Override
	public String room() {
		return "Ice Path";
	}

	@Override
	public void tick(Minecraft client, PuzzleMarks marks) {
		Silverfish fish = findFish(client);
		if (fish == null) {
			return;
		}
		// where the server put it, not where the client smooths it to: a slide's last step or a teleport counts at once
		Vec3 place = ServerPlace.of(fish);
		int[] inRoom = CurrentRoom.toRoom(Mth.floor(place.x), Mth.floor(place.y), Mth.floor(place.z));
		if (!SlideBoard.onIce(inRoom[0], inRoom[2])) {
			return;
		}
		IcePathRoute.Change change = route.update(inRoom[0], inRoom[2], place.x, place.y, place.z, client.level.getGameTime(), board);
		if (change != IcePathRoute.Change.NONE) {
			logChange(change, inRoom[0], inRoom[2]);
		}
		draw(marks);
	}

	/** The route: the part already done fainter, the rest in full; or the one line that no way out is left. */
	private void draw(PuzzleMarks marks) {
		if (route.noRoute()) {
			int[] block = inWorld(route.from());
			marks.label(block[0] + 0.5, block[1] + LABEL_LIFT, block[2] + 0.5, NO_ROUTE, LINE_RGB);
			return;
		}
		List<int[]> stops = route.stops();
		int doneSlide = route.doneSlide();
		int[] doneAt = route.doneAt();
		for (int i = 0; i + 1 < stops.size(); i++) {
			int[] from = stops.get(i);
			int[] to = stops.get(i + 1);
			if (i < doneSlide) {
				marks.line(inWorld(from), inWorld(to), LINE_LIFT, LINE_RGB, DONE_WEIGHT);
			} else if (i > doneSlide) {
				marks.line(inWorld(from), inWorld(to), LINE_LIFT, LINE_RGB);
			} else {
				// the slide it rests on: done up to where it rests, to come from there
				if (!same(from, doneAt)) {
					marks.line(inWorld(from), inWorld(doneAt), LINE_LIFT, LINE_RGB, DONE_WEIGHT);
				}
				if (!same(doneAt, to)) {
					marks.line(inWorld(doneAt), inWorld(to), LINE_LIFT, LINE_RGB);
				}
			}
		}
	}

	/** @return the silverfish on the ice: the one found last while it is still there, else the first one over the ice */
	private Silverfish findFish(Minecraft client) {
		if (fishId >= 0 && client.level.getEntity(fishId) instanceof Silverfish known && !known.isRemoved()) {
			return known;
		}
		int[] one = CurrentRoom.toWorld(SlideBoard.MIN_X, SlideBoard.Y, SlideBoard.MIN_Z);
		int[] other = CurrentRoom.toWorld(SlideBoard.MAX_X, SlideBoard.Y, SlideBoard.MAX_Z);
		AABB over = new AABB(Math.min(one[0], other[0]), one[1] - SEARCH_HEIGHT, Math.min(one[2], other[2]), Math.max(one[0], other[0]) + 1,
			one[1] + SEARCH_HEIGHT, Math.max(one[2], other[2]) + 1);
		List<Silverfish> found = client.level.getEntitiesOfClass(Silverfish.class, over, fish -> true);
		if (found.isEmpty()) {
			fishId = -1;
			return null;
		}
		fishId = found.getFirst().getId();
		return found.getFirst();
	}

	/** Reads the ice as the client has it: a block wherever something other than air stands on it. */
	private void readIce(Minecraft client) {
		for (int x = SlideBoard.MIN_X; x <= SlideBoard.MAX_X; x++) {
			for (int z = SlideBoard.MIN_Z; z <= SlideBoard.MAX_Z; z++) {
				int[] world = CurrentRoom.toWorld(x, SlideBoard.Y, z);
				at.set(world[0], world[1], world[2]);
				ice.setStone(x, z, !client.level.getBlockState(at).isAir());
			}
		}
	}

	/** With the debug probe: every time the route is worked out, with why, and every rest on the route. */
	private void logChange(IcePathRoute.Change change, int x, int z) {
		if (!DebugHooks.ACTIVE) {
			return;
		}
		if (change == IcePathRoute.Change.WORKED_OUT) {
			DebugHooks.log(SkyBlockDebug.DUNGEON, "Ice Path: route worked out ({}) from room x {} z {}: {}; {} time(s) this run", route.reason(), x, z,
				route.noRoute() ? "no route" : route.stops().size() - 1 + " slides", route.timesWorkedOut());
		} else {
			DebugHooks.log(SkyBlockDebug.DUNGEON, "Ice Path: the silverfish rests on the route at room x {} z {}, on slide {} of {}: route kept, the part behind it done",
				x, z, route.doneSlide() + 1, route.stops().size() - 1);
		}
	}

	private static boolean same(int[] a, int[] b) {
		return a[0] == b[0] && a[1] == b[1];
	}

	private static int[] inWorld(int[] block) {
		return CurrentRoom.toWorld(block[0], SlideBoard.Y, block[1]);
	}

	@Override
	public void reset() {
		route.reset();
		fishId = -1;
	}
}
