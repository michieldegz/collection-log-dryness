package com.skillingdryness;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.client.game.ItemStack;

/**
 * Decides which NPC kills are the player's and counts each kill once. One kill can be reported up to three ways, in
 * any order: its ground loot (NpcLootReceived), the game's loot report (ServerNpcLoot, which includes loot that goes
 * straight to the inventory) and its death (for monsters that can drop nothing, which RuneLite doesn't report).
 * <p>
 * Works without the game client: the plugin passes the tick, region and NPC details of each event, and the
 * {@link Listener} does the counting. Runs on the client thread.
 */
class KillMatcher
{
	/** Where loot was read from: a copy from the other kill report is the same drop. */
	static final int EVENT_LOOT = 0;
	static final int GROUND_LOOT = 1;
	static final int SERVER_LOOT = 2;

	/** The Loot Tracker-style event the Araxxor "Destroy" trigger listens to (Nid at 1/1,500, wiki Araxxor). */
	static final String ARAXXOR_DESTROY = "Araxxor (Destroy)";

	/** A kill without loot is counted when no loot event arrived this many ticks after the death. */
	private static final int NO_LOOT_DELAY = 8;
	/**
	 * NPCs the player fought within this many ticks count as their kills when they die. Long enough for venom, poison
	 * and thralls to finish a monster the player stopped hitting.
	 */
	private static final int ENGAGED_WINDOW = 30;
	/** Loot that arrived this many ticks before an NPC's death event belongs to that death. */
	private static final int LOOT_BEFORE_DEATH_WINDOW = 5;
	/** Ticks to wait for ground loot or a death before a game loot report alone counts as a kill. */
	private static final int SERVER_LOOT_WAIT = 15;
	/** How far apart the reports of one kill can be (The Nightmare's ground loot comes 10 ticks after it dies). */
	private static final int KILL_MATCH_WINDOW = 15;
	/** Late loot for a kill counted without loot within this many ticks doesn't count the kill again. */
	private static final int COUNTED_WITHOUT_LOOT_WINDOW = 100;
	private static final Set<String> ROYAL_TITANS = new HashSet<>(Arrays.asList("Branda the Fire Queen",
		"Eldric the Ice King"));

	/** What the matcher's decisions do. */
	interface Listener
	{
		/**
		 * Count a kill of the NPC at its combat level. {@code lootOnly}: when not null, only these items roll (see
		 * {@link #lootOnly}).
		 */
		void kill(String npc, int combatLevel, int tick, int region, Set<String> lootOnly);

		/** Record the tracked items of a kill's loot (copies from the other report of the kill are skipped). */
		void loot(Collection<ItemStack> items, int tick, int source);

		/** A group boss's fight is over for the player: its damage isn't part of the next fight. */
		void fightOver(String npc, int tick);

		/** Araxxor's loot was given up with Destroy; {@code countKill}: the kill wasn't counted from a clue drop. */
		void araxxorDestroyed(int tick, boolean countKill);

		/** Whether a death of this NPC without loot is still a kill (it can drop nothing). */
		boolean countsDeathWithoutLoot(String npc);

		String itemName(int itemId);
	}

	/** A kill already counted from one report, waiting for its other report. */
	private static final class KillNote
	{
		final String name;
		final int tick;

		KillNote(String name, int tick)
		{
			this.name = name;
			this.tick = tick;
		}
	}

	/** A game loot report waiting for the ground loot or the death of its kill. */
	private static final class ServerLoot
	{
		final String name;
		final int combatLevel;
		final Collection<ItemStack> items;
		final int tick;
		final int region;

		ServerLoot(String name, int combatLevel, Collection<ItemStack> items, int tick, int region)
		{
			this.name = name;
			this.combatLevel = combatLevel;
			this.items = items;
			this.tick = tick;
			this.region = region;
		}
	}

	/** A death that hasn't produced a loot event yet. */
	private static final class PendingDeath
	{
		final String name;
		final int combatLevel;
		final int tick;
		final int region;

		PendingDeath(String name, int combatLevel, int tick, int region)
		{
			this.name = name;
			this.combatLevel = combatLevel;
			this.tick = tick;
			this.region = region;
		}
	}

	private final Listener listener;

