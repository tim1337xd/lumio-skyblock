package dev.tim1337.lumio.skyblock.hud;

import dev.tim1337.lumio.api.experimental.debug.DebugHooks;
import dev.tim1337.lumio.skyblock.SkyBlockDebug;
import dev.tim1337.lumio.skyblock.mixin.accessor.HudTitleAccess;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * The one place Lumio's on-screen titles go through (dungeon alerts, fishing alerts, drop alerts, timers), drawn by the game's own title
 * rendering. One title at a time, in the order of {@link TitleOrder}: a title never takes the place of another of ours that still shows,
 * except an urgent one or one of a higher rank, and never one of a higher rank than its own. A title the server sends is the game's own and shows as the game decides.
 */
public final class TitleQueue {
	private static final int MILLIS_PER_TICK = 50;
	private static final int FADE_TICKS = 3;
	/** A standing hint shows this long when offered once, and is renewed when no more than this is left (before its fade-out begins). */
	private static final long STANDING_MILLIS = 1_000;
	private static final long STANDING_RENEW_MILLIS = (FADE_TICKS + 2) * MILLIS_PER_TICK;

	/** A title as the game shows it: the two lines, the fades around its stay, and whether it keeps its whole time ({@link TitleKeep}). */
	private record Title(Component title, Component subtitle, int fadeIn, int fadeOut, boolean kept, TitleEffects.Look look) {
	}

	private static final TitleOrder<Title> ORDER = new TitleOrder<>();
	/** The lowest rank whose title keeps its whole time against the server's times and clear packets: the rare Diana mobs'. */
	private static final TitleOrder.Rank KEPT_FROM = TitleOrder.Rank.SHARED_RARE_MOB;
	/** The title of ours that shows now and keeps its time, and until when; null while none does. */
	private static Title kept;
	private static long keptUntil;
	/** The title line of ours put on screen last, to tell it from one the server sent. */
	private static Component lastPut;

	private TitleQueue() {
	}

	/** A title with the usual short fades, for this long in all. */
	public static void show(Component title, Component subtitle, long millis, boolean urgent) {
		show(title, subtitle, FADE_TICKS, Math.max(1, Math.round(millis / (float) MILLIS_PER_TICK) - 2 * FADE_TICKS), FADE_TICKS, urgent);
	}

	/**
	 * A title with its own times, in ticks.
	 *
	 * @param urgent whether it is about this very moment and shows at once; otherwise it waits while another of Lumio's titles shows
	 */
	public static void show(Component title, Component subtitle, int fadeIn, int stay, int fadeOut, boolean urgent) {
		show(title, subtitle, fadeIn, stay, fadeOut, urgent, TitleOrder.Rank.NORMAL, null);
	}

	/**
	 * A title of a rank of its own, which a later title of a lower rank never takes the place of ({@link TitleOrder.Rank}).
	 */
	public static void show(Component title, Component subtitle, long millis, boolean urgent, TitleOrder.Rank rank) {
		show(title, subtitle, millis, urgent, rank, null);
	}

	/**
	 * A title of a rank of its own whose name is lit by an effect ({@link TitleEffects}), while the menu's animations are on.
	 *
	 * @param look the effect on its name, or null for none
	 */
	public static void show(Component title, Component subtitle, long millis, boolean urgent, TitleOrder.Rank rank, TitleEffects.Look look) {
		show(title, subtitle, FADE_TICKS, Math.max(1, Math.round(millis / (float) MILLIS_PER_TICK) - 2 * FADE_TICKS), FADE_TICKS, urgent, rank, look);
	}

	private static void show(Component title, Component subtitle, int fadeIn, int stay, int fadeOut, boolean urgent, TitleOrder.Rank rank,
		TitleEffects.Look look) {
		long millis = (long) (fadeIn + stay + fadeOut) * MILLIS_PER_TICK;
		put(ORDER.offer(new Title(title, subtitle, fadeIn, fadeOut, rank.compareTo(KEPT_FROM) >= 0, look), millis, urgent, rank, System.currentTimeMillis()));
	}

