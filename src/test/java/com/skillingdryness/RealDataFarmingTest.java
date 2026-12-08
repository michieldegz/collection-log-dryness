package com.skillingdryness;

import com.google.gson.Gson;
import com.skillingdryness.data.SourceDefinitions;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

/** Replays in-game farming messages against the bundled sources.json. */
public class RealDataFarmingTest
{
	private static final DrynessTracker.Levels LEVELS = new DrynessTracker.Levels()
	{
		@Override
		public int level(String skill)
		{
			return 80;
		}

		@Override
		public boolean hasMaxExperience(String skill)
		{
			return false;
		}
	};

	private static DrynessTracker tracker() throws Exception
	{
		try (Reader r = new InputStreamReader(SkillingDrynessPlugin.class.getResourceAsStream("sources.json"),
			StandardCharsets.UTF_8))
		{
			return new DrynessTracker(new Gson().fromJson(r, SourceDefinitions.class));
		}
	}

	@Test
	public void strawberryAllotmentAsSeenInGame() throws Exception
	{
		DrynessTracker t = tracker();
		// 20:54 eating strawberries, 20:55 harvesting: strawberries enter the inventory, then the generic message
		t.noteItemsGained(Collections.singletonList("Strawberry"), 100);
		t.handleMessage("You begin to harvest the allotment.", 101, LEVELS);
		t.handleMessage("You have run out of inventory space.", 110, LEVELS);
		t.handleMessage("The allotment is now empty.", 140, LEVELS);
		ItemProgress root = t.progressFor("Tangleroot");
		assertEquals(1, root.rolls);
		assertEquals(187360 - 25 * 80, root.breakdown.get("Strawberries").averageOneIn(), 1e-6);
	}

	@Test
	public void herbPatchAsSeenInGame() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleMessage("You begin to harvest the herb patch.", 1, LEVELS);
		t.handleMessage("The herb patch is now empty.", 30, LEVELS);
		assertEquals(1, t.progressFor("Tangleroot").rolls);
	}

	@Test
	public void aerialFishingCountsFishingXpAtLakeMolch() throws Exception
	{
		DrynessTracker t = tracker();
		// Seen in-game: no "Your cormorant returns with its catch." message, but every catch gives Fishing XP
		t.handleXpDrop("FISHING", 10, 0, 5432, LEVELS);
		t.handleXpDrop("FISHING", 20, 0, 5432, LEVELS);
		t.handleXpDrop("COOKING", 25, 0, 5432, LEVELS);
		assertEquals(2, t.progressFor("Heron").breakdown.get("Aerial fishing").rolls);
		assertEquals(636833 - 25 * 80, t.progressFor("Heron").breakdown.get("Aerial fishing").averageOneIn(), 1e-6);
		assertEquals(2, t.progressFor("Golden tench").rolls);
		// Fishing XP elsewhere isn't aerial fishing
		t.handleXpDrop("FISHING", 30, 0, 12345, LEVELS);
		assertEquals(2, t.progressFor("Golden tench").rolls);
	}
}
