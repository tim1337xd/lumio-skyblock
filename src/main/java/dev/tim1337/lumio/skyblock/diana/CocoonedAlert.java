package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.skyblock.hud.TitleOrder;

import java.util.List;

/**
 * The alert when a rare mob of the party is spun into a cocoon (2026-12-05): "Minos Inquisitor cocooned", under it whose mob it is when it is not the
 * player's own, with the rare mobs' alert sound. It follows the same choice as the other rare mob alerts: the mob ticked under "Alerts for", a party
 * member's only with "Shared mobs too", the title and the sound each with its own switch, and the rank of the player's own or a shared mob. Its
 * hatch tells nothing. Plain logic, unit tested.
 *
 * @param headline the title's line, the mob's name and "cocooned"
 * @param line     the line under it: the owner, or nothing for the player's own
 * @param rank     its place among the titles
 * @param title    whether its title shows
 * @param sound    whether its sound plays
 */
record CocoonedAlert(DianaMob mob, String headline, List<TitleSecondLine.Part> line, TitleOrder.Rank rank, boolean title, boolean sound) {
	/** The word after the mob's name. */
	static final String WORD = " cocooned";

	/**
	 * @param owner     who shared the mob, empty for the player's own
	 * @param ticked    whether the mob is ticked under "Alerts for" (with the feature on)
	 * @param sharedToo "Shared mobs too"
	 * @param titles    whether the titles are on
	 * @param sounds    whether the sounds are on
	 * @return the alert, or null when it has neither a title nor a sound
	 */
	static CocoonedAlert of(DianaMob mob, String owner, boolean ticked, boolean sharedToo, boolean titles, boolean sounds) {
		boolean own = owner.isEmpty();
		if (!mob.rare() || !ticked || !own && !sharedToo || !titles && !sounds) {
			return null;
		}
		List<TitleSecondLine.Part> line = own ? List.of() : TitleSecondLine.shared(owner, -1);
		return new CocoonedAlert(mob, mob.title() + WORD, line, RareMobTitles.rank(own), titles, sounds);
	}
}
