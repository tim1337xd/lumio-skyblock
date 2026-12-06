package dev.tim1337.lumio.skyblock.mining;

import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.skyblock.profit.ProfitHudFeature;

/**
 * Glacite Mineshaft corpses in one place: the highlight that finds them (shown through walls once seen, shareable with the party), the spots where they
 * lay before, which shaft it is and what is in it, and the tracker of their loot value including the keys they cost. Each part keeps its own switch
 * and settings, under its own id: this entry is on while any of them is, and only shows them on one sheet.
 */
public class CorpsesFeature extends AddonFeature {
	public CorpsesFeature(CorpseHighlightFeature highlight, CorpseSpotsFeature spots, MineshaftInfoFeature info, ProfitHudFeature profit) {
		super("corpses", "Corpses", "Mineshaft corpses: highlight, spots, loot.",
			true, false);
		pageGroup("Mineshafts and Hollows");
		iconRgb(0x3AF2FF);
		iconName("skull");
		summary("Mineshaft corpses, their spots and loot");
		addChild(highlight);
		addChild(spots);
		addChild(info);
		addChild(profit);
	}
}
