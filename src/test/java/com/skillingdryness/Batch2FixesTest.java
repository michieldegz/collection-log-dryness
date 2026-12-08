package com.skillingdryness;

import com.google.gson.Gson;
import com.skillingdryness.data.SourceDefinitions;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import org.junit.Test;

/** Replays the fixes from the minigames, bosses, clue and unusual-setup reviews against the bundled sources.json. */
public class Batch2FixesTest
{
	private static final class TestLevels implements DrynessTracker.Levels
	{
		final Map<Integer, Integer> varbits = new HashMap<>();
		String task;
		String awakened;

		@Override
		public boolean awakened(String npc)
		{
			return npc.equalsIgnoreCase(awakened);
		}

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

		@Override
		public int varbit(int id)
		{
			return varbits.getOrDefault(id, 0);
		}

		@Override
		public boolean onSlayerTask(String t)
		{
			return t.equalsIgnoreCase(task);
		}
	}

	private static DrynessTracker tracker() throws Exception
	{
		try (Reader r = new InputStreamReader(SkillingDrynessPlugin.class.getResourceAsStream("sources.json"),
			StandardCharsets.UTF_8))
		{
			return new DrynessTracker(new Gson().fromJson(r, SourceDefinitions.class));
		}
	}

	private static double oneIn(DrynessTracker t, String item, String label)
	{
		return t.progressFor(item).breakdown.get(label).averageOneIn();
	}

	@Test
	public void pyromancerRollsOnlyTheNextPieceInOrder() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleLoot("Reward cart (Wintertodt)", 1, 1, levels);
		assertEquals(150, oneIn(t, "Pyromancer garb", "Reward cart (Wintertodt)"), 1e-6);
		assertEquals(0, t.progressFor("Pyromancer hood").rolls);

