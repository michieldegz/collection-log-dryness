package com.skillingdryness;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.runelite.client.game.ItemStack;

/**
 * Matches drops to the rolls they came from: collection log messages and pop-ups, pet messages, tracked items that
 * reach the inventory, and kill loot reported twice. A drop is only recorded once its roll is known, because the
 * message can come before the roll (a boss's pet message as it dies, its loot a few ticks later) and rolls confirmed by
 * XP drops are only applied at the end of the tick.
 * <p>
 * Works without the game client: the plugin passes the ticks. Runs on the client thread.
 */
class DropAttribution
{
	/** A drop must show up within this many ticks of a roll to be attributed to it. */
	private static final int ROLL_WINDOW = 5;
	/** One drop reported twice within this many ticks (the log message and the loot) is recorded once. */
	static final int DEDUPE_WINDOW = 10;
	/**
	 * A pet message waits this many ticks for the roll it belongs to (the kill's loot can come after it): longer than
	 * the wait for a kill counted from the game's loot report alone.
	 */
	private static final int PET_MESSAGE_WINDOW = 20;
	/**
	 * A pet's roll comes at most a tick before its message (a skilling action's XP drop is the same tick): an earlier
	 * pet roll is another kill's (e.g. Supreme's, at the Dagannoth Kings).
	 */
	private static final int PET_ROLL_BEFORE_MESSAGE = 1;
	/** Longer than the wait for a game report alone plus The Nightmare's late ground loot. */
	private static final int LOOT_COPY_WINDOW = 30;

	/** What attribution decides. */
	interface Listener
	{
		/** Record that the player got this item; {@code fromLoot}: read from the drop itself. */
		void obtained(String item, int tick, boolean fromLoot);

		String itemName(int itemId);
	}

	private final Supplier<DrynessTracker> tracker;
	private final Listener listener;

	/** Collection log items whose message or pop-up came, waiting for their roll. */
	private final List<String> pendingClogItems = new ArrayList<>();
	/** When each waiting collection log item's message came. */
	private final Map<String, Integer> clogSeenTick = new HashMap<>();
	/** Tick of a pet chat message, resolved at the end of the tick once that tick's rolls are known. */
	private int petMessageTick = -1;
	/** The pet message was the one for a pet already owned */
	private boolean duplicatePet;
	/** Pet messages on the tick of the last one */
	private int petMessages;
	/** Tracked item names that appeared in the inventory this tick, resolved at the end of the tick. */
	private final List<String> inventoryGains = new ArrayList<>();
	/** Item -> {tick, source} of copies read from one kill report, waiting for the other report. */
	private final Map<String, List<int[]>> lootCopies = new HashMap<>();

	DropAttribution(Supplier<DrynessTracker> tracker, Listener listener)
	{
		this.tracker = tracker;
		this.listener = listener;
	}

	/** Logout, hop or account change: nothing waiting carries over. */
	void clearSession()
	{
		inventoryGains.clear();
		pendingClogItems.clear();
		clogSeenTick.clear();
		petMessageTick = -1;
		lootCopies.clear();
	}

	/** "New item added to your collection log: ...": recorded at the end of the tick, after that tick's loot. */
	void onCollectionLogMessage(String item)
	{
		pendingClogItems.add(item);
	}

	/**
	 * The collection log pop-up, for players who turned the chat notification off. It can be shown well after the drop
	 * when other pop-ups are queued, so an item already recorded is skipped.
	 *
	 * @param popupWindow how long ago the drop can have been recorded
	 */
	void onCollectionLogPopup(String item, int tick, int popupWindow)
	{
		if (tracker.get().obtainedWithin(item, tick, popupWindow) || awaitingRoll(item))
		{
			return;
		}
		// Like the chat message: it can come as the boss dies, before the kill's roll
		pendingClogItems.add(item);
	}

	/** A pet message; {@code duplicate}: the one for a pet already owned. */
	void onPetMessage(int tick, boolean duplicate)
	{
		petMessages = petMessageTick == tick ? petMessages + 1 : 1;
		petMessageTick = tick;
		duplicatePet = duplicate;
	}

	/** A tracked item (not a pet) appeared in the inventory: a drop if it lines up with a skilling roll. */
	void onInventoryGain(String item)
	{
		inventoryGains.add(item);
	}

	/** Whether a collection log message for this item is waiting for its roll (names compared as the log has them). */
	boolean awaitingRoll(String item)
	{
		DrynessTracker t = tracker.get();
		String name = t.canonicalName(item);
		return pendingClogItems.stream().anyMatch(i -> i.equalsIgnoreCase(item)
			|| (name != null && name.equals(t.canonicalName(i))));
	}

