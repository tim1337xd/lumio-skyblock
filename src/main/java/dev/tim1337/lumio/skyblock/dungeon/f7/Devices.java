/*
 * Arrow Align's frame index and colors are adapted from Odin (https://github.com/odtheking/Odin), src/main/kotlin/com/odtheking/odin/:
 * features/impl/boss/ArrowAlign.kt.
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
package dev.tim1337.lumio.skyblock.dungeon.f7;

import java.util.List;

/**
 * The logic of the Floor 7 device hints, without the game: the clicks each frame of Arrow Align still needs to match the known layouts (the
 * order of the Simon Says buttons is in {@link SimonSays}). The places in the world are in {@link F7DevicesFeature}.
 */
public final class Devices {
	/** The rotations of an item frame: eight steps for a full turn. */
	static final int FRAME_STEPS = 8;
	/** Arrow Align's grid: five by five frames. */
	public static final int FRAMES = 25;

	private Devices() {
	}

	/**
	 * Arrow Align: the layout whose frames are where the frames are, and the clicks each frame needs to point the right way.
	 *
	 * @param rotations each frame's rotation (0 to 7), or -1 where there is no frame
	 * @return the clicks per frame (0 for none), or null when no layout matches
	 */
	public static int[] arrowClicks(int[] rotations, List<int[]> layouts) {
		for (int[] layout : layouts) {
			if (layout.length != FRAMES || !sameFrames(rotations, layout)) {
				continue;
			}
			int[] clicks = new int[FRAMES];
			for (int i = 0; i < FRAMES; i++) {
				clicks[i] = layout[i] < 0 ? 0 : Math.floorMod(layout[i] - rotations[i], FRAME_STEPS);
			}
			return clicks;
		}
		return null;
	}

	private static boolean sameFrames(int[] rotations, int[] layout) {
		for (int i = 0; i < FRAMES; i++) {
			if (rotations[i] < 0 != layout[i] < 0) {
				return false;
			}
		}
		return true;
	}
}
