/*
 * The Wither Dragons' places, fight boxes and spawn particle test are adapted from Odin (https://github.com/odtheking/Odin),
 * src/main/kotlin/com/odtheking/odin/: features/impl/boss/WitherDragonsEnum.kt.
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
package dev.tim1337.lumio.skyblock.dungeon.f7;

/**
 * The five dragons of the Wither King's phase in Master Mode 7 (P5): each has a fixed color (it carries meaning, so it is never themed), the
 * statue it spawns at, the square where the server sends its spawn particles, and the area it is fought in. The places are the boss room's,
 * which never moves; they come from NoammAddons (CC0) and Odin (BSD-3-Clause), see the credits. Plain numbers, tested without the game.
 */
public enum WitherDragon {
	RED("Red", "Power", 0xFF5555, new Square(24, 30, 56, 62), new Spot(27, 14, 59), new Area(14.5, 13, 45.5, 39.5, 28, 70.5)),
	ORANGE("Orange", "Flame", 0xFFAA00, new Square(82, 88, 53, 59), new Spot(85, 14, 56), new Area(72, 8, 47, 102, 28, 77)),
	GREEN("Green", "Apex", 0x55FF55, new Square(23, 29, 91, 97), new Spot(27, 14, 94), new Area(7, 8, 80, 37, 28, 110)),
	BLUE("Blue", "Ice", 0x55FFFF, new Square(82, 88, 91, 97), new Spot(84, 14, 94), new Area(71.5, 13, 82.5, 96.5, 26, 107.5)),
	PURPLE("Purple", "Soul", 0xAA00AA, new Square(53, 59, 122, 128), new Spot(56, 14, 125), new Area(45.5, 13, 113.5, 68.5, 23, 136.5));

	/** The spawn particles: flames, sent as one packet of this many, at exactly this height, with this spread and no speed. */
	static final int SPAWN_PARTICLE_COUNT = 20;
	static final double SPAWN_PARTICLE_Y = 19.0;
	static final float SPAWN_SPREAD_ACROSS = 2f;
	static final float SPAWN_SPREAD_UP = 3f;

	/** Where the server sends a dragon's spawn particles from: whole blocks, both ends included. */
	record Square(int minX, int maxX, int minZ, int maxZ) {
		boolean contains(double x, double z) {
			return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
		}
	}

	/** The block the dragon spawns at, by its statue. */
	public record Spot(int x, int y, int z) {
	}

	/** The box the dragon is fought in. */
	public record Area(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		boolean containsAcross(double x, double z) {
			return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
		}

		/** @return how far a place is from the box, 0 inside it */
		double distance(double x, double y, double z) {
			double dx = Math.max(0, Math.max(minX - x, x - maxX));
			double dy = Math.max(0, Math.max(minY - y, y - maxY));
			double dz = Math.max(0, Math.max(minZ - z, z - maxZ));
			return Math.sqrt(dx * dx + dy * dy + dz * dz);
		}
	}

	private static final WitherDragon[] ALL = values();

	private final String label;
	private final String boss;
	private final int rgb;
	private final Square particles;
	private final Spot statue;
	private final Area area;

	WitherDragon(String label, String boss, int rgb, Square particles, Spot statue, Area area) {
		this.label = label;
		this.boss = boss;
		this.rgb = rgb;
		this.particles = particles;
		this.statue = statue;
		this.area = area;
	}

	/** @return the color's name, as players call the dragon: "Red" */
	public String label() {
		return label;
	}

	/** @return the dragon's name in the game: "Power" for the red one */
	public String boss() {
		return boss;
	}

	/** @return the dragon's fixed color, 0xRRGGBB */
	public int rgb() {
		return rgb;
	}

	public Spot statue() {
		return statue;
	}

	public Area area() {
		return area;
	}

	/** @return how far a place is from the dragon's area, 0 inside it */
	public double distanceToArea(double x, double y, double z) {
		return area.distance(x, y, z);
	}

	/**
	 * @param flame whether the particles are flames
	 * @return the dragon a packet of the server's particles says is spawning, or null for any other particles: flames, twenty of them, at a
	 *         height of exactly 19 and whole blocks across, spread 2, 3 and 2 blocks, without speed, inside one of the dragons' squares
	 */
	public static WitherDragon ofSpawnParticle(boolean flame, double x, double y, double z, float spreadX, float spreadY, float spreadZ, float speed,
		int count) {
		if (!flame || count != SPAWN_PARTICLE_COUNT || y != SPAWN_PARTICLE_Y || speed != 0f || spreadX != SPAWN_SPREAD_ACROSS
			|| spreadY != SPAWN_SPREAD_UP || spreadZ != SPAWN_SPREAD_ACROSS || x != Math.rint(x) || z != Math.rint(z)) {
			return null;
		}
		for (WitherDragon dragon : ALL) {
			if (dragon.particles.contains(x, z)) {
				return dragon;
			}
		}
		return null;
	}

	/** @return the dragon whose area a place lies in, across (x and z), or null: a new dragon there is that one */
	public static WitherDragon ofPlace(double x, double z) {
		for (WitherDragon dragon : ALL) {
			if (dragon.area.containsAcross(x, z)) {
				return dragon;
			}
		}
		return null;
	}
}
