package dev.tim1337.lumio.skyblock.fishing;

import java.util.regex.Pattern;

/**
 * The text the game shows at the player's own bobber (recorded 2026-11-28, in lava): a name tag of an armor stand right at the bobber, the
 * seconds until a fish bites as "2.1" (yellow, bold, in tenths), then "!!!" (red, bold) when one does. It stands within a few hundredths of a block
 * of the bobber across, and from 1.5 blocks below to half a block above it while it settles; damage numbers and mob names nearby are other texts
 * and lie further across. Plain logic, unit tested.
 */
final class BiteTag {
	/** The countdown and the bite, without colors. */
	private static final Pattern COUNTDOWN = Pattern.compile("^[0-9]{1,2}[.][0-9]$");
	static final String BITE = "!!!";
	/** The tag stands this near the bobber across, and this far below or above it, in blocks. */
	static final double ACROSS = 0.35;
	static final double BELOW = 2.0;
	static final double ABOVE = 1.0;

	private BiteTag() {
	}

	/** @return whether a text without colors is the countdown or the bite */
	static boolean isBiteText(String plain) {
		return BITE.equals(plain) || COUNTDOWN.matcher(plain).matches();
	}

	/** @return whether a tag this far from the bobber stands at it: right across, a little below or above */
	static boolean atBobber(double dx, double dy, double dz) {
		return Math.hypot(dx, dz) <= ACROSS && dy >= -BELOW && dy <= ABOVE;
	}
}