	/**
	 * A hint title that stands as long as its advice (the Diana warp title, of {@link TitleOrder.Rank#HINT}, 2026-12-01, as SBO's): call it every
	 * tick while the advice stands. It shows while no other of Lumio's titles shows or waits and the server's own title has the screen, and stays
	 * without flicker by being renewed shortly before its time is up; any other title takes its place at once, and it comes back once that one is
	 * over.
	 *
	 * @return whether it shows now
	 */
	public static boolean standing(Component title, Component subtitle) {
		long now = System.currentTimeMillis();
		Title hint = hint(title, subtitle);
		boolean onScreen = onScreen(title);
		if (ORDER.shows(hint, now) && onScreen && ORDER.left(now) > STANDING_RENEW_MILLIS) {
			return true;
		}
		if (!onScreen && serverTitleShows() || fadingOut()) {
			return false;
		}
		// it fades in only where no hint showed: renewed, or after another hint, it stays at full strength
		int fadeIn = ORDER.hintShows(now) && onScreenHint() ? 0 : FADE_TICKS;
		TitleOrder.Showing<Title> showing = ORDER.standing(hint, STANDING_MILLIS, now);
		if (showing == null) {
			return false;
		}
		kept = null;
		show(hint, fadeIn, showing.millis());
		return true;
	}

	/** The advice of a standing hint is gone: it fades out at once, when it still shows. */
	public static void endStanding(Component title, Component subtitle) {
		long now = System.currentTimeMillis();
		if (ORDER.end(hint(title, subtitle), (long) FADE_TICKS * MILLIS_PER_TICK, now) && onScreen(title)) {
			Minecraft client = Minecraft.getInstance();
			client.gui.hud.setTimes(0, 0, FADE_TICKS);
			client.gui.hud.setTitle(title);
		}
	}

	/** What a title was about is gone: it fades out at once when it shows, and does not come when it still waits. Told by the very text it was shown with. */
	public static void withdraw(Component title) {
		ORDER.withdraw(each -> each.title() == title);
		long now = System.currentTimeMillis();
		Title showing = ORDER.showing(now);
		if (showing == null || showing.title() != title) {
			return;
		}
		kept = null;
		if (ORDER.end(showing, (long) FADE_TICKS * MILLIS_PER_TICK, now) && onScreen(title)) {
			Minecraft client = Minecraft.getInstance();
			client.gui.hud.setTimes(0, 0, FADE_TICKS);
			client.gui.hud.setTitle(title);
		}
	}

	/** @return whether this standing hint is the title on screen now: ours to show, and not covered by a title the server sent */
	public static boolean shows(Component title, Component subtitle) {
		return ORDER.shows(hint(title, subtitle), System.currentTimeMillis()) && onScreen(title);
	}

	private static Title hint(Component title, Component subtitle) {
		return new Title(title, subtitle, FADE_TICKS, FADE_TICKS, false, null);
	}

	/** @return whether the game's title slot holds this very title, with time left */
	private static boolean onScreen(Component title) {
		HudTitleAccess slot = (HudTitleAccess) Minecraft.getInstance().gui.hud;
		return slot.evskyblock$title() == title && slot.evskyblock$titleTime() > 0;
	}

	/** @return whether the slot holds the hint put last, so a renewed or changed hint needs no fade in */
	private static boolean onScreenHint() {
		HudTitleAccess slot = (HudTitleAccess) Minecraft.getInstance().gui.hud;
		return slot.evskyblock$title() != null && slot.evskyblock$title() == lastPut && slot.evskyblock$titleTime() > 0;
	}

