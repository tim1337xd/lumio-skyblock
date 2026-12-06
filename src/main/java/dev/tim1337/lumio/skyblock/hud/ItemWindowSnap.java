package dev.tim1337.lumio.skyblock.hud;

import dev.tim1337.lumio.api.experimental.hud.GridSnap;

import java.util.ArrayList;
import java.util.List;

/**
 * Snapping of the item window while it is moved: to the screen's edges and to the item list (beside it, or in line with one of its edges), and
 * otherwise as the item search's panels snap, to the grid and the screen's center ({@link PanelSnap}). Each axis snaps on its own; an edge or the
 * list within reach wins over the grid. Shift (or "Snap to the grid" off) places it freely. Plain numbers on top of the snapper, so it is unit tested.
 */
final class ItemWindowSnap {
	/** How near an edge the window's edge must come to snap to it, in GUI units. */
	static final int REACH = 6;
	static final String ON_EDGE = "Screen edge";
	static final String ON_LIST = "Item list";

	private ItemWindowSnap() {
	}

	/**
	 * @param list the item list's box, or null when it is not shown
	 * @return the snapped box (its size kept) and the guides to draw
	 */
	static PanelSnap.Result move(GridSnap grid, int[] box, boolean free, int screenWidth, int screenHeight, int[] list) {
		if (free) {
			return new PanelSnap.Result(box.clone(), List.of());
		}
		PanelSnap.Result gridded = PanelSnap.move(grid, box, false);
		int[] snapped = gridded.box().clone();
		List<PanelSnap.Guide> guides = new ArrayList<>(2);
		int[] across = nearest(box[0], box[2], screenWidth, list == null ? null : new int[]{list[0], list[2]});
		int[] down = nearest(box[1], box[3], screenHeight, list == null ? null : new int[]{list[1], list[3]});
		if (across != null) {
			snapped[0] = across[0];
			guides.add(new PanelSnap.Guide(true, across[1], false, across[2] == 1 ? ON_LIST : ON_EDGE));
		} else {
			keepGuide(gridded, true, guides);
		}
		if (down != null) {
			snapped[1] = down[0];
			guides.add(new PanelSnap.Guide(false, down[1], false, down[2] == 1 ? ON_LIST : ON_EDGE));
		} else {
			keepGuide(gridded, false, guides);
		}
		return new PanelSnap.Result(snapped, guides);
	}

	private static void keepGuide(PanelSnap.Result gridded, boolean vertical, List<PanelSnap.Guide> guides) {
		for (PanelSnap.Guide guide : gridded.guides()) {
			if (guide.vertical() == vertical) {
				guides.add(guide);
			}
		}
	}

	/**
	 * The nearest target along one axis within reach: the screen's two edges (inside its margin), beside the list on either side, or in line with
	 * the list's start or end.
	 *
	 * @param list the list's start and size along the axis, or null
	 * @return {where the window starts, where the guide line lies, 1 for the list or 0 for the screen}, or null when nothing is within reach
	 */
	static int[] nearest(int start, int size, int screen, int[] list) {
		int margin = ItemPanelLayout.MARGIN;
		int gap = ItemPanelLayout.GAP;
		List<int[]> targets = new ArrayList<>(6);
		targets.add(new int[]{margin, margin, 0});
		targets.add(new int[]{screen - margin - size, screen - margin, 0});
		if (list != null) {
			int listEnd = list[0] + list[1];
			targets.add(new int[]{list[0] - gap - size, list[0], 1});
			targets.add(new int[]{listEnd + gap, listEnd, 1});
			targets.add(new int[]{list[0], list[0], 1});
			targets.add(new int[]{listEnd - size, listEnd, 1});
		}
		int[] best = null;
		int bestDistance = REACH + 1;
		for (int[] target : targets) {
			int distance = Math.abs(target[0] - start);
			if (distance < bestDistance) {
				bestDistance = distance;
				best = target;
			}
		}
		return best;
	}
}
