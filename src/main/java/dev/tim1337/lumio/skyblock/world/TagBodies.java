package dev.tim1337.lumio.skyblock.world;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectIterator;

import java.util.List;

/**
 * Pairs floating name tags (the armor stands that carry a mob's name) with the mob under each, and keeps each pair from one pass to the next: a kept
 * pair costs a distance check, and only a tag without a mob is searched for, so a new mob is paired in the pass after its tag shows. A tag whose mob
 * died or went is spent: while it lingers it never pairs again, so an outline can never move from a dead mob onto a neighbor under the same tag (a
 * pairing for mobs the server sends anew may let a tag whose mob went alive pair again, {@link #pairAgainWhenRemoved}).
 * Generic over the entity type, so it is tested without the game; one pass is {@link #begin()}, a {@link #bodyOf} per tag, {@link #end()}.
 */
public final class TagBodies<E> {
	/** What the pairing reads of an entity. */
	public interface Reader<E> {
		int id(E entity);

		double x(E entity);

		double y(E entity);

		double z(E entity);

		/** @return whether the entity is there and living: not removed, and for a mob no health of zero and no death animation */
		boolean living(E entity);

		/**
		 * @return for a mob that is no longer living: whether it died (health zero, death animation) rather than only went from the client's world with
		 *         its health left. Asked only by a pairing that pairs again after a removal ({@link TagBodies#pairAgainWhenRemoved}); dead at first.
		 */
		default boolean died(E entity) {
			return true;
		}
	}

	/** The mobs that may stand under a tag: near it, no armor stand and not the player; living or not. */
	public interface Finder<E> {
		List<E> near(E tag, double across, double below);
	}

	/** Told when a pair is made or ends; for the probes. */
	public interface Listener<E> {
		void paired(E tag, E body);

		void spent(E tag, E body);

		/** The tag's mob went from the client's world alive, and the tag looks for its mob again ({@link TagBodies#pairAgainWhenRemoved}). */
		default void left(E tag, E body) {
		}
	}

	/** How far beside its tag a new mob may stand (its middle; a block beside the tag plus half a mob), and how far under it its feet may be, in blocks. */
	public static final double ACROSS_BLOCKS = 1.25;
	public static final double BELOW_BLOCKS = 3.5;
	/** A kept mob may stray this much farther before it is looked for anew: the tag follows its mob a moment late. */
	static final double KEEP_SLACK_BLOCKS = 0.75;
	/** Spent tags kept at most; past it they are forgotten, a whole pass's worth of dead mobs is far less. */
	static final int MOST_SPENT = 1024;

	private final Reader<E> reader;
	private final Int2ObjectOpenHashMap<E> bodyByTag = new Int2ObjectOpenHashMap<>();
	private final Int2IntOpenHashMap tagByBody = new Int2IntOpenHashMap();
	/** Tags whose mob died or went, with the tag, until the tag itself goes. */
	private final Int2ObjectOpenHashMap<E> spent = new Int2ObjectOpenHashMap<>();
	private final IntOpenHashSet asked = new IntOpenHashSet();
	private Listener<E> listener;
	private int searches;
	/** Whether a mob that went alive (removed, its health left) leaves its tag free to pair again, rather than spent. */
	private boolean pairAgainWhenRemoved;

	public TagBodies(Reader<E> reader) {
		this.reader = reader;
		tagByBody.defaultReturnValue(Integer.MIN_VALUE);
	}

	/**
	 * A mob that goes from the client's world alive (removed, with its health left) does not spend its tag: the tag looks for its mob again, as the
	 * server may send a new entity in its place under the same tag (Hypixel's Diana mobs that are players, 2026-12-01). A mob that dies still spends its
	 * tag. Not for the dungeon's mobs, whose removed bodies must never pass their outline on to a neighbor.
	 *
	 * @return this pairing
	 */
	public TagBodies<E> pairAgainWhenRemoved() {
		pairAgainWhenRemoved = true;
		return this;
	}

	/** Tells a listener of every pair made and ended, or none with null. */
	public void listen(Listener<E> listener) {
		this.listener = listener;
	}

	/** A pass begins: the pairs of tags not asked for in it end with it. */
	public void begin() {
		asked.clear();
	}

