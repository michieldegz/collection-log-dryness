package com.skillingdryness;

/**
 * One record as RuneLite's Loot Tracker stores it in the "loottracker" config group under "drops_TYPE_NAME".
 * Only read, never written.
 */
class LootTrackerRecord
{
	String type;
	String name;
	int kills;
	/** Item id, quantity, item id, quantity, ... */
	int[] drops;
}