	/** Kills counted from their ground loot or death, waiting for the game's report. */
	private final List<KillNote> recentKills = new ArrayList<>();
	/** Kills counted from the game's loot report alone: a ground loot report that comes later is the same kill. */
	private final List<KillNote> serverOnlyKills = new ArrayList<>();
	private final List<ServerLoot> pendingServerLoot = new ArrayList<>();
	/** NPC index -> a death that hasn't produced a loot event yet. */
	private final Map<Integer, PendingDeath> pendingDeaths = new HashMap<>();
	/** NPC index -> tick the player last fought it. */
	private final Map<Integer, Integer> engaged = new HashMap<>();
	/** NPC index -> {own damage, others' damage, others hit at all, last hit tick}, for whose kill a death is. */
	private final Map<Integer, long[]> damageOn = new HashMap<>();
	/** NPC index -> tick a kill was already counted without loot, so late loot doesn't count it twice. */
	private final Map<Integer, Integer> countedWithoutLoot = new HashMap<>();
	/** NPC index -> tick its loot arrived. */
	private final Map<Integer, Integer> lootedRecently = new HashMap<>();
	private int pickpocketTick = -100;
	private int araxxorDestroyTick = -1;
	private int araxxorGoneTick = -1;
	private int araxxorLootTick = -1;
	/** A clue-only kill after Destroy was counted as an Araxxor kill already. */
	private int araxxorKillCountedTick = -1;

	KillMatcher(Listener listener)
	{
		this.listener = listener;
	}

	/** Logout, hop or account change: nothing waiting carries over. */
	void clearSession()
	{
		engaged.clear();
		pendingDeaths.clear();
		countedWithoutLoot.clear();
		lootedRecently.clear();
		recentKills.clear();
		serverOnlyKills.clear();
		pendingServerLoot.clear();
		damageOn.clear();
		araxxorDestroyTick = -1;
		araxxorGoneTick = -1;
	}

	/** Whether a kill is in the game's count already but not counted yet (its loot or report is awaited). */
	boolean hasKillsWaiting()
	{
		return !pendingDeaths.isEmpty() || !pendingServerLoot.isEmpty();
	}

	/** "You pick the man's pocket.": the game reports pickpockets as NPC loot too. */
	void onPickpocket(int tick)
	{
		pickpocketTick = tick;
	}

	/** The player chose Destroy on Araxxor's corpse: counted once the corpse is gone without loot. */
	void onAraxxorDestroy(int tick)
	{
		// The confirmation can still be declined
		araxxorDestroyTick = tick;
		araxxorGoneTick = -1;
	}

	/** A new NPC was given this index. */
	void onNpcSpawned(int index)
	{
		damageOn.remove(index);
		countedWithoutLoot.remove(index);
	}

	/** A hit on an NPC by the player ({@code mine}) or another player ({@code others}). */
	void onHit(int index, int amount, boolean mine, boolean others, int tick)
	{
		if (mine || others)
		{
			// Who hit it decides whose kill it is: ironmen get no credit once anyone else hit it, others only get the
			// drop if they did the most damage
			long[] d = damageOn.computeIfAbsent(index, k -> new long[4]);
			d[3] = tick;
			if (mine)
			{
				d[0] += amount;
			}
			else
			{
				d[1] += amount;
				d[2] = 1;
			}
		}
		if (mine)
		{
			engaged.put(index, tick);
		}
	}

	/** An NPC left the scene. A dead one despawns after its death animation: kept until its death has been handled. */
	void onNpcDespawned(int index, boolean dead, boolean araxxorCorpse, int tick)
	{
		if (araxxorCorpse && araxxorDestroyTick >= 0)
		{
			araxxorGoneTick = tick;
		}
		if (!dead)
		{
			engaged.remove(index);
		}
	}

	/**
	 * An NPC died. RuneLite only reports a kill when it drops something, so deaths of NPCs the player was fighting are
	 * remembered and counted if no loot follows.
	 *
	 * @param ironman the player is an ironman (no credit once anyone else hit the NPC)
	 */
	void onNpcDeath(int index, String name, int combatLevel, int tick, int region, boolean ironman)
	{
		Integer fought = engaged.get(index);
		// Only NPCs the player attacked or hit recently: an NPC attacking the player that someone else kills is not theirs
		boolean mine = fought != null && tick - fought <= ENGAGED_WINDOW;
		// The index may belong to a respawned NPC: an earlier no-loot kill must not swallow this one's loot
		countedWithoutLoot.remove(index);
		Integer looted = lootedRecently.get(index);
		// RuneLite can deliver the loot before the death event: that kill is already counted
		boolean alreadyLooted = looted != null && tick - looted <= LOOT_BEFORE_DEATH_WINDOW;
		long[] damage = damageOn.remove(index);
		// The Revenant maledictus's top damager always gets loot (an emblem or totem): without loot it wasn't theirs
		if (mine && !alreadyLooted && listener.countsDeathWithoutLoot(name) && !someoneElsesKill(damage, ironman)
			&& !"Revenant maledictus".equals(name))
		{
			pendingDeaths.put(index, new PendingDeath(name, combatLevel, tick, region));
		}
	}