	/**
	 * @return the living mob under the tag: the one kept from before while it still stands under it, else the nearest living one under it that no other
	 *         tag has; null when there is none, or when the tag is spent (its mob died or went)
	 */
	public E bodyOf(E tag, Finder<E> finder) {
		int tagId = reader.id(tag);
		asked.add(tagId);
		if (spent.containsKey(tagId)) {
			return null;
		}
		E kept = bodyByTag.get(tagId);
		if (kept != null) {
			if (!reader.living(kept)) {
				if (!pairAgainWhenRemoved || reader.died(kept)) {
					spend(tagId, tag, kept);
					return null;
				}
				// it went alive: its place under the tag is free for the entity the server sends in its stead
				unpair(tagId, kept);
				if (listener != null) {
					listener.left(tag, kept);
				}
			} else if (under(tag, kept, ACROSS_BLOCKS + KEEP_SLACK_BLOCKS, BELOW_BLOCKS + KEEP_SLACK_BLOCKS)) {
				return kept;
			} else {
				unpair(tagId, kept);
			}
		}
		searches++;
		E best = null;
		double bestSq = Double.MAX_VALUE;
		for (E body : finder.near(tag, ACROSS_BLOCKS, BELOW_BLOCKS)) {
			if (!reader.living(body) || !under(tag, body, ACROSS_BLOCKS, BELOW_BLOCKS)) {
				continue;
			}
			int owner = tagByBody.get(reader.id(body));
			if (owner != Integer.MIN_VALUE && owner != tagId) {
				continue;
			}
			double dx = reader.x(body) - reader.x(tag);
			double dy = reader.y(body) - reader.y(tag);
			double dz = reader.z(body) - reader.z(tag);
			double distanceSq = dx * dx + dy * dy + dz * dz;
			if (distanceSq < bestSq) {
				bestSq = distanceSq;
				best = body;
			}
		}
		if (best != null) {
			bodyByTag.put(tagId, best);
			tagByBody.put(reader.id(best), tagId);
			if (listener != null) {
				listener.paired(tag, best);
			}
		}
		return best;
	}

	/** The pass ends: the pairs of the tags not asked for end (the tag went, lost its mark or left the area), and spent tags that went are forgotten. */
	public void end() {
		ObjectIterator<Int2ObjectMap.Entry<E>> pairs = bodyByTag.int2ObjectEntrySet().fastIterator();
		while (pairs.hasNext()) {
			Int2ObjectMap.Entry<E> pair = pairs.next();
			if (!asked.contains(pair.getIntKey())) {
				tagByBody.remove(reader.id(pair.getValue()));
				pairs.remove();
			}
		}
		if (spent.size() > MOST_SPENT) {
			spent.clear();
			return;
		}
		ObjectIterator<Int2ObjectMap.Entry<E>> gone = spent.int2ObjectEntrySet().fastIterator();
		while (gone.hasNext()) {
			if (!reader.living(gone.next().getValue())) {
				gone.remove();
			}
		}
	}

	/** Forgets every pair and spent tag: a new world, or the feature off. */
	public void clear() {
		bodyByTag.clear();
		tagByBody.clear();
		spent.clear();
		asked.clear();
	}

	/** @return the pairs now */
	public int pairs() {
		return bodyByTag.size();
	}

	/** @return whether a tag is spent: its mob died or went */
	public boolean spent(int tagId) {
		return spent.containsKey(tagId);
	}

	/** @return how many searches for a tag's mob were made so far; a kept pair needs none */
	public int searches() {
		return searches;
	}

	private void spend(int tagId, E tag, E body) {
		unpair(tagId, body);
		spent.put(tagId, tag);
		if (listener != null) {
			listener.spent(tag, body);
		}
	}

	private void unpair(int tagId, E body) {
		bodyByTag.remove(tagId);
		tagByBody.remove(reader.id(body));
	}

	/** @return whether a mob stands under a tag: its feet at most this far beside it and this far below it, never above it */
	private boolean under(E tag, E body, double across, double below) {
		double drop = reader.y(tag) - reader.y(body);
		return drop >= 0.0 && drop <= below && Math.abs(reader.x(body) - reader.x(tag)) <= across && Math.abs(reader.z(body) - reader.z(tag)) <= across;
	}
}
