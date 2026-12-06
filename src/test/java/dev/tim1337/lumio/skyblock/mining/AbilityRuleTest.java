package dev.tim1337.lumio.skyblock.mining;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.tim1337.lumio.api.experimental.util.TextColors;

import java.util.ArrayList;
import java.util.List;

/** Where the pickaxe ability shows, how its tool is told from the lore, and that a missed end is announced once, later. */
class AbilityRuleTest {
	private static final boolean MINES = true;
	private static final boolean ELSEWHERE = false;
	private static final long T = 1_000_000L;

	/** A lore that still names the ability, with its cooldown and active time. */
	private static final PickaxeTool DRILL = PickaxeTool.of(List.of("Breaking Power 10", "Mining Speed: +1,800", "", "Ability: Mining Speed Boost  RIGHT CLICK",
		"Grants +200% Mining Speed for 20s.", "Cooldown: 90s", "", "This item can be reforged!", "a MYTHIC DRILL a"));
	/** The Diana spade, as the item repository has it. */
	private static final PickaxeTool SPADE = PickaxeTool.of(List.of("§7Use to reveal and dig up §eGriffin", "§eBurrows §7in the hub while Diana's",
		"§2Mythological Ritual §7is active.", "", "§7Maximum Burrow Chain Length: §a4", "", "§7Burrows dug with this item may contain:", "§8 ● §cMonsters",
		"§8 ● §fGriffin Feathers", "§8 ● §6Coins", "", "§6Ability: Echo §e§lRIGHT CLICK", "§7Show the way to the next or nearby Griffin", "§7burrow.",
		"§8Cooldown: §a3s", "", "§9§lRARE "));
	/** A Rod of the Sea, as the item repository has it, with a rod's ability added: a rod stays off whatever its lore says. */
	private static final PickaxeTool ROD = PickaxeTool.of(List.of("§7Damage: §c+150", "§7Strength: §c+150", "§7Fishing Speed: §b+80", "§7Sea Creature Chance: §3+15%",
		"§7Gemstones: §8[] []", "", "§9ථ Hook §8§lNONE", "§9ꨃ Line §8§lNONE", "§9࿉ Sinker §8§lNONE", "", "§6Ability: Cast Away  §e§lRIGHT CLICK", "§8Cooldown: §a5s", "",
		"§8This item can be reforged!", "§4❣ §cRequires §aFishing Skill 24§c.", "§6§lLEGENDARY FISHING ROD"));

	/** A Divan's Drill, as the item repository has it: the ability is chosen in the Heart of the Mountain, so its lore names none. */
	private static final List<String> DIVANS_DRILL = List.of("§8Breaking Power 10", "", "§7Damage: §c+75", "§7Mining Speed: §6+1,800", "§7Mining Fortune: §6+150",
		"§7Gemstones: §8[§7§8] [§7§8] [] [] [✦]", "", "§7Fuel Tank: §cNot Installed", "§7Increases fuel capacity with part", "§7installed.", "",
		"§7Drill Engine: §cNot Installed", "§7Increases §6 Mining Speed §7with part", "§7installed.", "", "§7Upgrade Module: §cNot Installed",
		"§7Applies a passive upgrade with part", "§7installed.", "", "§7Apply Drill Parts to this Drill by", "§7talking to a §2Drill Mechanic§7!", "",
		"§7Fuel: §23,000§8/3k", "", "§8This item can be reforged!", "§4❣ §cRequires §5Heart of the Mountain Tier 7§c.", "§d§lMYTHIC DRILL");
	/** A Gemstone Gauntlet, as the item repository has it: its own two abilities, with cooldowns of their own, are no pickaxe ability. */
	private static final List<String> GEMSTONE_GAUNTLET = List.of("§8Breaking Power 8", "", "§7Damage: §c+300", "§7Strength: §c+50", "§7Mining Speed: §6+800",
		"§7Gemstones: §8[§7§8] [§7§8] [§7§8] [§7§8] [§7§8]", "", "§6Ability: Reduced To Atoms", "§7On §6Mining Islands§7, mobs hit by this Gauntlet will",
		"§7drop the same §dGemstones §7as your filled", "§7Gemstone Slots.", "§8Cooldown: §a2s", "", "§6Ability: Kinetic",
		"§7Killing mobs on §6Mining Islands §7reduces your", "§6Forge Timers §7by §a0s§7.", "§8(+0.5s per Perfect Gemstone)", "§8Cooldown: §a1s", "",
		"§8This item can be reforged!", "§4❣ §cRequires §5Heart of the Mountain Tier 6§c.", "§6§lLEGENDARY GAUNTLET");
	/** A Mithril Pickaxe, as the item repository has it. */
	private static final List<String> MITHRIL_PICKAXE = List.of("§8Breaking Power 5", "", "§7Damage: §c+40", "§7Mining Speed: §6+300", "§7Mining Fortune: §6+7", "",
		"§8This item can be reforged!", "§4❣ §cRequires §5Heart of the Mountain Tier 2§c.", "§a§lUNCOMMON PICKAXE");
	/** A changed ability, as a lore that still names one says it: after the stats, before the reforge line. */
	private static final List<String> PICKOBULUS = List.of("", "§6Ability: Pickobulus  §e§lRIGHT CLICK", "§7Throw your pickaxe to create an",
		"§7explosion mining all ores in a §a3§7 block radius.", "§8Cooldown: §a50s");

