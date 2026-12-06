package dev.tim1337.lumio.skyblock.diana;

import java.util.ArrayList;
import java.util.List;

/**
 * The current target, of the line and of the warp hint alike (2026-12-01, audit "diana-burrow-removal", section "line and warp target"; one for both again
 * since 2026-12-04), chosen as SBO and SkyHanni choose theirs: the nearest of every target that shows a marker (guesses and burrows of every kind alike, no
 * kind before another), measured from the player's feet in all three directions. The running chain's guess can lead before every nearer target ("Dig nearby
 * first" at 0).
 *
 * <p>It is chosen every tick and never held, so it changes the moment another one is the nearest. Only after a dig whose chain goes on no other target is
 * chosen until the arrow's guess is there, {@link DianaTargets#ARROW_WAIT_MILLIS} at most: a target led to before may stay while it is open, else there is
 * none. Before, the line jumped to an older target in the 25 ms until the arrow was read and was held there for a second (100 of 284 digs with the next
 * burrow the nearest). The hint is kept from flickering by itself ({@link SteadyWarpHint}). Plain logic, tested without the game.
 */
final class DianaNextTarget {
	/** The id the line and the warp hint use for a shared rare mob's marker, which they lead to before every burrow while it shows (2026-12-02). */
	static final int SHARED_ID = Integer.MAX_VALUE;

	private final List<DianaTargets.Target> candidates = new ArrayList<>();
	private int current = -1;

	/**
	 * Chooses the target, every tick.
	 *
	 * @param shown  which targets show a marker (only those can be the target)
	 * @param lead   the target that leads before every nearer one while it shows (the chain's guess with "Dig nearby first" at 0), or -1 for none
	 * @param player the player's feet
	 * @return the id of the current target, or -1 with none
	 */
	int update(DianaTargets targets, java.util.function.Predicate<DianaTargets.Target> shown, int lead, double[] player, long now) {
		candidates.clear();
		for (DianaTargets.Target target : targets.all()) {
			if (shown.test(target)) {
				candidates.add(target);
			}
		}
		int first = index(lead) >= 0 ? lead : nearest(candidates, player);
		if (!targets.arrowComing(now)) {
			current = first;
		} else if (index(current) < 0) {
			current = -1;
		}
		return current;
	}

	/** @return the id of the current target, or -1 */
	int current() {
		return current;
	}

	/** @return the targets the choice was made from (every target that shows a marker), as of the last {@link #update}; read only */
	List<DianaTargets.Target> candidates() {
		return candidates;
	}

	/**
	 * Fills {@code into} with the candidates as the warp hint takes them: each {x, z, top y, id} of its block's middle.
	 *
	 * @return the index of the current target in it, or -1
	 */
	int spots(List<double[]> into) {
		into.clear();
		for (DianaTargets.Target target : candidates) {
			into.add(new double[] {target.block[0] + 0.5, target.block[2] + 0.5, target.block[1] + 1.0, target.id});
		}
		return index(current);
	}

	/** @return a target's index in the candidates, so in {@link #spots} too, or -1 for one that shows no marker */
	int index(int id) {
		for (int i = 0; i < candidates.size(); i++) {
			if (candidates.get(i).id == id) {
				return i;
			}
		}
		return -1;
	}

	/** No target any more (leaving the ritual or the Hub). */
	void clear() {
		candidates.clear();
		current = -1;
	}

	/** @return the id of the target nearest the player, or -1 for none */
	static int nearest(List<DianaTargets.Target> candidates, double[] player) {
		int best = -1;
		double bestDistance = Double.MAX_VALUE;
		for (DianaTargets.Target target : candidates) {
			double distance = distance(target, player);
			if (distance < bestDistance) {
				bestDistance = distance;
				best = target.id;
			}
		}
		return best;
	}

	/** @return how far a target's block (its top middle, where one stands to dig) is from the player's feet */
	static double distance(DianaTargets.Target target, double[] player) {
		return Math.sqrt(square(target.block[0] + 0.5 - player[0]) + square(target.block[1] + 1.0 - player[1]) + square(target.block[2] + 0.5 - player[2]));
	}

	private static double square(double value) {
		return value * value;
	}
}