	/**
	 * The tracked items of some loot. One kill can be reported twice (its ground loot and the game's loot report), in
	 * any order and paired with the wrong same-name kill: a copy of an item from the other report within a short time
	 * is the same drop.
	 *
	 * @param source {@link KillMatcher#EVENT_LOOT}, {@link KillMatcher#GROUND_LOOT} or {@link KillMatcher#SERVER_LOOT}
	 */
	void onLoot(Collection<ItemStack> items, int tick, int source)
	{
		if (items == null)
		{
			return;
		}
		lootCopies.values().forEach(copies -> copies.removeIf(c -> tick - c[0] > LOOT_COPY_WINDOW));
		lootCopies.values().removeIf(List::isEmpty);
		for (ItemStack stack : items)
		{
			String name = listener.itemName(stack.getId());
			if (!tracker.get().isTracked(name))
			{
				continue;
			}
			if (source != KillMatcher.EVENT_LOOT)
			{
				List<int[]> copies = lootCopies.computeIfAbsent(name, k -> new ArrayList<>());
				int[] other = copies.stream().filter(c -> c[1] != source).findFirst().orElse(null);
				if (other != null)
				{
					copies.remove(other);
					continue;
				}
				copies.add(new int[]{tick, source});
			}
			listener.obtained(name, tick, true);
		}
	}

	/** At the end of each tick: waiting log items, pet messages and inventory gains whose roll has come. */
	void resolve(int tick)
	{
		DrynessTracker t = tracker.get();
		// Before the log's items are recorded below: a pet named by the log is recorded from that message
		boolean petInLog = !duplicatePet && pendingClogItems.stream().anyMatch(t::isPet);
		for (Iterator<String> it = pendingClogItems.iterator(); it.hasNext(); )
		{
			String item = it.next();
			int seen = clogSeenTick.computeIfAbsent(item, k -> tick);
			String name = t.canonicalName(item);
			// A pet's or a boss drop's message comes as the boss dies; its roll when the loot appears a few ticks later
			if (name != null && t.obtainedWithin(item, tick, tick - seen + DEDUPE_WINDOW))
			{
				// Recorded meanwhile from the loot: the same drop
				it.remove();
				clogSeenTick.remove(item);
			}
			else if (name == null || t.rolledRecently(name, tick, tick - seen + ROLL_WINDOW)
				|| tick - seen >= PET_MESSAGE_WINDOW)
			{
				listener.obtained(item, tick, false);
				it.remove();
				clogSeenTick.remove(item);
			}
		}
		if (petMessageTick >= 0)
		{
			if (petInLog)
			{
				// The collection log names the new pet: recorded from that message
				petMessageTick = -1;
			}
			else
			{
				// The roll can come shortly before the message, or after it when the kill's loot arrives later
				List<String> pets = petCandidates(tick);
				if (pets.size() == 1 || (pets.size() > 1 && pets.size() == petMessages))
				{
					// Two messages for the two pets one action rolled (Heron and Soup): both
					pets.forEach(p -> listener.obtained(p, tick, false));
					petMessageTick = -1;
				}
				else if (tick - petMessageTick >= PET_MESSAGE_WINDOW)
				{
					// Not known which of several pets (or none rolled): nothing is recorded rather than a guess
					petMessageTick = -1;
				}
			}
		}
		for (String name : inventoryGains)
		{
			if (t.rolledRecentlyBySkilling(name, tick, ROLL_WINDOW))
			{
				listener.obtained(name, tick, false);
			}
		}
		inventoryGains.clear();
	}

	/** Drops whose roll was still awaited: recorded now (logout, shutdown), before saving. */
	void resolveWaiting(int tick)
	{
		DrynessTracker t = tracker.get();
		boolean petInLog = !duplicatePet && pendingClogItems.stream().anyMatch(t::isPet);
		pendingClogItems.forEach(item -> listener.obtained(item, tick, false));
		pendingClogItems.clear();
		clogSeenTick.clear();
		if (petMessageTick >= 0 && !petInLog)
		{
			// A pet message whose roll has come (the kills before this were just counted)
			List<String> pets = petCandidates(tick);
			if (pets.size() == 1)
			{
				listener.obtained(pets.get(0), tick, false);
			}
		}
		petMessageTick = -1;
	}

	/**
	 * The pets the waiting pet message can be for. A new-pet message isn't for a pet you have, the duplicate message is:
	 * that only chooses between several (owned isn't always known, e.g. the pets page not opened yet).
	 */
	private List<String> petCandidates(int tick)
	{
		DrynessTracker t = tracker.get();
		List<String> pets = t.recentPets(tick, tick - petMessageTick + PET_ROLL_BEFORE_MESSAGE);
		if (pets.size() > 1)
		{
			List<String> fitting = new ArrayList<>(pets);
			fitting.removeIf(p -> t.isOwned(p) != duplicatePet);
			if (!fitting.isEmpty())
			{
				return fitting;
			}
		}
		return pets;
	}
}
