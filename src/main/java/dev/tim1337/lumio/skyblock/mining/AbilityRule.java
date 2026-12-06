package dev.tim1337.lumio.skyblock.mining;

/**
 * When the pickaxe ability may be shown, for everything that belongs to it (panel, notice, sound): only with a pickaxe, drill or gauntlet in
 * hand, and only on a mining island. The cooldown runs on meanwhile. One that ends while it may not be shown waits, and is announced
 * once when both hold again; using the ability again, another profile or a new connection drops it. Plain, so it is unit tested.
 */
final class AbilityRule {
	private boolean wasReady = true;
	/** Whether this use's end was announced: the counted cooldown and the server's message can both bring it back to ready, a moment apart. */
	private boolean announced;
	/** Whether a cooldown ended that was not announced yet. */
	private boolean waiting;
	/** Whether what ended until the next step is not announced. */
	private boolean forgotten;

	/** @return whether the pickaxe ability is shown with this item in hand, at this place */
	static boolean shows(PickaxeTool held, boolean onMiningIsland) {
		return onMiningIsland && held.usesAbility();
	}

	/** The ability was used: what ended before is no news any more. */
	void used() {
		wasReady = false;
		announced = false;
		waiting = false;
	}

	/** Another profile, or a new connection: a cooldown that ended until now is not announced. One that still runs is, when it ends. */
	void forget() {
		forgotten = true;
	}

	/**
	 * Called once per frame.
	 *
	 * @param ready whether the ability is ready
	 * @param shows {@link #shows} now
	 * @return whether to announce now that it is ready
	 */
	boolean step(boolean ready, boolean shows) {
		if (forgotten) {
			forgotten = false;
			waiting = false;
			wasReady = ready;
		}
		if (!ready) {
			wasReady = false;
			waiting = false;
			return false;
		}
		if (!wasReady) {
			wasReady = true;
			waiting = !announced;
		}
		if (!waiting || !shows) {
			return false;
		}
		waiting = false;
		announced = true;
		return true;
	}
}
