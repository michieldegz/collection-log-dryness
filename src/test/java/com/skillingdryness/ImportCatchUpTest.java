package com.skillingdryness;

import java.util.*;
import static org.junit.Assert.*;
import org.junit.Test;

/** Import from the Loot Tracker and game counts, and catching up missed rolls from counts. */
public class ImportCatchUpTest extends TestSupport
{
	@Test
	public void importGivesOnlyTheNextOutfitPieceItsRolls() throws Exception
	{
		DrynessTracker t = tracker();
		java.util.List<DrynessTracker.ImportCandidate> c = importOf(t, "Reward cart (Wintertodt)", 3000);
		assertEquals(3000, line(c, "Pyromancer garb").getCount());
		assertEquals(1 / 152.22, line(c, "Pyromancer garb").p, 1e-9);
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
	public void revenantImportUsesTheOffTaskRate() throws Exception
	{
		DrynessTracker t = tracker();
		java.util.Map<String, Long> counts = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		counts.put("Revenant dragon", 1000L);
		DrynessTracker.ImportCandidate craw = t.importCandidates(counts, null, "test", new TestLevels()).stream()
			.filter(c -> c.item.equals("Craw's bow (u)")).findFirst().orElseThrow(AssertionError::new);
		DrynessTracker t2 = tracker();
		t2.handleNpcKill("Revenant dragon", 1, 0, new TestLevels());
		assertEquals(oneIn(t2, "Craw's bow (u)", "Revenant dragon"), 1 / craw.p, 1);
	}

	@Test
	public void wallBeastLootTrackerRecordImports() throws Exception
	{
		DrynessTracker t = tracker();
		assertEquals(true, t.hasActivity("Hole in the wall"));
		assertEquals(100, line(importOf(t, "Hole in the wall", 100), "Mystic hat (light)").getCount());
	}

	@Test
	public void colosseumAndDoomLootTrackerRecordsImport() throws Exception
	{
		DrynessTracker t = real();
		assertTrue(t.hasActivity("Fortis Colosseum"));
		assertTrue(t.hasActivity("Doom of Mokhaiotl"));
		assertTrue(line(importOf(t, "Fortis Colosseum", 50), "Echo crystal") != null);
		assertTrue(line(importOf(t, "Doom of Mokhaiotl", 80), "Avernic treads") != null);
	}

	@Test
	public void littleNightmarePastKillsAreEstimated() throws Exception
	{
		DrynessTracker t = tracker();
		assertTrue(line(importOf(t, "The Nightmare", 500), "Little Nightmare").isTypicalRate());
	}

	@Test
	public void oborKillCountCatchesUpTheChest() throws Exception
	{
		DrynessTracker t = tracker();
		assertEquals(50, line(importOf(t, "Obor", 50), "Hill giant club").getCount());
	}

	@Test
	public void p01_catchUpDoesNotResurrectDismissedRolls()
	{
		DrynessTracker t = synth();
		t.updateOwned("Hand", false);
		assertEquals(500, t.catchUp("Demon", 500, 0, L).get(0).count);
		assertTrue(t.removeEarlierRolls("Hand", "Demon"));
		// One kill without its loot event (filled quietly by the plugin)
		t.catchUp("Demon", 501, 0, L);
		assertEquals(1, t.progressFor("Hand").rolls);
		// The next kill-count message
		t.handleNpcKill("Demon", 10, 0, L);
		t.catchUp("Demon", 502, 0, L);
		assertEquals("dismissed 500 must stay dismissed", 2, t.progressFor("Hand").rolls);
	}

	@Test
	public void p02_manualAddAfterDismissNotSubtractedTwice()
	{
		DrynessTracker t = synth();
		t.updateOwned("Hand", false);
		t.catchUp("Demon", 500, 0, L);
		t.removeEarlierRolls("Hand", "Demon");
		t.addEarlierRolls("Hand", "Demon", 500, 0.01);
		// 1000 kills now, none of the extra 500 tracked
		t.catchUp("Demon", 1000, 0, L);
		assertEquals(1000, t.progressFor("Hand").rolls);
	}

	@Test
	public void p03_catchUpFillsFixedRateItemsOfDt2Boss() throws Exception
	{
		DrynessTracker t = real();
		t.updateOwned("Baron", false);
		t.updateOwned("Ice quartz", false);
		List<DrynessTracker.ImportCandidate> added = t.catchUp("Duke Sucellus", 300, 0, L);
		assertTrue("Baron (fixed 1/2500) should be caught up", added.stream().anyMatch(c -> c.item.equals("Baron")));
	}

	@Test
	public void p04_catchUpLeavesNexlingToImportBecauseItScalesWithTheShare() throws Exception
	{
		// wiki Nex: the Nexling's chance is "affected by their contribution", so past kills' rate isn't known
		DrynessTracker t = real();
		t.updateOwned("Nexling", false);
		List<DrynessTracker.ImportCandidate> added = t.catchUp("Nex", 100, 0, L);
		assertTrue(added.stream().noneMatch(c -> c.item.equals("Nexling")));
	}

	@Test
	public void p05_importSeesReceivedItemUnderGameName() throws Exception
	{
		DrynessTracker t = real();
		Map<String, Set<String>> received = new HashMap<>();
		received.put("Kraken", new HashSet<>(Collections.singletonList("Trident of the seas (full)")));
		received.put("Crawling Hand", new HashSet<>(Collections.singletonList("Crawling hand")));
		Map<String, Long> counts = new HashMap<>();
		counts.put("Kraken", 2000L);
		counts.put("Crawling Hand", 600L);
		for (DrynessTracker.ImportCandidate c : t.importCandidates(counts, received, "lt", L))
		{
			if (c.item.equals("Trident of the Seas") || c.item.equals("Crawling hand (item)"))
			{
				assertTrue(c.item + " was received per Loot Tracker", c.alreadyHave);
			}
		}
	}

	@Test
	public void p17_importThenCatchUpNoDouble()
	{
		DrynessTracker t = synth();
		t.updateOwned("Hand", false);
		t.applyImports(t.importCandidates(Collections.singletonMap("Demon", 900L), null, "lt", L));
		t.catchUp("Demon", 1000, 0, L);
		assertEquals(1000, t.progressFor("Hand").rolls);
		t.catchUp("Demon", 1000, 0, L);
		assertEquals(1000, t.progressFor("Hand").rolls);
	}

	@Test
	public void q01_oneOutsideCountNeverImportsAnItemUnderTwoLabels() throws Exception
	{
		DrynessTracker t = real();
		List<String> problems = new ArrayList<>();
		for (String k : t.activityNames())
		{
			Map<String, Set<String>> labels = new HashMap<>();
			for (DrynessTracker.ImportCandidate c : t.importCandidates(Collections.singletonMap(k, 1_000_000L), null, "x", L))
			{
				labels.computeIfAbsent(c.item, x -> new TreeSet<>()).add(c.label);
			}
			labels.forEach((item, ls) -> { if (ls.size() > 1) problems.add(k + " -> " + item + " " + ls); });
		}
		assertEquals(problems.toString(), 0, problems.size());
	}

	@Test
	public void defaultUsualRunsAreTheRunsTheDataShows()
	{
		// The settings' defaults keep Import...'s rates as they were (run_sources.json "Rates shown: ...")
		java.util.Set<String> none = new java.util.HashSet<>();
		assertEquals(123.94, 1 / RunRewards.cox(30000, 30000, false, 1, -1).get("Dexterous prayer scroll"), 0.01);
		assertEquals(86.45, 1 / RunRewards.tob(false, 4, 0).get("Avernic defender hilt"), 0.01);
		assertEquals(61.74, 1 / RunRewards.toa(300, 1, 25000, 0, none).get("Osmumten's fang"), 0.01);
		assertEquals(102, 1 / RunRewards.tfa(2, 0.5, none).get("Rondache"), 0.01);
	}

	@Test
	public void importUsesTheUsualShareAndRun() throws Exception
	{
		DrynessTracker t = real();
		DrynessTracker.Levels usual = new DrynessTracker.Levels()
		{
			public int level(String s) { return 80; }
			public boolean hasMaxExperience(String s) { return false; }
			public double usualContribution(String npc) { return "Nex".equals(npc) ? 0.25 : 1; }
			public Map<String, Double> usualRunChances(String model)
			{
				return RunTracker.COX.equals(model) ? Collections.singletonMap("Twisted bow", 1.0 / 10000) : null;
			}
		};
		DrynessTracker.ImportCandidate horn = null;
		for (DrynessTracker.ImportCandidate c : t.importCandidates(Collections.singletonMap("Nex", 100L), null, "x", usual))
		{
			if (c.item.equals("Nihil horn")) horn = c;
		}
		// Nex's 1/258 at a quarter of the damage
		assertEquals(1.0 / (258 / 0.25), horn.p, 1e-12);
		DrynessTracker.ImportCandidate tbow = null;
		for (DrynessTracker.ImportCandidate c : t.importCandidates(Collections.singletonMap("Chambers of Xeric", 10L), null, "x", usual))
		{
			if (c.item.equals("Twisted bow")) tbow = c;
		}
		assertEquals(1.0 / 10000, tbow.p, 1e-12);
	}

	@Test
	public void aSmallerNumberByHandReplacesTheCaughtUpRolls()
	{
		DrynessTracker t = synth();
		t.updateOwned("Hand", false);
		t.catchUp("Demon", 1000, 0, L);
		t.removeEarlierRolls("Hand", "Demon");
		t.addEarlierRolls("Hand", "Demon", 300, 0.01);
		t.catchUp("Demon", 1000, 0, L);
		assertEquals(300, t.progressFor("Hand").rolls);
		// Later kills on mobile still fill in
		t.catchUp("Demon", 1050, 0, L);
		assertEquals(350, t.progressFor("Hand").rolls);
	}

	@Test
	public void afterAResetANumberByHandTakesThePlaceOfTheOldRolls()
	{
		DrynessTracker t = synth();
		t.updateOwned("Hand", false);
		t.catchUp("Demon", 500, 0, L);
		t.reset("Hand");
		t.catchUp("Demon", 500, 0, L);
		assertEquals(0, t.progressFor("Hand").rolls);
		t.addEarlierRolls("Hand", "Demon", 300, 0.01);
		t.catchUp("Demon", 900, 0, L);
		assertEquals(700, t.progressFor("Hand").rolls);
	}

	@Test
	public void aSecondImportDoesntOfferTheKeysUnderTheChest() throws Exception
	{
		for (String boss : new String[]{"Obor", "Bryophyta"})
		{
			DrynessTracker t = tracker();
			t.applyImports(importOf(t, boss, 1000));
			assertEquals(boss, 0, importOf(t, boss, 1000).size());
		}
	}

	@Test
	public void runningTotalsSavedByTheChatCommandsPluginAreKnown() throws Exception
	{
		DrynessTracker t = tracker();
		assertTrue(t.hasActivity("bird's egg offerings"));
		assertTrue(t.hasActivity("hallowed sepulchre floor 5"));
		assertEquals(40, line(importOf(t, "hallowed sepulchre floor 5", 40), "Giant Squirrel").getCount());
	}
}
