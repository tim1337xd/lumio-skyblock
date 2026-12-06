package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.skyblock.hud.TitleOrder;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;

/**
 * The titles of the rare Diana mobs and drops (2026-12-01, DianaTitles.png): the player's own mob the moment its dig line comes, a party member's
 * shared one when its line comes, a rare drop with its drop line. Two lines: the name large in its own color, under it one calm white line with
 * what belongs to it ({@link TitleSecondLine}), a back-to-back streak there in gold, never beside the name. Its rank keeps a later title of a lower
 * one (a rare drop, a burrow or warp hint) from taking its place ({@link TitleOrder.Rank}).
 */
final class RareMobTitles {
	/** The second line's color: calm white. */
	static final int LINE_RGB = 0xFFFFFF;

	private RareMobTitles() {
	}

	/** @return the title's line: the mob's name */
	static String headline(DianaMob mob) {
		return mob.title();
	}

	/** @return the title's line for another player's mob the client has ("Find rare mobs around me"): "Minos Inquisitor nearby" */
	static String nearbyHeadline(DianaMob mob) {
		return mob.title() + " nearby";
	}

	/** @return the line under a shared mob's name: who shared it and how far the place is, "Name · 84 m", or the name alone without a distance */
	static String sharedSubtitle(String sender, double distance) {
		return distance < 0 ? sender : sender + " · " + Math.round(distance) + " m";
	}

	/** @return the rank of a rare mob's title: the player's own above another player's, shared or found nearby */
	static TitleOrder.Rank rank(boolean own) {
		return own ? TitleOrder.Rank.OWN_RARE_MOB : TitleOrder.Rank.SHARED_RARE_MOB;
	}

	/** @return whether a mob is one of the rarest, whose title gets the stronger effect: the Manticore and King Minos */
	static boolean rarest(DianaMob mob) {
		return mob == DianaMob.MANTICORE || mob == DianaMob.KING_MINOS;
	}

	/** @return whether a drop is one of the rarest mobs' */
	static boolean rarest(DianaDrop drop) {
		return drop.mob() != null && rarest(drop.mob());
	}

	/** @return a drop's name color as the panels show it, without the alpha */
	static int dropRgb(DianaDrop drop) {
		return DianaRarity.drop(drop) & 0xFFFFFF;
	}

	/** @return the second line as the game shows it: white, the streak's word in gold */
	static Component secondLine(List<TitleSecondLine.Part> parts) {
		MutableComponent line = Component.empty();
		for (int i = 0; i < parts.size(); i++) {
			if (i > 0) {
				line.append(Component.literal(TitleSecondLine.GAP).withColor(LINE_RGB));
			}
			TitleSecondLine.Part part = parts.get(i);
			line.append(Component.literal(part.text()).withColor(part.gold() ? BackToBack.GOLD_RGB : LINE_RGB));
		}
		return line;
	}
}
