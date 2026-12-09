package com.skillingdryness;

import static org.junit.Assert.assertEquals;
import com.google.gson.Gson;
import com.skillingdryness.data.SourceDefinitions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.runelite.client.game.ItemStack;
import org.junit.Test;

/** Drops are recorded once, and only once the roll they came from is known. */
public class DropAttributionTest
{
	private static final String JSON = "{\"sources\":[{\"id\":\"vorkath\",\"name\":\"Vorkath\",\"items\":[\"Vorki\","
		+ "\"Draconic visage\"],\"triggers\":[{\"npc\":\"Vorkath\",\"rolls\":{\"Vorki\":{\"oneIn\":3000},"
		+ "\"Draconic visage\":{\"oneIn\":5000}}}]},"
		+ "{\"id\":\"fishing\",\"name\":\"Fishing\",\"items\":[\"Heron\"],\"triggers\":[{\"pattern\":\"^You catch a shark\","
		+ "\"rolls\":{\"Heron\":{\"base\":82243,\"skill\":\"FISHING\"}}}]}]}";
	private static final int VISAGE = 1;
	private static final int BONES = 2;

	private static final DrynessTracker.Levels LEVELS = new DrynessTracker.Levels()
	{
		@Override
		public int level(String skill)
		{
			return 99;
		}

		@Override
		public boolean hasMaxExperience(String skill)
		{
			return false;
		}
	};

	private final DrynessTracker tracker = new DrynessTracker(new Gson().fromJson(JSON, SourceDefinitions.class));
	private final List<String> obtained = new ArrayList<>();
	private final DropAttribution drops = new DropAttribution(() -> tracker, new DropAttribution.Listener()
	{
		@Override
		public void obtained(String item, int tick, boolean fromLoot)
		{
			obtained.add(item + "@" + tick);
		}

		@Override
		public String itemName(int itemId)
		{
			return itemId == VISAGE ? "Draconic visage" : "Bones";
		}
	});

	{
		tracker.addPets(Arrays.asList("Vorki", "Heron"));
	}

	private static List<ItemStack> items(int... ids)
	{
		List<ItemStack> list = new ArrayList<>();
		for (int id : ids)
		{
			list.add(new ItemStack(id, 1));
		}
		return list;
	}

	@Test
	public void oneKillReportedTwiceIsOneDrop()
	{
		drops.onLoot(items(VISAGE, BONES), 100, KillMatcher.GROUND_LOOT);
		drops.onLoot(items(VISAGE, BONES), 101, KillMatcher.SERVER_LOOT);
		assertEquals(Collections.singletonList("Draconic visage@100"), obtained);
		// A later kill's drop is another one
		drops.onLoot(items(VISAGE), 120, KillMatcher.GROUND_LOOT);
		assertEquals(2, obtained.size());
	}

	@Test
	public void lootTrackerEventsAreNotDeduplicated()
	{
		drops.onLoot(items(VISAGE), 100, KillMatcher.EVENT_LOOT);
		drops.onLoot(items(VISAGE), 100, KillMatcher.EVENT_LOOT);
		assertEquals(2, obtained.size());
	}

	@Test
	public void logMessageWaitsForTheKillsRoll()
	{
		// The message comes as the boss dies, its loot (and roll) a few ticks later
		drops.onCollectionLogMessage("Draconic visage");
		drops.resolve(100);
		assertEquals(Collections.emptyList(), obtained);
		tracker.handleNpcKill("Vorkath", 102, -1, LEVELS);
		drops.resolve(102);
		assertEquals(Collections.singletonList("Draconic visage@102"), obtained);
	}

	@Test
	public void untrackedLogItemIsRecordedAtOnce()
	{
		drops.onCollectionLogMessage("Something new");
		drops.resolve(100);
		assertEquals(Collections.singletonList("Something new@100"), obtained);
	}

	@Test
	public void petMessageGoesToThePetThatRolled()
	{
		tracker.handleNpcKill("Vorkath", 100, -1, LEVELS);
		drops.onPetMessage(100, false);
		drops.resolve(100);
		assertEquals(Collections.singletonList("Vorki@100"), obtained);
	}

	@Test
	public void onePetMessageForTwoPetRollsRecordsNothing()
	{
		tracker.handleNpcKill("Vorkath", 100, -1, LEVELS);
		tracker.handleMessage("You catch a shark.", 100, LEVELS);
		drops.onPetMessage(100, false);
		for (int t = 100; t <= 130; t++)
		{
			drops.resolve(t);
		}
		assertEquals(Collections.emptyList(), obtained);
	}

	@Test
	public void twoPetMessagesForTwoPetRollsRecordBoth()
	{
		tracker.handleNpcKill("Vorkath", 100, -1, LEVELS);
		tracker.handleMessage("You catch a shark.", 100, LEVELS);
		drops.onPetMessage(100, false);
		drops.onPetMessage(100, false);
		drops.resolve(100);
		assertEquals(2, obtained.size());
	}

	@Test
	public void waitingDropsAreRecordedOnLogout()
	{
		drops.onCollectionLogMessage("Draconic visage");
		drops.resolveWaiting(100);
		assertEquals(Collections.singletonList("Draconic visage@100"), obtained);
	}
}
