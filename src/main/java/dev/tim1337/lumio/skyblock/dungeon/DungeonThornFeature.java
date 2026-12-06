/*
 * The F4 and M4 lantern lists, in their order, and the bear's 68-tick rule are adapted from Odin (https://github.com/odtheking/Odin),
 * src/main/kotlin/com/odtheking/odin/: features/impl/boss/SpiritBear.kt.
 *
 * Copyright (c) 2025, odtheking
 *
 * Redistribution and use in source and binary forms, with or without modification, are permitted provided that the following
 * conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the following disclaimer in
 *    the documentation and/or other materials provided with the distribution.
 *
 * 3. Neither the name of the copyright holder nor the names of its contributors may be used to endorse or promote products derived from
 *    this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
 * LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE
 * COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION)
 * HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 *
 * (The BSD 3-Clause License, also in this jar as assets/lumio-skyblock/skyblock/dungeon/LICENSE-odin.txt.) The rest of this file is
 * Lumio: Hypixel SkyBlock's own, under the GNU General Public License, version 3.
 */
package dev.tim1337.lumio.skyblock.dungeon;

import static dev.tim1337.lumio.skyblock.SkyBlockAddon.make;

import dev.tim1337.lumio.api.draw.Canvas;
import dev.tim1337.lumio.api.experimental.draw.HudTheme;
import dev.tim1337.lumio.api.experimental.draw.PanelKit;
import dev.tim1337.lumio.api.experimental.draw.SystemColors;
import dev.tim1337.lumio.api.experimental.draw.TextScale;
import dev.tim1337.lumio.api.experimental.util.FeatureGuard;
import dev.tim1337.lumio.api.experimental.util.ServerTicks;
import dev.tim1337.lumio.api.feature.AddonPanel;
import dev.tim1337.lumio.api.setting.ColorChoice;
import dev.tim1337.lumio.skyblock.SkyBlockFeatures;
import dev.tim1337.lumio.skyblock.hud.PlainFit;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;

/**
 * Thorn (F4, M4): how many spirit mobs are left until the Spirit Bear comes (the lanterns of the arena light up one by one), then the time until it
 * spawns, in server ticks, and the bear outlined (hidden by the world, never through walls). It keeps the id of the old "Boss helpers" module, so
 * its switch, color and place carry over; the old module's Livid part moved to {@link DungeonLividFeature}.
 */
public class DungeonThornFeature extends AddonPanel {
	/** The lanterns of Thorn's arena that light up as spirit mobs die; the last one starts the bear. */
	private static final int[][] F4_LANTERNS = {{-3, 33}, {-9, 31}, {-16, 26}, {-20, 20}, {-23, 13}, {-24, 6}, {-24, 0}, {-22, -7}, {-18, -13}, {-12, -19},
		{-5, -22}, {1, -24}, {8, -24}, {14, -23}, {21, -19}, {27, -14}, {31, -8}, {33, -1}, {34, 5}, {33, 12}, {31, 19}, {27, 25}, {20, 30}, {14, 33},
		{7, 34}};
	private static final int[][] M4_LANTERNS = {{-2, 33}, {-7, 32}, {-13, 28}, {-17, 24}, {-21, 18}, {-23, 13}, {-24, 7}, {-24, 2}, {-23, -4}, {-21, -9},
		{-17, -14}, {-12, -19}, {-6, -22}, {-1, -23}, {5, -24}, {10, -24}, {16, -22}, {21, -19}, {27, -15}, {30, -10}, {32, -5}, {34, 1}, {34, 7}, {33, 12},
		{31, 18}, {28, 23}, {23, 28}, {18, 31}, {12, 33}, {7, 34}};
	private static final int LANTERN_Y = 77;
	private static final int BEAR_SPAWN_TICKS = 68;
	private static final int CHECK_TICKS = 5;
	private static final int FLOOR = 4;
	private static final int WIDTH = 140;
	private static final int PAD = PanelKit.PAD;
	/**
	 * The widest values the row can show, measured for the width of a Plain panel (2026-11-29), so it does not change as the bear's countdown
	 * runs or the panel goes from the lanterns to the bear.
	 */
	private static final String[] WIDEST_VALUES = {"0.00 s", "Alive!", "00 / 00"};

	private final ColorChoice bearColor = add(make().color("bear_color", Component.literal("Spirit Bear color"), SystemColors.ORANGE_RGB), "General");

	private int bearId = -1;
	private int lanternsLit;
	private boolean lastLit;
	/** Server ticks until the bear spawns, 0 when it is there, -1 before. */
	private int bearIn = -1;
	private int ticks;
	private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
	/** What the row needs, for the width of a Plain panel. */
	private final PlainFit fit = new PlainFit();

