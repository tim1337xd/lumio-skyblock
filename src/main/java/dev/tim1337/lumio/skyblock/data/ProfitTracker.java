package dev.tim1337.lumio.skyblock.data;

import dev.tim1337.lumio.api.experimental.draw.Draw;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.LongSupplier;

import static dev.tim1337.lumio.skyblock.data.SavedValue.read;

/**
 * The gains of one activity (mining, farming, slayer, ...): items that went into the inventory and sacks during the activity, coins gained along with
 * them, and the time spent. Kept in three buckets (all time, today, current session), so each one's profit and the profit per hour (profit over time
 * spent) can be shown.
 * <p>
 * Items are counted; their value is computed from current prices, as other tracker mods do, so a price change changes the profit. The last known price
 * of every item is stored with it, for when prices have not been fetched yet.
 */
public final class ProfitTracker {
	/** Said after the name of a drop that counted from the chat line alone. */
	static final String FROM_CHAT = " · from chat";
	/** Below this much active time the per-hour rate is not shown, as it would swing wildly. */
	private static final long MIN_ACTIVE_MILLIS = 10_000L;
	/** The time range the profit is shown for. */
	public enum Range {
		SESSION("Session", "Since the game was started"),
		TODAY("Today", "Since midnight"),
		LIFETIME("All time", "Everything since the tracker was first on"),
		/** Since a start time the panel gives (the Diana profit panel: the event's start); offered only by a panel that has one. */
		SINCE_START("Since the start", "Since the start the panel follows");

		/** The ranges every panel offers: a panel with a start of its own offers {@link #SINCE_START} too. */
		public static final List<Range> USUAL = List.of(SESSION, TODAY, LIFETIME);

		private final String title;
		private final String hint;

		Range(String title, String hint) {
			this.title = title;
			this.hint = hint;
		}

		public Component displayName() {
			return Component.literal(title);
		}

		public String title() {
			return title;
		}

		public String hint() {
			return hint;
		}

		/** @return the range a click moves to among the ones offered, the next one or (step -1) the one before */
		public static Range next(List<Range> offered, Range now, int step) {
			int at = Math.max(0, offered.indexOf(now));
			return offered.get(Math.floorMod(at + step, offered.size()));
		}
	}

	private static final String ENCHANTED_BOOK_NAME = "Enchanted Book";
	private static final String BOOK_PREFIX = "ENCHANTMENT_";

	/**
	 * Books counted while the item list named every book "Enchanted Book" were saved under that name: they are shown by the enchantment their key
	 * names.
	 *
	 * @return the name a row shows for an item counted under a key with a name
	 */
	static String shownName(String id, String name) {
		if (id == null || !id.startsWith(BOOK_PREFIX) || !(name == null || name.isBlank() || ENCHANTED_BOOK_NAME.equals(name))) {
			return name;
		}
		String known = ItemRepo.bookName(id);
		return known != null && !ENCHANTED_BOOK_NAME.equals(known) ? known : PriceKeys.bookName(id);
	}

	/** A gained item: its amount, name, and the last known price of one. */
	public static final class Entry {
		public final String id;
		public String name;
		public long count;
		public double lastPrice;
		/** Whether it came as a drop the server announced (a rare drop, an RNG meter drop, a loot share): such a drop is always listed. */
		public boolean announced;
		/** Whether a drop of it counted from the chat line alone, as its item never showed (a full inventory, the stash). */
		public boolean fromChat;
		/** Its name as listed, with "from chat" where that is so; made once per change. */
		private String label;
		private String labelOf;
		private boolean labelFromChat;
		/** The id resolved from the name when the item's own id has no price, and when it was resolved. */
		private String nameId;
		private long nameCheckedAt;

		public Entry(String id, String name) {
			this.id = id;
			this.name = name;
		}

