/*
 * The etherwarp ray walk is adapted from Odin (https://github.com/odtheking/Odin), src/main/kotlin/com/odtheking/odin/:
 * features/impl/render/Etherwarp.kt (traverseVoxels).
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
package dev.tim1337.lumio.skyblock.world;

/**
 * A ray through the block grid (voxel traversal, Amanatides and Woo): from a start point along a vector whose length is the reach, every block it
 * touches, in order and without gaps, starting with the block of the start point and ending with the block that holds the end point. It holds no
 * block rules: each block is handed to a visitor, which stops the ray. Plain logic, unit tested; it allocates nothing.
 */
final class EtherwarpRay {
	/** Upper bound of the steps of one ray: a ray of the longest reach crosses far fewer blocks. */
	static final int MAX_STEPS = 1000;

	/** Looks at one block of the ray. */
	interface Visitor {
		/**
		 * @param last whether this is the block that holds the end point
		 * @return whether the ray goes on
		 */
		boolean visit(int x, int y, int z, boolean last);
	}

	private EtherwarpRay() {
	}

	/** Walks the ray, block by block, until the visitor stops it or the end point's block was visited. */
	static void walk(double startX, double startY, double startZ, double alongX, double alongY, double alongZ, Visitor visitor) {
		int x = floor(startX);
		int y = floor(startY);
		int z = floor(startZ);
		int stepX = (int) Math.signum(alongX);
		int stepY = (int) Math.signum(alongY);
		int stepZ = (int) Math.signum(alongZ);
		// the ray parameter (0 at the start, 1 at the end) where it next crosses a block border on each axis, and how much it grows from one border
		// to the next
		double deltaX = stepX == 0 ? Double.MAX_VALUE : Math.abs(1.0 / alongX);
		double deltaY = stepY == 0 ? Double.MAX_VALUE : Math.abs(1.0 / alongY);
		double deltaZ = stepZ == 0 ? Double.MAX_VALUE : Math.abs(1.0 / alongZ);
		double nextX = stepX > 0 ? (x + 1 - startX) * deltaX : stepX < 0 ? (startX - x) * deltaX : Double.MAX_VALUE;
		double nextY = stepY > 0 ? (y + 1 - startY) * deltaY : stepY < 0 ? (startY - y) * deltaY : Double.MAX_VALUE;
		double nextZ = stepZ > 0 ? (z + 1 - startZ) * deltaZ : stepZ < 0 ? (startZ - z) * deltaZ : Double.MAX_VALUE;
		// counting the blocks to the end is exact, where comparing positions could miss the last block by rounding
		int remaining = Math.abs(floor(startX + alongX) - x) + Math.abs(floor(startY + alongY) - y) + Math.abs(floor(startZ + alongZ) - z);
		for (int step = 0; step < MAX_STEPS; step++) {
			if (!visitor.visit(x, y, z, remaining == 0) || remaining-- == 0) {
				return;
			}
			if (nextX <= nextY && nextX <= nextZ) {
				nextX += deltaX;
				x += stepX;
			} else if (nextY <= nextZ) {
				nextY += deltaY;
				y += stepY;
			} else {
				nextZ += deltaZ;
				z += stepZ;
			}
		}
	}

	private static int floor(double value) {
		return (int) Math.floor(value);
	}
}
