package com.skillingdryness;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.client.game.ItemStack;
import org.junit.Test;

/** Which kills are the player's, and that each kill is counted once however it's reported. */
public class KillMatcherTest
{
	private static final int REGION = 1234;
	private static final Map<Integer, String> NAMES = new HashMap<>();

	static
	{
		NAMES.put(1, "Bones");
		NAMES.put(2, "Clue scroll (elite)");
		NAMES.put(3, "Desiccated page");
		NAMES.put(4, "Ancient emblem");
	}

	private final List<String> kills = new ArrayList<>();
	private final List<Set<String>> lootOnly = new ArrayList<>();
	private final List<String> loot = new ArrayList<>();
	private final List<String> araxxor = new ArrayList<>();
	private final KillMatcher matcher = new KillMatcher(new KillMatcher.Listener()
	{
		@Override
		public void kill(String npc, int combatLevel, int tick, int region, Set<String> only)
		{
			kills.add(npc + "@" + tick);
			lootOnly.add(only);
		}

		@Override
		public void loot(Collection<ItemStack> items, int tick, int source)
		{
			loot.add(items.size() + "@" + tick + "/" + source);
		}

		@Override
		public void fightOver(String npc, int tick)
		{
		}

		@Override
		public void araxxorDestroyed(int tick, boolean countKill)
		{
			araxxor.add(tick + "/" + countKill);
		}

		@Override
		public boolean countsDeathWithoutLoot(String npc)
		{
			return true;
		}

		@Override
		public String itemName(int itemId)
		{
			return NAMES.getOrDefault(itemId, "Other");
		}
	});

	private static List<ItemStack> items(int... ids)
	{
		List<ItemStack> list = new ArrayList<>();
		for (int id : ids)
		{
			list.add(new ItemStack(id, 1));
		}
		return list;
	}

	private void ticks(int from, int to)
	{
		for (int t = from; t <= to; t++)
		{
			matcher.onTick(t);
		}
	}

	@Test
	public void groundLootAndGameReportAreOneKill()
	{
		matcher.onHit(5, 20, true, false, 99);
		matcher.onNpcDeath(5, "Zulrah", 1, 100, REGION, false);
		matcher.onGroundLoot(5, "Zulrah", 1, items(1), 102, REGION);
		matcher.onServerLoot("Zulrah", 1, items(1), 103, REGION);
		ticks(100, 130);
		assertEquals(Collections.singletonList("Zulrah@102"), kills);
		assertEquals(Arrays.asList("1@102/" + KillMatcher.GROUND_LOOT, "1@103/" + KillMatcher.SERVER_LOOT), loot);
	}

	@Test
	public void gameReportAloneCountsAfterTheWait()
	{
		// Loot straight to the inventory: no ground loot and no death event follow
		matcher.onServerLoot("Araxxor", 1, items(1), 100, REGION);
		ticks(100, 114);
		assertEquals(Collections.emptyList(), kills);
		matcher.onTick(115);
		assertEquals(Collections.singletonList("Araxxor@115"), kills);
		// Its ground loot coming late is the same kill
		matcher.onGroundLoot(9, "Araxxor", 1, items(1), 118, REGION);
		assertEquals(1, kills.size());
	}

	@Test
	public void deathWithoutLootCountsOnceEvenIfLootComesLate()
	{
		matcher.onHit(5, 10, true, false, 100);
		matcher.onNpcDeath(5, "Jelly", 1, 101, REGION, false);
		ticks(101, 108);
		assertEquals(Collections.emptyList(), kills);
		matcher.onTick(109);
		assertEquals(Collections.singletonList("Jelly@109"), kills);
		matcher.onGroundLoot(5, "Jelly", 1, items(1), 112, REGION);
		assertEquals(1, kills.size());
		assertEquals(Collections.singletonList("1@112/" + KillMatcher.GROUND_LOOT), loot);
	}