		/** @return its name as the top drops list it: "Flash I", or "Flash I · from chat" when a drop of it counted from the chat line alone */
		public String label() {
			if (label == null || !name.equals(labelOf) || labelFromChat != fromChat) {
				labelOf = name;
				labelFromChat = fromChat;
				shownName = ProfitTracker.shownName(id, SkyBlockPrices.clean(name));
				label = fromChat ? shownName + FROM_CHAT : shownName;
			}
			return label;
		}

		/** @return its name as a row shows it, without "from chat": a book by its enchantment ("Flash I") */
		public String shownName() {
			label();
			return shownName;
		}

		private String shownName;

		/** @return the total value in coins at current prices, or at the last known price when there is none */
		public double value() {
			return value(SkyBlockPrices.Mode.BUY_ORDER);
		}

		/** @return the total value by the given price mode; the last known price is only used for buy order mode, which is the stored one */
		public double value(SkyBlockPrices.Mode mode) {
			double price = SkyBlockPrices.price(id, mode);
			if (price <= 0) {
				// a sack item whose id was unknown on arrival: resolve it by name now that names are known. The lookup is throttled rather than done every
				// call, since it cleans the name with regexes and the panels query every value every frame
				long now = System.currentTimeMillis();
				if (now - nameCheckedAt > 30_000L) {
					nameCheckedAt = now;
					// a book counted from a chat line under its shown name ("Drain IV") is sold under its enchantment's id
					nameId = BookIds.isBook(id) ? ItemRepo.bookProduct(shownName(), id) : SkyBlockPrices.idForName(name);
				}
				if (nameId != null) {
					price = SkyBlockPrices.price(nameId, mode);
				}
			}
			if (mode != SkyBlockPrices.Mode.BUY_ORDER) {
				return count * Math.max(0, price);
			}
			if (price > 0) {
				lastPrice = price;
			}
			return count * lastPrice;
		}
	}

	/** @return whether it is a book no market has a price of, so its row says so instead of a 0 */
	public static boolean withoutPrice(Entry entry, SkyBlockPrices.Mode mode) {
		return mode != SkyBlockPrices.Mode.NPC && BookIds.isBook(entry.id) && SkyBlockPrices.bookWithoutPrice(entry.id, entry.value(mode));
	}

	/** The gains of one time range. */
	public static final class Bucket {
		public final Map<String, Entry> items = new LinkedHashMap<>();
		/** Coins gained directly rather than as items: coins from killed mobs. */
		public double coins;
		/** Coins spent on the activity: slayer quest costs. They are subtracted from the profit. */
		public double spent;
		/** Active time in milliseconds: only time spent doing the activity counts, not time away. */
		public long activeMillis;
		/** Completed activity rounds: fishing catches, slayer bosses. */
		public long events;
		/** What an activity counts besides its rounds, by name: the Enchanting Exp, the ULTRA-RARE books, the best place. */
		public final Map<String, Long> counters = new LinkedHashMap<>();
		/** The day this bucket belongs to, for the today bucket. */
		public String day = "";

		public double total() {
			return total(SkyBlockPrices.Mode.BUY_ORDER);
		}

		public double total(SkyBlockPrices.Mode mode) {
			return gross(mode) - spent;
		}

		/** @return the gross gain before costs are subtracted */
		public double gross(SkyBlockPrices.Mode mode) {
			double sum = coins;
			for (Entry entry : items.values()) {
				sum += entry.value(mode);
			}
			return sum;
		}

		/** @return the profit extrapolated to an hour from the time spent so far, also before an hour has passed; 0 during the first seconds, which are too few to judge */
		public double perHour() {
			return perHour(SkyBlockPrices.Mode.BUY_ORDER);
		}

		public double perHour(SkyBlockPrices.Mode mode) {
			if (activeMillis < MIN_ACTIVE_MILLIS) {
				return 0;
			}
			return total(mode) / (activeMillis / 3_600_000.0);
		}

