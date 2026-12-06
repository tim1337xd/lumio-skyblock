package dev.tim1337.lumio.skyblock.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The block rules of the rewrite give what the code gave before (spec, sections 4 to 6), until the game's checks change them. */
class WarpBlockRulesTest {
	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void theCollisionDecidesForMostBlocks() {
		assertTrue(WarpBlockRules.air(Blocks.AIR.defaultBlockState()));
		assertTrue(WarpBlockRules.passes(Blocks.AIR.defaultBlockState()));
		assertFalse(WarpBlockRules.passes(Blocks.STONE.defaultBlockState()));
		assertTrue(WarpBlockRules.takesRoom(Blocks.STONE.defaultBlockState()));
		assertEquals(1, WarpBlockRules.feetOffset(Blocks.STONE.defaultBlockState()));
		assertTrue(WarpBlockRules.passes(Blocks.SHORT_GRASS.defaultBlockState()));
		assertFalse(WarpBlockRules.takesRoom(Blocks.SHORT_GRASS.defaultBlockState()));
		assertFalse(WarpBlockRules.air(Blocks.SHORT_GRASS.defaultBlockState()));
		assertTrue(WarpBlockRules.passes(Blocks.WATER.defaultBlockState()));
		// fences are a block and a half high: the feet go two blocks up
		assertFalse(WarpBlockRules.passes(Blocks.OAK_FENCE.defaultBlockState()));
		assertEquals(2, WarpBlockRules.feetOffset(Blocks.OAK_FENCE.defaultBlockState()));
		assertEquals(1, WarpBlockRules.feetOffset(Blocks.STONE_SLAB.defaultBlockState()));
	}

	@Test
	void theCorrectionsKeepTheirAnswers() {
		// stop the ray, leave room
		assertFalse(WarpBlockRules.passes(Blocks.OAK_SIGN.defaultBlockState()));
		assertFalse(WarpBlockRules.takesRoom(Blocks.OAK_SIGN.defaultBlockState()));
		assertFalse(WarpBlockRules.passes(Blocks.STONE_PRESSURE_PLATE.defaultBlockState()));
		assertFalse(WarpBlockRules.takesRoom(Blocks.TRIPWIRE_HOOK.defaultBlockState()));
		// passed, room free
		assertTrue(WarpBlockRules.passes(Blocks.STONE_BUTTON.defaultBlockState()));
		assertFalse(WarpBlockRules.takesRoom(Blocks.LEVER.defaultBlockState()));
		// passed, but take the feet's room
		assertTrue(WarpBlockRules.passes(Blocks.SKELETON_SKULL.defaultBlockState()));
		assertTrue(WarpBlockRules.takesRoom(Blocks.SKELETON_SKULL.defaultBlockState()));
		assertTrue(WarpBlockRules.takesRoom(Blocks.LADDER.defaultBlockState()));
		assertTrue(WarpBlockRules.passes(Blocks.REPEATER.defaultBlockState()));
	}
}
