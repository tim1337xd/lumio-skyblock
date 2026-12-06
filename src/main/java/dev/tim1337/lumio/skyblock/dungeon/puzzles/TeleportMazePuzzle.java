/*
 * The Teleport Maze's rule (which pads stay possible, the next pad) is adapted from Odin (https://github.com/odtheking/Odin),
 * src/main/kotlin/com/odtheking/odin/: features/impl/dungeon/puzzlesolvers/TPMazeSolver.kt.
 *
 * Copyright (c) 2025, odtheking
 *
 * Redistribution and use in source and binary forms, with or without modification, are permitted provided that the following
 * conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the following disclaimer in
 *    the documentation and/or other materials provided with the distribution.
 *
 * 3. Neither the name of the copyright holder nor the names of its contributors may be used to endorse or promote products derived from
 *    this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
 * LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE
 * COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION)
 * HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 *
 * (The BSD 3-Clause License, also in this jar as assets/lumio-skyblock/skyblock/dungeon/LICENSE-odin.txt.) The rest of this file is
 * Lumio: Hypixel SkyBlock's own, under the GNU General Public License, version 3.
 */
package dev.tim1337.lumio.skyblock.dungeon.puzzles;

import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import dev.tim1337.lumio.skyblock.dungeon.CurrentRoom;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/**
 * Teleport Maze: each teleport of the player, as the server sends it, tells the pads his line of view crosses after it (the way out is one of
 * them); see {@link MazePads}. In the cell he arrived in, the pad to take next is marked, the way out green once only one pad is left (yellow
 * while several are), used pads red. As in the legit Odin, the possible pads are drawn through walls (waiting for the rule's OK, branch
 * wip/teleport-maze-through-walls); the pad to take next and the used pads stay hidden by terrain.
 */
public final class TeleportMazePuzzle implements RoomPuzzle {
	/** Where the game puts the player after a maze teleport: on the floor's half block, at the middle of a block across and down. */
	private static final double LANDING_Y = MazePads.PAD_Y + 0.5;
	private static final double HALF_BLOCK_SLACK = 1e-3;
	private static final int WAY_OUT_RGB = SystemColors.GREEN_RGB;
	private static final int MAYBE_RGB = SystemColors.YELLOW_RGB;
	private static final int NEXT_RGB = SystemColors.TEAL_RGB;
	private static final int USED_RGB = SystemColors.RED_RGB;
	/** With several pads possible, they are drawn weaker than the pad to take next. */
	private static final float MAYBE_WEIGHT = 0.5f;
	/** At most this many pads are named in a probe line. */
	private static final int MOST_NAMED = 8;

	private MazePads pads;
	/** For the probes: when the player was first seen in the room, the last teleport, and what was last marked. */
	private long enteredMillis;
	private long teleportMillis;
	private String marked = "";

	@Override
	public String room() {
		return "Teleport Maze";
	}

	/**
	 * A teleport of the player in this room, after the game applied it.
	 *
	 * @param yaw the way the player faces after it
	 * @param pitch the pitch the server set, 0 when it kept the player's own
	 * @param packetYaw the packet's own values, for the probe
	 */
	public void teleported(double fromX, double fromZ, double toX, double toY, double toZ, float yaw, float pitch, String packetYaw) {
		if (DebugHooks.ACTIVE && enteredMillis == 0) {
			enteredMillis = System.currentTimeMillis();
		}
		if (!landing(toX, toY, toZ)) {
			if (DebugHooks.ACTIVE) {
				DebugHooks.log(SkyBlockDebug.DUNGEON, "Teleport Maze: a teleport to {} {} {} ({}) is no maze landing; left as it is", round(toX), round(toY), round(toZ),
					packetYaw);
			}
			return;
		}
		if (pads == null) {
			pads = new MazePads(worldPads());
		}
		MazePads.Step step = pads.teleported(fromX, fromZ, toX, toZ, yaw, pitch);
		teleportMillis = System.currentTimeMillis();
		if (DebugHooks.ACTIVE) {
			if (step == null) {
				DebugHooks.log(SkyBlockDebug.DUNGEON, "Teleport Maze: a teleport from {} {} to {} {} ends at no pad of the maze", round(fromX), round(fromZ), round(toX),
					round(toZ));
			} else {
				DebugHooks.log(SkyBlockDebug.DUNGEON,
					"Teleport Maze: teleport {} at +{} ms in the room: used {}, arrived on {}, from {} {} to {} {}, yaw {} pitch {} ({}); ruled out {}; {} left{}; next {}",
					pads.teleports(), teleportMillis - enteredMillis, name(step.used()), name(step.arrived()), round(fromX), round(fromZ), round(toX), round(toZ),
					round(yaw), round(pitch), packetYaw, names(step.ruledOut()), step.left(), step.left() <= MOST_NAMED ? " " + names(possibleNow()) : "",
					pads.solved() ? "none, the maze is done" : name(step.next()));
			}
		}
	}