		t.updateOwned("Pyromancer garb", true);
		t.handleLoot("Reward cart (Wintertodt)", 1, 10, levels);
		assertEquals(1, t.progressFor("Pyromancer hood").rolls);
		assertEquals(150, oneIn(t, "Pyromancer hood", "Reward cart (Wintertodt)"), 1e-6);
		assertEquals(0, t.progressFor("Pyromancer boots").rolls);
	}

	@Test
	public void anglerSplitsTheChanceOverMissingPieces() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleLoot("Fishing Trawler", 1, 1, levels);
		assertEquals(48, oneIn(t, "Angler boots", "Fishing Trawler"), 1e-6);

		t.updateOwned("Angler hat", true);
		t.updateOwned("Angler top", true);
		t.handleLoot("Fishing Trawler", 1, 10, levels);
		// 1/12 over the two missing pieces; the average of 1/48 and 1/24
		assertEquals(2, t.progressFor("Angler boots").rolls);
		assertEquals(1 / (1 - (1 - 1.0 / 48) * (1 - 1.0 / 24)) , 1 / t.progressFor("Angler boots")
			.breakdown.get("Fishing Trawler").chanceToHaveByNow(), 1e-6);
	}

	@Test
	public void lunarChestRollsOnlyTheDefeatedMoonsSets() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		levels.varbits.put(9858, 1);
		t.handleLoot("Lunar Chest", 1, 1, levels);
		assertEquals(224, oneIn(t, "Blood Moon helm", "Lunar Chest"), 1e-6);
		assertEquals(0, t.progressFor("Blue Moon helm").rolls);
		assertEquals(0, t.progressFor("Eclipse atlatl").rolls);

		// Nothing known: all three sets
		levels.varbits.clear();
		t.handleLoot("Lunar Chest", 1, 10, levels);
		assertEquals(1, t.progressFor("Eclipse atlatl").rolls);
	}

	@Test
	public void drakeUsesTheOnTaskRateOnlyOnTask() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleNpcKill("Drake", 1, 0, levels);
		assertEquals(2560, oneIn(t, "Drake's claw", "Drake"), 1e-6);
		levels.task = "Drakes";
		t.handleNpcKill("Drake", 20, 0, levels);
		assertEquals(2, t.progressFor("Drake's claw").rolls);
		assertEquals(1 / (1 - (1 - 1.0 / 2560) * (1 - 1.0 / 512)), 1 / t.progressFor("Drake's claw")
			.breakdown.get("Drake").chanceToHaveByNow(), 1e-6);
	}

	@Test
	public void freeToPlayWorldsOnlyRollFreeToPlayContent() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.setMembersWorld(false);
		t.handleMessage("You catch a swordfish.", 1, levels);
		assertEquals(0, t.progressFor("Heron").rolls);
		t.handleNpcKill("Obor", 10, 0, levels);
		assertEquals(1, t.progressFor("Giant champion scroll").rolls);
		t.setMembersWorld(true);
		t.handleMessage("You catch a swordfish.", 20, levels);
		assertEquals(1, t.progressFor("Heron").rolls);
	}

	@Test
	public void wallBeastLootIsReportedForTheHoleInTheWall() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Hole in the wall", 1, 0, new TestLevels());
		assertEquals(512, oneIn(t, "Mystic hat (light)", "Wall beast"), 1e-6);
	}

	@Test
	public void mimicRollsThirdAgeOnTopOfTheCasket() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("The Mimic", 1, 0, new TestLevels());
		assertEquals(5244, oneIn(t, "3rd Age platebody", "The Mimic"), 1e-6);
		assertNull(t.progressFor("3rd Age platebody").breakdown.get("Clue Scroll (Master)"));
	}

	@Test
	public void soakedPageIgnoresTheDuplicateReplacementRows() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleLoot("Reward pool (Tempoross)", 1, 1, new TestLevels());
		assertEquals(8000 / 149.0, oneIn(t, "Soaked page", "Reward pool (Tempoross)"), 0.01);
	}

	@Test
	public void awakenedKillsTripleTheUniqueTable() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		levels.awakened = "Vardorvis";
		t.handleNpcKill("Vardorvis", 1, 0, levels);
		assertEquals(1088 / 3.0, oneIn(t, "Ultor vestige", "Vardorvis"), 1e-6);
		// The pet and the secondary table are unchanged
		assertEquals(3000, oneIn(t, "Butch", "Vardorvis"), 1e-6);
	}

	@Test
	public void royalTitansPagesOnlyRollsJustThePet() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Branda the Fire Queen", 1, 0, new TestLevels(), java.util.Collections.singleton("Bran"));
		assertEquals(1, t.progressFor("Bran").rolls);
		assertEquals(0, t.progressFor("Fire element staff crown").rolls);
	}

	@Test
	public void sacrificeAndDestroyRollThePetAtDoubleRate() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleMessage("You don't feel lucky during your sacrifice.", 1, levels);
		assertEquals(1500, oneIn(t, "Bran", "Royal Titans (Sacrifice)"), 1e-6);
		t.handleLoot(SkillingDrynessPlugin.ARAXXOR_DESTROY, 1, 10, levels);
		assertEquals(1500, oneIn(t, "Nid", "Araxxor (Destroy)"), 1e-6);
		assertEquals(0, t.progressFor("Araxyte fang").rolls);
	}

	@Test
	public void sepulchreCoffinUsesTheFloorFromTheCompletionMessages()
	{
		RunTracker rt = new RunTracker();
		java.util.function.IntUnaryOperator none = id -> 0;
		assertEquals(1 / 40.0, rt.chances(RunTracker.SEPULCHRE_COFFIN, none, none, java.util.Collections.emptySet())
			.get("Strange old lockpick"), 1e-12);
		rt.onRegion(9565);
		assertEquals(1 / 200.0, rt.chances(RunTracker.SEPULCHRE_COFFIN, none, none, java.util.Collections.emptySet())
			.get("Strange old lockpick"), 1e-12);
		rt.onChat("You have completed Floor 2 of the Hallowed Sepulchre! Total completions: 12.");
		assertEquals(1 / 90.0, rt.chances(RunTracker.SEPULCHRE_COFFIN, none, none, java.util.Collections.emptySet())
			.get("Strange old lockpick"), 1e-12);
	}

	private static java.util.List<DrynessTracker.ImportCandidate> importOf(DrynessTracker t, String name, long n)
	{
		Map<String, Long> counts = new HashMap<>();
		counts.put(name, n);
		return t.importCandidates(counts, null, "test", new TestLevels());
	}

	private static DrynessTracker.ImportCandidate line(java.util.List<DrynessTracker.ImportCandidate> c, String item)
	{
		return c.stream().filter(x -> x.getItem().equals(item)).findFirst().orElse(null);
	}

	@Test
	public void importGivesOnlyTheNextOutfitPieceItsRolls() throws Exception
	{
		DrynessTracker t = tracker();
		java.util.List<DrynessTracker.ImportCandidate> c = importOf(t, "Reward cart (Wintertodt)", 3000);
		assertEquals(3000, line(c, "Pyromancer garb").getCount());
		assertEquals(1 / 150.0, line(c, "Pyromancer garb").p, 1e-9);
		assertNull(line(c, "Pyromancer hood"));
		assertNull(line(c, "Pyromancer boots"));

		t.updateOwned("Pyromancer garb", true);
		c = importOf(t, "Reward cart (Wintertodt)", 3000);
		// When the hood started rolling isn't known: offered, not ticked
		assertEquals(true, line(c, "Pyromancer hood").isTypicalRate());
		assertNull(line(c, "Pyromancer robe"));
	}

	@Test
	public void importUsesOnTaskRatesUnticked() throws Exception
	{
		DrynessTracker t = tracker();
		DrynessTracker.ImportCandidate claw = line(importOf(t, "Drake", 1000), "Drake's claw");
		assertEquals(1 / 512.0, claw.p, 1e-9);
		assertEquals(true, claw.isTypicalRate());
	}

	@Test
	public void wallBeastLootTrackerRecordImports() throws Exception
	{
		DrynessTracker t = tracker();
		assertEquals(true, t.hasActivity("Hole in the wall"));
		assertEquals(100, line(importOf(t, "Hole in the wall", 100), "Mystic hat (light)").getCount());
	}
}
