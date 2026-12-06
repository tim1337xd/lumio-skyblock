package dev.tim1337.lumio.skyblock.diana;

/**
 * What a Diana panel's head shows beside its title (the rule of 2026-12-02: the title keeps its room, "Diana stats" ran into "Paused · This event" in
 * the Minecraft font): the hunt's status and the range where both fit, else the status without the range ("Paused"), else the range alone, else
 * nothing; never anything over the title. Nothing is cut in the middle of a word. Plain logic, unit tested.
 */
enum HeadForm {
	BOTH, STATUS, RANGE, NOTHING;

	/**
	 * @param room   the room right of the whole title and its gap
	 * @param status how wide the status is alone, 0 without one
	 * @param range  how wide the range is alone, 0 without one
	 * @param gap    what stands between the two, such as " · "
	 */
	static HeadForm of(float room, float status, float range, float gap) {
		if (status + range + (status > 0f && range > 0f ? gap : 0f) <= room) {
			return BOTH;
		}
		if (status > 0f && status <= room) {
			return STATUS;
		}
		return range > 0f && range <= room ? RANGE : NOTHING;
	}

	boolean status() {
		return this == BOTH || this == STATUS;
	}

	boolean range() {
		return this == BOTH || this == RANGE;
	}
}