		/** @return whether enough active time is stored for a rate: below it the trackers show none ("-"), as it would swing wildly */
		public boolean rateKnown() {
			return activeMillis >= MIN_ACTIVE_MILLIS;
		}

		public boolean isEmpty() {
			return items.isEmpty() && coins == 0 && spent == 0;
		}

		/** Adds another bucket's gains to this one: what was counted before the profile was known. */
		void add(Bucket other) {
			coins += other.coins;
			spent += other.spent;
			activeMillis += other.activeMillis;
			events += other.events;
			other.counters.forEach((name, count) -> counters.merge(name, count, Long::sum));
			for (Entry theirs : other.items.values()) {
				Entry own = items.get(theirs.id);
				if (own == null) {
					own = new Entry(theirs.id, theirs.name);
					items.put(own.id, own);
				}
				own.count += theirs.count;
				own.announced |= theirs.announced;
				own.fromChat |= theirs.fromChat;
				if (theirs.lastPrice > 0) {
					own.lastPrice = theirs.lastPrice;
				}
			}
		}

		void clear() {
			items.clear();
			coins = 0;
			spent = 0;
			activeMillis = 0;
			events = 0;
			counters.clear();
		}

		/** @return activity rounds per hour from the time spent so far, or 0 if too little time has passed */
		public double eventsPerHour() {
			return activeMillis < MIN_ACTIVE_MILLIS ? 0 : events / (activeMillis / 3_600_000.0);
		}

		JsonObject toJson() {
			JsonObject json = new JsonObject();
			json.addProperty("coins", coins);
			json.addProperty("spent", spent);
			json.addProperty("active_ms", activeMillis);
			json.addProperty("events", events);
			if (!day.isEmpty()) {
				json.addProperty("day", day);
			}
			JsonObject list = new JsonObject();
			for (Entry entry : items.values()) {
				JsonObject item = new JsonObject();
				item.addProperty("name", entry.name);
				item.addProperty("count", entry.count);
				item.addProperty("price", entry.lastPrice);
				if (entry.announced) {
					item.addProperty("drop", true);
				}
				if (entry.fromChat) {
					item.addProperty("chat", true);
				}
				list.add(entry.id, item);
			}
			json.add("items", list);
			if (!counters.isEmpty()) {
				JsonObject counted = new JsonObject();
				counters.forEach(counted::addProperty);
				json.add("counters", counted);
			}
			return json;
		}

		/** Takes saved gains in place of its own. A broken entry is left out, and everything else is kept. */
		void fromJson(JsonObject json) {
			clear();
			coins = read(json, "coins", JsonElement::getAsDouble, 0.0);
			spent = read(json, "spent", JsonElement::getAsDouble, 0.0);
			activeMillis = read(json, "active_ms", JsonElement::getAsLong, 0L);
			events = read(json, "events", JsonElement::getAsLong, 0L);
			day = read(json, "day", JsonElement::getAsString, "");
			if (json.get("counters") instanceof JsonObject counted) {
				for (String name : counted.keySet()) {
					Long count = read(counted, name, JsonElement::getAsLong, null);
					if (count != null) {
						counters.put(name, count);
					}
				}
			}
			if (json.get("items") instanceof JsonObject list) {
				for (String id : list.keySet()) {
					JsonObject item = read(list, id, JsonElement::getAsJsonObject, null);
					long count = item == null ? 0 : read(item, "count", JsonElement::getAsLong, 0L);
					if (count <= 0) {
						continue;
					}
					String name = read(item, "name", JsonElement::getAsString, null);
					Entry entry = new Entry(id, SkyBlockPrices.clean(name != null ? name : SkyBlockPrices.nameOf(id)));
					entry.count = count;
					entry.lastPrice = read(item, "price", JsonElement::getAsDouble, 0.0);
					entry.announced = read(item, "drop", JsonElement::getAsBoolean, false);
					entry.fromChat = read(item, "chat", JsonElement::getAsBoolean, false);
					items.put(id, entry);
				}
			}
		}
	}

