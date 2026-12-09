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
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** Replays the fixes from the minigames, bosses, clue and unusual-setup reviews against the bundled sources.json. */
public class Batch2FixesTest
{
	private static class TestLevels implements DrynessTracker.Levels
	{
		final Map<Integer, Integer> varbits = new HashMap<>();
		String task;
		String awakened;
		boolean skulled;
		boolean ring;
		int team = 1;

		@Override
		public int teamSize(String npc)
		{
			return team;
		}

		@Override
		public boolean skulled()
		{
			return skulled;
		}

		@Override
		public boolean ringOfWealth()
		{
			return ring;
		}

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
		t.handleNpcKill("Scurrius", 10, 0, levels);
		assertEquals(1, t.progressFor("Scurrius' spine").rolls);
		// Members' items on a free-to-play table don't roll there
		t.handleNpcKill("Obor", 12, 0, levels);
		assertEquals(0, t.progressFor("Giant champion scroll").rolls);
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

	@Test
	public void raidModelFixes()
	{
		java.util.Set<String> none = java.util.Collections.emptySet();
		// TFA: no fragments once all four are owned
		java.util.Set<String> fragments = new java.util.HashSet<>(RunRewards.TFA_FRAGMENTS);
		for (String f : RunRewards.TFA_FRAGMENTS)
		{
			assertNull(RunRewards.tfa(4, 0.25, fragments).get(f));
		}
		// Fortis: missing armour pieces first
		java.util.Set<String> twoPieces = new java.util.HashSet<>(java.util.Arrays.asList("Sunfire fanatic helm",
			"Sunfire fanatic cuirass"));
		double missingOne = RunRewards.fortis(12, twoPieces).get("Sunfire fanatic chausses");
		double split = RunRewards.fortis(12, none).get("Sunfire fanatic chausses");
		assertEquals(true, missingOne > 2.5 * split);
		assertNull(RunRewards.fortis(12, twoPieces).get("Sunfire fanatic helm"));
		assertEquals(110.0 / 4800, RunRewards.fortis(12, none).get("Uncut onyx"), 1e-12);
		// ToA without points: thread and jewels still roll
		Map<String, Double> toa = RunRewards.toa(300, 1, 0, 0, none);
		assertEquals(0.1, toa.get("Thread of Elidinis"), 1e-12);
		assertNull(toa.get("Tumeken's guardian"));
		// CoX: two different common drops out of 33
		Map<String, Double> cox = RunRewards.cox(30_000, 30_000, false, 1, -1);
		assertEquals((1 - cox.get("Olmlet") * 53) * 2.0 / 33, cox.get("Dark relic"), 1e-12);
	}

	@Test
	public void toaProtectionCountsEveryMode()
	{
		RunTracker rt = new RunTracker();
		rt.onChat("Your completed Tombs of Amascut count is: 10.");
		rt.onChat("Your completed Tombs of Amascut: Expert Mode count is: 5.");
		java.util.function.IntUnaryOperator none = id -> 0;
		// 15 completions: the thread's chance is at its best (3/10)
		assertEquals(0.3, rt.chances(RunTracker.TOA, none, none, java.util.Collections.emptySet())
			.get("Thread of Elidinis"), 1e-12);
	}

	@Test
	public void tobRewardClaimedAgainIsTheSameRaid()
	{
		RunTracker rt = new RunTracker();
		rt.onTobParty(5);
		rt.onRewardRolled(RunTracker.TOB);
		assertEquals(true, rt.alreadyRolled(RunTracker.TOB));
		java.util.function.IntUnaryOperator none = id -> 0;
		rt.onRegion(12613);
		assertEquals(false, rt.alreadyRolled(RunTracker.TOB));
	}

	@Test
	public void itemNamesAreValidConfigKeys() throws Exception
	{
		// RuneLite's ConfigManager rejects keys containing ':' or starting with '$'
		for (String file : new String[]{"sources.json", "run_sources.json"})
		{
			try (Reader r = new InputStreamReader(SkillingDrynessPlugin.class.getResourceAsStream(file),
				StandardCharsets.UTF_8))
			{
				for (com.skillingdryness.data.SourceDefinition src : new Gson().fromJson(r, SourceDefinitions.class).sources)
				{
					for (String item : src.items)
					{
						assertEquals(item, false, item.contains(":") || item.startsWith("$"));
					}
				}
			}
		}
	}

