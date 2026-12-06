package dev.tim1337.lumio.skyblock.dungeon.waypoints;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.experimental.waypoint.WaypointStyle;
import dev.tim1337.lumio.api.setting.AddonSetting;
import dev.tim1337.lumio.api.setting.Slider;
import dev.tim1337.lumio.api.setting.Toggle;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * The look of the dungeon waypoints: the general one of Waypoints › All waypoints while "Use the general look" is on (as it is at first), or their
 * own, the same four rows (label size and background, strength, how far points show). Everything else is fixed at the look dungeon points always
 * had by default: a box with its outline, no beam, labels without the distance, smaller far away, with their shadow, fading when close. Before
 * 2026-11-30 the own look had fifteen rows; the rest are not read again.
 */
final class DungeonLook {
	static final String GROUP = "Look";
	static final String STRENGTH_KEY = "look_strength";
	static final String OLD_FILL_KEY = "look_fill";
	static final String OLD_BEAM_STRENGTH_KEY = "look_beam_strength";
	private static final float PERCENT = 100f;

	private final Toggle useGeneral = make().toggle("use_general_look", Component.literal("Use the general look"), true);
	private final Slider textSize = make().slider("look_text_size", Component.literal("Label size"), PERCENT, 50f, 200f, 0).unit("%");
	private final Toggle textBackground = make().toggle("look_text_background", Component.literal("Label background"), false);
	private final Slider strength = make().slider(STRENGTH_KEY, Component.literal("Strength"), PERCENT, 0f, 200f, 0).unit("%");
	private final Slider maxDistance = make().slider("look_max_distance", Component.literal("Max distance"), 0f, 0f, 512f, 0).unit(" blocks").offAtZero("Any");

	private WaypointStyle style = WaypointStyle.DEFAULT;
	private boolean distance;

	DungeonLook() {
		useGeneral.setDescription("Off: the look below");
		strength.setDescription("Fill and beam");
		for (AddonSetting<?> setting : own()) {
			setting.visibleWhen(() -> !useGeneral.get());
		}
	}

	private List<AddonSetting<?>> own() {
		return List.of(textSize, textBackground, strength, maxDistance);
	}

	/** @return the group's settings, in the order they show: the switch, then the dungeon waypoints' own look */
	List<AddonSetting<?>> settings() {
		List<AddonSetting<?>> all = new java.util.ArrayList<>();
		all.add(useGeneral);
		all.addAll(own());
		return all;
	}

	/** Takes the look as it is set now; called once a tick, so drawing reads finished values. */
	void refresh() {
		boolean general = useGeneral.get();
		WaypointStyle own = general ? null : ownStyle(textSize.get() / PERCENT, textBackground.get(), strength.get() / PERCENT, Math.round(maxDistance.get()));
		style = WaypointStyle.pick(general, WaypointStyle.general(), own);
		distance = showsDistance(general, style);
	}

	/** @return the own look of these four values; the rest is the look dungeon points had by their own look's defaults */
	static WaypointStyle ownStyle(float textSize, boolean textBackground, float strength, int maxDistance) {
		WaypointStyle fixed = WaypointStyle.DEFAULT;
		return new WaypointStyle(textSize, fixed.textScaling(), fixed.showName(), false, fixed.textShadow(), textBackground, fixed.marker(),
			fixed.lineWidth(), strength, fixed.beam(), fixed.beamHeight(), strength, fixed.fadeNear(), maxDistance, fixed.iconSize());
	}

	/** @return the look the dungeon waypoints draw by */
	WaypointStyle style() {
		return style;
	}

	/** @return whether the labels have the distance */
	boolean distance() {
		return distance;
	}

	/** @return whether dungeon labels have the distance: never with the general look (they never had one), with their own look where it says so */
	static boolean showsDistance(boolean useGeneral, WaypointStyle style) {
		return !useGeneral && style.showDistance();
	}

	/**
	 * Moves a config of before 2026-11-30 on, before it is read: the fill and the beam strength of the own look became one Strength, which takes the
	 * fill where the player changed it, else the beam's; at their defaults nothing is left behind. Never fails on a broken value.
	 */
	static void migrate(JsonObject json) {
		if (json == null || json.has(STRENGTH_KEY)) {
			return;
		}
		float fill = percent(json.get(OLD_FILL_KEY));
		float chosen = fill != PERCENT ? fill : percent(json.get(OLD_BEAM_STRENGTH_KEY));
		if (chosen != PERCENT) {
			json.addProperty(STRENGTH_KEY, chosen);
		}
	}

	private static float percent(JsonElement element) {
		if (element instanceof JsonPrimitive primitive && primitive.isNumber()) {
			float value = primitive.getAsFloat();
			return Float.isFinite(value) ? value : PERCENT;
		}
		return PERCENT;
	}
}
