package dev.tim1337.lumio.skyblock.diana;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import java.util.function.Consumer;

/**
 * The deaths of the ritual's rare mobs near the player, for the loot share counters ({@link LootShareRule}): a rare mob's name tag that reads no health
 * left ("Minos Inquisitor 0/80M❤", the recording of 2026-12-01, 19:04:02) is its death, once per tag. Read from the name tags the client has, a few
 * times a second, within SBO's reach; nothing is drawn or sent.
 */
final class RareMobDeaths {
	/** How often the tags are read, in ticks. */
	private static final int SCAN_TICKS = 2;

	/** The tags that read dead at the last look and at this one: a tag is one death, however long it stays at 0. */
	private IntOpenHashSet deadBefore = new IntOpenHashSet();
	private IntOpenHashSet deadNow = new IntOpenHashSet();
	private int ticks;

	/** Every tick while Diana is active: each rare mob that died since the last look goes to {@code died}. */
	void tick(Minecraft client, Consumer<DianaMob> died) {
		if (++ticks % SCAN_TICKS != 0 || client.level == null || client.player == null) {
			return;
		}
		deadNow.clear();
		double reachSq = LootShareRule.DEATH_REACH * LootShareRule.DEATH_REACH;
		for (Entity tag : client.level.entitiesForRendering()) {
			if (!tag.hasCustomName() || tag.distanceToSqr(client.player) > reachSq) {
				continue;
			}
			String text = tag.getCustomName().getString();
			DianaMob mob = DianaMob.rareInTag(text);
			if (mob == null || !LootShareRule.deadTag(text)) {
				continue;
			}
			deadNow.add(tag.getId());
			if (!deadBefore.contains(tag.getId())) {
				died.accept(mob);
			}
		}
		IntOpenHashSet swap = deadBefore;
		deadBefore = deadNow;
		deadNow = swap;
	}

	void clear() {
		deadBefore.clear();
		deadNow.clear();
	}
}
