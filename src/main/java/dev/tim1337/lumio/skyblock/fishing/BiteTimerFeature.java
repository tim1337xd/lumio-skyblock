package dev.tim1337.lumio.skyblock.fishing;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.BoldText;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.util.TextColors;
import dev.tim1337.lumio.api.feature.AddonPanel;
import dev.tim1337.lumio.api.setting.Choice;
import dev.tim1337.lumio.api.setting.Toggle;
import dev.tim1337.lumio.skyblock.data.SkyBlock;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.FishingHook;

/**
 * Bite timer (Fishing): the countdown the game shows next to the player's own bobber until a fish bites, and its "!!!" when one does, large on the
 * screen. Only that text of the game, read from the name tag at the player's own bobber (kept from when it first stands there until it goes or the player reels in); nothing is predicted. The bite
 * changes its color and pops once; a sound on the bite and hiding the text at the bobber are the player's choice.
 */
public class BiteTimerFeature extends AddonPanel {
	/** The pop of a bite: how long, and how much larger at its start. */
	private static final long POP_MILLIS = 250L;
	private static final float POP = 0.35f;
	private static final float PITCH = 1.6f;
	private static final float VOLUME = 0.8f;
	private static final int HEIGHT_PAD = 6;
	private static final String SAMPLE = "1.5";
	/** The game's text is hidden only while the timer was drawn this recently. */
	private static final long DRAWN_MILLIS = 300L;

	/** How large the text is. */
	public enum Size {
		SMALL("Small", 1.5f), NORMAL("Normal", 2f), LARGE("Large", 3f), HUGE("Huge", 4.5f);

		final String label;
		final float scale;

		Size(String label, float scale) {
			this.label = label;
			this.scale = scale;
		}
	}

	private final Choice<Size> size = add(make().choice("size", Component.literal("Size"), Size.NORMAL, value -> Component.literal(value.label), Choice.Style.SEGMENTED),
		"General");
	private final Toggle sound = add(make().toggle("sound", Component.literal("Sound on bite"), false), "General");
	private final Toggle hideAtBobber = add(make().toggle("hide_at_bobber", Component.literal("Hide the text at the bobber"), false), "General");

	/** The game's text at the bobber now, or null; its name tag; and when the last bite began. */
	private String text;
	private int tagId = -1;
	private boolean bitten;
	private long bitAt;
	/** When the timer was last drawn on the screen (not as the HUD editor's sample), and whether it ever was in this game. */
	private long drawnAt;
	private boolean everDrawn;
	/** How wide the text was when last drawn, without the pop; 0 before the first time. */
	private float textWidth;

	public BiteTimerFeature() {
		super("bite_timer", "Bite timer", "The bite countdown, large on screen.", false, Anchor.CENTER, false, 0f, 40f);
		iconRgb(SystemColors.BLUE_RGB);
		iconName("timer");
		summary("The bite countdown, large");
		offerNoBackground();
		lookIn("Look");
	}

	/** Called every tick: the text of the stand kept as the player's own timer, or the one that has come at the bobber. */
	public void tick(Minecraft client) {
		FishingHook hook = client.player == null || !isEnabled() || !SkyBlock.allowed() ? null : client.player.fishing;
		ArmorStand stand = hook == null ? null : kept(client);
		if (hook == null) {
			// reeled in, the feature off or no SkyBlock: nothing is kept
			tagId = -1;
		} else if (stand == null) {
			stand = find(client, hook);
		}
		String found = stand == null ? null : textOf(stand);
		boolean bite = found != null && BiteTag.BITE.equals(found);
		if (bite && !bitten) {
			bitAt = System.currentTimeMillis();
			if (sound.get()) {
				FishingAlertsFeature.Sound.PLING.play(client, PITCH, VOLUME);
			}
		}
		bitten = bite;
		text = found;
	}

	/** @return the stand kept as the timer while it is still in the world, else null (and nothing is kept) */
	private ArmorStand kept(Minecraft client) {
		if (tagId < 0 || client.level == null) {
			return null;
		}
		Entity entity = client.level.getEntity(tagId);
		if (entity instanceof ArmorStand stand && !stand.isRemoved()) {
			return stand;
		}
		tagId = -1;
		return null;
	}

