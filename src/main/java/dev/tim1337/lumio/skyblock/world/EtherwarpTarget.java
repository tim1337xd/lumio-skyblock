/*
 * The etherwarp target walk is adapted from Odin (https://github.com/odtheking/Odin), src/main/kotlin/com/odtheking/odin/:
 * features/impl/render/Etherwarp.kt (getEtherPos, traverseVoxels).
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

import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Finds where an etherwarp lands, the way the server decides it (`dev/etherwarp-spec.md`): a ray from the eyes along the look direction
 * ({@link EtherwarpRay}), up to the item's reach ({@link EtherwarpItem}). The first block the ray cannot pass is the target, and the warp works when
 * the two blocks above it (above its collision top, for fences and walls) leave room for the feet and the head ({@link WarpBlockRules}). A reach
 * that ends inside a passable block that is not air (tall grass, water) targets that block, and the warp fails; in air there is no target. An
 * unloaded chunk on the way ends the ray without a target.
 * <p>
 * Used on the game's thread only; a ray allocates nothing.
 */
final class EtherwarpTarget {
	/**
	 * The eyes' height above the feet while sneaking: the client's is the 26.x one, about 1.27; Hypixel's server has 1.8 rules, where it is 1.54.
	 * Which one the server uses is checked in the game first (spec, setup 3; the debug view "skyblock.etherwarp" shows the target for both).
	 */
	static final double SNEAK_EYES_1_8 = 1.54;

	private final EtherwarpItem item = new EtherwarpItem();
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
	private final EtherwarpRay.Visitor visitor = this::visit;
	private ClientChunkCache chunks;
	private boolean found;
	private boolean valid;

	/** @return the etherwarp reach of the item in blocks, or 0 for an item that does not etherwarp */
	int range(net.minecraft.world.item.ItemStack stack) {
		return item.range(stack);
	}

	/** @return whether the item last passed to {@link #range} only etherwarps while sneaking (every one but the conduit) */
	boolean needsSneak() {
		return item.needsSneak();
	}

	/** @return whether the last ray hit a block within reach */
	boolean found() {
		return found;
	}

	/** @return whether the etherwarp to the last ray's block works */
	boolean valid() {
		return valid;
	}

	/** @return the block the last ray hit; only meaningful while {@link #found} */
	BlockPos pos() {
		return pos;
	}

	/** Casts a ray from a start point along a vector whose length is the reach; read the result with {@link #found}, {@link #valid}, {@link #pos}. */
	void cast(ClientLevel level, double startX, double startY, double startZ, double alongX, double alongY, double alongZ) {
		found = false;
		valid = false;
		chunks = level.getChunkSource();
		EtherwarpRay.walk(startX, startY, startZ, alongX, alongY, alongZ, visitor);
		chunks = null;
	}

	private boolean visit(int x, int y, int z, boolean last) {
		LevelChunk chunk = chunks.getChunkNow(x >> 4, z >> 4);
		if (chunk == null) {
			// not loaded: nothing is known there
			return false;
		}
		BlockState state = chunk.getBlockState(pos.set(x, y, z));
		if (!WarpBlockRules.passes(state)) {
			found = true;
			int feetY = y + WarpBlockRules.feetOffset(state);
			valid = !takesRoom(chunk, x, feetY, z) && !takesRoom(chunk, x, feetY + 1, z);
			return false;
		}
		if (last) {
			// the reach ends inside a passable block such as tall grass: the server targets it and the warp fails; in air there is no target
			found = !WarpBlockRules.air(state);
		}
		return true;
	}

	/** @return whether the block takes the room the feet or the head need; the blocks above the target are in the same chunk column */
	private boolean takesRoom(LevelChunk chunk, int x, int y, int z) {
		return WarpBlockRules.takesRoom(chunk.getBlockState(probe.set(x, y, z)));
	}
}
