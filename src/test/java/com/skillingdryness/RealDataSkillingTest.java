package com.skillingdryness;

import com.google.gson.Gson;
import com.skillingdryness.data.SourceDefinitions;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** Replays the triggers added for wider collection log coverage against the bundled sources.json. */
public class RealDataSkillingTest
{
	private static final int LEVEL = 80;

	private static final DrynessTracker.Levels LEVELS = new DrynessTracker.Levels()
	{
		@Override
		public int level(String skill)
		{
			return LEVEL;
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

	private static double pet(int base)
	{
		return base - 25 * LEVEL;
	}

	@Test
	public void stallStealWithThievingXpRollsRockyAtTheStallsRate() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleMenuClick("Steal-from", "Baker's stall", 11730, 10, LEVELS);
		t.handleXpDrop("THIEVING", 11, 0, 10553, LEVELS);
		ItemProgress rocky = t.progressFor("Rocky");
		assertEquals(1, rocky.rolls);
		assertEquals(pet(124066), rocky.breakdown.get("Baker's stall").averageOneIn(), 1e-6);

		// The steal message no longer rolls on its own (the old pattern triggers are gone)
		t.handleMessage("You steal a cake.", 12, LEVELS);
		assertEquals(1, rocky.rolls);

		// Matched by object ID, whatever the stall is called in the menu
		t.handleMenuClick("Steal from", "Gem Stall", 6162, 20, LEVELS);
		t.handleXpDrop("THIEVING", 21, 0, 11678, LEVELS);
		assertEquals(pet(36490), rocky.breakdown.get("Gem stall").averageOneIn(), 1e-6);

		// A Sailing-era stall
		t.handleMenuClick("Steal-from", "Veg stall", 58100, 30, LEVELS);
		t.handleXpDrop("THIEVING", 31, 0, 0, LEVELS);
		assertEquals(pet(206777), rocky.breakdown.get("Veg stall (Sailing-era)").averageOneIn(), 1e-6);
		assertEquals(3, rocky.rolls);
	}

	@Test
	public void stallClickWithoutThievingXpDoesNotRoll() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleMenuClick("Steal-from", "Silk stall", 11729, 10, LEVELS);
		t.handleXpDrop("AGILITY", 11, 0, 10553, LEVELS);
		assertEquals(0, t.progressFor("Rocky").rolls);
	}