	private final LongSupplier millis;
	private final DayClock clock;
	private final Bucket session = new Bucket();
	private final Bucket today = new Bucket();
	private final Bucket lifetime = new Bucket();
	/** Since a start the panel gives ({@link Range#SINCE_START}); filled only while one is set, kept with its start. */
	private final Bucket since = new Bucket();
	private long sinceStart;
	/** The buckets that count now: the three, and the one since the start while a start is set. */
	private Bucket[] counting = {session, today, lifetime};
	/** Incremented on every gain, for redrawing and saving. */
	private int changes;
	/** The session's profit over time, recorded here whatever the panel shows; and the gains it last saw. */
	private final ProfitHistory history = new ProfitHistory();
	private int historyChanges = -1;

	public ProfitTracker() {
		this(System::currentTimeMillis);
	}

	/** @param millis the time now in epoch milliseconds, which tells the day */
	ProfitTracker(LongSupplier millis) {
		this.millis = millis;
		this.clock = new DayClock(millis);
	}

	/** @return a range's gains; "today" is that of now, also when nothing was counted since midnight */
	public Bucket bucket(Range range) {
		if (range == Range.TODAY && !today.day.isEmpty()) {
			rollDay();
		}
		return switch (range) {
			case SESSION -> session;
			case TODAY -> today;
			case LIFETIME -> lifetime;
			case SINCE_START -> since;
		};
	}

	/**
	 * Counts from a start on, for {@link Range#SINCE_START}: a new start begins that range afresh, the same start goes on.
	 *
	 * @param startMillis the start (epoch milliseconds), or 0 for none
	 */
	public void since(long startMillis) {
		if (startMillis == sinceStart) {
			return;
		}
		sinceStart = startMillis;
		since.clear();
		counting = startMillis > 0 ? new Bucket[] {session, today, lifetime, since} : new Bucket[] {session, today, lifetime};
		changes++;
	}

	/** @return the start the range since a start counts from, 0 for none */
	public long sinceStart() {
		return sinceStart;
	}

	public int changes() {
		return changes;
	}

	/** Resets the today bucket when the day changes. */
	private void rollDay() {
		String key = clock.today();
		if (!today.day.equals(key)) {
			today.clear();
			today.day = key;
			changes++;
		}
	}

	/** Records a gained item. */
	public void add(String id, String name, long count) {
		if (count <= 0 || id == null || id.isEmpty()) {
			return;
		}
		rollDay();
		for (Bucket bucket : counting) {
			Entry entry = bucket.items.computeIfAbsent(id, key -> new Entry(key, name));
			if (name != null && !name.isBlank()) {
				entry.name = name;
			}
			entry.count += count;
			double price = SkyBlockPrices.price(id);
			if (price > 0) {
				entry.lastPrice = price;
			}
		}
		changes++;
	}

	/**
	 * Records a drop the server announced: counted like any gain, and always listed among the top drops, also when it has no price (worth 0 then, but
	 * never lost silently).
	 *
	 * @param fromChat whether its item never showed and it counts from the chat line alone
	 */
	public void addDrop(String id, String name, long count, boolean fromChat) {
		add(id, name, count);
		for (Bucket bucket : counting) {
			Entry entry = bucket.items.get(id);
			if (entry != null) {
				entry.announced = true;
				entry.fromChat |= fromChat;
			}
		}
	}

	/** Takes back items counted before that turned out to be no gain. */
	public void remove(String id, long count) {
		if (count <= 0 || id == null) {
			return;
		}
		rollDay();
		for (Bucket bucket : counting) {
			Entry entry = bucket.items.get(id);
			if (entry != null) {
				entry.count -= Math.min(entry.count, count);
				if (entry.count == 0) {
					bucket.items.remove(id);
				}
			}
		}
		changes++;
	}

