package dev.tim1337.lumio.skyblock.mining;

import dev.tim1337.lumio.api.experimental.util.TextColors;
import dev.tim1337.lumio.skyblock.data.ItemTypes;

import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A held item as the pickaxe ability sees it, from its lore: a pickaxe, drill or gauntlet by its type line can use the ability. Since the ability is
 * chosen in the Heart of the Mountain, a tool's lore names none (recorded 2026-12-06: a Divan's Drill, "MYTHIC DRILL", with no ability line); where a
 * lore still names one, used with a right click, its name and cooldown are read. Other items have such abilities too (the Diana spade's "Echo", a
 * rod's), and are no tool here. Plain, so it is unit tested.
 *
 * @param tool           whether the item is a pickaxe, drill or gauntlet, which uses the pickaxe ability
 * @param ability        the ability's name if the lore names it, or empty
 * @param cooldownMillis its cooldown as the lore says it, 0 when it does not
 * @param activeMillis   how long it is active after a use, 0 when the lore does not say it
 */
record PickaxeTool(boolean tool, String ability, long cooldownMillis, long activeMillis) {
	/** Anything that is no tool for the pickaxe ability. */
	static final PickaxeTool NONE = new PickaxeTool(false, "", 0L, 0L);

	/** The last word of the type line: "MYTHIC DRILL", "LEGENDARY GAUNTLET", "SPECIAL DUNGEON PICKAXE". */
	private static final Set<String> TYPES = Set.of("PICKAXE", "DRILL", "GAUNTLET");
	private static final String ABILITY_START = "Ability:";
	private static final Pattern ABILITY = Pattern.compile("^Ability:\\s*(.+?)\\s+RIGHT CLICK", Pattern.CASE_INSENSITIVE);
	private static final Pattern COOLDOWN = Pattern.compile("Cooldown:\\s*(\\d{1,4})s");
	/** The active phase: "... for 20s". */
	private static final Pattern DURATION = Pattern.compile("\\bfor\\s+(\\d{1,3})s\\b");

	/** @return whether the item uses the pickaxe ability: every pickaxe, drill and gauntlet, whichever ability is chosen */
	boolean usesAbility() {
		return tool;
	}

	/** @return what the item with these lore lines is */
	static PickaxeTool of(List<String> lore) {
		String type = ItemTypes.ofLore(lore).type();
		if (!TYPES.contains(type.substring(type.lastIndexOf(' ') + 1))) {
			return NONE;
		}
		String ability = "";
		long duration = 0L;
		for (String line : lore) {
			String text = TextColors.noColors(line).strip();
			if (ability.isEmpty()) {
				Matcher name = ABILITY.matcher(text);
				if (name.find()) {
					ability = name.group(1).strip();
				}
				continue;
			}
			if (text.startsWith(ABILITY_START)) {
				// the next ability's lines are not this one's
				break;
			}
			Matcher lasts = DURATION.matcher(text);
			if (duration == 0L && lasts.find()) {
				duration = Long.parseLong(lasts.group(1)) * 1000L;
			}
			Matcher cooldown = COOLDOWN.matcher(text);
			if (cooldown.find()) {
				long base = Long.parseLong(cooldown.group(1)) * 1000L;
				return new PickaxeTool(true, ability, base, duration < base ? duration : 0L);
			}
		}
		return new PickaxeTool(true, ability, 0L, 0L);
	}
}