	/**
	 * @return whether the title of ours in the slot is in its fade out: what waits for its turn, and a standing hint, let these few ticks pass, so the
	 *         title goes in one smooth step (2026-12-02); only an urgent or a higher title takes its place at once
	 */
	private static boolean fadingOut() {
		HudTitleAccess slot = (HudTitleAccess) Minecraft.getInstance().gui.hud;
		int ticks = slot.evskyblock$titleTime();
		return slot.evskyblock$title() != null && slot.evskyblock$title() == lastPut && ticks > 0 && ticks <= slot.evskyblock$titleFadeOutTime();
	}

	/**
	 * @return whether a title the server sent shows now (one that is not the last of ours): a hint waits for it to end, as SBO's warp title waits
	 *         for any other title, and never writes over it
	 */
	private static boolean serverTitleShows() {
		HudTitleAccess slot = (HudTitleAccess) Minecraft.getInstance().gui.hud;
		Component shown = slot.evskyblock$title();
		return shown != null && shown != lastPut && slot.evskyblock$titleTime() > 0 && !shown.getString().isEmpty();
	}

	/** Once per client tick: the next waiting title, when its turn has come; a kept title the server cut short shows again. */
	public static void tick(Minecraft client) {
		if (client.level == null) {
			ORDER.clear();
			kept = null;
			TitleEffects.clear();
			return;
		}
		long now = System.currentTimeMillis();
		if (ORDER.waiting() > 0 && !fadingOut()) {
			put(ORDER.next(now));
		}
		keep(client, now);
	}

	private static void put(TitleOrder.Showing<Title> showing) {
		if (showing == null) {
			return;
		}
		Title title = showing.title();
		kept = title.kept() ? title : null;
		keptUntil = System.currentTimeMillis() + showing.millis();
		TitleEffects.shown(title.title(), title.look(), System.currentTimeMillis());
		show(title, title.fadeIn(), showing.millis());
	}

	private static void show(Title title, int fadeIn, long millis) {
		Minecraft client = Minecraft.getInstance();
		int stay = Math.max(1, Math.round(millis / (float) MILLIS_PER_TICK) - fadeIn - title.fadeOut());
		client.gui.hud.setTimes(fadeIn, stay, title.fadeOut());
		lastPut = title.title();
		client.gui.hud.setTitle(title.title());
		client.gui.hud.setSubtitle(title.subtitle());
	}

	/**
	 * A rare mob's title keeps its whole time: the server's times packet sets the time of whatever title shows (a "0 0 0" ends ours at once) and its
	 * clear packet empties the slot; then ours shows again, without its fade in, for what is left, unless it is in its fade out already. A title the server sends gives way to nothing:
	 * ours is dropped (2026-12-01: "no spawn title" for the Inquisitor, whose dig line was read and its title put on screen).
	 */
	private static void keep(Minecraft client, long now) {
		if (kept == null) {
			return;
		}
		long left = keptUntil - now;
		if (left <= 0) {
			kept = null;
			return;
		}
		HudTitleAccess slot = (HudTitleAccess) client.gui.hud;
		Component shown = slot.evskyblock$title();
		int ticks = slot.evskyblock$titleTime();
		switch (TitleKeep.decide(shown == kept.title(), shown == null || ticks <= 0, ticks, left, (long) kept.fadeOut() * MILLIS_PER_TICK)) {
			case RESTORE -> {
				if (DebugHooks.ACTIVE) {
					DebugHooks.log(SkyBlockDebug.SKYBLOCK, "Title \"{}\" cut short ({} ticks left in the game, {} ms ours): shown again", kept.title().getString(),
						shown == null ? 0 : ticks, left);
				}
				TitleEffects.shownAgain();
				show(kept, 0, left);
			}
			case GIVE_UP -> {
				if (DebugHooks.ACTIVE) {
					DebugHooks.log(SkyBlockDebug.SKYBLOCK, "Title \"{}\" gave way to \"{}\"", kept.title().getString(), shown.getString());
				}
				kept = null;
			}
			case NOTHING -> {
			}
		}
	}
}