	/**
	 * Records items turned into another form (crafted, compacted): in every time range, what was used leaves as far as the range holds it, never below
	 * zero, and the product comes in for the part made of what it held, by value (by count where an ingredient has no price). So the profit moves only
	 * by the price difference of that part, and items had before the range began are never counted as a gain.
	 *
	 * @param share what this tracker gives up at most, by item
	 * @param used  all that the conversion used, by item
	 * @param made  how many of the product the whole conversion made
	 */
	public void convert(Map<String, Long> share, Map<String, Long> used, String product, String name, long made) {
		if (made <= 0 || product == null || product.isEmpty() || used.isEmpty()) {
			return;
		}
		rollDay();
		boolean priced = true;
		for (String id : used.keySet()) {
			priced &= SkyBlockPrices.price(id) > 0;
		}
		for (Bucket bucket : counting) {
			double all = 0;
			double given = 0;
			for (Map.Entry<String, Long> item : used.entrySet()) {
				double weight = priced ? SkyBlockPrices.price(item.getKey()) : 1.0;
				all += weight * item.getValue();
				Entry entry = bucket.items.get(item.getKey());
				long out = entry == null ? 0 : Math.min(entry.count, Math.min(item.getValue(), share.getOrDefault(item.getKey(), 0L)));
				if (out > 0) {
					entry.count -= out;
					if (entry.count == 0) {
						bucket.items.remove(item.getKey());
					}
					given += weight * out;
				}
			}
			// what the counted part made, rounded down: never more than the counted items can have made
			long counted = all > 0 ? (long) Math.floor(made * given / all + ROUNDING) : 0;
			if (counted > 0) {
				Entry entry = bucket.items.computeIfAbsent(product, key -> new Entry(key, name));
				if (name != null && !name.isBlank()) {
					entry.name = name;
				}
				entry.count += Math.min(made, counted);
				double price = SkyBlockPrices.price(product);
				if (price > 0) {
					entry.lastPrice = price;
				}
			}
		}
		changes++;
	}

	/** Leeway for a product count that is whole but computed in floating point. */
	private static final double ROUNDING = 1e-9;

	/** Records directly gained coins. */
	public void addCoins(double coins) {
		if (coins <= 0) {
			return;
		}
		rollDay();
		for (Bucket bucket : counting) {
			bucket.coins += coins;
		}
		changes++;
	}

	/** Records coins spent on the activity: a slayer quest cost. */
	public void addCost(double coins) {
		if (coins <= 0) {
			return;
		}
		rollDay();
		for (Bucket bucket : counting) {
			bucket.spent += coins;
		}
		changes++;
	}

	/** Records one completed round: a catch, a boss. */
	public void addEvent() {
		rollDay();
		for (Bucket bucket : counting) {
			bucket.events++;
		}
		changes++;
	}

	/** Adds to one of what an activity counts, in every time range. */
	public void count(String key, long amount) {
		rollDay();
		for (Bucket bucket : counting) {
			bucket.counters.merge(key, amount, Long::sum);
		}
		changes++;
	}

	/** Keeps the lowest value of one of what an activity counts, in every time range: a best place. */
	public void least(String key, long value) {
		rollDay();
		for (Bucket bucket : counting) {
			bucket.counters.merge(key, value, Math::min);
		}
		changes++;
	}

	/** Sets one of what an activity counts in every time range, as a streak that ends. */
	public void setLifetimeCount(String key, long value) {
		rollDay();
		for (Bucket bucket : counting) {
			bucket.counters.put(key, value);
		}
		changes++;
	}

	/** Records time spent on the activity. */
	public void addTime(long millis) {
		if (millis <= 0) {
			return;
		}
		rollDay();
		for (Bucket bucket : counting) {
			bucket.activeMillis += millis;
		}
	}

	/** Clears all time, and today and the session with it, which are part of it: none of them may show more than all time. */
	public void clearAllTime() {
		reset(Range.LIFETIME);
		reset(Range.TODAY);
		reset(Range.SESSION);
	}