	@Test
	void theSpadeOnTheHub() {
		assertEquals(PickaxeTool.NONE, SPADE, "its Echo is no pickaxe ability, and its 3 s no pickaxe cooldown");
		assertFalse(AbilityRule.shows(SPADE, ELSEWHERE));
		assertFalse(AbilityRule.shows(SPADE, MINES));
	}

	@Test
	void theDrillOnTheHub() {
		assertFalse(AbilityRule.shows(DRILL, ELSEWHERE));
	}

	@Test
	void theDrillInTheDwarvenMines() {
		assertEquals(new PickaxeTool(true, "Mining Speed Boost", 90_000L, 20_000L), DRILL);
		assertTrue(AbilityRule.shows(DRILL, MINES));
	}

	@Test
	void theRodInTheCrystalHollows() {
		assertEquals(PickaxeTool.NONE, ROD);
		assertFalse(AbilityRule.shows(ROD, MINES));
	}

	/** The blocker of 2026-12-06: a tool whose lore names no ability was no tool, so a Divan's Drill showed nothing in the Glacite Tunnels. */
	@Test
	void everyToolShowsItOnAMiningIslandWithOrWithoutTheAbilityInItsLore() {
		for (List<String> lore : List.of(DIVANS_DRILL, GEMSTONE_GAUNTLET, MITHRIL_PICKAXE)) {
			String type = TextColors.noColors(lore.getLast());
			PickaxeTool plain = PickaxeTool.of(lore);
			assertEquals(new PickaxeTool(true, "", 0L, 0L), plain, type + ": a tool, its own lines no ability of the pickaxe");
			assertTrue(AbilityRule.shows(plain, MINES), type);
			assertFalse(AbilityRule.shows(plain, ELSEWHERE), type);

			PickaxeTool changed = PickaxeTool.of(withAbility(lore, PICKOBULUS));
			assertEquals(new PickaxeTool(true, "Pickobulus", 50_000L, 0L), changed, type + " naming a changed ability");
			assertTrue(AbilityRule.shows(changed, MINES), type);
			assertFalse(AbilityRule.shows(changed, ELSEWHERE), type);
		}
	}

	@Test
	void theReadyNoticeComesWithEveryToolAndNeverWithTheSpadeOrTheRod() {
		for (List<String> lore : List.of(DIVANS_DRILL, GEMSTONE_GAUNTLET, MITHRIL_PICKAXE, withAbility(DIVANS_DRILL, PICKOBULUS),
			withAbility(GEMSTONE_GAUNTLET, PICKOBULUS), withAbility(MITHRIL_PICKAXE, PICKOBULUS))) {
			AbilityClock clock = new AbilityClock(text -> {
			});
			AbilityRule rule = new AbilityRule();
			PickaxeTool tool = PickaxeTool.of(lore);
			clock.used(T, false);
			rule.used();
			assertFalse(step(rule, clock, T + 30_000L, tool, MINES));
			assertFalse(step(rule, clock, T + 61_000L, SPADE, MINES), "the spade in hand as it ends");
			assertFalse(step(rule, clock, T + 62_000L, ROD, MINES), "the rod in hand");
			assertTrue(step(rule, clock, T + 63_000L, tool, MINES), TextColors.noColors(lore.getLast()) + " back in hand");
			assertFalse(step(rule, clock, T + 64_000L, tool, MINES), "once");
		}
	}

