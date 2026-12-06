package dev.tim1337.lumio.skyblock.diana;

/**
 * How the controls of a Diana panel's head fit beside its title (2026-12-04, DianaHide.png; the price in place of the hidden rows' button since
 * 2026-12-05): the range, the price (only on a panel that shows values) and Reset, side by side at the right. Where they have no room in full the price
 * takes its short word ("Sell"), then the range its short name ("Event"); where even that has no room beside the whole title, the title gives way
 * (2026-12-06: a panel keeps the width it has while playing when a screen opens). The status beside the title gives way before any of them. Plain
 * logic, unit tested.
 */
enum HeadControls {
	FULL, SHORT_PRICE, SHORT_BOTH, NOTHING;

	/** The gap between two buttons. */
	static final float GAP = 4f;
	/**
	 * How far a sum of widths may pass the room and still count as fitting: a panel exactly as wide as the buttons need could otherwise lose them all
	 * to a float's rounding (found by the room test, 2026-12-05). Far below a pixel at any size.
	 */
	static final float ROUNDING = 0.01f;

	/**
	 * How wide each button is, with its sides.
	 *
	 * @param price  the price button, 0 on a panel without values
	 * @param asking Reset while it asks for its second click: it stands alone then
	 */
	record Widths(float range, float shortRange, float price, float shortPrice, float reset, float asking) {
		/** @return what the head needs at least right of its title */
		float least() {
			return Math.max(of(SHORT_BOTH), asking);
		}

		/** @return how wide the buttons are together in a form */
		float of(HeadControls form) {
			if (form == NOTHING) {
				return 0f;
			}
			float second = priceIn(form);
			return rangeIn(form) + GAP + (second > 0f ? second + GAP : 0f) + reset;
		}

		/** @return how wide the range is in a form */
		float rangeIn(HeadControls form) {
			return form == SHORT_BOTH ? shortRange : range;
		}

		/** @return how wide the price is in a form, 0 without one */
		float priceIn(HeadControls form) {
			return form == FULL ? price : shortPrice;
		}
	}

	/**
	 * Where the buttons stand: their left ends, in the panel's own pixels, and where the leftmost starts; the price's -1 where it has none.
	 *
	 * @param left where the leftmost button starts; the status beside the title ends before it
	 */
	record Placed(HeadControls form, float range, float price, float reset, float left) {
	}

	/** @param room the room right of the title and its gap */
	static HeadControls of(float room, Widths widths) {
		for (HeadControls form : values()) {
			if (widths.of(form) <= room + ROUNDING) {
				return form;
			}
		}
		return NOTHING;
	}

	/**
	 * Places the buttons at the head's right, in the fullest form that fits beside the whole title; where none does, in the shortest form, and the
	 * title gives way to them (its room ends a gap before {@link Placed#left()}).
	 *
	 * @param titleEnd where the whole title ends
	 * @param right    where the head's text ends at the right
	 * @param gap      the least gap after the title
	 */
	static Placed place(float titleEnd, float right, float gap, Widths widths) {
		HeadControls fits = of(right - titleEnd - gap, widths);
		HeadControls form = fits == NOTHING ? SHORT_BOTH : fits;
		float reset = right - widths.reset();
		float price = widths.priceIn(form) > 0f ? reset - GAP - widths.priceIn(form) : -1f;
		float range = (widths.priceIn(form) > 0f ? price : reset) - GAP - widths.rangeIn(form);
		return new Placed(form, range, price, reset, range);
	}
}