	public void reset(Range range) {
		bucket(range).clear();
		if (range == Range.SESSION) {
			history.clear();
		}
		if (range == Range.TODAY) {
			today.day = clock.today();
		}
		changes++;
	}

	/**
	 * Records the session's total for the chart when a sample is due: every few seconds of activity, and right after a gain. Called every tick by
	 * the tracker's feature, whatever its panel shows; the total is only worked out when a sample is taken.
	 */
	public void recordHistory(SkyBlockPrices.Mode mode) {
		boolean gained = changes != historyChanges;
		if ((session.activeMillis > 0 || gained) && history.due(session.activeMillis, gained)) {
			historyChanges = changes;
			history.record(session.activeMillis, session.total(mode));
		}
	}

	/** @return the session's profit over time */
	public ProfitHistory history() {
		return history;
	}

	/** @return the most valuable items, most valuable first */
	public List<Entry> top(Range range, int most) {
		return top(range, most, SkyBlockPrices.Mode.BUY_ORDER);
	}

	public List<Entry> top(Range range, int most, SkyBlockPrices.Mode mode) {
		List<Entry> list = new ArrayList<>(bucket(range).items.values());
		list.sort(Comparator.comparingDouble((Entry entry) -> entry.value(mode)).reversed().thenComparing(entry -> entry.name, String.CASE_INSENSITIVE_ORDER));
		if (list.size() <= most) {
			return list;
		}
		// announced drops are listed in place of the least valuable of the rest, but never in place of the most valuable rows: many announced
		// drops of little worth (a fishing session's) once pushed out the books that made most of the profit
		List<Entry> shown = new ArrayList<>(list.subList(0, most));
		int kept = most - most / 2;
		for (Entry entry : list.subList(most, list.size())) {
			if (!entry.announced) {
				continue;
			}
			for (int i = shown.size() - 1; i >= kept; i--) {
				if (!shown.get(i).announced) {
					shown.remove(i);
					shown.add(entry);
					break;
				}
			}
		}
		shown.sort(Comparator.comparingDouble((Entry entry) -> entry.value(mode)).reversed().thenComparing(entry -> entry.name, String.CASE_INSENSITIVE_ORDER));
		return shown;
	}

	public JsonObject toJson() {
		rollDay();
		JsonObject json = new JsonObject();
		json.add("today", today.toJson());
		json.add("lifetime", lifetime.toJson());
		if (sinceStart > 0) {
			json.add("since", since.toJson());
			json.addProperty("since_start", sinceStart);
		}
		return json;
	}

	public void fromJson(JsonObject json) {
		if (json == null) {
			return;
		}
		if (json.has("today") && json.get("today").isJsonObject()) {
			today.fromJson(json.getAsJsonObject("today"));
		}
		if (json.has("lifetime") && json.get("lifetime").isJsonObject()) {
			lifetime.fromJson(json.getAsJsonObject("lifetime"));
		}
		Long start = read(json, "since_start", JsonElement::getAsLong, null);
		if (start != null && json.has("since") && json.get("since").isJsonObject()) {
			since(Math.max(0L, start));
			since.fromJson(json.getAsJsonObject("since"));
		}
		rollDay();
		changes++;
	}

	/** Takes the saved values of another profile in place of its own (today and all time); the session goes on. Null for a profile without any. */
	public void replaceSaved(JsonObject json) {
		today.clear();
		today.day = "";
		lifetime.clear();
		since(0L);
		fromJson(json);
		if (json == null) {
			rollDay();
			changes++;
		}
	}