	@Test
	public void deathOfAnNpcThePlayerDidntFightIsNotTheirs()
	{
		matcher.onNpcDeath(5, "Jelly", 1, 101, REGION, false);
		ticks(101, 120);
		assertEquals(Collections.emptyList(), kills);
	}

	@Test
	public void someoneElseWithMoreDamageGetsTheKill()
	{
		matcher.onHit(5, 10, true, false, 100);
		matcher.onHit(5, 30, false, true, 100);
		matcher.onNpcDeath(5, "Jelly", 1, 101, REGION, false);
		ticks(101, 120);
		assertEquals(Collections.emptyList(), kills);
	}

	@Test
	public void ironmanGetsNoCreditOnceAnyoneElseHit()
	{
		matcher.onHit(5, 30, true, false, 100);
		matcher.onHit(5, 1, false, true, 100);
		matcher.onNpcDeath(5, "Jelly", 1, 101, REGION, true);
		ticks(101, 120);
		assertEquals(Collections.emptyList(), kills);
	}

	@Test
	public void pickpocketLootIsNotAKill()
	{
		matcher.onPickpocket(100);
		matcher.onServerLoot("Man", 1, items(1), 101, REGION);
		ticks(101, 130);
		assertEquals(Collections.emptyList(), kills);
	}

	@Test
	public void araxxorDestroyedWithoutLootRollsTheDestroy()
	{
		matcher.onAraxxorDestroy(100);
		matcher.onNpcDespawned(7, true, true, 101);
		ticks(101, 102);
		assertEquals(Collections.emptyList(), araxxor);
		matcher.onTick(103);
		assertEquals(Collections.singletonList("103/true"), araxxor);
	}

	@Test
	public void araxxorDestroyedWithAClueIsAKillWithoutItsTable()
	{
		matcher.onAraxxorDestroy(100);
		matcher.onServerLoot("Araxxor", 1, items(2), 101, REGION);
		assertEquals(Collections.singletonList("Araxxor@101"), kills);
		assertEquals(Collections.emptySet(), lootOnly.get(0));
		matcher.onNpcDespawned(7, true, true, 102);
		ticks(102, 104);
		// The kill was counted already
		assertEquals(Collections.singletonList("104/false"), araxxor);
	}

	@Test
	public void royalTitansTakePagesOnlyRollsThePet()
	{
		matcher.onGroundLoot(5, "Branda the Fire Queen", 1, items(3, 2), 100, REGION);
		assertEquals(Collections.singleton("Bran"), lootOnly.get(0));
		matcher.onGroundLoot(6, "Eldric the Ice King", 1, items(1), 100, REGION);
		assertNull(lootOnly.get(1));
	}

	@Test
	public void revenantMaledictusWithoutAnEmblemOrTotemWasntTheTopDamager()
	{
		matcher.onGroundLoot(5, "Revenant maledictus", 1, items(1), 100, REGION);
		assertEquals(Collections.emptySet(), lootOnly.get(0));
		matcher.onGroundLoot(6, "Revenant maledictus", 1, items(4, 1), 200, REGION);
		assertNull(lootOnly.get(1));
	}

	@Test
	public void flushCountsKillsStillWaiting()
	{
		matcher.onHit(5, 10, true, false, 100);
		matcher.onNpcDeath(5, "Jelly", 1, 101, REGION, false);
		matcher.onServerLoot("Vorkath", 1, items(1), 101, REGION);
		matcher.flush(102);
		assertEquals(Arrays.asList("Jelly@102", "Vorkath@102"), kills);
		ticks(102, 130);
		assertEquals(2, kills.size());
	}

	@Test
	public void gameReportKeepsItsItemsAfterRuneLiteClearsTheList()
	{
		// LootManager.processScriptLoot clears its own list right after posting the event
		List<ItemStack> live = new ArrayList<>(items(1));
		matcher.onServerLoot("Araxxor", 1, live, 100, REGION);
		live.clear();
		ticks(100, 115);
		assertEquals(Collections.singletonList("1@115/" + KillMatcher.SERVER_LOOT), loot);
	}
}