	@Test
	public void caseOnlyRenamesMoveTheProgress() throws Exception
	{
		DrynessTracker t = tracker();
		Map<String, ItemProgress> saved = new HashMap<>();
		ItemProgress p = new ItemProgress();
		p.rolls = 500;
		saved.put("tanzanite fang", p);
		java.util.Set<String> moved = t.setProgress(saved);
		assertEquals(java.util.Collections.singleton("tanzanite fang"), moved);
		assertEquals(500, t.getProgress().get("Tanzanite fang").rolls);
	}

	@Test
	public void hydraRingPiecesComeInOrder() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Alchemical Hydra", 1, 0, new TestLevels());
		assertEquals(181.1, oneIn(t, "Hydra's eye", "Alchemical Hydra"), 0.1);
		assertEquals(0, t.progressFor("Hydra's heart").rolls);
		t.updateOwned("Hydra's eye", true);
		t.handleNpcKill("Alchemical Hydra", 20, 0, new TestLevels());
		assertEquals(1, t.progressFor("Hydra's fang").rolls);
	}

	@Test
	public void oborKillCountCatchesUpTheChest() throws Exception
	{
		DrynessTracker t = tracker();
		assertEquals(50, line(importOf(t, "Obor", 50), "Hill giant club").getCount());
	}

	@Test
	public void aDropSeenOnlyInTheCollectionLogEndsTheStreak() throws Exception
	{
		DrynessTracker t = tracker();
		t.updateOwned("Quetzin", false, true);
		t.handleLoot("Hunters' loot sack (expert)", 1, 1, new TestLevels());
		// Got it on mobile: the log now shows it
		t.updateOwned("Quetzin", true, true);
		assertEquals(0, t.progressFor("Quetzin").rolls);
		assertEquals(java.util.Collections.singletonList(1L), t.progressFor("Quetzin").history);
	}

	@Test
	public void markingAnItemByHandKeepsItsRolls() throws Exception
	{
		DrynessTracker t = tracker();
		t.updateOwned("Quetzin", false, true);
		t.handleLoot("Hunters' loot sack (expert)", 1, 1, new TestLevels());
		t.updateOwned("Quetzin", true, false);
		t.updateOwned("Quetzin", false, false);
		assertEquals(1, t.progressFor("Quetzin").rolls);
		// The log read after an un-mark doesn't end the streak either
		t.updateOwned("Quetzin", true, true);
		assertEquals(1, t.progressFor("Quetzin").rolls);
	}

	@Test
	public void quetzinIsCountedFromExpertAndMasterSacksOnly() throws Exception
	{
		assertEquals(java.util.Arrays.asList("Hunters' loot sack (expert)", "Hunters' loot sack (master)"),
			tracker().rolledBy("Quetzin"));
	}