	/**
	 * A death without loot that isn't the player's roll: an ironman gets no credit once anyone else hit it (wiki
	 * Ironman Mode), and otherwise the drop goes to whoever did the most damage.
	 */
	private static boolean someoneElsesKill(long[] damage, boolean ironman)
	{
		if (damage == null || damage[2] == 0)
		{
			return false;
		}
		return ironman || damage[1] >= damage[0];
	}

	/** An NPC's ground loot (RuneLite's NpcLootReceived). */
	void onGroundLoot(int index, String name, int combatLevel, Collection<ItemStack> items, int tick, int region)
	{
		if ("Araxxor".equals(name) && !onlyTertiaries(items))
		{
			araxxorLootTick = tick;
		}
		pendingDeaths.remove(index);
		lootedRecently.put(index, tick);
		Integer counted = countedWithoutLoot.remove(index);
		if (counted != null && tick - counted < COUNTED_WITHOUT_LOOT_WINDOW)
		{
			// Late loot for a kill that was already counted: the kill isn't counted again, but its drops are
			listener.loot(items, tick, GROUND_LOOT);
			return;
		}
		if (takeNote(serverOnlyKills, name, tick) != null)
		{
			// Counted from the game's report already (e.g. The Nightmare's ground loot comes late)
			listener.loot(items, tick, GROUND_LOOT);
			return;
		}
		listener.kill(name, combatLevel, tick, region, lootOnly(name, items, tick));
		noteKillCounted(name, tick);
		listener.fightOver(name, tick);
		listener.loot(items, tick, GROUND_LOOT);
	}

	/**
	 * The game's own loot report for a kill (RuneLite's Loot Tracker reads only this one). Kills already counted are
	 * matched by name; the rest are counted once no other report followed.
	 */
	void onServerLoot(String name, int combatLevel, Collection<ItemStack> items, int tick, int region)
	{
		if (tick - pickpocketTick <= 1)
		{
			// Pickpocket loot (LootTrackerPlugin ignores it the same way): counted from its Loot Tracker event
			return;
		}
		if ("Araxxor".equals(name) && !onlyTertiaries(items))
		{
			araxxorLootTick = tick;
		}
		if (takeNote(recentKills, name, tick) != null)
		{
			// The same kill: copies of drops already read from its ground loot are skipped per item
			listener.loot(items, tick, SERVER_LOOT);
			return;
		}
		if ("Araxxor".equals(name) && araxxorDestroyTick >= 0 && onlyTertiaries(items))
		{
			// Destroyed with a clue: a kill without its table (Nid is rolled by the Destroy)
			listener.kill(name, combatLevel, tick, region, Collections.emptySet());
			araxxorKillCountedTick = tick;
			listener.loot(items, tick, SERVER_LOOT);
			serverOnlyKills.add(new KillNote(name, tick));
			return;
		}
		// A copy: RuneLite's LootManager clears its list right after the event, and this is read ticks later
		pendingServerLoot.add(new ServerLoot(name, combatLevel, new ArrayList<>(items), tick, region));
	}

	/** Once per tick: deaths and game reports that waited long enough are counted, old notes expire. */
	void onTick(int tick)
	{
		for (Iterator<Map.Entry<Integer, PendingDeath>> it = pendingDeaths.entrySet().iterator(); it.hasNext(); )
		{
			Map.Entry<Integer, PendingDeath> e = it.next();
			PendingDeath death = e.getValue();
			if (tick - death.tick >= NO_LOOT_DELAY)
			{
				it.remove();
				countedWithoutLoot.put(e.getKey(), tick);
				listener.kill(death.name, death.combatLevel, tick, death.region, null);
				noteKillCounted(death.name, tick);
			}
		}
		for (Iterator<ServerLoot> it = pendingServerLoot.iterator(); it.hasNext(); )
		{
			ServerLoot loot = it.next();
			if (tick - loot.tick >= SERVER_LOOT_WAIT)
			{
				// No ground loot and no death followed: the loot went straight to the inventory
				it.remove();
				listener.kill(loot.name, loot.combatLevel, tick, loot.region, lootOnly(loot.name, loot.items, tick));
				listener.fightOver(loot.name, tick);
				listener.loot(loot.items, tick, SERVER_LOOT);
				serverOnlyKills.add(new KillNote(loot.name, tick));
			}
		}
		recentKills.removeIf(k -> tick - k.tick > KILL_MATCH_WINDOW);
		serverOnlyKills.removeIf(k -> tick - k.tick > KILL_MATCH_WINDOW);
		if (araxxorDestroyTick >= 0 && araxxorGoneTick >= 0 && tick - araxxorGoneTick >= 2)
		{
			// The corpse went without loot after Destroy: the loot was given up for a better Nid roll
			if (araxxorLootTick < araxxorDestroyTick)
			{
				// Still a kill (its kill count goes up) unless counted already
				listener.araxxorDestroyed(tick, araxxorKillCountedTick < araxxorDestroyTick);
			}
			araxxorDestroyTick = -1;
			araxxorGoneTick = -1;
		}
		engaged.values().removeIf(t -> tick - t > ENGAGED_WINDOW);
		// By anyone's last hit, so damage others did before the player's first hit still counts
		damageOn.values().removeIf(d -> tick - d[3] > ENGAGED_WINDOW);
		countedWithoutLoot.values().removeIf(t -> tick - t > COUNTED_WITHOUT_LOOT_WINDOW);
		lootedRecently.values().removeIf(t -> tick - t > LOOT_BEFORE_DEATH_WINDOW);
	}