	@Test
	void aToolIsToldByItsType() {
		assertTrue(PickaxeTool.of(List.of("§6Ability: Pickobulus  §e§lRIGHT CLICK", "§8Cooldown: §a40s", "§5§lEPIC PICKAXE")).usesAbility());
		assertTrue(PickaxeTool.of(List.of("Mining Speed: +1,800", "MYTHIC DRILL")).usesAbility(), "whatever is chosen in the Heart of the Mountain");
		assertTrue(PickaxeTool.of(List.of("Ability: Dungeon Breaker DIG", "Charges: 20/20", "SPECIAL DUNGEON PICKAXE")).usesAbility());
		assertEquals("", PickaxeTool.of(List.of("Ability: Dungeon Breaker DIG", "Charges: 20/20", "SPECIAL DUNGEON PICKAXE")).ability());
		assertFalse(PickaxeTool.of(List.of("Ability: Dig  RIGHT CLICK", "Cooldown: 3s", "UNCOMMON SHOVEL")).usesAbility());
		assertFalse(PickaxeTool.of(List.of("Use to reveal and dig up Griffin", "RARE")).usesAbility());
		assertFalse(PickaxeTool.of(List.of()).usesAbility());
		// the gauntlet's own abilities come first, with cooldowns of their own
		assertEquals(new PickaxeTool(true, "Pickobulus", 40_000L, 0L), PickaxeTool.of(List.of("Ability: Reduced To Atoms", "Cooldown: 2s", "", "Ability: Pickobulus  RIGHT CLICK",
			"Throw your pickaxe.", "Cooldown: 40s", "", "Ability: Kinetic", "Cooldown: 1s", "LEGENDARY GAUNTLET")));
	}

	/** @return the lore with the ability's lines before its "This item can be reforged!" line */
	private static List<String> withAbility(List<String> lore, List<String> ability) {
		List<String> lines = new ArrayList<>();
		for (String line : lore) {
			if (line.contains("This item can be reforged!")) {
				lines.addAll(ability);
				lines.add("");
			}
			lines.add(line);
		}
		return lines;
	}

	@Test
	void aMissedEndIsAnnouncedOnceWhenBothHoldAgain() {
		AbilityClock clock = new AbilityClock(text -> {
		});
		clock.lore(DRILL.cooldownMillis());
		AbilityRule rule = new AbilityRule();
		clock.used(T, false);
		rule.used();
		// to the Hub with the spade: the cooldown runs on, hidden, and ends there
		assertFalse(step(rule, clock, T + 30_000L, SPADE, ELSEWHERE));
		assertEquals(60_000L, clock.left(T + 30_000L));
		assertFalse(step(rule, clock, T + 90_000L, SPADE, ELSEWHERE));
		assertFalse(step(rule, clock, T + 95_000L, DRILL, ELSEWHERE));
		assertFalse(step(rule, clock, T + 99_000L, ROD, MINES));
		assertTrue(step(rule, clock, T + 100_000L, DRILL, MINES));
		// not again on an item switch, nor after a moment on cooldown by a late server line
		assertFalse(step(rule, clock, T + 101_000L, ROD, MINES));
		assertFalse(step(rule, clock, T + 102_000L, DRILL, MINES));
		clock.onCooldownFor(T + 103_000L, 1);
		assertFalse(step(rule, clock, T + 103_000L, DRILL, MINES));
		assertFalse(step(rule, clock, T + 104_000L, DRILL, MINES));
		// the next use is announced again
		clock.used(T + 110_000L, false);
		rule.used();
		assertFalse(step(rule, clock, T + 110_000L, DRILL, MINES));
		assertTrue(step(rule, clock, T + 200_000L, DRILL, MINES));
	}

	@Test
	void theRightTimeIsLeftWhenTheDrillIsTakenOutAgain() {
		AbilityClock clock = new AbilityClock(text -> {
		});
		clock.lore(DRILL.cooldownMillis());
		AbilityRule rule = new AbilityRule();
		clock.used(T, false);
		rule.used();
		assertFalse(step(rule, clock, T + 10_000L, ROD, MINES));
		assertFalse(step(rule, clock, T + 70_000L, DRILL, MINES));
		assertEquals(20_000L, clock.left(T + 70_000L));
		assertTrue(step(rule, clock, T + 90_000L, DRILL, MINES), "at its end, not late");
	}

	@Test
	void usingItAgainDropsTheMissedEnd() {
		AbilityRule rule = new AbilityRule();
		rule.used();
		assertFalse(rule.step(true, false));
		rule.used();
		assertFalse(rule.step(false, true));
		assertTrue(rule.step(true, true), "only the second cooldown's end");
		assertFalse(rule.step(true, true));
	}

	@Test
	void aNewConnectionDropsWhatEndedButNotWhatRuns() {
		AbilityRule waiting = new AbilityRule();
		waiting.used();
		assertFalse(waiting.step(true, false));
		waiting.forget();
		assertFalse(waiting.step(true, true));

		AbilityRule endedWhileAway = new AbilityRule();
		endedWhileAway.used();
		assertFalse(endedWhileAway.step(false, true));
		endedWhileAway.forget();
		assertFalse(endedWhileAway.step(true, true));

		AbilityRule running = new AbilityRule();
		running.used();
		running.forget();
		assertFalse(running.step(false, true));
		assertTrue(running.step(true, true));
	}

	private static boolean step(AbilityRule rule, AbilityClock clock, long now, PickaxeTool held, boolean place) {
		return rule.step(clock.left(now) == 0, AbilityRule.shows(held, place));
	}
}