	/**
	 * Adds saved values to its own: all time always, today only when it is the same day, and the range since a start: taken over with its start while
	 * this has none (the game just started), added when it began no earlier than this one's (a moment before the profile was known).
	 */
	public void addSaved(JsonObject json) {
		if (json == null) {
			return;
		}
		ProfitTracker other = new ProfitTracker(millis);
		other.fromJson(json);
		rollDay();
		lifetime.add(other.lifetime);
		if (other.sinceStart > 0 && sinceStart == 0) {
			since(other.sinceStart);
		}
		if (other.sinceStart > 0 && other.sinceStart >= sinceStart) {
			since.add(other.since);
		}
		if (other.today.day.equals(today.day)) {
			today.add(other.today);
		}
		changes++;
	}

	// ------------------------------------------------------------------------------------------------ formatting

	/** The texts of the formatters below, kept by their numbers: panels write the same numbers every frame (see {@link NumberTexts}). */
	private static final NumberTexts COINS = new NumberTexts(bits -> coinsNow(Double.longBitsToDouble(bits)));
	private static final NumberTexts RATES = new NumberTexts(bits -> rateNow(Double.longBitsToDouble(bits)));
	private static final NumberTexts COUNTS = new NumberTexts(ProfitTracker::countNow);
	private static final NumberTexts TIMES = new NumberTexts(ProfitTracker::timeOfSeconds);

	/** @return coins as short text: 1,234 below ten thousand, then 12.3k, 1.24M, 2.1B */
	public static String coins(double value) {
		return COINS.of(Double.doubleToRawLongBits(value));
	}

	private static String coinsNow(double value) {
		double abs = Math.abs(value);
		String sign = value < 0 ? "-" : "";
		if (abs >= 1_000_000_000) {
			return sign + trim(abs / 1_000_000_000, 2) + "B";
		}
		if (abs >= 1_000_000) {
			return sign + trim(abs / 1_000_000, 2) + "M";
		}
		if (abs >= 10_000) {
			return sign + trim(abs / 1_000, 1) + "k";
		}
		return sign + String.format(Locale.ROOT, "%,d", Math.round(abs));
	}

	private static String trim(double value, int decimals) {
		return Draw.trimZeros(String.format(Locale.ROOT, decimals == 1 ? "%.1f" : "%.2f", value));
	}

	/** @return coins per hour as short text: 840/h, 84.5k/h, 1.12m/h, 2.1b/h */
	public static String rate(double value) {
		return RATES.of(Double.doubleToRawLongBits(value));
	}

	private static String rateNow(double value) {
		double abs = Math.abs(value);
		String sign = value < 0 ? "-" : "";
		if (abs >= 1_000_000_000) {
			return sign + trim(abs / 1_000_000_000, 2) + "b/h";
		}
		if (abs >= 1_000_000) {
			return sign + trim(abs / 1_000_000, 2) + "m/h";
		}
		if (abs >= 1_000) {
			return sign + trim(abs / 1_000, 1) + "k/h";
		}
		return sign + Math.round(abs) + "/h";
	}

	/** @return a count as short text: 1,240 or 12.5k */
	public static String count(long value) {
		return COUNTS.of(value);
	}

	private static String countNow(long value) {
		if (value >= 100_000) {
			return trim(value / 1_000.0, 1) + "k";
		}
		return String.format(Locale.ROOT, "%,d", value);
	}

	/** @return a duration as short text including seconds: 42s, 12m 05s, 1h 05m 09s, 3d 2h */
	public static String time(long millis) {
		// the text depends on the whole seconds alone, so a clock asked every frame is formatted once a second
		return TIMES.of(millis / 1000L);
	}

	private static String timeOfSeconds(long seconds) {
		long minutes = seconds / 60;
		if (minutes < 1) {
			return seconds + "s";
		}
		if (minutes < 60) {
			return minutes + "m " + String.format(Locale.ROOT, "%02ds", seconds % 60);
		}
		long hours = minutes / 60;
		if (hours < 48) {
			return hours + "h " + String.format(Locale.ROOT, "%02dm %02ds", minutes % 60, seconds % 60);
		}
		return (hours / 24) + "d " + (hours % 24) + "h";
	}
}
