package dev.tim1337.lumio.skyblock.mining;

import java.util.List;

/**
 * Where corpse spots come from: the player's own, kept as they were seen ({@link CorpseSpotStore}), and later a list bundled with the add-on. Each
 * is asked on its own and their spots are merged for a visit (see {@link CorpseVisit#guessesFrom}); a bundled list is never written into the own
 * file, so adding one changes nothing that is stored.
 */
public interface CorpseSpotSource {
	/** @return the spots of a shaft by its code ("TOPA_1"), with how often a corpse was seen there and how often it was empty */
	List<CorpseSpotStore.Spot> spots(String code);
}
