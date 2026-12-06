package dev.tim1337.lumio.skyblock.farming;

import java.util.Arrays;

/**
 * Which of the stands that wear a head are pests, from one look through the Garden's stands. A stand is a pest's body when a pest's name tag floats
 * over it ({@link PestMarks#body}), or, at any distance, when it wears a head a pest was seen wearing ({@link PestHeads}): the Garden sends a pest's
 * name tag only near the player, its body as far as the game draws it. A head is learned only from a name tag with that one body in its reach, so a
 * decoration beside a pest is never taken for one. The player's place is no input: no distance decides. Plain logic without the game, so it is unit
 * tested; its arrays are kept between looks.
 */
final class PestBodies {
	private double[] places = new double[48];
	private String[] textures = new String[16];
	private boolean[] pests = new boolean[16];
	private int count;
	/** Whether the last look learned a head. */
	private boolean learned;

	/** A new look: no stands yet. */
	void clear() {
		count = 0;
		learned = false;
	}

	/** A stand that wears a head, at its place; its head's texture id, or "" for a head without one. */
	void head(double x, double y, double z, String texture) {
		if (count == pests.length) {
			int size = count * 2;
			places = Arrays.copyOf(places, size * 3);
			textures = Arrays.copyOf(textures, size);
			pests = Arrays.copyOf(pests, size);
		}
		places[count * 3] = x;
		places[count * 3 + 1] = y;
		places[count * 3 + 2] = z;
		textures[count] = texture;
		pests[count] = false;
		count++;
	}

	/** A pest's name tag at this place, after every head of the look: the body under it is a pest, and its head is learned when no other is near. */
	void tag(double x, double y, double z, PestHeads heads) {
		int body = PestMarks.body(x, y, z, places, count);
		if (body < 0) {
			return;
		}
		pests[body] = true;
		if (PestMarks.within(x, y, z, places, count) == 1 && heads.learn(textures[body])) {
			learned = true;
		}
	}

	/** After the name tags: every other stand that wears a learned pest head is a pest too. */
	void byHead(PestHeads heads) {
		for (int i = 0; i < count; i++) {
			if (!pests[i] && heads.known(textures[i])) {
				pests[i] = true;
			}
		}
	}

	int count() {
		return count;
	}

	/** @return whether the stand added as the index-th head is a pest's body */
	boolean pest(int index) {
		return pests[index];
	}

	/** @return whether the look learned a head (to be saved) */
	boolean learned() {
		return learned;
	}
}