	/** @return whether a place is where the game puts the player after a maze teleport */
	static boolean landing(double x, double y, double z) {
		return Math.abs(y - LANDING_Y) < HALF_BLOCK_SLACK && onHalf(x) && onHalf(z);
	}

	private static boolean onHalf(double value) {
		double fraction = value - Math.floor(value);
		return Math.abs(fraction - 0.5) < HALF_BLOCK_SLACK;
	}

	private static int[][] worldPads() {
		int[][] world = new int[MazePads.ROOM_PADS.length][];
		for (int i = 0; i < world.length; i++) {
			int[] at = CurrentRoom.toWorld(MazePads.ROOM_PADS[i][0], MazePads.PAD_Y, MazePads.ROOM_PADS[i][1]);
			world[i] = new int[] {at[0], at[2]};
		}
		return world;
	}

	@Override
	public void tick(Minecraft client, PuzzleMarks marks) {
		if (DebugHooks.ACTIVE && enteredMillis == 0) {
			enteredMillis = System.currentTimeMillis();
			DebugHooks.log(SkyBlockDebug.DUNGEON, "Teleport Maze: in the room; no mark until the first teleport");
		}
		if (pads == null || pads.solved()) {
			return;
		}
		int next = pads.next();
		for (int i = 0; i < pads.pads(); i++) {
			int[] block = CurrentRoom.toWorld(MazePads.ROOM_PADS[i][0], MazePads.PAD_Y, MazePads.ROOM_PADS[i][1]);
			if (pads.done(i)) {
				marks.block(block, USED_RGB, false);
			} else if (pads.possible(i)) {
				boolean one = pads.left() == 1;
				marks.box(new PuzzleMarks.Box(block[0], block[1], block[2], block[0] + 1, block[1] + 1, block[2] + 1, one ? WAY_OUT_RGB : MAYBE_RGB, true,
					one || i == next ? 1f : MAYBE_WEIGHT, true));
			} else if (i == next) {
				marks.block(block, NEXT_RGB, true);
			}
		}
		if (DebugHooks.ACTIVE) {
			String now = marksText();
			if (!now.equals(marked)) {
				marked = now;
				DebugHooks.log(SkyBlockDebug.DUNGEON, "Teleport Maze: marked {} at +{} ms after teleport {} (+{} ms in the room)", now,
					System.currentTimeMillis() - teleportMillis, pads.teleports(), System.currentTimeMillis() - enteredMillis);
			}
		}
	}

	/** For a debug tool: whether the solver works, the pads in the world and what it marks now. */
	public List<String> debugLines() {
		List<String> lines = new ArrayList<>();
		boolean inRoom = CurrentRoom.data() != null && room().equals(CurrentRoom.name());
		lines.add(inRoom ? "in the room" : "not in the room");
		if (!inRoom) {
			return lines;
		}
		StringBuilder world = new StringBuilder("pads");
		for (int[] pad : worldPads()) {
			world.append(' ').append(pad[0]).append(',').append(pad[1]);
		}
		lines.add(world.toString());
		lines.add(pads == null ? "marks none (no teleport yet)" : "marks " + (pads.solved() ? "none, the maze is done" : marksText()) + ", used " + names(used()));
		return lines;
	}

	/** @return what the solver marks now: the pad to take next and the pads still possible */
	private String marksText() {
		return "next " + name(pads.next()) + ", " + pads.left() + " possible " + names(possibleNow());
	}

	private List<Integer> possibleNow() {
		List<Integer> list = new ArrayList<>();
		for (int i = 0; pads != null && i < pads.pads(); i++) {
			if (pads.possible(i)) {
				list.add(i);
			}
		}
		return list;
	}

	private List<Integer> used() {
		List<Integer> list = new ArrayList<>();
		for (int i = 0; i < pads.pads(); i++) {
			if (pads.done(i)) {
				list.add(i);
			}
		}
		return list;
	}

	/** @return a pad by its place in the room's own count, such as "18/22", or "none" */
	private static String name(int pad) {
		return pad < 0 ? "none" : MazePads.ROOM_PADS[pad][0] + "/" + MazePads.ROOM_PADS[pad][1];
	}

	private static String names(List<Integer> list) {
		StringBuilder text = new StringBuilder("[");
		for (int i = 0; i < list.size(); i++) {
			text.append(i == 0 ? "" : " ").append(name(list.get(i)));
		}
		return text.append(']').toString();
	}

	private static String round(double value) {
		return String.valueOf(Math.round(value * 100) / 100.0);
	}

	@Override
	public void reset() {
		pads = null;
		enteredMillis = 0;
		teleportMillis = 0;
		marked = "";
	}
}
