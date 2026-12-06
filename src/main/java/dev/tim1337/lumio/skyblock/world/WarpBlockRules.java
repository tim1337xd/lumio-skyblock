/*
 * The etherwarp block flags and feet offset are adapted from Odin (https://github.com/odtheking/Odin), src/main/kotlin/com/odtheking/odin/:
 * features/impl/render/Etherwarp.kt (computeFlags).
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

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * What a block means for an etherwarp (spec, sections 4 to 6): whether the ray passes it, whether it takes the room of the feet or the head, and
 * how many blocks above it the feet go. The general rule is the game's own: a block with an empty collision shape is passed and leaves room, any
 * other stops the ray and takes room, and the feet go above its collision top. Hypixel's server works with 1.8 blocks, so some blocks differ from
 * that rule; those are the corrections below. They follow the rules NoammAddons and Odin worked out (credited as before) until each is checked on
 * Hypixel (spec, section 10). Computed once per block state and kept in a table, so a ray allocates nothing.
 */
final class WarpBlockRules {
	// the rules of a block state, as bits; COMPUTED tells a computed entry from an empty one
	private static final int COMPUTED = 1;
	private static final int AIR = 1 << 1;
	private static final int PASSES = 1 << 2;
	private static final int TAKES_ROOM = 1 << 3;
	/** The bits above hold how many blocks above this one the feet go: 1, or 2 for blocks taller than a block (fences, walls). */
	private static final int FEET_SHIFT = 4;
	private static int[] table;

	private WarpBlockRules() {
	}

	/** @return whether the ray goes through the block */
	static boolean passes(BlockState state) {
		return (rules(state) & PASSES) != 0;
	}

	/** @return whether the block takes the room the feet or the head need */
	static boolean takesRoom(BlockState state) {
		return (rules(state) & TAKES_ROOM) != 0;
	}

	/** @return whether the block is air: a ray whose reach ends there has no target */
	static boolean air(BlockState state) {
		return (rules(state) & AIR) != 0;
	}

	/** @return how many blocks above the block the feet go after a warp onto it */
	static int feetOffset(BlockState state) {
		return rules(state) >>> FEET_SHIFT;
	}

	private static int rules(BlockState state) {
		int id = Block.getId(state);
		if (id < 0) {
			return compute(state);
		}
		int[] rules = table;
		if (rules == null || id >= rules.length) {
			int[] grown = new int[Math.max(Block.BLOCK_STATE_REGISTRY.size(), id + 1)];
			if (rules != null) {
				System.arraycopy(rules, 0, grown, 0, rules.length);
			}
			table = rules = grown;
		}
		int found = rules[id];
		if (found == 0) {
			rules[id] = found = compute(state);
		}
		return found;
	}

	private static int compute(BlockState state) {
		try {
			VoxelShape collision = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
			Correction correction = Correction.of(state.getBlock());
			boolean passes = correction == null ? collision.isEmpty() : correction.passes;
			boolean takesRoom = correction == null ? !collision.isEmpty() : correction.takesRoom;
			int feet = collision.isEmpty() ? 1 : Math.max(1, (int) Math.ceil(collision.max(Direction.Axis.Y)));
			return COMPUTED | feet << FEET_SHIFT | (state.isAir() ? AIR : 0) | (passes ? PASSES : 0) | (takesRoom ? TAKES_ROOM : 0);
		} catch (RuntimeException e) {
			// a block that cannot answer without a real world: treated as a full block
			return COMPUTED | 1 << FEET_SHIFT | TAKES_ROOM;
		}
	}

	/**
	 * The blocks the 1.8 server treats unlike their 26.x collision says: for each, whether the ray passes it and whether it takes room. Derived from
	 * the rules of NoammAddons and Odin; each entry goes, or gets its own reason, once its case in the spec's section 10 is checked on Hypixel.
	 */
	enum Correction {
		/** Signs, banners, tripwire hooks and pressure plates stop the ray, but take no room above the block they are on. */
		STOPS_WITHOUT_ROOM(false, false),
		/** Small blocks the ray goes through although they have a hitbox, leaving the room free. */
		PASSED(true, false),
		/** Small blocks the ray goes through, which still take the room of the feet. */
		PASSED_TAKES_ROOM(true, true);

		final boolean passes;
		final boolean takesRoom;

		Correction(boolean passes, boolean takesRoom) {
			this.passes = passes;
			this.takesRoom = takesRoom;
		}

		/** @return the correction of a block, or null when its collision decides */
		static Correction of(Block block) {
			if (block instanceof SignBlock || block instanceof AbstractBannerBlock || block instanceof TripWireHookBlock || block instanceof BasePressurePlateBlock) {
				return STOPS_WITHOUT_ROOM;
			}
			if (block instanceof AbstractSkullBlock || block instanceof DiodeBlock || block instanceof FlowerPotBlock || block instanceof LadderBlock) {
				return PASSED_TAKES_ROOM;
			}
			if (block instanceof ButtonBlock || block instanceof BubbleColumnBlock || block instanceof PistonHeadBlock || block instanceof LeverBlock
				|| block instanceof NetherWartBlock || block instanceof RedstoneTorchBlock) {
				return PASSED;
			}
			return null;
		}
	}
}
