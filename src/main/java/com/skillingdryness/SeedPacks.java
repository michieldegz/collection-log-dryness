package com.skillingdryness;

/**
 * One roll per seed pack. RuneLite's Loot Tracker reports a "Seed pack" event for every Take, and each Take gives one of
 * the pack's 6 to 10 rewards (wiki Seed pack: "The player may keep taking seeds until all seeds have been removed");
 * Take-all empties it in one event. The pack leaves the inventory with its last reward, and that inventory change can
 * be seen just before or just after the event it belongs to.
 */
final class SeedPacks
{
	/** LootTrackerPlugin SEEDPACK_EVENT. */
	static final String EVENT = "Seed pack";

	/** A reward was taken from a pack that is still in the inventory. */
	private boolean open;
	private int goneTick = -1;
	/** Whether the pack that left on {@link #goneTick} was counted already. */
	private boolean goneCounted;

	void clear()
	{
		open = false;
		goneTick = -1;
	}

	/** A "Seed pack" event: whether it is the first of its pack, which rolls. */
	boolean onTake(int tick)
	{
		boolean counted;
		if (goneTick == tick)
		{
			// The last reward, seen after its pack left
			counted = goneCounted;
			goneCounted = true;
		}
		else
		{
			counted = open;
			open = true;
		}
		return !counted;
	}

	/** A seed pack left the inventory. */
	void onPackGone(int tick)
	{
		goneTick = tick;
		goneCounted = open;
		open = false;
	}
}
