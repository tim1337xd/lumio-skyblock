package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tim1337.lumio.skyblock.data.TextContrast;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** The Diana stats panel's blocks (2026-12-01, variant A of DianaStats2.png): order, counters, drop rows, the LS mark, heights and colors. */
class DianaSincePanelTest {
	@Test
	void blocksFollowTheMobsPanelsOrder() {
		List<DianaMob> order = new ArrayList<>();
		for (DianaSincePanel.Block block : DianaSincePanel.BLOCKS) {
			order.add(block.mob());
		}
		assertEquals(List.of(DianaMob.KING_MINOS, DianaMob.MANTICORE, DianaMob.SPHINX, DianaMob.MINOS_INQUISITOR, DianaMob.MINOS_CHAMPION,
			DianaMob.MINOTAUR), order);
		// the same relative order as the Mobs panel
		int last = -1;
		List<DianaMob> mobsOrder = List.of(DianaMobsPanel.ORDER);
		for (DianaMob mob : order) {
			assertTrue(mobsOrder.indexOf(mob) > last, mob + " out of the Mobs panel's order");
			last = mobsOrder.indexOf(mob);
		}
	}

	@Test
	void championAndMinotaurHaveNoMobsCounter() {
		for (DianaSincePanel.Block block : DianaSincePanel.BLOCKS) {
			if (block.mob() == DianaMob.MINOS_CHAMPION || block.mob() == DianaMob.MINOTAUR) {
				assertNull(block.mobsSince(), block.mob() + " has no mobs-since counter");
				assertEquals(1, block.drops().size(), block.mob() + " shows its drop row");
			} else {
				assertNotNull(block.mobsSince(), block.mob() + " counts the mobs since the last one");
				assertEquals(block.mob(), block.mobsSince().mob);
			}
		}
	}

	@Test
	void everyCounterShowsOnceUnderItsMob() {
		Set<DianaCounts.Since> shown = EnumSet.noneOf(DianaCounts.Since.class);
		for (DianaSincePanel.Block block : DianaSincePanel.BLOCKS) {
			if (block.mobsSince() != null) {
				assertTrue(shown.add(block.mobsSince()));
			}
			for (DianaSincePanel.DropRow drop : block.drops()) {
				assertEquals(block.mob(), drop.since().mob, drop.name() + " under its own mob");
				assertTrue(drop.lootShare() || shown.add(drop.since()), drop.name() + " once");
			}
		}
		assertEquals(EnumSet.allOf(DianaCounts.Since.class), shown, "all counters always shown");
	}

	@Test
	void onlyTheChimeraHasALootShareRow() {
		List<String> inquisitor = new ArrayList<>();
		for (DianaSincePanel.Block block : DianaSincePanel.BLOCKS) {
			for (DianaSincePanel.DropRow drop : block.drops()) {
				if (block.mob() == DianaMob.MINOS_INQUISITOR) {
					inquisitor.add(drop.name() + (drop.lootShare() ? " LS" : ""));
				} else {
					assertFalse(drop.lootShare(), drop.name());
				}
			}
		}
		assertEquals(List.of("Chimera", "Chimera LS"), inquisitor);
	}

	@Test
	void theLootShareRowCountsSinceTheLastShare() {
		DianaCounts counts = new DianaCounts();
		counts.mob(DianaMob.MINOS_INQUISITOR);
		counts.mob(DianaMob.MINOS_INQUISITOR);
		counts.lootShareKill(DianaMob.MINOS_INQUISITOR);
		DianaSincePanel.DropRow own = null;
		DianaSincePanel.DropRow share = null;
		for (DianaSincePanel.DropRow drop : DianaSincePanel.BLOCKS.get(3).drops()) {
			if (drop.lootShare()) {
				share = drop;
			} else {
				own = drop;
			}
		}
		assertEquals(counts.since(DianaCounts.Since.INQUISITORS_SINCE_CHIMERA), own.of(counts));
		assertEquals(counts.sinceShare(DianaDrop.CHIMERA), share.of(counts));
		assertEquals(2, own.of(counts), "the own Inquisitors");
		assertEquals(1, share.of(counts), "the loot share Inquisitor alone, never the own ones");
	}

	@Test
	void dropNamesAreTheMockupsShortOnes() {
		List<String> names = new ArrayList<>();
		for (DianaSincePanel.Block block : DianaSincePanel.BLOCKS) {
			for (DianaSincePanel.DropRow drop : block.drops()) {
				if (!drop.lootShare()) {
					names.add(drop.name());
				}
			}
		}
		assertTrue(names.containsAll(List.of("Wool", "Core", "Stinger", "Looting VII", "Brain Food", "Chimera", "Minos Relic", "Daedalus Stick")),
			names.toString());
	}

	@Test
	void heightIsTheCaptionBlocksAndGaps() {
		// six blocks, nine drop rows, five gaps
		float expected = DianaSincePanel.CAPTION + 6 * DianaSincePanel.MOB_ROW + 9 * DianaPanel.ROW + 5 * DianaSincePanel.BLOCK_GAP;
		assertEquals(expected, DianaSincePanel.rowsHeight(), 1e-4);
	}

	@Test
	void mobColorsAreTheMobsPanelsAndReadOnBothBackgrounds() {
		for (DianaSincePanel.Block block : DianaSincePanel.BLOCKS) {
			int color = DianaSincePanel.mobColor(block.mob()) & 0xFFFFFF;
			assertEquals(DianaRarity.mob(block.mob()) & 0xFFFFFF, color, block.mob() + " in the Mobs panel's color");
			double glass = TextContrast.onDark(color);
			double plain = TextContrast.contrast(color, TextContrast.PLAIN_BACKDROP);
			assertTrue(glass >= DianaSincePanel.LEAST_CONTRAST, block.mob() + " on the glass: " + glass);
			assertTrue(plain >= DianaSincePanel.LEAST_CONTRAST, block.mob() + " on Plain: " + plain);
		}
	}
}