	public DungeonThornFeature() {
		super("dungeon_boss", "Thorn", "F4: spirit mobs and the Spirit Bear.", false,
			Anchor.CENTER, false, 0f, 60f);
		defaultPlaceOn(Screen.MEDIUM, Anchor.CENTER, false, 0f, 134f);
		defaultPlaceOn(Screen.SMALL, Anchor.CENTER, false, -34f, 60f, 0.8f);
		iconRgb(SystemColors.ORANGE_RGB);
		iconName("paw");
		summary("Spirit mobs and the bear");
		lookIn("Look");
		badge("F4");
		offerNoBackground();
		ServerTicks.listen(() -> {
			if (bearIn > 0) {
				bearIn--;
			}
		});
		Dungeon.listen(new Dungeon.Listener() {
			@Override
			public void left() {
				bearId = -1;
				lanternsLit = 0;
				lastLit = false;
				bearIn = -1;
			}
		});
	}

	/**
	 * The old "Boss helpers" settings: its Thorn switch off turns this module off; its Livid switch and color go to the Livid module. Only while the
	 * old keys are still there; they are not written again.
	 */
	@Override
	public void load(JsonObject json) {
		super.load(json);
		if (json.get("thorn") instanceof JsonPrimitive thorn && thorn.isBoolean() && !thorn.getAsBoolean()) {
			setEnabled(false);
		}
		if (json.has("livid") || json.has("livid_color")) {
			boolean wasOn = json.get("enabled") instanceof JsonPrimitive enabled && enabled.isBoolean() && enabled.getAsBoolean();
			SkyBlockFeatures.DUNGEON_LIVID.takeOver(json, wasOn);
		}
	}

	/** Nothing stays marked once the tick is off ({@link FeatureGuard}). */
	public void clear() {
		bearId = -1;
	}

	/** Watches the arena a few times a second, only in the boss room of F4 and M4. */
	public void tick(Minecraft client) {
		if (++ticks % CHECK_TICKS != 0 || !isEnabled() || !Dungeon.inBoss() || client.level == null || client.player == null || Dungeon.floor() == null
			|| Dungeon.floor().number() != FLOOR) {
			bearId = -1;
			return;
		}
		int[][] lanterns = Dungeon.floor().master() ? M4_LANTERNS : F4_LANTERNS;
		int lit = 0;
		for (int[] lantern : lanterns) {
			at.set(lantern[0], LANTERN_Y, lantern[1]);
			if (client.level.getBlockState(at).is(Blocks.SEA_LANTERN)) {
				lit++;
			}
		}
		lanternsLit = lit;
		int[] last = lanterns[lanterns.length - 1];
		at.set(last[0], LANTERN_Y, last[1]);
		boolean lastNow = client.level.getBlockState(at).is(Blocks.SEA_LANTERN);
		if (lastNow && !lastLit) {
			bearIn = BEAR_SPAWN_TICKS;
		} else if (!lastNow) {
			bearIn = -1;
		}
		lastLit = lastNow;
		bearId = -1;
		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity instanceof Player player && player.getName().getString().equals("Spirit Bear")) {
				bearId = player.getId();
			}
		}
	}

	/** @return whether the entity is outlined now: the Spirit Bear (Lumio's own outline, drawn with it and hidden by the world, never through walls) */
	public boolean glows(Entity entity) {
		return bearId >= 0 && entity.getId() == bearId;
	}

	public int color(Entity entity) {
		return bearColor.get() & 0xFFFFFF;
	}

	private boolean shownNow() {
		return isEnabled() && Dungeon.inBoss() && Dungeon.floor() != null && Dungeon.floor().number() == FLOOR;
	}

	@Override
	public boolean shown(Minecraft client) {
		return shownNow() || simulated();
	}

	@Override
	public boolean inEditorWhenHidden() {
		return true;
	}

	@Override
	public int panelWidth() {
		return fit.width(WIDTH, !hasBackground());
	}

	@Override
	public int panelHeight() {
		return 2 * PAD + 12;
	}

	@Override
	public void drawPanel(Canvas ui, GuiGraphicsExtractor graphics, Minecraft client) {
		int width = panelWidth();
		drawGlass(ui, width, panelHeight(), PanelKit.RADIUS);
		int most = Dungeon.floor() != null && Dungeon.floor().master() ? M4_LANTERNS.length : F4_LANTERNS.length;
		String value;
		int color;
		if (!shownNow()) {
			value = "1.45 s";
			color = SystemColors.YELLOW;
		} else if (bearIn > 0) {
			value = DungeonTime.seconds(bearIn);
			color = SystemColors.YELLOW;
		} else if (bearIn == 0) {
			value = "Alive!";
			color = SystemColors.GREEN;
		} else {
			value = lanternsLit + " / " + most;
			color = 0xFFFF6EC7;
		}
		ui.textAtScaled("Bear", PAD, PAD + 2, TextScale.BODY, HudTheme.secondary());
		TabularText.drawRight(ui, value, width - PAD, PAD + 2, TextScale.BODY, true, color);
		fit.begin();
		float nameRight = PAD + ui.widthScaled("Bear", TextScale.BODY);
		fit.row(nameRight, TabularText.width(ui, value, TextScale.BODY, true));
		for (String widest : WIDEST_VALUES) {
			fit.row(nameRight, TabularText.width(ui, widest, TextScale.BODY, true));
		}
		fit.end();
	}
}
