package dev.tim1337.lumio.skyblock.data;

import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.api.experimental.util.FeatureGuard;
import dev.tim1337.lumio.api.experimental.util.Guard;
import dev.tim1337.lumio.api.experimental.util.TextColors;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Detects items the player gains in Hypixel SkyBlock: items landing in the inventory (by diffing the inventory every few ticks), and items going into
 * sacks, which the server reports in chat ("[Sacks] +12 items", with the items in the message's hover text). Nothing is counted while a server menu
 * is open or shortly after it closed, since items moved out of a chest or bought are not gains. What is only moved or picked up again after being dropped
 * is no gain either, and what is crafted or compacted of the player's own items is a conversion, which moves the profit only by the price difference:
 * see {@link ItemFlow}.
 */
public final class ItemGains {
	/** Receives gained items. */
	@FunctionalInterface
	public interface Listener {
		/**
		 * @param id    the SkyBlock item id, such as ENCHANTED_CARROT
		 * @param name  the item name, without colors
		 * @param count the gained amount
		 * @param sacks whether the items went into the sacks rather than the inventory
		 */
		void gained(String id, String name, long count, boolean sacks);
	}

	/** Who wants every item of a sack summary, in and out (the pickup log). */
	private static final List<Consumer<List<SackMessage.Entry>>> SACK_LISTENERS = new ArrayList<>();

	private static final List<Listener> LISTENERS = new ArrayList<>();
	private static final List<Listener> TAKEN_LISTENERS = new ArrayList<>();
	private static Map<String, Long> before = new HashMap<>();
	private static final Map<String, String> NAMES = new HashMap<>();
	/** Items seen in the inventory, by id, for their icons: a sack item that was never in the inventory has none. */
	private static final Map<String, ItemStack> ICONS = new HashMap<>();

	/** @return the icon of an item seen in the inventory, or null */
	public static ItemStack iconOf(String id) {
		return id == null ? null : ICONS.get(id);
	}
	/**
	 * Hears what the sack check found (see {@link SackLedger}): a gain the sack summaries missed, or an estimate taken back, spread over the
	 * listeners by what each counted of the item since the sack was read before.
	 */
	public interface CheckListener {
		/** @return how much of an item this listener counted since a time */
		long countedSince(String id, long since);

		/**
		 * @param serverChanges when the player changed server since the time, oldest first: only there are summaries lost
		 * @return how much of an item this listener can have lost at all since a time: its own rate of the item before each server change, over a lost
		 *     window; nothing where it did not count the item then (another activity, a Bazaar buy)
		 */
		long lostAtMost(String id, long since, long[] serverChanges);

		/** Its share of what the check found: more (positive) or fewer (negative) than it counted since a time. */
		void corrected(String id, String name, long count, long since);
	}

	private static final List<CheckListener> CHECK_LISTENERS = new ArrayList<>();

	/** Listens to the sack check. */
	public static void listenChecks(CheckListener listener) {
		CHECK_LISTENERS.add(listener);
	}

	/** "PRISTINE! You found ☘ Flawed Peridot Gemstone x39!" (the gem's sign before its name): Flawed gems that come with no sack summary of their own. */
	private static final Pattern PRISTINE = Pattern.compile("^PRISTINE! You found\\s+(?:[^\\w\\s]\\s+)?(Flawed \\w+ Gemstone) x([\\d,]+)!");
	/** The sack menu being read, its contents last seen, how long they stayed the same, and whether it was read since it opened. */
	private static Object sackScreen;
	private static String sackSeen = "";
	private static int sackSteady;
	private static boolean sackRead;
	/** A menu's contents count as settled once they stayed the same this many ticks: the server fills a menu over a few. */
	private static final int SACK_SETTLED_TICKS = 5;

	/** What reached the sacks beyond the summaries: Pristine gems, Rough of lost windows, and the check against the sack. */
	private static final SackLedger LEDGER = new SackLedger(new SackLedger.Out() {
		@Override
		public void gained(String id, long count) {
			String name = NAMES.getOrDefault(id, SkyBlockPrices.nameOf(id));
			NAMES.putIfAbsent(id, name);
			if (DebugHooks.ACTIVE) {
				DebugHooks.log(SkyBlockDebug.PROFIT, "Sack ledger: +{} {} with no summary", count, id);
			}
			emit(id, name, count, true);
		}

		@Override
		public void corrected(String id, long count, long since) {
			String name = NAMES.getOrDefault(id, SkyBlockPrices.nameOf(id));
			long[] changes = serverChangesSince(since);
			long[] counted = new long[CHECK_LISTENERS.size()];
			long[] most = new long[counted.length];
			long total = 0;
			for (int i = 0; i < counted.length; i++) {
				counted[i] = Math.max(0L, CHECK_LISTENERS.get(i).countedSince(id, since));
				most[i] = count > 0 ? CHECK_LISTENERS.get(i).lostAtMost(id, since, changes) : 0L;
				total += counted[i];
			}
			if (DebugHooks.ACTIVE) {
				DebugHooks.log(SkyBlockDebug.PROFIT, "Sack check: {} {} against what was counted since {} ({} counted, {} server changes)", count > 0 ? "+" + count : count, id, since,
					total, changes.length);
			}
			// in proportion to what each counted, never more than each can have lost; nobody counted the item since: it came outside of every
			// tracker, and stays outside
			long[] shares = SackLedger.shares(count, counted, most);
			for (int i = 0; i < shares.length; i++) {
				if (shares[i] != 0) {
					CHECK_LISTENERS.get(i).corrected(id, name, shares[i], since);
				}
			}
		}
	});

	/** When the player last changed server (a new world): sack summaries are lost only there. Kept for as long as a sack reading is checked against. */
	private static final java.util.ArrayDeque<Long> SERVER_CHANGES = new java.util.ArrayDeque<>();
	private static final int MOST_SERVER_CHANGES = 512;

	private static void serverChanged(long now) {
		while (!SERVER_CHANGES.isEmpty() && (now - SERVER_CHANGES.peekFirst() > SackLedger.MOST_CHECKED_MILLIS || SERVER_CHANGES.size() >= MOST_SERVER_CHANGES)) {
			SERVER_CHANGES.removeFirst();
		}
		SERVER_CHANGES.addLast(now);
	}

	/** @return when the player changed server since a time, oldest first */
	private static long[] serverChangesSince(long since) {
		return SERVER_CHANGES.stream().filter(at -> at >= since).mapToLong(Long::longValue).toArray();
	}

	/**
	 * Lines of items that come from outside and reach the sacks (a Bazaar order claimed or filled, an auction collected, a trade, the stash): a
	 * summary lost at a server change would have named them, so the next sack check leaves them out (see {@link SackLedger#foreign}).
	 */
	private static final Pattern FROM_OUTSIDE = Pattern.compile("^(?:\\[Bazaar\\] |Trade completed with|You (?:claimed|collected) .*auction|You picked up .* from your (?:item |material )?stash)");

	private static boolean screenWasOpen;
	private static long screenClosedAt;
	private static long levelSince;
	private static Object lastLevel;
	private static int tick;

	private ItemGains() {
	}

	/** Listens to every sack summary in chat: each item that went in or was taken out. */
	public static void listenSacks(Consumer<List<SackMessage.Entry>> listener) {
		SACK_LISTENERS.add(listener);
	}

	/** Listens to gains taken back: something counted turned out to come from the player's own items. */
	public static void listenTaken(Listener listener) {
		TAKEN_LISTENERS.add(listener);
	}

	public static void listen(Listener listener) {
		LISTENERS.add(listener);
	}

	/** A tick that ended in the middle: what was gained is not told a second time by the next one, which starts from what the inventory holds then. */
	private static final FeatureGuard GUARD = FeatureGuard.shared("item gains").letGo(() -> before = new HashMap<>());

	public static void register() {
		PlayedProfile.listen("sack profile", ItemGains::profileChanged);
		ClientTickEvents.END_CLIENT_TICK.register(GUARD.tick(ItemGains::tick));
	}

	/** @return the lore of an item, line by line, without colors */
	public static List<String> loreLines(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) {
			return List.of();
		}
		List<String> lines = new ArrayList<>(lore.lines().size());
		for (Component line : lore.lines()) {
			lines.add(TextColors.noColors(line.getString()));
		}
		return lines;
	}

	/** @return the SkyBlock id the server stores in an item's custom data, or null if it has none */
	public static String idOf(ItemStack stack) {
		if (stack.isEmpty()) {
			return null;
		}
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null) {
			return null;
		}
		// Custom data can only be read as a full copy, which for a SkyBlock item (enchantments, gems, stats) is large; this is queried for every
		// inventory item several times per second, by many features. An item's data never changes (a modified item gets new data), so the id is
		// read once and cached per data instance.
		String id = ID_CACHE.get(data);
		if (id == null) {
			if (ID_CACHE.size() > CACHED_MOST) {
				ID_CACHE.clear();
			}
			id = data.copyTag().getString("id").filter(s -> !s.isBlank()).orElse("");
			ID_CACHE.put(data, id);
		}
		return id.isEmpty() ? null : id;
	}

	/** @return the SkyBlock UUID the server stores in a single item's custom data (stacks have none), or "" if it has none; cached per data instance as {@link #idOf} */
	public static String uuidOf(ItemStack stack) {
		CustomData data = stack.isEmpty() ? null : stack.get(DataComponents.CUSTOM_DATA);
		if (data == null) {
			return "";
		}
		String uuid = UUID_CACHE.get(data);
		if (uuid == null) {
			if (UUID_CACHE.size() > CACHED_MOST) {
				UUID_CACHE.clear();
			}
			uuid = data.copyTag().getStringOr("uuid", "");
			UUID_CACHE.put(data, uuid);
		}
		return uuid;
	}

	/** Cached id per custom data instance (identity, not equality); "" for data without an id. */
	private static final Map<CustomData, String> ID_CACHE = new IdentityHashMap<>();
	/** The same for the UUID. */
	private static final Map<CustomData, String> UUID_CACHE = new IdentityHashMap<>();
	private static final int CACHED_MOST = 4096;

	/** Whether anything needs the gains right now; while nothing does (trackers disabled), the inventory is not scanned at all. */
	private static BooleanSupplier wanted = () -> true;

	public static void wantedWhen(BooleanSupplier condition) {
		wanted = condition;
	}

	private static void tick(Minecraft client) {
		if (client.level == null || client.player == null || !wanted.getAsBoolean()) {
			// forgotten once, not made anew every tick while nothing wants it
			if (!before.isEmpty()) {
				before = new HashMap<>();
			}
			lastLevel = null;
			return;
		}
		long now = System.currentTimeMillis();
		if (client.level != lastLevel) {
			lastLevel = client.level;
			levelSince = now;
			serverChanged(now);
			before = new HashMap<>();
		}
		LEDGER.tick(now);
		boolean screenOpen = client.gui.screen() != null && !(client.gui.screen() instanceof ChatScreen);
		if (screenOpen) {
			screenWasOpen = true;
			readSack(client.gui.screen(), now);
			return;
		}
		if (screenWasOpen) {
			screenWasOpen = false;
			screenClosedAt = now;
		}
		// crops, immediately, from the farming tool's counter
		CropCounter.tick(client);
		if (++tick % 2 != 0) {
			return;
		}
		Map<String, Long> counts = MenuSlot.tally(client.player.getInventory().getNonEquipmentItems(), ItemGains::learned, ItemStack::getCount);
		// nothing is counted right after closing a menu or joining a world: the inventory is only being populated then
		boolean settled = now - screenClosedAt > 1500 && now - levelSince > 4000 && !before.isEmpty();
		// what left is noted also across a menu: put into the sacks or crafted there, it comes back in a sack summary later. It goes on after the
		// items that landed before it, which wait a moment for a drop line: in this order a compaction is seen as it happened
		for (Map.Entry<String, Long> entry : before.entrySet()) {
			long lost = entry.getValue() - counts.getOrDefault(entry.getKey(), 0L);
			if (lost > 0) {
				String key = entry.getKey();
				LEDGER.touched(key);
				DROPS.inOrder(() -> FLOW.left(key, lost, now));
			}
		}
		for (Map.Entry<String, Long> entry : counts.entrySet()) {
			if (!before.isEmpty() && entry.getValue() > before.getOrDefault(entry.getKey(), 0L)) {
				// also across a menu: taken out of a sack, it is no gain the sack check may count
				LEDGER.touched(entry.getKey());
			}
		}
		if (!settled && !before.isEmpty() && now - levelSince > 4000 && now - screenClosedAt <= 1500) {
			// what came in from a menu is no gain, but it can be what was crafted there of what left
			for (Map.Entry<String, Long> entry : counts.entrySet()) {
				long came = entry.getValue() - before.getOrDefault(entry.getKey(), 0L);
				if (came > 0) {
					String key = entry.getKey();
					DROPS.inOrder(() -> FLOW.appeared(key, came, now));
				}
			}
		}
		if (settled) {
			for (Map.Entry<String, Long> entry : counts.entrySet()) {
				long gained = entry.getValue() - before.getOrDefault(entry.getKey(), 0L);
				if (gained > 0) {
					// Flawed gems a Pristine line counted a moment ago are that line's
					long fresh = LEDGER.landed(entry.getKey(), gained, now);
					if (fresh > 0) {
						DROPS.landed(entry.getKey(), fresh, now);
					}
				}
			}
		}
		before = counts;
		DROPS.tick(now);
	}

	/**
	 * Reads an open sack menu for the check against the sack ({@link SackLedger}): once its contents stayed the same a few ticks, so the server has
	 * filled it; the first reading since it opened is checked, a later one is the player moving items.
	 */
	private static void readSack(Object screen, long now) {
		if (!(screen instanceof AbstractContainerScreen<?> container) || !SackMenu.is(container.getTitle().getString())) {
			sackScreen = null;
			return;
		}
		if (container != sackScreen) {
			sackScreen = container;
			sackSeen = "";
			sackSteady = 0;
			sackRead = false;
		}
		List<SackMenu.Item> items = new ArrayList<>();
		StringBuilder seen = new StringBuilder();
		for (Slot slot : container.getMenu().slots) {
			ItemStack stack = slot.getItem();
			if (slot.container instanceof Inventory || stack.isEmpty()) {
				continue;
			}
			String name = SkyBlockPrices.clean(stack.getHoverName().getString());
			List<String> lore = loreLines(stack);
			items.add(new SackMenu.Item(name, lore));
			seen.append(name).append(lore).append('\n');
		}
		String contents = seen.toString();
		if (!contents.equals(sackSeen)) {
			sackSeen = contents;
			sackSteady = 0;
			return;
		}
		if (++sackSteady != SACK_SETTLED_TICKS || items.isEmpty()) {
			return;
		}
		LEDGER.read(SackMenu.counts(items, SkyBlockPrices::idForName), now, !sackRead);
		sackRead = true;
	}

	/** @return the key an item is counted by (see {@link #countedKey}), its icon and name learned on the way, or null for one not counted */
	private static String learned(ItemStack stack) {
		String id = countedKey(stack);
		if (id == null) {
			return null;
		}
		if (!ICONS.containsKey(id) && ICONS.size() < 400) {
			ICONS.put(id, stack.copyWithCount(1));
		}
		if (!NAMES.containsKey(id)) {
			String shown = COUNTED_NAMES.get(id);
			String name = shown != null ? shown : SkyBlockPrices.clean(stack.getHoverName().getString());
			NAMES.put(id, name);
			SkyBlockPrices.learnName(id, name);
		}
		return id;
	}

	/** Items whose value hangs on what is inside them: counted by their price key, not by their id. */
	private static final String ENCHANTED_BOOK = "ENCHANTED_BOOK";
	private static final Set<String> COUNTED_BY_CONTENT = Set.of(ENCHANTED_BOOK, "PET", "RUNE", "UNIQUE_RUNE", "POTION", "ATTRIBUTE_SHARD");
	/** The key an item is counted by, per custom data instance, as {@link #idOf}. */
	private static final Map<CustomData, String> COUNTED_CACHE = new IdentityHashMap<>();
	/** The name of what is counted by its content ("Flash I"), by its key. */
	private static final Map<String, String> COUNTED_NAMES = new HashMap<>();

	/**
	 * @return the key a gained item is counted by: an enchanted book by its enchantment's product, a pet by its kind and rarity, a rune, an attribute
	 *         shard or a potion by its price key (see {@link PriceKeys#counted}); anything else by its id
	 */
	static String countedKey(ItemStack stack) {
		String id = idOf(stack);
		if (id == null || !COUNTED_BY_CONTENT.contains(id) && !id.startsWith("ATTRIBUTE_SHARD")) {
			return id;
		}
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		String key = COUNTED_CACHE.get(data);
		if (key == null) {
			if (COUNTED_CACHE.size() > CACHED_MOST) {
				COUNTED_CACHE.clear();
			}
			JsonObject json = NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE, data.copyTag()) instanceof JsonObject object ? object : new JsonObject();
			PriceKeys.Counted counted = PriceKeys.counted(id, json, ItemRepo::shardProduct, ItemRepo::bookName);
			key = counted.key() == null ? id : counted.key();
			if (counted.name() != null && COUNTED_NAMES.size() < CACHED_MOST) {
				COUNTED_NAMES.put(key, counted.name());
			}
			COUNTED_CACHE.put(data, key);
		}
		return key;
	}

	/** @return an item's SkyBlock id, a book's by its enchantment (ENCHANTMENT_ULTIMATE_FLASH_1), as the trackers count it; null for an item without one */
	public static String idByEnchantment(ItemStack stack) {
		String id = idOf(stack);
		return ENCHANTED_BOOK.equals(id) ? countedKey(stack) : id;
	}

	/** Receives drops the server announced, matched with their item or counted from the line alone. */
	@FunctionalInterface
	public interface DropListener {
		/**
		 * @param id       the key the item is counted by
		 * @param name     its name
		 * @param count    how many
		 * @param fromChat whether its item never showed (a full inventory, the stash) and it counts from the chat line alone
		 */
		void dropped(String id, String name, long count, boolean fromChat);
	}

	private static final List<DropListener> DROP_LISTENERS = new ArrayList<>();

	private static final List<DropListener> SHARD_LISTENERS = new ArrayList<>();

	/** Listens to shards the player got (charmed, caught, a loot share of shards), from the server's line: they never reach the inventory. */
	public static void listenShards(DropListener listener) {
		SHARD_LISTENERS.add(listener);
	}

	/** Listens to announced drops: rare drops, RNG meter drops and loot shares, each once, also when the kill was not the player's. */
	public static void listenDrops(DropListener listener) {
		DROP_LISTENERS.add(listener);
	}

	/** Announced drops matched with what arrives; what no line announced goes on through {@link #FLOW}. */
	private static final AnnouncedDrops DROPS = new AnnouncedDrops(new AnnouncedDrops.Out() {
		@Override
		public void arrived(String key, long count) {
			FLOW.landed(key, count, System.currentTimeMillis());
		}

		@Override
		public void dropped(String key, String name, long count, boolean fromChat) {
			String shown = name != null ? name : NAMES.getOrDefault(key, SkyBlockPrices.nameOf(key));
			NAMES.putIfAbsent(key, shown);
			// crops already counted from the farming tool are not counted again, as with any gain
			// an announced drop may reach the sacks in a window no summary was sent of: the sack check must not count it again
			LEDGER.counted(key, count);
			long fresh = withoutCorpseLoot(key, CropCounter.settle(key, shown, count));
			if (fresh <= 0) {
				return;
			}
			for (DropListener listener : DROP_LISTENERS) {
				Guard.run("drop tracker", () -> listener.dropped(CropCounter.canonical(key), shown, fresh, fromChat));
			}
		}
	});

	/** A rare drop or a loot share in chat is announced to {@link #DROPS}, when the item it names is known. */
	private static void dropLine(Component message, String text) {
		long now = System.currentTimeMillis();
		// shards go into the Hunting Box, never into the inventory: their line is all there is of them, so they are counted from it alone
		DropMessage.ShardGain shards = DropMessage.shards(text);
		if (shards != null) {
			String id = ItemRepo.shardByName(shards.name());
			String name = shards.name() + " Shard";
			NAMES.putIfAbsent(id, name);
			for (DropListener listener : SHARD_LISTENERS) {
				listener.dropped(id, name, shards.amount(), false);
			}
			return;
		}
		DropMessage.LootShare share = DropMessage.lootShare(text);
		if (share != null) {
			if (!share.named()) {
				DROPS.lootShare(now);
				return;
			}
			String id = idForDropName(share.name(), share.amount());
			if (id != null) {
				DROPS.announce(id, NAMES.getOrDefault(id, singular(share.name(), share.amount())), share.amount(), now);
			}
			return;
		}
		DropMessage drop = DropMessage.parse(text);
		if (drop == null) {
			return;
		}
		String id;
		if (drop.book()) {
			// "Flash I" is ENCHANTMENT_ULTIMATE_FLASH_1: the item list knows the product by the enchantment, the name alone misses "ULTIMATE"
			id = ItemRepo.bookProduct(drop.name(), drop.bookId());
		} else if (drop.pet()) {
			id = DropPriceIds.petId(drop.name(), DropMessage.nameColor(message, drop.name(), 0));
		} else {
			id = idForDropName(drop.name(), drop.amount());
		}
		// an item whose id is not known is left to its arrival: announcing it could count it twice
		if (id != null) {
			DROPS.announce(id, drop.name(), drop.amount(), now);
		}
	}

	/** @return the id of an item by the name a drop line gives, also in the plural ("3 Thunder Shards"); null when it is not known */
	private static String idForDropName(String name, int amount) {
		String id = SkyBlockPrices.idForName(SkyBlockPrices.clean(name));
		return id != null || amount <= 1 ? id : SkyBlockPrices.idForName(SkyBlockPrices.clean(singular(name, amount)));
	}

	private static String singular(String name, int amount) {
		return amount > 1 && name.endsWith("s") ? name.substring(0, name.length() - 1) : name;
	}

	/** What really came in, from everything that changed: see {@link ItemFlow}. */
	private static final ItemFlow FLOW = new ItemFlow(ItemGains::craftingWays, new ItemFlow.Out() {
		@Override
		public void gained(String id, long count, boolean sacks) {
			String name = NAMES.getOrDefault(id, SkyBlockPrices.nameOf(id));
			// crops already counted from the tool are not counted again
			long fresh = CropCounter.settle(id, name, count);
			if (fresh > 0) {
				emit(CropCounter.canonical(id), name, fresh, sacks);
			}
		}

		@Override
		public void taken(String id, long count) {
			String name = NAMES.getOrDefault(id, SkyBlockPrices.nameOf(id));
			for (Listener listener : TAKEN_LISTENERS) {
				Guard.run("item loss tracker", () -> listener.gained(CropCounter.canonical(id), name, count, false));
			}
		}

		@Override
		public void converted(Map<String, Long> used, String product, long made) {
			Map<String, Long> canonical = new HashMap<>();
			used.forEach((id, count) -> canonical.merge(CropCounter.canonical(id), count, Long::sum));
			String id = CropCounter.canonical(product);
			String name = NAMES.getOrDefault(product, SkyBlockPrices.nameOf(product));
			if (DebugHooks.ACTIVE) {
				DebugHooks.log(SkyBlockDebug.PROFIT, "Converted {} into {} {}", canonical, made, id);
			}
			List<Map<String, Long>> shares = shares(canonical, CONVERSION_LISTENERS);
			for (int i = 0; i < shares.size(); i++) {
				ConversionListener listener = CONVERSION_LISTENERS.get(i);
				Map<String, Long> share = shares.get(i);
				if (!share.isEmpty()) {
					Guard.run("item conversion tracker", () -> listener.converted(share, canonical, id, name, made));
				}
			}
		}
	});

	/**
	 * Hears the player's items turned into another form (crafted, compacted, taken apart): what was used leaves a tracker as far as it holds it,
	 * the product comes in for the part made of what it held.
	 */
	public interface ConversionListener {
		/** @return how much of an item this listener holds now, as counted in its session: what a conversion can take out of it at most */
		long holds(String id);

		/**
		 * @param share its share of what was used, by item: never more than it holds
		 * @param used  all that was used, by item
		 * @param made  how many of the product the whole conversion made
		 */
		void converted(Map<String, Long> share, Map<String, Long> used, String product, String name, long made);
	}

	private static final List<ConversionListener> CONVERSION_LISTENERS = new ArrayList<>();

	/** Listens to conversions of the player's own items. */
	public static void listenConversions(ConversionListener listener) {
		CONVERSION_LISTENERS.add(listener);
	}

	/**
	 * @return each listener's share of what a conversion used, item by item: in proportion to what each holds, never more than it holds, so two trackers
	 *     that counted the same item never take out more than was used between them; empty for one that holds none of it
	 */
	static List<Map<String, Long>> shares(Map<String, Long> used, List<? extends ConversionListener> listeners) {
		List<Map<String, Long>> shares = new ArrayList<>(listeners.size());
		for (int i = 0; i < listeners.size(); i++) {
			shares.add(new HashMap<>());
		}
		for (Map.Entry<String, Long> item : used.entrySet()) {
			long[] holds = new long[listeners.size()];
			for (int i = 0; i < holds.length; i++) {
				holds[i] = Math.max(0L, listeners.get(i).holds(item.getKey()));
			}
			long[] each = SackLedger.shares(item.getValue(), holds, holds);
			for (int i = 0; i < each.length; i++) {
				if (each[i] > 0) {
					shares.get(i).put(item.getKey(), each[i]);
				}
			}
		}
		return shares;
	}

	private static List<ItemFlow.Way> craftingWays(String id) {
		return craftingWays(id, ItemRepo.recipesFor(id));
	}

	/** @return the crafting recipes among an item's ways, as the flow takes them: how many one craft makes, of what (the item repository's ratios) */
	static List<ItemFlow.Way> craftingWays(String id, List<ItemRepo.Recipe> recipes) {
		List<ItemFlow.Way> ways = new ArrayList<>();
		for (ItemRepo.Recipe recipe : recipes) {
			if (!recipe.crafting()) {
				continue;
			}
			long makes = 1;
			for (ItemRepo.Stack made : recipe.outputs()) {
				if (made != null && id.equals(made.id())) {
					makes = Math.max(1L, Math.round(made.count()));
				}
			}
			Map<String, Long> needs = new HashMap<>();
			for (ItemRepo.Stack input : recipe.inputs()) {
				if (input != null && input.id() != null && !input.id().isBlank()) {
					needs.merge(input.id(), Math.round(input.count()), Long::sum);
				}
			}
			List<ItemFlow.Part> parts = new ArrayList<>(needs.size());
			needs.forEach((item, count) -> parts.add(new ItemFlow.Part(item, count)));
			ways.add(new ItemFlow.Way(makes, parts));
		}
		return ways;
	}

	/** Chat lines the sack ledger needs: a Pristine proc counts its Flawed gems. */
	private static void sackLines(String text) {
		if (FROM_OUTSIDE.matcher(text).find()) {
			LEDGER.foreign(System.currentTimeMillis());
			return;
		}
		Matcher pristine = PRISTINE.matcher(text);
		if (pristine.find()) {
			String name = SkyBlockPrices.clean(pristine.group(1));
			String id = SkyBlockPrices.idForName(name);
			if (id == null) {
				id = name.toUpperCase(Locale.ROOT).replace(' ', '_').replace("GEMSTONE", "GEM");
			}
			NAMES.putIfAbsent(id, name);
			try {
				LEDGER.pristine(id, Long.parseLong(pristine.group(2).replace(",", "")), System.currentTimeMillis());
			} catch (NumberFormatException tooLong) {
				// no count: left out
			}
		}
	}

	/** Another profile has other sacks. */
	private static void profileChanged(String before, String named) {
		if (before != null) {
			LEDGER.reset();
		}
	}

	/** Every chat message passes here; sack messages are parsed. */
	public static void onMessage(Component message) {
		onMessage(message, System.currentTimeMillis());
	}

	/** A chat message at a time (a replay's own clock in the tests). */
	static void onMessage(Component message, long now) {
		String text = message.getString().strip();
		if (!SackMessage.is(text)) {
			sackLines(TextColors.noColors(text));
			for (String line : text.split("\\n")) {
				corpseLine(TextColors.noColors(line).strip());
			}
			dropLine(message, text);
			return;
		}
		SkyBlock.evidence(120_000);
		List<String> hover = new ArrayList<>();
		// The item list is the message's hover text, which is attached to several message parts (the server splits it into differently colored
		// parts sharing the same hover text): read every text only once, or every item is counted twice.
		Set<String> seenTexts = new HashSet<>();
		message.visit((style, part) -> {
			if (style.getHoverEvent() instanceof HoverEvent.ShowText show) {
				String over = show.value().getString();
				if (seenTexts.add(over)) {
					for (String line : over.split("\\n")) {
						hover.add(TextColors.noColors(line).strip());
					}
				}
			}
			return Optional.<Object>empty();
		}, Style.EMPTY);
		List<SackMessage.Entry> entries = SackMessage.entries(hover);
		for (Consumer<List<SackMessage.Entry>> listener : SACK_LISTENERS) {
			listener.accept(entries);
		}
		Map<String, Long> in = new HashMap<>();
		Map<String, Long> out = new HashMap<>();
		Map<String, Long> said = new HashMap<>();
		for (SackMessage.Entry entry : entries) {
			String name = SkyBlockPrices.clean(entry.name());
			String id = SkyBlockPrices.idForName(name);
			if (id == null) {
				id = name.toUpperCase(Locale.ROOT).replace(' ', '_');
			}
			NAMES.putIfAbsent(id, name);
			said.merge(id, entry.count(), Long::sum);
			// what went in, before anything taken out: the server's name for the Sunflower or Moonflower the tool counted
			CropCounter.named(id, entry.count(), now);
			// an announced drop that went into the sacks counts as that drop, once
			long count = entry.count() > 0 ? DROPS.intoSacks(id, entry.count()) : entry.count();
			// what went in and what was taken out stay apart: in one summary they are never the same items (mined and compacted, crafted and crafted on)
			if (count != 0) {
				(count > 0 ? in : out).merge(id, count, Long::sum);
			}
		}
		// Flawed gems Pristine lines counted already are no gain again
		LEDGER.summary(said, now).forEach((id, covered) -> in.computeIfPresent(id, (key, count) -> Math.max(0L, count - covered)));
		in.values().removeIf(count -> count == 0);
		DROPS.inOrder(() -> FLOW.sacks(in, out, now));
	}

	/** "TUNGSTEN CORPSE LOOT!", the heading above a mineshaft corpse's loot list, with its kind. */
	private static final Pattern CORPSE_HEADER = Pattern.compile("(\\w+)\\s+CORPSE LOOT!$");
	/** A loot list line: "Tungsten x12", or just a name for one item. */
	private static final Pattern CORPSE_ITEM = Pattern.compile("^(.+?)(?:\\s+x([\\d,]+))?$");
	/** "Enchanted Book (Ice Cold I)": a book is priced by the enchantment in brackets. */
	private static final Pattern CORPSE_BOOK = Pattern.compile("^Enchanted Book \\((.+? (?:[IVX]+|\\d{1,2}))\\)$");
	/** The Heart of the Mountain perk message that occasionally saves a corpse's key. */
	private static final String KEY_SAVED = "LUCKY! Your Resourceful perk saved your key from being consumed!";
	/** Until when chat lines belong to a corpse loot list. */
	private static long corpseListUntil;
	/** Corpse loot by id: amount and expiry. It arrives later (sacks report every 30 seconds) and must not count as gains of the current activity then. */
	private static final Map<String, long[]> corpseLoot = new HashMap<>();

	/**
	 * An opened corpse: its kind as named in chat ("TUNGSTEN"), its loot, whether its key was consumed, and whether every line of its loot list could be
	 * read (a list with a line that could not, or with none, is not complete: what it is worth is not known for sure).
	 */
	public record Corpse(String kind, List<Drop> drops, boolean keyUsed, boolean complete) {
	}

	/** An item from a corpse: its id, name and amount. */
	public record Drop(String id, String name, long count) {
	}

	private static final List<Consumer<Corpse>> CORPSE_LISTENERS = new ArrayList<>();
	/** The corpse whose loot list is being read, and its loot so far. */
	private static String corpseKind;
	private static final List<Drop> corpseDrops = new ArrayList<>();
	/** Whether a line of the loot list being read could not be read. */
	private static boolean corpseBroken;
	/** Whether the next corpse kept its key; the server announces it before the list. */
	private static boolean keySaved;

	/** Registers a listener for every opened corpse, called once its whole loot list has been read. */
	public static void listenCorpses(Consumer<Corpse> listener) {
		CORPSE_LISTENERS.add(listener);
	}

	/** When the last line of a corpse's loot list came, for the case its closing bar never does. */
	private static long corpseLineAt;
	/** How long a loot list may wait for its closing bar before it counts as complete without it. */
	private static final long CLOSING_BAR_MILLIS = 300L;

	/** Reports the corpse whose list is being read, with all its loot. */
	private static void finishCorpse() {
		corpseListUntil = 0;
		if (corpseKind != null) {
			Corpse corpse = new Corpse(corpseKind, List.copyOf(corpseDrops), !keySaved, !corpseBroken && !corpseDrops.isEmpty());
			corpseKind = null;
			keySaved = false;
			for (var listener : CORPSE_LISTENERS) {
				listener.accept(corpse);
			}
		}
	}

	/** Every tick: a loot list whose closing bar did not come within a few ticks of its last line is complete without it. */
	public static void tickCorpse() {
		if (corpseKind != null && !corpseDrops.isEmpty() && System.currentTimeMillis() - corpseLineAt > CLOSING_BAR_MILLIS) {
			finishCorpse();
		}
	}

	private static void corpseLine(String line) {
		long now = System.currentTimeMillis();
		if (line.equals(KEY_SAVED)) {
			keySaved = true;
			return;
		}
		Matcher header = CORPSE_HEADER.matcher(line);
		if (header.find()) {
			corpseListUntil = now + 2000L;
			corpseKind = header.group(1).toUpperCase(Locale.ROOT);
			corpseDrops.clear();
			corpseBroken = false;
			return;
		}
		if (now > corpseListUntil || line.isEmpty() || line.equals("REWARDS")) {
			return;
		}
		corpseLineAt = now;
		// the list ends with the separator bar: report the corpse with all its loot
		if (line.contains("▬")) {
			finishCorpse();
			return;
		}
		Matcher matcher = CORPSE_ITEM.matcher(line);
		if (!matcher.matches()) {
			corpseBroken = true;
			return;
		}
		long count = 1;
		if (matcher.group(2) != null) {
			try {
				count = Long.parseLong(matcher.group(2).replace(",", ""));
			} catch (NumberFormatException e) {
				corpseBroken = true;
				return;
			}
		}
		String name = SkyBlockPrices.clean(matcher.group(1));
		String id = SkyBlockPrices.idForName(name);
		Matcher book = CORPSE_BOOK.matcher(name);
		if (book.matches()) {
			// "Enchanted Book (Ice Cold I)" is sold as the enchantment: ENCHANTMENT_ICE_COLD_1
			id = ItemRepo.bookProduct(book.group(1), BookIds.spelled(book.group(1)));
		} else if (id == null) {
			id = name.toUpperCase(Locale.ROOT).replace(' ', '_');
		}
		LEDGER.counted(id, count);
		long[] loot = corpseLoot.computeIfAbsent(id, key -> new long[2]);
		loot[0] += count;
		loot[1] = now + 60_000L;
		if (corpseKind != null) {
			corpseDrops.add(new Drop(id, name, count));
		}
	}

	/** @return the remaining gain after subtracting corpse loot of the item */
	private static long withoutCorpseLoot(String id, long count) {
		long[] loot = corpseLoot.get(id);
		if (loot == null) {
			return count;
		}
		if (System.currentTimeMillis() > loot[1]) {
			corpseLoot.remove(id);
			return count;
		}
		long taken = Math.min(count, loot[0]);
		loot[0] -= taken;
		if (loot[0] <= 0) {
			corpseLoot.remove(id);
		}
		return count - taken;
	}

	/** Notifies all listeners of gained items. */
	static void emit(String id, String name, long count, boolean sacks) {
		count = withoutCorpseLoot(id, count);
		if (count <= 0) {
			return;
		}
		long gained = count;
		for (Listener listener : LISTENERS) {
			// each on its own: one tracker that fails must not keep the gain from the others
			Guard.run("item gain tracker", () -> listener.gained(id, name, gained, sacks));
		}
	}
}