	/** Logout, hop or shutdown: every kill still waiting for loot or a report is counted now. */
	void flush(int tick)
	{
		for (PendingDeath death : pendingDeaths.values())
		{
			listener.kill(death.name, death.combatLevel, tick, death.region, null);
			// A waiting game report of the same kill isn't another kill
			noteKillCounted(death.name, tick);
		}
		pendingDeaths.clear();
		for (ServerLoot loot : pendingServerLoot)
		{
			listener.kill(loot.name, loot.combatLevel, tick, loot.region, lootOnly(loot.name, loot.items, tick));
			listener.loot(loot.items, tick, SERVER_LOOT);
		}
		pendingServerLoot.clear();
		recentKills.clear();
		serverOnlyKills.clear();
	}

	private static KillNote takeNote(List<KillNote> notes, String name, int tick)
	{
		for (Iterator<KillNote> it = notes.iterator(); it.hasNext(); )
		{
			KillNote k = it.next();
			if (name != null && k.name.equalsIgnoreCase(name) && tick - k.tick <= KILL_MATCH_WINDOW)
			{
				it.remove();
				return k;
			}
		}
		return null;
	}

	/** A kill counted from its ground loot or its death: a game loot report for it is then not counted again. */
	private void noteKillCounted(String name, int tick)
	{
		for (Iterator<ServerLoot> it = pendingServerLoot.iterator(); it.hasNext(); )
		{
			ServerLoot loot = it.next();
			if (loot.name.equalsIgnoreCase(name))
			{
				it.remove();
				listener.loot(loot.items, tick, SERVER_LOOT);
				return;
			}
		}
		recentKills.add(new KillNote(name, tick));
	}

	/**
	 * Kills whose loot was given up roll only part of their table; null when the whole table rolls. Royal Titans
	 * "Take pages": only desiccated pages (and tertiaries) instead of the drop table, so only the pet rolls.
	 */
	private Set<String> lootOnly(String npc, Collection<ItemStack> items, int tick)
	{
		if (npc == null || items == null || items.isEmpty())
		{
			return null;
		}
		if ("Araxxor".equals(npc) && araxxorDestroyTick >= 0 && onlyTertiaries(items))
		{
			// Destroyed: the elite clue is still rolled; Nid is rolled by the Destroy itself
			araxxorKillCountedTick = tick;
			return Collections.emptySet();
		}
		if ("Revenant maledictus".equals(npc))
		{
			// wiki: the top damager always gets an ancient emblem or totem with its two table rolls; everyone else
			// who hit it only gets blighted supplies
			for (ItemStack stack : items)
			{
				String name = listener.itemName(stack.getId());
				if ("Ancient emblem".equals(name) || "Ancient totem".equals(name))
				{
					return null;
				}
			}
			return Collections.emptySet();
		}
		if (!ROYAL_TITANS.contains(npc))
		{
			return null;
		}
		boolean pages = false;
		for (ItemStack stack : items)
		{
			String name = listener.itemName(stack.getId());
			if ("Desiccated page".equalsIgnoreCase(name))
			{
				pages = true;
			}
			else if (!name.startsWith("Clue scroll") && !"Bran".equals(name))
			{
				return null;
			}
		}
		// Take pages: only the pet rolls. Sacrifice (only a clue): nothing, the sacrifice message rolls the pet
		return pages ? Collections.singleton("Bran") : Collections.emptySet();
	}

	/** Only clue scrolls (and pets): what a kill gives when its loot was given up. */
	private boolean onlyTertiaries(Collection<ItemStack> items)
	{
		for (ItemStack stack : items)
		{
			String name = listener.itemName(stack.getId());
			if (!name.startsWith("Clue scroll") && !"Nid".equals(name) && !"Bran".equals(name))
			{
				return false;
			}
		}
		return true;
	}
}
