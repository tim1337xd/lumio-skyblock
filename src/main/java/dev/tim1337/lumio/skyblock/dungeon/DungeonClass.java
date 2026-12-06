/*
 * The home quadrants and priorities of the classes (the leap order "Odin") are adapted from Odin (https://github.com/odtheking/Odin),
 * src/main/kotlin/com/odtheking/odin/: utils/skyblock/dungeon/DungeonEnums.kt (DungeonClass).
 *
 * Copyright (c) 2025, odtheking
 *
 * Redistribution and use in source and binary forms, with or without modification, are permitted provided that the following
 * conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the following disclaimer in
 *    the documentation and/or other materials provided with the distribution.
 *
 * 3. Neither the name of the copyright holder nor the names of its contributors may be used to endorse or promote products derived from
 *    this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
 * LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE
 * COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION)
 * HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 *
 * (The BSD 3-Clause License, also in this jar as assets/lumio-skyblock/skyblock/dungeon/LICENSE-odin.txt.) The rest of this file is
 * Lumio: Hypixel SkyBlock's own, under the GNU General Public License, version 3.
 */
package dev.tim1337.lumio.skyblock.dungeon;

/**
 * The dungeon classes, with the colors the game gives them, the letter shown for them, the quadrant of the leap overlay each calls home and how strongly
 * it claims it when two classes share a home, so the cards stand where players used to Odin's leap menu expect them.
 */
public enum DungeonClass {
	ARCHER("Archer", 0xFFAA00, 0, 2),
	BERSERK("Berserk", 0xFF5555, 1, 0),
	HEALER("Healer", 0xFF55FF, 2, 2),
	MAGE("Mage", 0x55FFFF, 3, 2),
	TANK("Tank", 0x55FF55, 3, 1),
	NONE("Unknown", 0xAAAAAA, 0, 3);

	private final String label;
	private final int rgb;
	private final int homeQuadrant;
	private final int claim;

	DungeonClass(String label, int rgb, int homeQuadrant, int claim) {
		this.label = label;
		this.rgb = rgb;
		this.homeQuadrant = homeQuadrant;
		this.claim = claim;
	}

	public String label() {
		return label;
	}

	public int rgb() {
		return rgb;
	}

	public char letter() {
		return label.charAt(0);
	}

	/** @return the quadrant of the leap overlay the class calls home: 0 top left, 1 top right, 2 bottom left, 3 bottom right */
	public int homeQuadrant() {
		return homeQuadrant;
	}

	/** @return how strongly the class claims its home quadrant: lower is stronger */
	public int claim() {
		return claim;
	}

	/** @return the class of a name in the player list ("Mage", "Berserk"), or NONE */
	public static DungeonClass of(String name) {
		for (DungeonClass each : values()) {
			if (each.label.equalsIgnoreCase(name)) {
				return each;
			}
		}
		return NONE;
	}
}