	@Test
	public void continuousActionsRollPerXpDrop() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleMenuClick("Chop", "Engorged bloodwood tree", 10048, 1, levels);
		t.handleXpDrop("WOODCUTTING", 5, 0, 10874, levels);
		t.handleXpDrop("WOODCUTTING", 9, 0, 10874, levels);
		t.handleXpDrop("WOODCUTTING", 13, 0, 10874, levels);
		assertEquals(3, t.progressFor("Beaver").breakdown.get("Engorged bloodwood tree").rolls);
		// A regular bloodwood tree is still one roll per click
		t.handleMenuClick("Chop", "Bloodwood tree", -1, 100, levels);
		t.handleXpDrop("WOODCUTTING", 104, 0, 10874, levels);
		t.handleXpDrop("WOODCUTTING", 108, 0, 10874, levels);
		assertEquals(1, t.progressFor("Beaver").breakdown.get("Bloodwood tree").rolls);
	}

	@Test
	public void revenantsUseTheSkullAndTaskRates() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleNpcKill("Revenant knight", 1, 0, levels);
		double base = oneIn(t, "Craw's bow (u)", "Revenant knight");
		double emblem = oneIn(t, "Ancient emblem", "Revenant knight");
		DrynessTracker t2 = tracker();
		levels.task = "Revenants";
		levels.skulled = true;
		t2.handleNpcKill("Revenant knight", 1, 0, levels);
		assertEquals(base * 0.2 * 0.55, oneIn(t2, "Craw's bow (u)", "Revenant knight"), base * 0.01);
		// Skulled, the emblem is rarer
		assertEquals(emblem * 3.3, oneIn(t2, "Ancient emblem", "Revenant knight"), emblem * 0.01);
	}

	@Test
	public void skulledMaledictusKeepsTheGuaranteedEmblemOrTotem() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		levels.skulled = true;
		t.handleNpcKill("Revenant maledictus", 1, 0, levels);
		// The skull only changes the two table rolls: the emblem or totem stays about one in two
		assertEquals(2.0, oneIn(t, "Ancient emblem", "Revenant maledictus"), 0.05);
		assertEquals(2.0, oneIn(t, "Ancient totem", "Revenant maledictus"), 0.05);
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
	public void colosseumAndDoomLootTrackerRecordsImport() throws Exception
	{
		DrynessTracker t = EdgeProbeTest.real();
		assertTrue(t.hasActivity("Fortis Colosseum"));
		assertTrue(t.hasActivity("Doom of Mokhaiotl"));
		assertTrue(line(importOf(t, "Fortis Colosseum", 50), "Echo crystal") != null);
		assertTrue(line(importOf(t, "Doom of Mokhaiotl", 80), "Avernic treads") != null);
	}

	@Test
	public void ringOfWealthUsesTheRareDropTableRingRate() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleNpcKill("Abyssal demon", 1, 0, levels);
		double base = oneIn(t, "Shield left half", "Abyssal demon");
		DrynessTracker t2 = tracker();
		levels.ring = true;
		t2.handleNpcKill("Abyssal demon", 1, 0, levels);
		// The ring removes 113 of the mega-rare table's 128 slots: about 8.5 times as likely
		assertEquals(base * 15 / 128, oneIn(t2, "Shield left half", "Abyssal demon"), base * 0.02);
	}

	@Test
	public void ringOfWealthAtMonstersThatRollTwice() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		levels.ring = true;
		t.handleNpcKill("Zulrah", 1, 0, levels);
		// wiki: 1/780.78 per roll with the ring, two rolls per kill
		assertEquals(1 / (1 - Math.pow(1 - 1 / 780.78, 2)), oneIn(t, "Shield left half", "Zulrah"), 1);
	}

	@Test
	public void littleNightmareGoesByTeamSize() throws Exception
	{
		for (int team : new int[]{1, 2, 7})
		{
			DrynessTracker t = tracker();
			TestLevels levels = new TestLevels();
			levels.team = team;
			t.handleNpcKill("The Nightmare", 1, 0, levels);
			assertEquals(Math.min(800.0 * team, 4000), oneIn(t, "Little Nightmare", "The Nightmare"), 1e-6);
		}
	}

	@Test
	public void scurryOnlyForTheTopDamagerAndYamaNeedsFifteenPercent()
	{
		RunTracker rt = new RunTracker();
		// A duo: 60% is always the most damage, 40% never
		rt.onHit("Scurrius", 60, true, false, false, 1, () -> 2);
		rt.onHit("Scurrius", 40, false, true, false, 2, () -> 2);
		assertEquals(1, rt.contribution("Scurrius"), 1e-9);
		rt.endFights();
		rt.onHit("Scurrius", 40, true, false, false, 1, () -> 2);
		rt.onHit("Scurrius", 60, false, true, false, 2, () -> 2);
		assertEquals(0, rt.contribution("Scurrius"), 1e-9);
		// A third player joining later: in a trio less than half is only an estimate, not zero
		rt.endFights();
		rt.onHit("Scurrius", 45, true, false, false, 1, () -> 2);
		rt.onHit("Scurrius", 35, false, true, false, 2, () -> 2);
		rt.onHit("Scurrius", 20, false, true, false, 40, () -> 3);
		assertEquals(0.45, rt.contribution("Scurrius"), 1e-9);
	}

	@Test
	public void yamaBelowFifteenPercentRollsNothing() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels()
		{
			@Override
			public double contribution(String npc)
			{
				return 0.1;
			}
		};
		t.handleNpcKill("Yama", 1, 0, levels);
		assertEquals(0, t.progressFor("Yami").rolls);
		assertEquals(0, t.progressFor("Soulflame horn").rolls);
	}

	@Test
	public void littleNightmarePastKillsAreEstimated() throws Exception
	{
		DrynessTracker t = tracker();
		assertTrue(line(importOf(t, "The Nightmare", 500), "Little Nightmare").isTypicalRate());
	}

	@Test
	public void wildernessGiantKeysOnFreeWorlds() throws Exception
	{
		DrynessTracker t = tracker();
		t.setMembersWorld(false);
		t.handleNpcKill("Hill Giant", 1, 12348, new TestLevels());
		assertEquals(1, t.progressFor("Giant key").rolls);
		assertEquals(64, oneIn(t, "Giant key", "Hill Giant (Wilderness)"), 1e-6);
		t.handleNpcKill("Moss giant", 2, 12603, new TestLevels());
		assertEquals(1, t.progressFor("Mossy key").rolls);
	}

	@Test
	public void shayzienCryptSkeletonsDontRollTheCatacombsTable() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Skeleton", 1, 5786, new TestLevels());
		assertEquals(0, t.progressFor("Ancient shard").rolls);
		t.handleNpcKill("Hill Giant", 2, 5786, new TestLevels());
		assertEquals(1, t.progressFor("Ancient shard").rolls);
	}

	@Test
	public void ordinarySlayerMonstersRollTheBattlestaffs() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Dust devil", 1, 12345, new TestLevels());
		assertEquals(4000, oneIn(t, "Dust battlestaff", "Dust devil"), 1e-6);
		t.handleNpcKill("Waterfiend", 2, 12345, new TestLevels());
		assertEquals(3000, oneIn(t, "Mist battlestaff", "Waterfiend"), 1e-6);
	}

	@Test
	public void chompyChickNeedsTheEliteDiaryAndSkullHalvesTheStronghold() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleNpcKill("Chompy bird", 1, 0, levels);
		assertEquals(0, t.progressFor("Chompy chick").rolls);
		levels.varbits.put(4474, 1);
		t.handleNpcKill("Chompy bird", 2, 0, levels);
		assertEquals(1, t.progressFor("Chompy chick").rolls);
		t.handleNpcKill("Ankou", 3, 6556, new TestLevels());
		assertEquals(0, t.progressFor("Left skull half").rolls);
		t.handleNpcKill("Ankou", 4, 7757, new TestLevels());
		assertEquals(1, t.progressFor("Left skull half").rolls);
		// The Sepulchre of Death's south-west room
		t.handleNpcKill("Ankou", 5, 7756, new TestLevels());
		assertEquals(2, t.progressFor("Left skull half").rolls);
	}

	@Test
	public void frozenTearOnlyInTheRuinsAndNoxiousPiecesShareOneChance() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Blue dragon", 1, 11673, new TestLevels());
		assertEquals(0, t.progressFor("Frozen tear").rolls);
		t.handleNpcKill("Blue dragon", 2, 6550, new TestLevels());
		assertEquals(1, t.progressFor("Frozen tear").rolls);
		t.handleNpcKill("Araxxor", 3, 14489, new TestLevels());
		double any = 0;
		for (String piece : new String[]{"Noxious point", "Noxious blade", "Noxious pommel"})
		{
			any += 1 / oneIn(t, piece, "Araxxor");
		}
		assertEquals(1 / 200.0, any, 1e-9);
	}

	@Test
	public void ringOfWealthForCombinedTablesAndLocationTables() throws Exception
	{
		TestLevels levels = new TestLevels();
		levels.ring = true;
		DrynessTracker t = tracker();
		t.handleNpcKill("Brutal black dragon", 1, 0, levels);
		assertEquals(417.0, oneIn(t, "Dragon spear", "Brutal black dragon"), 1);
		DrynessTracker t2 = tracker();
		t2.handleNpcKill("Skeleton", 1, 6043, levels);
		assertEquals(3333.93, oneIn(t2, "Shield left half", "Skeleton (Shayzien Crypts)"), 1);
	}

	@Test
	public void defendersComeInOrder() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Cyclops", 1, 11319, new TestLevels());
		assertEquals(1, t.progressFor("Bronze defender").rolls);
		assertEquals(0, t.progressFor("Rune defender").rolls);
		// Only a rune defender in the log: the rune one again, at 1/50
		DrynessTracker t2 = tracker();
		t2.updateOwned("Rune defender", true);
		t2.handleNpcKill("Cyclops", 1, 11319, new TestLevels());
		assertEquals(0, t2.progressFor("Bronze defender").rolls);
		assertEquals(50, oneIn(t2, "Rune defender", "Cyclops (Warriors' Guild Rooftop)"), 1e-6);
	}

	@Test
	public void wildernessGodWarsGoblinsRollTheEcumenicalKey() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Goblin", 1, 12190, new TestLevels());
		assertEquals(1, t.progressFor("Ecumenical key").rolls);
		// The regular God Wars Dungeon's goblins (Bandos) don't drop it
		t.handleNpcKill("Goblin", 2, 11347, new TestLevels());
		assertEquals(1, t.progressFor("Ecumenical key").rolls);
	}

	@Test
	public void diaryRewardRates() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleNpcKill("Lizardman", 1, 0, levels);
		assertEquals(250, oneIn(t, "Xeric's talisman (inert)", "Lizardman"), 1e-6);
		DrynessTracker t2 = tracker();
		levels.varbits.put(7925, 1);
		t2.handleNpcKill("Lizardman", 1, 0, levels);
		assertEquals(125, oneIn(t2, "Xeric's talisman (inert)", "Lizardman"), 1e-6);
	}

	@Test
	public void atlatlDartsByMoonsDefeated() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		levels.varbits.put(9858, 1);
		t.handleLoot("Lunar Chest", 1, 1, levels);
		assertEquals(6.109, oneIn(t, "Atlatl dart", "Lunar Chest"), 0.01);
	}

	@Test
	public void jadAndZukPetsOnTask() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		levels.task = "TzTok-Jad";
		t.handleMessage("Your TzTok-Jad kill count is: 5.", 1, levels);
		assertEquals(100, oneIn(t, "TzRek-Jad", "Fight Caves"), 1e-6);
		levels.task = "TzKal-Zuk";
		t.handleMessage("Your TzKal-Zuk kill count is: 5.", 50, levels);
		assertEquals(75, oneIn(t, "Jal-Nib-Rek", "Inferno"), 1e-6);
		levels.task = null;
		t.handleMessage("Your TzKal-Zuk kill count is: 6.", 100, levels);
		assertEquals(2 / (1 / 75.0 + 1 / 100.0), oneIn(t, "Jal-Nib-Rek", "Inferno"), 1e-6);
	}

	@Test
	public void moonKeyChestDoesNotRollTheHuascaSeed() throws Exception
	{
		DrynessTracker t = tracker();
		for (int i = 0; i < 5; i++)
		{
			t.handleLoot("Chest (Moon key)", 1, i * 10, new TestLevels());
		}
		assertEquals(5, t.progressFor("Helmet of the moon").rolls);
		assertEquals(0, t.progressFor("Huasca seed").rolls);
	}

	@Test
	public void gameNamesOfTrackedItemsResolve() throws Exception
	{
		DrynessTracker t = tracker();
		// The collection log message and pop-up name the casket glory by its charges
		assertEquals("Amulet of glory (t)", t.canonicalName("Amulet of glory (t4)"));
		assertEquals("Imcando hammer", t.canonicalName("Imcando hammer (broken)"));
	}
}
