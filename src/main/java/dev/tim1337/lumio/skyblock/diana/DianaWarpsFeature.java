package dev.tim1337.lumio.skyblock.diana;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.util.KeyNames;
import dev.tim1337.lumio.api.feature.AddonFeature;
import dev.tim1337.lumio.api.feature.KeyPlace;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.MultiToggle;
import dev.tim1337.lumio.api.setting.Slider;
import dev.tim1337.lumio.api.setting.Toggle;
import dev.tim1337.lumio.skyblock.SkyBlockAddon;
import dev.tim1337.lumio.skyblock.data.CommandSender;
import dev.tim1337.lumio.skyblock.hud.TitleQueue;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Diana › Warps: one hint toward the current target, the one the line leads to ({@link DianaNextTarget}), when a Hub warp is clearly quicker to it from
 * where the player stands, decided as SBO decides its warp, with its two distances on sliders ({@link WarpHint#choose}, 2026-12-05); none while the target is near, and it does not
 * flicker ({@link SteadyWarpHint}, 2026-12-04). It shows under the target's label ("Warp: Castle · Press R") or as a title "Warp: Castle" with the warp key
 * under it ("Show the hint", 2026-12-01). A warp the look-ahead chose for another target says "next" ("Warp: Wizard · next · Press R", 2026-12-05).
 * The player's own key (unbound at first) sends that one warp, one per press, exactly as long as the hint stands, whichever way it shows. The feature's
 * own switch is its only on/off. Off at first.
 */
public final class DianaWarpsFeature extends AddonFeature {
	static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(SkyBlockAddon.ID, "diana"));

	private static final String WARP = "Warp: ";
	static final String SAVES_KEY = "warp_if_saves";
	static final String DIG_FIRST_KEY = "dig_nearby_first";
	static final String SHOW_KEY = "show_hint";
	/** The warp title's color: the hint's, apart from the rare mobs' and drops' own colors. */
	private static final int TITLE_RGB = SystemColors.TEAL_RGB;
	private static final int KEY_LINE_RGB = 0xE0E0E6;
	private static final String PRESS = "Press ";
	/** A warp for another target than the line's (the look-ahead's, {@link WarpHint.Hint#next}) says so in a word (2026-12-05). */
	private static final String NEXT = "next";
	/** In the key's place while it is unbound: under the title, and short under the label. */
	private static final String UNBOUND = "Set a key to warp";
	private static final String UNBOUND_SHORT = "Set a key";

	/** Where the hint shows. */
	public enum HintPlace {
		/** The second line under the target's label: "Warp: Castle · Press R". */
		GUESS("At the guess"),
		/** A title "Warp: Castle" with the warp key under it, as long as the advice stands (as SBO's warp title). */
		TITLE("As a title");

		private final Component label;

		HintPlace(String label) {
			this.label = Component.literal(label);
		}

		public Component label() {
			return label;
		}
	}

	private final Choice<HintPlace> place = add(make().choice(SHOW_KEY, Component.literal("Show the hint"), HintPlace.GUESS, HintPlace::label,
		Choice.Style.SEGMENTED), "General");
	private final Map<DianaWarps, Toggle> warpSwitches = new EnumMap<>(DianaWarps.class);
	private final MultiToggle warps;
	/** "Warp if it saves" (SBO's "Warp Block Difference"): the walk must be longer than the way from the landing by more. 0 shows Off. */
	private final Slider saves = distance(SAVES_KEY, "Warp if it saves", DianaSettingsMove.SAVES_AT_FIRST);
	/** "Dig nearby first" (SBO's "Don't Warp If Close"): no warp while the target or the landing is this near. 0 shows Off. */
	private final Slider digFirst = distance(DIG_FIRST_KEY, "Dig nearby first", DianaSettingsMove.DIG_FIRST_AT_FIRST);
	private KeyMapping warpKey;
	private final List<WarpHint.Point> usable = new ArrayList<>();
	private final SteadyWarpHint steady = new SteadyWarpHint();
	/** The hint shown now, or null: what the warp key goes by. */
	private WarpHint.Hint hint;
	/** The line under the target's label, made again only when its warp, its "next" or the key changes. */
	private String note = "";
	private String noteWarp;
	private boolean noteNext;
	private String noteKey;
	/** The warp title on screen (or offered), null with none; its key line, made again only when the warp, its "next" or the key changes. */
	private Component title;
	private Component keyLine = Component.empty();
	private String titleWarp;
	private boolean titleNext;
	private String titleKey;

	public DianaWarpsFeature() {
		super(DianaSettingsMove.WARPS, "Warps", "A hint when a warp is quicker", false);
		// its section of the Diana page (2026-12-01, DianaMenu2.png)
		pageGroup(DianaFeature.HUNT_GROUP);
		iconRgb(SystemColors.PURPLE_RGB);
		iconName("portal");
		summary("Warp hint and warp key");
		List<Toggle> warpList = new ArrayList<>();
		for (DianaWarps warp : DianaWarps.values()) {
			Toggle toggle = make().toggle("warp_" + warp.name().toLowerCase(Locale.ROOT), Component.literal(warp.title()), warp.onAtFirst(),
				Toggle.Style.CHECKBOX);
			warpSwitches.put(warp, toggle);
			warpList.add(toggle);
		}
		warps = add(make().multi("warps", Component.literal("Warps to use"), warpList).asChips(), "General");
		// in the order of the sheet: where the hint shows, the warps, then when it shows
		add(saves, "General", "The warp must beat walking by this much");
		add(digFirst, "General", "Burrows this close come before a warp");
		searchWords("warp hint title guess key distance shorter saves dig first close near burrow");
	}

	public void register() {
		// no default key: the player sets one
		warpKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key." + SkyBlockAddon.ID + ".diana_warp", InputConstants.Type.KEYSYM,
			InputConstants.UNKNOWN.getValue(), CATEGORY));
		addKey(warpKey, KeyPlace.WORLD);
	}

	private static Slider distance(String key, String label, int atFirst) {
		return make().slider(key, Component.literal(label), atFirst, 0f, DianaSettingsMove.MOST_BLOCKS, 0).step(DianaSettingsMove.STEP_BLOCKS)
			.unit(" blocks").offAtZero();
	}

	/** @return where the hint shows */
	HintPlace place() {
		return place.get();
	}

	/** @return whether the chain's guess leads the line before every nearer target: "Dig nearby first" at 0 (2026-12-02) */
	boolean guessLeads() {
		return isEnabled() && digFirst.get() <= 0;
	}

	/** @return the hint shown now, or null */
	WarpHint.Hint hint() {
		return hint;
	}

	/** @return how the hint is set, for the debug tools: "Warp if it saves", "Dig nearby first" and where it shows */
	String setting() {
		return Math.round(saves.get()) + "/" + Math.round(digFirst.get()) + " " + place.get();
	}

	/**
	 * The way to the next target ({@link DianaNextTarget}): walking, or a warp of the player's when that is cheaper ({@link WarpHint#way}). While the
	 * feature is off, walking is the only way counted.
	 *
	 * @param targets the shown targets, each {x, z, top y, id}
	 * @param index   the next target's index in them, or -1
	 */
	WarpHint.Pick way(Minecraft client, List<double[]> targets, int index) {
		if (client.player == null) {
			return WarpHint.Pick.NONE;
		}
		return WarpHint.way(usable(), client.player.getX(), client.player.getZ(), targets, index);
	}

	/**
	 * Works out the hint and takes the presses of the warp key: one press sends the hint's warp once, exactly while the hint stands. The hint is a second
	 * line under the target's label ({@link DianaMarkers#hint}), or a title ({@link HintPlace#TITLE}).
	 *
	 * @param guesses       the shown targets, each {x, z, top y, id} (guesses and burrows alike)
	 * @param target        the current target's index in them ({@link DianaNextTarget}, or a shared rare mob's), or -1
	 * @param guessComing   whether the chain's next guess is still coming ({@link WarpHint#shows})
	 * @return whether the warp key sent a warp, an action of the ritual
	 */
	boolean tick(Minecraft client, boolean ritualHere, List<double[]> guesses, int target, boolean guessComing, long now,
		CommandSender sender, DianaMarkers markers) {
		boolean pressed = false;
		while (warpKey != null && warpKey.consumeClick()) {
			pressed = true;
		}
		if (ritualHere && isEnabled() && client.player != null) {
			hint = steady.tick(WarpHint.choose(usable(), client.player.getX(), client.player.getY(), client.player.getZ(), guesses, target, saves.get(),
				digFirst.get()), guesses, guessComing, now);
		} else {
			hint = null;
			steady.clear();
		}
		HintPlace shownAs = place.get();
		String key = hint == null || warpKey == null ? "" : KeyNames.of(warpKey);
		showHint(guesses, markers, shownAs == HintPlace.GUESS ? hint : null, key);
		showTitle(shownAs == HintPlace.TITLE ? hint : null, key);
		boolean warps = pressed && client.gui.screen() == null && keyWarps(hint != null);
		if (pressed) {
			DianaProbe.key(warps ? hint.warp().command() : null, guessComing);
		}
		if (warps) {
			sender.send("warp " + hint.warp().command());
			return true;
		}
		return false;
	}

	/**
	 * Whether a press of the warp key sends the advised warp: as long as the advice stands, whichever way the hint shows, also while another title
	 * (a rare mob's, a drop's) has taken the warp title's place for a moment (rule of 2026-12-01).
	 *
	 * @param advice whether a warp is advised now
	 */
	static boolean keyWarps(boolean advice) {
		return advice;
	}

	/** Puts the hint under the label of its target; made again only when it changes; null takes it away. */
	private void showHint(List<double[]> guesses, DianaMarkers markers, WarpHint.Hint shown, String key) {
		if (shown == null) {
			markers.hint(-1, "");
			return;
		}
		String warp = shown.warp().name();
		if (!warp.equals(noteWarp) || shown.next() != noteNext || !key.equals(noteKey)) {
			noteWarp = warp;
			noteNext = shown.next();
			noteKey = key;
			note = note(warp, noteNext, key);
		}
		markers.hint((int) guesses.get(shown.guess())[3], note);
	}

	/**
	 * The hint as a title, "Warp: Castle" with the warp key under it, as SBO's warp title: it stands as long as the advice does (offered every tick),
	 * gives way to any other title (a rare mob's or a drop's above all) and comes back after it, and fades out when the advice is gone. A warp for the
	 * next target says so in the second line ({@link #keyLine}).
	 */
	private void showTitle(WarpHint.Hint shown, String key) {
		if (shown == null) {
			if (title != null) {
				TitleQueue.endStanding(title, keyLine);
				title = null;
			}
			return;
		}
		String warp = shown.warp().name();
		if (title == null || !warp.equals(titleWarp) || shown.next() != titleNext || !key.equals(titleKey)) {
			// a new warp, "next" or key takes the old title's place at once, without a fade
			titleWarp = warp;
			titleNext = shown.next();
			titleKey = key;
			title = Component.literal(title(warp)).withColor(TITLE_RGB);
			keyLine = Component.literal(keyLine(titleNext, key)).withColor(KEY_LINE_RGB);
		}
		TitleQueue.standing(title, keyLine);
	}

	/**
	 * @param next whether the warp is for another target than the line's ({@link WarpHint.Hint#next})
	 * @return the line under the target's label: "Warp: Castle · Press R", "Warp: Wizard · next · Press R" for the next target, or "Set a key" in the
	 *         key's place while it is unbound (empty); the word stays beside the warp, the key part last as in every form
	 */
	static String note(String warp, boolean next, String key) {
		return WARP + warp + (next ? DianaMarkerPlan.SEPARATOR + NEXT : "") + DianaMarkerPlan.SEPARATOR + (key.isEmpty() ? UNBOUND_SHORT : PRESS + key);
	}

	/** @return the title's large line: "Warp: Castle", the same for the next target, so the longest ("Warp: Dark Auction") still fits the screen */
	static String title(String warp) {
		return WARP + warp;
	}

	/**
	 * @return the title's second line: "Press R", "next · Press R" for a warp for the next target, "Set a key to warp" while the key is unbound (empty).
	 *         The word goes here, not into the large line: "Warp: Dark Auction · next" at the title's size is wider than a 1080p screen at the auto GUI
	 *         scale (2026-12-05).
	 */
	static String keyLine(boolean next, String key) {
		return (next ? NEXT + DianaMarkerPlan.SEPARATOR : "") + (key.isEmpty() ? UNBOUND : PRESS + key);
	}

	/** @return the warps the player has and chose; none while the feature is off */
	private List<WarpHint.Point> usable() {
		usable.clear();
		if (isEnabled()) {
			for (DianaWarps warp : DianaWarps.values()) {
				WarpHint.Point point = warp.point();
				if (point != null && warpSwitches.get(warp).get()) {
					usable.add(point);
				}
			}
		}
		return usable;
	}
}