	@Test
	public void pickpocketsStillRollRocky() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleMessage("You pick the man's pocket.", 1, LEVELS);
		assertEquals(1, t.progressFor("Rocky").rolls);
	}

	@Test
	public void sqirkPickedRollsRocky() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleMenuClick("Pick-Fruit", "Sq'irk tree", 12943, 10, LEVELS);
		t.handleItemsGained(Collections.singletonList("Summer sq'irk"), 12, LEVELS);
		ItemProgress rocky = t.progressFor("Rocky");
		assertEquals(1, rocky.rolls);
		assertEquals(pet(10339), rocky.breakdown.get("Sq'irk tree").averageOneIn(), 1e-6);
	}

	@Test
	public void barroniteCrushRollsTheCamdozaalItems() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleMessage("You crush a barronite deposit with your hammer.", 1, LEVELS);
		assertEquals(1, t.progressFor("Barronite head").rolls);
		assertEquals(200, t.progressFor("Barronite head").breakdown.get("Barronite deposit").averageOneIn(), 1e-6);
		assertEquals(300, t.progressFor("Imcando hammer").breakdown.get("Barronite deposit").averageOneIn(), 1e-6);
		assertEquals(350, t.progressFor("Ancient globe").breakdown.get("Barronite deposit").averageOneIn(), 1e-6);
		// Only the researched trigger rolls them: one roll each
		assertEquals(1, t.progressFor("Ancient treatise").rolls);
	}

	@Test
	public void pendantOfAtesRollsOnAmoxliatlAndFrostNagua() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Amoxliatl", 1, 5524, LEVELS);
		ItemProgress pendant = t.progressFor("Pendant of Ates (inert)");
		assertEquals(1, pendant.rolls);
		assertEquals(25, pendant.breakdown.get("Amoxliatl").averageOneIn(), 1e-6);
		t.handleNpcKill("Frost Nagua", 2, 5524, LEVELS);
		assertEquals(2, pendant.rolls);
		assertEquals(100, pendant.breakdown.get("Frost Nagua").averageOneIn(), 1e-6);
	}

	@Test
	public void anglersPaintRollsOnPlayerTrawlCatchesOnly() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleMessage("You catch a marlin!", 1, LEVELS);
		ItemProgress paint = t.progressFor("Angler's paint");
		assertEquals(1, paint.rolls);
		assertEquals(18000, paint.breakdown.get("Marlin").averageOneIn(), 1e-6);
		t.handleMessage("You catch a giant krill!", 2, LEVELS);
		assertEquals(2, paint.rolls);
		// Crewmate catches roll the big fish but not the paint
		t.handleMessage("Jolly Jim catches a golden haddock!", 3, LEVELS);
		assertEquals(2, paint.rolls);
		assertEquals(1, t.progressFor("Golden haddock").rolls);
	}

	@Test
	public void trawlCatchesWithSpelledOutCountsRollOnce() throws Exception
	{
		// In-game 2026-12-16: "You catch three haddock!" wasn't counted. wiki Deep sea trawling: the rare fish (and
		// paint, Heron) roll "upon a successful catch (rather than rolling once for each fish caught)"
		DrynessTracker t = tracker();
		t.handleMessage("You catch three haddock!", 1, LEVELS);
		t.handleMessage("You catch three haddock!", 2, LEVELS);
		t.handleMessage("You catch a haddock!", 3, LEVELS);
		t.handleMessage("You catch 12 haddock!", 4, LEVELS);
		assertEquals("one roll per catch, not per fish", 4, t.progressFor("Golden haddock").rolls);
		assertEquals(4, t.progressFor("Angler's paint").rolls);
		t.handleMessage("Jolly Jim catches two haddock!", 5, LEVELS);
		assertEquals("crewmate catches with a count too", 5, t.progressFor("Golden haddock").rolls);
	}

	@Test
	public void crystalImplingCatchRollsElvenSignet() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleMenuClick("Catch", "Crystal impling", -1, 10, LEVELS);
		t.handleXpDrop("HUNTER", 11, 0, 13150, LEVELS);
		ItemProgress signet = t.progressFor("Elven signet");
		assertEquals(1, signet.rolls);
		assertEquals(128, signet.breakdown.get("Crystal impling").averageOneIn(), 1e-6);
	}

	@Test
	public void fishingTrawlerRewardRollsHeronAndTheAnglerOutfit() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleLoot("Fishing Trawler", 1, 1, LEVELS);
		ItemProgress heron = t.progressFor("Heron");
		assertEquals(1, heron.rolls);
		assertEquals(2500, heron.breakdown.get("Fishing Trawler (Heron)").averageOneIn(), 1e-6);
		assertEquals(1, t.progressFor("Angler hat").rolls);
	}

	@Test
	public void mimicKillRollsRingOfThirdAge() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("The Mimic", 1, 0, LEVELS);
		ItemProgress ring = t.progressFor("Ring of 3rd Age");
		assertEquals(1, ring.rolls);
		assertEquals(38, ring.breakdown.get("The Mimic").averageOneIn(), 1e-6);
	}

	@Test
	public void blastMineCountsExcavatingHardRockOnly() throws Exception
	{
		DrynessTracker t = tracker();
		// Collecting ore from the operator gives Mining XP too: that alone is no roll
		t.handleXpDrop("MINING", 5, 0, 5948, LEVELS);
		ItemProgress golem = t.progressFor("Rock golem");
		assertEquals(0, golem.rolls);
		t.handleMenuClick("Excavate", "Hard rock", 28579, 10, LEVELS);
		t.handleXpDrop("MINING", 12, 0, 5948, LEVELS);
		assertEquals(1, golem.rolls);
		assertEquals(pet(123600), golem.breakdown.get("Blast mine").averageOneIn(), 1e-6);
	}

	@Test
	public void volcanicSulphurIsAMineClickAndLovakiteNextToItCountsOnce() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleMenuClick("Mine", "Volcanic sulphur", 28497, 10, LEVELS);
		t.handleXpDrop("MINING", 12, 0, 5692, LEVELS);
		ItemProgress golem = t.progressFor("Rock golem");
		assertEquals(1, golem.rolls);
		assertEquals(pet(710000), golem.breakdown.get("Volcanic sulphur").averageOneIn(), 1e-6);

		// Lovakite in the same region: its message rolls, the XP drop adds nothing
		t.handleMessage("You manage to mine some lovakite.", 20, LEVELS);
		t.handleXpDrop("MINING", 20, 0, 5692, LEVELS);
		assertEquals(2, golem.rolls);
		assertEquals(1, golem.breakdown.get("Lovakite").rolls);
	}

	@Test
	public void sunstoneMessageRollsRockGolem() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleMessage("You manage to mine some sunstone.", 1, LEVELS);
		ItemProgress golem = t.progressFor("Rock golem");
		assertEquals(1, golem.rolls);
		assertEquals(pet(741600), golem.breakdown.get("Sunstone").averageOneIn(), 1e-6);
	}

	@Test
	public void grapeVineRollsTangleRootOnCheckHealthAndCoralWhenThePatchEmpties() throws Exception
	{
		DrynessTracker t = tracker();
		// wiki Grape vine: Check-health is its first option, so the pet rolls there (wiki Tangleroot, Drop rates)
		t.noteItemsGained(Collections.singletonList("Grapes"), 100);
		t.handleMessage("The vine patch is now empty.", 110, LEVELS);
		ItemProgress root = t.progressFor("Tangleroot");
		assertEquals("the last pick doesn't roll", 0, root.rolls);
		t.handleMenuClick("Check-health", "Grape vine", 11756, 120, LEVELS);
		t.handleXpDrop("FARMING", 122, 0, 0, LEVELS);
		assertEquals(1, root.rolls);
		assertEquals(pet(385426), root.breakdown.get("Grape vine").averageOneIn(), 1e-6);

		harvest(t, "Collect", "Umbral coral", 200, 6);
		assertEquals(2, root.rolls);
		assertEquals(pet(98364), root.breakdown.get("Coral").averageOneIn(), 1e-6);
		assertNull(root.breakdown.get("Herb patch"));
	}

	/** Clicks a grown patch, picks it {@code picks} times and empties it: RuneLite's PatchImplementation names. */
	private static void harvest(DrynessTracker t, String option, String crop, int tick, int picks)
	{
		long before = t.progressFor("Tangleroot").rolls;
		t.handleMenuClick(option, crop, 30500, tick, LEVELS);
		assertTrue("nothing to wait for before the first pick", t.harvestsAwaitingEmpty().isEmpty());
		for (int i = 1; i <= picks; i++)
		{
			t.handleXpDrop("FARMING", tick + 2 * i, 0, 0, LEVELS);
			t.expirePending(tick + 2 * i);
		}
		assertEquals("a pick that leaves something on the patch doesn't roll", before,
			t.progressFor("Tangleroot").rolls);
		assertEquals(1, t.harvestsAwaitingEmpty().size());
		// The plugin sees that the object no longer shows the crop
		t.harvestEmptied(t.harvestsAwaitingEmpty().get(0), tick + 2 * picks, LEVELS);
		assertTrue(t.harvestsAwaitingEmpty().isEmpty());
	}

	@Test
	public void patchesWithoutAnEmptyMessageRollOnceWhenTheyShowNoCrop() throws Exception
	{
		String[][] patches = {{"Pick", "Seaweed", "Giant seaweed", "7500"},
			{"Pick", "Bittercap Mushrooms", "Bittercap mushrooms", "7500"},
			{"Pick", "Belladonna", "Belladonna", "8000"}, {"Collect", "Elkhorn coral", "Coral", "98364"},
			{"Pick", "Marigold", "Flower patch", "281040"}, {"Pick", "Limpwurt plant", "Flower patch", "281040"},
			{"Pick", "White lily", "Flower patch", "281040"}, {"Pick", "Woad plant", "Flower patch", "281040"}};
		for (String[] patch : patches)
		{
			DrynessTracker t = tracker();
			harvest(t, patch[0], patch[1], 100, 5);
			ItemProgress root = t.progressFor("Tangleroot");
			assertEquals(patch[1], 1, root.rolls);
			assertEquals(patch[1], pet(Integer.parseInt(patch[3])), root.breakdown.get(patch[2]).averageOneIn(), 1e-6);
		}
	}

	@Test
	public void calcifiedRocksRollRockGolemForTheBoneShardsToo() throws Exception
	{
		// wiki Calcified rocks: 74 of 75 successes are bone shards; the message is in the wiki's crowdsourcing plugin
		DrynessTracker t = tracker();
		t.handleMessage("You manage to chip off some bone shards.", 1, LEVELS);
		t.handleMessage("You manage to mine a calcified deposit.", 5, LEVELS);
		ItemProgress golem = t.progressFor("Rock golem");
		assertEquals(2, golem.rolls);
		assertEquals(pet(741600), golem.breakdown.get("Calcified rocks (bone shards)").averageOneIn(), 1e-6);
	}
}