	/**
	 * @return the countdown or bite text standing right at the player's own bobber, now kept as the timer until it goes or the player reels in (no
	 *         check of distance or water after that: in lava the bobber's liquid flag flickers, and in a lag the stand and the bobber drift apart for a
	 *         moment, 2026-11-28); null when there is none
	 */
	private ArmorStand find(Minecraft client, FishingHook hook) {
		if (client.level == null) {
			return null;
		}
		ArmorStand best = null;
		double bestDistance = Double.MAX_VALUE;
		for (Entity entity : client.level.getEntities(hook, hook.getBoundingBox().inflate(BiteTag.ACROSS, BiteTag.BELOW, BiteTag.ACROSS))) {
			if (entity instanceof ArmorStand stand && atOwnBobber(stand, hook)) {
				double distance = stand.distanceToSqr(hook);
				if (distance < bestDistance) {
					bestDistance = distance;
					best = stand;
				}
			}
		}
		if (best != null) {
			tagId = best.getId();
		}
		return best;
	}

	/** @return whether a stand shows the countdown or the bite right at this bobber */
	private static boolean atOwnBobber(ArmorStand stand, FishingHook hook) {
		String name = textOf(stand);
		return name != null && BiteTag.atBobber(stand.getX() - hook.getX(), stand.getY() - hook.getY(), stand.getZ() - hook.getZ());
	}

	/** @return a stand's countdown or bite text, or null when it shows something else */
	private static String textOf(ArmorStand stand) {
		if (!stand.hasCustomName()) {
			return null;
		}
		String name = TextColors.noColors(stand.getCustomName().getString()).strip();
		return BiteTag.isBiteText(name) ? name : null;
	}

	/**
	 * Asked when the game draws a stand's name, every frame: whether it is the game's text at the player's own bobber and the timer shows it instead.
	 * A new stand at the bobber with the countdown or the bite is kept from its first frame, before the next tick; another player's timer or any
	 * other text never is. Only while the timer is really drawn: if it is not (moved off, the HUD hidden, a screen over it), the game's text stays.
	 */
	public boolean hidesTag(Entity entity) {
		if (!hideAtBobber.get() || !isEnabled() || !(entity instanceof ArmorStand stand)) {
			return false;
		}
		if (stand.getId() != tagId) {
			Minecraft client = Minecraft.getInstance();
			FishingHook hook = client.player == null ? null : client.player.fishing;
			if (tagId >= 0 || hook == null || !atOwnBobber(stand, hook)) {
				return false;
			}
			tagId = stand.getId();
		}
		return textOf(stand) != null && timerDrawn();
	}

	/** @return whether the timer was drawn a moment ago, or has been drawn before and its text has only just come */
	private boolean timerDrawn() {
		long now = System.currentTimeMillis();
		return now - drawnAt <= DRAWN_MILLIS || everDrawn && text == null;
	}

	@Override
	public boolean shown(Minecraft client) {
		return text != null;
	}

	@Override
	public int panelWidth() {
		// only the canvas knows the font drawn: its width from the last frame, before the first one the game's font for a frame
		float width = textWidth > 0f ? textWidth : Minecraft.getInstance().font.width(text == null ? SAMPLE : text) * size.get().scale;
		return Math.round(width) + 2 * PanelKit.PAD;
	}

	@Override
	public int panelHeight() {
		return Math.round(Minecraft.getInstance().font.lineHeight * size.get().scale) + HEIGHT_PAD;
	}

	@Override
	public void drawPanel(Canvas ui, GuiGraphicsExtractor graphics, Minecraft client) {
		String shown = text == null ? SAMPLE : text;
		float scale = size.get().scale;
		int color = HudTheme.text();
		if (bitten) {
			// the bite: its own color, and one short pop
			float t = Math.min(1f, (System.currentTimeMillis() - bitAt) / (float) POP_MILLIS);
			scale *= 1f + POP * (1f - t) * (1f - t);
			color = 0xFF000000 | SystemColors.RED_RGB;
		}
		if (text != null && !simulated()) {
			drawnAt = System.currentTimeMillis();
			everDrawn = true;
		}
		drawGlass(ui, panelWidth(), panelHeight(), PanelKit.RADIUS);
		float width = BoldText.width(ui, shown, scale, color);
		float height = client.font.lineHeight * scale;
		ui.textAtScaledBold(shown, (panelWidth() - width) / 2f, (panelHeight() - height) / 2f + 1f, scale, color);
		textWidth = BoldText.width(ui, shown, size.get().scale, color);
	}
}
