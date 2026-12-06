package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.tim1337.lumio.skyblock.diana.DianaSoundTurn.Ask;
import dev.tim1337.lumio.skyblock.diana.DianaSoundTurn.Kind;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The Diana alerts' sounds never stack: one for what comes together, the grandest; a lesser one while it is young is left out. */
class DianaSoundTurnTest {
	private static final long G = DianaSoundTurn.GATHER_MILLIS;
	private final DianaSoundTurn turn = new DianaSoundTurn();

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static Ask ask(Kind kind) {
		return new Ask(kind, false, DianaMelodies.Drop.CHIME);
	}

	@Test
	void twoDropsAtOncePlayOneSoundTheGranderInEitherOrder() {
		turn.ask(ask(Kind.DROP), 0);
		turn.ask(ask(Kind.GRAND_DROP), 50);
		assertNull(turn.next(50), "what comes together is gathered first");
		assertEquals(Kind.GRAND_DROP, turn.next(G).kind());
		assertNull(turn.next(G + 50), "once");
		turn.clear();
		turn.ask(ask(Kind.GRAND_DROP), 0);
		turn.ask(ask(Kind.DROP), 0);
		assertEquals(Kind.GRAND_DROP, turn.next(G).kind());
		assertNull(turn.next(10_000), "the lesser one never comes after it");
	}

	@Test
	void ofTwoAlikeTheStreakPlays() {
		Ask streak = new Ask(Kind.DROP, true, DianaMelodies.Drop.CHIME);
		turn.ask(ask(Kind.DROP), 0);
		turn.ask(streak, 0);
		assertEquals(streak, turn.next(G));
		// but it does not start the same kind anew while that is young
		turn.ask(new Ask(Kind.DROP, true, DianaMelodies.Drop.CHIME), 200);
		assertNull(turn.next(200 + G));
	}

	@Test
	void aLesserOrEqualOneIsLeftOutWhileTheSoundIsYoungAGranderOneTakesItsPlace() {
		turn.ask(ask(Kind.SPAWN), 0);
		assertEquals(Kind.SPAWN, turn.next(G).kind());
		turn.ask(ask(Kind.DROP), 300);
		assertNull(turn.next(300 + G));
		turn.ask(ask(Kind.SPAWN), 450);
		assertNull(turn.next(450 + G));
		turn.ask(ask(Kind.GRAND_SPAWN), 800);
		assertEquals(Kind.GRAND_SPAWN, turn.next(800 + G).kind());
		turn.ask(ask(Kind.SPAWN), 2_000);
		assertNull(turn.next(2_000 + G), "a grand one keeps its turn longer");
	}

	@Test
	void afterItsTimeTheNextOnePlays() {
		turn.ask(ask(Kind.SPAWN), 0);
		turn.next(G);
		long later = G + DianaSoundTurn.COMMON_MILLIS;
		turn.ask(ask(Kind.DROP), later - G);
		assertEquals(Kind.DROP, turn.next(later).kind());
	}

	@Test
	void leavingTheWorldForgetsWhatWaits() {
		turn.ask(ask(Kind.SPAWN), 0);
		turn.clear();
		assertNull(turn.next(G));
	}
}
