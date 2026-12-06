package dev.tim1337.lumio.skyblock.diana;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The lines the debug tools pair: a guess with what it is unsure about, a dig with the burrow's block and kind. */
class DianaProbeTest {
	@Test
	void aSpadePlaceHasNoSpread() {
		assertEquals("{\"source\":\"spade\",\"use\":3,\"block\":[10,70,-5],\"spread\":null,\"score\":1.250,\"points\":9,\"player\":[0.500,70.000,0.500],\"distance\":"
			+ "11.180}", DianaProbe.guessJson("spade", 3, new int[] {10, 70, -5}, null, null, 1.25, 9, new double[] {0.5, 70, 0.5}));
	}

	@Test
	void aStretchHasHalfItsLengthAsSpread() {
		String line = DianaProbe.guessJson("arrow", 4, new int[] {30, 70, 0}, new int[] {10, 70, 0}, new int[] {50, 72, 0}, Double.NaN, 40,
			new double[] {0.5, 70, 0.5});
		assertEquals("{\"source\":\"arrow\",\"use\":4,\"block\":[30,70,0],\"near\":[10,70,0],\"far\":[50,72,0],\"spread\":20.000,\"score\":null,\"points\":40,"
			+ "\"player\":[0.500,70.000,0.500],\"distance\":30.000}", line);
	}

	@Test
	void anArrowNamesItsLineAndBlocks() {
		assertEquals("{\"use\":7,\"from\":[0.500,70.500,0.500],\"direction\":[0.60000000,0.00000000,0.80000000],\"unknown\":true,\"blocks\":[[3,70,4],[6,70,8]]}",
			DianaProbe.arrowJson(7, new ArrowShape.Ray(0.5, 70.5, 0.5, 0.6, 0, 0.8, 0, 117), java.util.List.of(new int[] {3, 70, 4}, new int[] {6, 70, 8}), true));
	}

	@Test
	void aDigNamesItsBurrowOrNone() {
		assertEquals("{\"line\":\"mob\",\"mob\":\"MINOS_HUNTER\",\"block\":[1,69,2],\"kind\":\"mob\",\"player\":[1.500,70.000,2.500]}",
			DianaProbe.digJson("mob", "MINOS_HUNTER", new int[] {1, 69, 2}, "mob", new double[] {1.5, 70, 2.5}));
		assertEquals("{\"line\":\"burrow\",\"block\":null,\"kind\":null,\"player\":[0.000,0.000,0.000]}", DianaProbe.digJson("burrow", null, null, null,
			new double[3]));
	}

	@Test
	void aPickAndAClosedGuessAreOneLineEach() {
		WarpHint.Point castle = new WarpHint.Point("Castle", "castle", 0, 70, 0);
		assertEquals("{\"guess\":7,\"looked\":false,\"way\":\"warp castle\",\"walk\":200.000,\"cost\":38.000,\"open\":[5,7]}",
			DianaProbe.pickJson(7, new WarpHint.Pick(1, false, castle, 200, 38), java.util.List.of(new double[] {0, 0, 70, 5}, new double[] {0, 0, 70, 7})));
		assertEquals("{\"guess\":-1,\"looked\":false,\"way\":\"walk\",\"walk\":0.000,\"cost\":0.000,\"open\":[]}",
			DianaProbe.pickJson(-1, WarpHint.Pick.NONE, java.util.List.of()));
		assertEquals("{\"guess\":4,\"source\":\"arrow\",\"use\":12,\"block\":[1,70,2],\"why\":\"dug\"}",
			DianaProbe.closedJson(4, "arrow", 12, new int[] {1, 70, 2}, "dug"));
	}

	@Test
	void aHintsChangeTellsWhatTookItsPlaceAndHowLongItStood() {
		DianaTargets targets = new DianaTargets();
		targets.guess("arrow", 1, new int[] {-240, 80, 40}, null, null, 0, true);
		targets.seen(new int[] {120, 70, -60}, DianaBurrow.MOB, 700);
		DianaTargets.Target guess = targets.all().get(0);
		DianaTargets.Target burrow = targets.all().get(1);
		assertEquals("{\"warp\":\"castle\",\"before\":\"castle\",\"stood\":1000,\"target\":1,\"kind\":\"mob\",\"block\":[120,70,-60],"
			+ "\"chain\":0,\"chainBlock\":[-240,80,40],\"set\":\"60/60 GUESS\",\"player\":[100.000,71.000,-60.000]}",
			DianaProbe.hintJson("castle", "castle", 1_000, 1, burrow, guess, "60/60 GUESS", new double[] {100, 71, -60}));
		assertEquals("{\"warp\":null,\"before\":\"castle\",\"stood\":700,\"target\":-1,\"kind\":null,\"block\":null,\"chain\":-1,"
			+ "\"chainBlock\":null,\"set\":\"20/0 TITLE\",\"player\":[0.000,0.000,0.000]}",
			DianaProbe.hintJson(null, "castle", 700, -1, null, null, "20/0 TITLE", new double[3]));
	}
}
