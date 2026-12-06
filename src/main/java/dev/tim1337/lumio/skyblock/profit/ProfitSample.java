package dev.tim1337.lumio.skyblock.profit;

import dev.tim1337.lumio.skyblock.data.ProfitActivity;
import dev.tim1337.lumio.skyblock.data.ProfitHistory;
import dev.tim1337.lumio.skyblock.data.ProfitTracker;
import dev.tim1337.lumio.skyblock.data.SkyBlockPrices;

/** Made-up numbers of an activity, which the HUD editor shows while it simulates the activity and nothing was tracked yet. */
final class ProfitSample {
	private final ProfitActivity activity;
	private ProfitTracker sample;

	private static final long SAMPLE_BURROWS = 1284L;
	private static final long SAMPLE_DIANA_MILLIS = 181 * 60_000L;

	ProfitSample(ProfitActivity activity) {
		this.activity = activity;
	}

	/** @return whether a tracker is the sample; also true of none while no sample was made */
	boolean is(ProfitTracker shown) {
		return shown == sample;
	}

	ProfitTracker tracker() {
		if (sample == null) {
			sample = new ProfitTracker();
			String[][] items = switch (activity) {
				case MINING -> new String[][]{{"MITHRIL_ORE", "Mithril", "1240", "260"}, {"TITANIUM_ORE", "Titanium", "31", "6800"}, {"FINE_JADE_GEM", "Fine Jade Gemstone", "4", "41000"},
					{"ROUGH_JADE_GEM", "Rough Jade Gemstone", "380", "140"}, {"GLACITE", "Glacite", "120", "320"}};
				case FARMING -> new String[][]{{"ENCHANTED_CARROT", "Enchanted Carrot", "812", "640"}, {"ENCHANTED_GOLDEN_CARROT", "Enchanted Golden Carrot", "5", "41000"},
					{"CARROT_ITEM", "Carrot", "2900", "4"}, {"ENCHANTED_SEEDS", "Enchanted Seeds", "9", "900"}};
				case SLAYER -> new String[][]{{"REVENANT_FLESH", "Revenant Flesh", "214", "1100"}, {"FOUL_FLESH", "Foul Flesh", "6", "32000"},
					{"REVENANT_VISCERA", "Revenant Viscera", "1", "140000"}, {"ROTTEN_FLESH", "Rotten Flesh", "640", "3"}};
				case FISHING -> new String[][]{{"ENCHANTED_RAW_FISH", "Enchanted Raw Fish", "96", "900"}, {"MAGMA_FISH", "Magmafish", "410", "110"},
					{"SHARK_FIN", "Shark Fin", "12", "9000"}, {"ENCHANTED_SPONGE", "Enchanted Sponge", "18", "2100"}};
				case EXPERIMENTS -> new String[][]{{"ENCHANTMENT_GROWTH_6", "Growth VI", "2", "410000"}, {"ENCHANTMENT_ULTIMATE_WISE_1", "Ultimate Wise I", "1", "690000"},
					{"TITANIC_EXP_BOTTLE", "Titanic Experience Bottle", "2", "200000"}, {"METAPHYSICAL_SERUM", "Metaphysical Serum", "1", "229000"}};
				case DRAGONS -> new String[][]{{"ASPECT_OF_THE_DRAGON", "Aspect of the Dragons", "1", "2820000"}, {"SUPERIOR_FRAGMENT", "Superior Dragon Fragment", "6", "275000"},
					{"DRAGON_CLAW", "Dragon Claw", "2", "367000"}, {"ENCHANTED_ENDER_PEARL", "Enchanted Ender Pearl", "32", "17000"}};
				case DIANA -> new String[][]{{"CHIMERA_BOOK", "Chimera", "3", "48000000"}, {"DAEDALUS_STICK", "Daedalus Stick", "3", "13600000"},
					{"GRIFFIN_FEATHER", "Griffin Feather", "212", "88000"}, {"ANCIENT_CLAW", "Ancient Claw", "3100", "3900"}};
				case CORPSES -> new String[][]{{"FINE_ONYX_GEM", "Fine Onyx Gemstone", "14", "52000"}, {"SHATTERED_PENDANT", "Shattered Locket", "1", "410000"},
					{"BEJEWELED_COLLAR", "Bejeweled Collar", "2", "95000"}, {"TUNGSTEN_PLATE", "Tungsten Plate", "6", "12000"}, {"UMBER_PLATE", "Umber Plate", "5", "11000"}};
			};
			for (String[] item : items) {
				ProfitTracker.Entry entry = sample.bucket(ProfitTracker.Range.SESSION).items.computeIfAbsent(item[0], key -> new ProfitTracker.Entry(key, item[1]));
				entry.count = Long.parseLong(item[2]);
				entry.lastPrice = Double.parseDouble(item[3]);
			}
			if (activity == ProfitActivity.SLAYER) {
				sample.bucket(ProfitTracker.Range.SESSION).coins = 38_400;
				sample.bucket(ProfitTracker.Range.SESSION).events = 22;
				sample.bucket(ProfitTracker.Range.SESSION).spent = 150_000;
			}
			if (activity == ProfitActivity.CORPSES) {
				sample.bucket(ProfitTracker.Range.SESSION).spent = 186_000;
				sample.bucket(ProfitTracker.Range.SESSION).events = 9;
			}
			if (activity == ProfitActivity.DIANA) {
				// the treasure burrows' coins, for the Diana loot panel's Coins row
				sample.bucket(ProfitTracker.Range.SESSION).coins = 1_150_000;
			}
			if (activity == ProfitActivity.EXPERIMENTS || activity == ProfitActivity.DRAGONS) {
				ProfitTracker.Bucket shown = sample.bucket(ProfitTracker.Range.SESSION);
				shown.spent = activity == ProfitActivity.DRAGONS ? 2_400_000 : 312_000;
				shown.events = activity == ProfitActivity.DRAGONS ? 7 : 3;
				shown.counters.put(dev.tim1337.lumio.skyblock.experiments.ExperimentProfit.XP, 600_000L);
				shown.counters.put(dev.tim1337.lumio.skyblock.experiments.ExperimentProfit.ULTRA_RARE, 1L);
				shown.counters.put(dev.tim1337.lumio.skyblock.experiments.ExperimentProfit.BOTTLES, 2L);
				shown.counters.put(dev.tim1337.lumio.skyblock.dragons.DragonProfit.EYES, 12L);
				shown.counters.put(dev.tim1337.lumio.skyblock.dragons.DragonProfit.BEST_PLACE, 1L);
			}
			sample.bucket(ProfitTracker.Range.SESSION).activeMillis = 72 * 60_000L;
			if (activity == ProfitActivity.DIANA) {
				// as many burrows and as long as the Diana panels' sample event
				sample.bucket(ProfitTracker.Range.SESSION).events = SAMPLE_BURROWS;
				sample.bucket(ProfitTracker.Range.SESSION).activeMillis = SAMPLE_DIANA_MILLIS;
			}
		}
		return sample;
	}

	/** A rising history for the sample in the HUD editor. */
	private ProfitHistory sampleHistory;

	ProfitHistory history(SkyBlockPrices.Mode mode) {
		if (sampleHistory == null) {
			sampleHistory = new ProfitHistory();
			double sampleTotal = tracker().bucket(ProfitTracker.Range.SESSION).total(mode);
			for (int i = 0; i <= 18; i++) {
				// a little uneven, as a real session is
				double share = i / 18.0;
				sampleHistory.record(i * 4 * 60_000L, sampleTotal * (share * share * 0.35 + share * 0.65));
			}
		}
		return sampleHistory;
	}
}
