package com.skillingdryness;

import com.google.gson.Gson;
import com.skillingdryness.data.SourceDefinitions;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class RunRewardsTest
{
	@Test
	public void barrowsPiecesAreNotChosenTwiceInOneChest()
	{
		// wiki Chest (Barrows): "once chosen it will not be chosen again on future rolls", so a specific piece is
		// (1 + N) rolls x P(N) / 4N exactly: 7/2448 with six brothers, 2/(392 x 4) with one
		Map<String, Double> six = RunRewards.barrows(new HashSet<>(RunRewards.BROTHERS), 1000);
		assertEquals(7.0 / 2448, six.get("Dharok's greataxe"), 1e-12);
		Map<String, Double> one = RunRewards.barrows(new HashSet<>(Collections.singletonList("Karil")), 98);
		assertEquals(2.0 / 392 / 4, one.get("Karil's crossbow"), 1e-12);
	}

	@Test
	public void barrowsAllSixBrothersMatchesTheWiki()
	{
		Map<String, Double> c = RunRewards.barrows(new HashSet<>(RunRewards.BROTHERS), 1000);
		// Wiki: a specific piece is about 1/350.14 with all six brothers
		assertEquals(1 / 350.14, c.get("Dharok's greataxe"), 1e-5);
		// Bolt racks: 125 of 1,012 potential per roll that misses the unique table, 7 rolls
		assertTrue(c.get("Bolt rack") > 0.5);
	}

	@Test
	public void barrowsOnlyRollsPiecesOfBrothersKilled()
	{
		Set<String> killed = new HashSet<>(Collections.singletonList("Karil"));
		Map<String, Double> c = RunRewards.barrows(killed, 98);
		assertTrue(c.containsKey("Karil's crossbow"));
		assertNull(c.get("Dharok's greataxe"));
		// 2 rolls at 1/392, one of 4 pieces
		assertEquals(2.0 / 392 / 4, c.get("Karil's crossbow"), 1e-12);
		assertTrue("Nothing killed: no loot", RunRewards.barrows(Collections.emptySet(), 0).isEmpty());
	}

	@Test
	public void coxSoloThirtyThousandPoints()
	{
		Map<String, Double> c = RunRewards.cox(30_000, 30_000, false, 1, -1);
		assertEquals(30_000 / 867_600.0 * 2 / 60, c.get("Twisted bow"), 1e-12);
		assertEquals(30_000 / 867_600.0 / 53, c.get("Olmlet"), 1e-12);
		assertNull("normal mode has no dust", c.get("Metamorphic dust"));
	}

	@Test
	public void coxRollsPerFiveHundredSeventyThousandAndYourShare()
	{
		// 855,000 team points: 65.7% + 32.85%; with a quarter of the points a quarter of that is yours
		Map<String, Double> c = RunRewards.cox(855_000, 213_750, false, 4, -1);
		double team = 570_000 / 867_600.0 + 285_000 / 867_600.0;
		assertEquals(team / 4 * 14 / 60, c.get("Dexterous prayer scroll"), 1e-12);
	}

	@Test
	public void coxChallengeModeDustOnlyWithinTheTimeLimit()
	{
		assertEquals(1.0 / 400, RunRewards.cox(60_000, 30_000, true, 2, 60 * 60).get("Metamorphic dust"), 1e-12);
		assertNull(RunRewards.cox(60_000, 30_000, true, 2, 66 * 60).get("Metamorphic dust"));
		assertEquals(30_000.0 / 60_000 * 60_000 / 867_600 * 2 / 56,
			RunRewards.cox(60_000, 30_000, true, 2, -1).get("Twisted bow"), 1e-12);
	}

	@Test
	public void tobVialOfBloodOnlyWithoutAUnique()
	{
		// wiki Monumental chest: commons only without a unique, three rolls at 2/30 (1/5.50 for a 4-man)
		Map<String, Double> c = RunRewards.tob(false, 4, 0);
		assertEquals(5.50, 1 / c.get("Vial of blood"), 0.01);
		assertTrue(RunRewards.tob(true, 1, 0).get("Vial of blood") < c.get("Vial of blood"));
	}

	@Test
	public void fracturedArchiveCabbageOnlyRewards()
	{
		// wiki Chest (The Fractured Archive): poor runs give only cabbage, and then no tertiaries
		assertTrue(RunRewards.onlyCabbage(Arrays.asList("Cabbage", "Cabbage")));
		assertFalse(RunRewards.onlyCabbage(Arrays.asList("Cabbage", "Coins")));
		assertFalse(RunRewards.onlyCabbage(Collections.emptyList()));
	}

	@Test
		public void tobShareFallsWithDeaths()
	{
		double clean = RunRewards.tob(false, 4, 0).get("Scythe of Vitur (uncharged)");
		double died = RunRewards.tob(false, 4, 2).get("Scythe of Vitur (uncharged)");
		assertEquals((1 / 9.1) * (18 + 3.5) / 86 / 19, clean, 1e-12);
		assertTrue(died < clean);
		assertNull("normal mode has no kits", RunRewards.tob(false, 4, 0).get("Holy ornament kit"));
		assertTrue(RunRewards.tob(true, 4, 0).containsKey("Holy ornament kit"));
	}

	@Test
	public void toaUniqueRateFollowsPointsAndRaidLevel()
	{
		Map<String, Double> c = RunRewards.toa(300, 1, 25_000, 0, Collections.emptySet());
		double unique = 25_000 / (100.0 * (10_500 - 20 * 300));
		assertEquals(unique / 24, c.get("Tumeken's shadow (uncharged)"), 1e-4 * unique);
		// Raid level 400: 1% per 3,700 points (wiki example)
		assertEquals(3700, 10_500 - 20 * RunRewards.toaUniqueLevel(400), 1e-9);
		// The party chance is capped at 55%: a team of 8 at 64,000 points each would be above it
		Map<String, Double> capped = RunRewards.toa(500, 8, 64_000, 0, Collections.emptySet());
		double sum = 0;
		for (String u : RunRewards.TOA_UNIQUES)
		{
			sum += capped.get(u);
		}
		assertEquals(0.55 / 8, sum, 0.001);
		// Below raid level 150 the uniques other than fang and Lightbearer need an extra 1/50 roll
		Map<String, Double> low = RunRewards.toa(100, 1, 10_000, 0, Collections.emptySet());
		assertEquals(low.get("Masori body"), low.get("Lightbearer") * (1 / 12.0) / (1 / 3.43) / 50, 1e-9);
	}

	@Test
	public void toaThreadAndJewelBadLuckProtection()
	{
		Map<String, Double> fresh = RunRewards.toa(300, 1, 20_000, 15, Collections.emptySet());
		assertEquals(0.3, fresh.get("Thread of Elidinis"), 1e-12);
		assertEquals(4.0 / 50 * (1 + 2.0 * 15 / 75) / 4, fresh.get("Jewel of the Sun"), 1e-12);
		Set<String> owned = new HashSet<>(java.util.Arrays.asList("Thread of Elidinis", "Eye of the Corruptor",
			"Breach of the Scarab", "Jewel of the Sun"));
		Map<String, Double> later = RunRewards.toa(300, 1, 20_000, 200, owned);
		assertEquals(1.0 / 50, later.get("Thread of Elidinis"), 1e-12);
		assertEquals(4.0 / 50 * 3, later.get("Jewel of Amascut"), 1e-12);
		assertNull("owned jewels can't drop while one is missing", later.get("Jewel of the Sun"));
	}

	@Test
	public void doomRollsEveryLevelCompleted()
	{
		assertEquals(1.0 / 2500, RunRewards.doom(2).get("Mokhaiotl cloth"), 1e-12);
		assertNull(RunRewards.doom(2).get("Dom"));
		double expected = 1 - (1 - 1.0 / 2500) * (1 - 1.0 / 2000) * (1 - 1.0 / 1350);
		assertEquals(expected, RunRewards.doom(4).get("Mokhaiotl cloth"), 1e-12);
		assertEquals(1.0 / 1000, RunRewards.doom(6).get("Dom"), 1e-12);
	}

	@Test
	public void fortisRollsEveryWaveFromFour()
	{
		assertTrue(RunRewards.fortis(3).isEmpty());
		assertEquals(1.0 / 124 * 4 / 10, RunRewards.fortis(4).get("Echo crystal"), 1e-12);
		assertNull(RunRewards.fortis(6).get("Tonalztics of Ralos (uncharged)"));
		assertEquals(1.0 / 200, RunRewards.fortis(12).get("Smol Heredit"), 1e-12);
		assertNull(RunRewards.fortis(11).get("Smol Heredit"));
	}

	@Test
	public void runTrackerFollowsFortisWavesAndToaPoints()
	{
		RunTracker run = new RunTracker();
		run.onChat("Wave 5 completed! Wave duration: 1:02");
		run.onChat("Wave 6 completed! Wave duration: 1:30");
		Map<String, Double> c = run.chances(RunTracker.FORTIS, id -> 0, id -> 0, Collections.emptySet());
		assertEquals(RunRewards.fortis(6), c);
		run.onChat("Sol Heredit jumps down from his seat...");
		assertTrue(run.chances(RunTracker.FORTIS, id -> 0, id -> 0, Collections.emptySet()).containsKey("Smol Heredit"));

		run.onRegion(15188);
		run.onChat("You enter the Tombs of Amascut...");
		run.onOwnHit(0, "Ba-Ba", 1000);
		run.onChat("Challenge complete: Ba-Ba. Duration: 3:00.");
		run.onLootMetadata("Tombs of Amascut", new int[]{300, 1, 0});
		Map<String, Double> toa = run.chances(RunTracker.TOA, id -> 0, id -> 0, Collections.emptySet());
		// 5,000 start + 2,000 Ba-Ba points - 5,000
		assertEquals(RunRewards.toa(300, 1, 2000, 0, Collections.emptySet()), toa);
	}

	@Test
	public void runSourcesRollThroughTheTracker() throws Exception
	{
		SourceDefinitions defs;
		try (Reader r = new InputStreamReader(SkillingDrynessPlugin.class.getResourceAsStream("run_sources.json"),
			StandardCharsets.UTF_8))
		{
			defs = new Gson().fromJson(r, SourceDefinitions.class);
		}
		DrynessTracker t = new DrynessTracker(defs);
		DrynessTracker.Levels levels = new DrynessTracker.Levels()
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

			@Override
			public Map<String, Double> computedChances(String model)
			{
				return model.equals("barrows") ? RunRewards.barrows(new HashSet<>(RunRewards.BROTHERS), 1000)
					: model.equals("maggot_egg") ? RunRewards.maggotEgg(2) : null;
			}
		};
		t.handleLoot("Barrows", 1, 10, levels);
		assertEquals(1, t.progressFor("Verac's flail").rolls);
		assertEquals(1 / 350.14, t.progressFor("Verac's flail").expected, 1e-5);
		t.handleComputed("maggot_egg", 20, levels);
		assertEquals(0.5, t.progressFor("Maggot marquess").expected, 1e-12);
		// No chances known (e.g. state missing): nothing rolls
		t.handleLoot("Tombs of Amascut", 1, 30, levels);
		ItemProgress fang = t.getProgress().get("Osmumten's fang");
		assertFalse(fang != null && fang.rolls > 0);
	}

	/** Every item a model computes must be listed on its trigger, or its chance is silently dropped. */
	@Test
	public void computedItemsAreListedOnTheirTriggers() throws Exception
	{
		SourceDefinitions defs;
		try (Reader r = new InputStreamReader(SkillingDrynessPlugin.class.getResourceAsStream("run_sources.json"),
			StandardCharsets.UTF_8))
		{
			defs = new Gson().fromJson(r, SourceDefinitions.class);
		}
		Map<String, Map<String, Double>> samples = new java.util.HashMap<>();
		samples.put("barrows", RunRewards.barrows(new HashSet<>(RunRewards.BROTHERS), 1000));
		Map<String, Double> cox = new java.util.HashMap<>(RunRewards.cox(900_000, 100_000, true, 3, 40 * 60));
		cox.putAll(RunRewards.cox(900_000, 100_000, false, 3, -1));
		samples.put("cox", cox);
		samples.put("tob", RunRewards.tob(true, 3, 0));
		samples.put("toa", RunRewards.toa(500, 3, 30_000, 10, Collections.emptySet()));
		samples.put("doom", RunRewards.doom(10));
		samples.put("fortis", RunRewards.fortis(12));
		samples.put("maggot_egg", RunRewards.maggotEgg(10));
		samples.put("maggot_stomach", RunRewards.maggotStomach());
		samples.put("tfa", RunRewards.tfa(2, 0.5, Collections.emptySet()));
		samples.put("barracuda_trial", RunRewards.barracudaTrial(0, 4, new int[][]{{16000, 8000, 5334}}, new int[]{240}, 100, new int[]{270}));
		samples.put("fountain_of_rune", Collections.singletonMap("Amulet of eternal glory", 1.0 / 25_000));
		int checked = 0;
		for (com.skillingdryness.data.SourceDefinition source : defs.sources)
		{
			for (com.skillingdryness.data.TriggerDefinition t : source.triggers)
			{
				if (t.computed == null)
				{
					// A fixed-rate roll next to a run's (the quiver gamble)
					continue;
				}
				Map<String, Double> sample = samples.get(t.computed);
				assertTrue("no sample for " + t.computed, sample != null);
				for (String item : sample.keySet())
				{
					assertTrue(t.computed + " computes " + item + ", not listed", t.rolls.containsKey(item));
				}
				checked++;
			}
		}
		assertEquals(11, checked);
	}

	@Test
	public void aFortisRunWithoutAClaimDoesNotCarryOver()
	{
		RunTracker run = new RunTracker();
		run.onChat("Wave 9 completed! Wave duration: 1:00");
		// Died on wave 10; the next run starts at wave 1
		run.onChat("Wave: 1  Normal");
		run.onChat("Wave 4 completed! Wave duration: 1:00");
		assertEquals(RunRewards.fortis(4), run.chances(RunTracker.FORTIS, id -> 0, id -> 0, Collections.emptySet()));
	}

	@Test
	public void aRunWithNoChancesStillCountsSoItIsNotImportedLater() throws Exception
	{
		SourceDefinitions defs;
		try (Reader r = new InputStreamReader(SkillingDrynessPlugin.class.getResourceAsStream("run_sources.json"),
			StandardCharsets.UTF_8))
		{
			defs = new Gson().fromJson(r, SourceDefinitions.class);
		}
		DrynessTracker t = new DrynessTracker(defs);
		DrynessTracker.Levels nothing = new DrynessTracker.Levels()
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

			@Override
			public Map<String, Double> computedChances(String model)
			{
				return Collections.emptyMap();
			}
		};
		t.handleLoot("Barrows", 1, 1, nothing);
		assertTrue(t.importCandidates(Collections.singletonMap("Barrows chest", 1L), null, "test", nothing).isEmpty());
	}

	@Test
	public void twoLootCopiesWithinTheWindowAreTwoDrops()
	{
		String json = "{\"sources\":[{\"id\":\"s\",\"name\":\"S\",\"items\":[\"Ancient shard\"],\"triggers\":["
			+ "{\"npc\":\"Dust devil\",\"rolls\":{\"Ancient shard\":{\"oneIn\":200}}}]}]}";
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(json, SourceDefinitions.class));
		assertTrue(t.recordObtained("Ancient shard", 10, 10, true) != null);
		assertTrue("second kill's copy", t.recordObtained("Ancient shard", 12, 10, true) != null);
		assertNull("its collection log message is the same drop", t.recordObtained("Ancient shard", 12, 10, false));
		assertEquals(2, t.progressFor("Ancient shard").obtained);
	}

	@Test
	public void fracturedArchiveByTeamAndShare()
	{
		Map<String, Double> solo = RunRewards.tfa(1, 1, Collections.emptySet());
		assertEquals(1 / 17.0 * 5 / 15, solo.get("Rondache"), 1e-12);
		Map<String, Double> duo = RunRewards.tfa(2, 0.5, Collections.emptySet());
		// The wiki's even-split column: a duo is 1/34 for any unique
		double any = 0;
		for (String u : new String[]{"Rondache", "Zorya's tome (uncharged)", "Horn of Bran", "Ascension crossbows",
			"Obligator (uncharged)"})
		{
			any += duo.get(u);
		}
		assertEquals(1 / 34.0, any, 1e-12);
		assertEquals(1 / 14.0 / 4, duo.get("Fragment of deep water"), 1e-12);
		Set<String> owned = new HashSet<>(java.util.Arrays.asList("Fragment of deep water", "Fragment of living earth",
			"Fragment of burning fire", "Archivist's folio (inert)"));
		Map<String, Double> later = RunRewards.tfa(1, 1, owned);
		assertEquals(1 / 14.0, later.get("Fragment of whispering wind"), 1e-12);
		assertNull(later.get("Fragment of deep water"));
		assertNull(later.get("Archivist's folio (inert)"));
	}

	@Test
	public void houseOnTheHillRollsOnlyTheNextNote()
	{
		assertEquals(Collections.singletonMap("Scribbled note", 1.0 / 3), RunRewards.houseOnTheHill(Collections.emptySet()));
		Set<String> owned = new HashSet<>(java.util.Arrays.asList("Scribbled note", "Partial note"));
		assertEquals(Collections.singletonMap("Ancient note", 1.0 / 3), RunRewards.houseOnTheHill(owned));
	}

	@Test
	public void groupBossUniquesScaleWithTheDamageShare() throws Exception
	{
		RunTracker run = new RunTracker();
		run.onHit("Nex", 300, true, false, false, 1);
		run.onHit("Nex", 700, false, true, false, 1);
		run.onHit("Nex", 500, false, false, false, 1);
		assertEquals(0.3, run.contribution("Nex"), 1e-12);
		run.onHit("Branda the Fire Queen", 100, true, false, false, 1);
		run.onHit("Eldric the Ice King", 300, false, true, false, 1);
		assertEquals("both Titans together", 0.25, run.contribution("Eldric the Ice King"), 1e-12);
		run.onBossLoot("Nex", 10);
		assertEquals("still this fight right after the loot", 0.3, run.contribution("Nex"), 1e-12);
		run.onHit("Nex", 50, true, false, false, 100);
		assertEquals("next fight starts from zero", 1, run.contribution("Nex"), 1e-12);

		DrynessTracker t;
		try (Reader r = new InputStreamReader(SkillingDrynessPlugin.class.getResourceAsStream("sources.json"),
			StandardCharsets.UTF_8))
		{
			t = new DrynessTracker(new Gson().fromJson(r, SourceDefinitions.class));
		}
		DrynessTracker.Levels quarter = new DrynessTracker.Levels()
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

			@Override
			public double contribution(String npc)
			{
				return 0.25;
			}
		};
		t.handleNpcKill("Nex", 1, 11601, quarter);
		double full = 1 / 43.0 * 3 / 12;
		assertEquals("Zaryte vambraces at a quarter of the solo rate", full / 4,
			t.progressFor("Zaryte vambraces").expected, full * 0.02);
		assertEquals("Nexling scales with the share too", 1 / 2000.0, t.progressFor("Nexling").expected, 1e-6);
	}

	@Test
	public void barracudaTrialCompletesWhenItsCountGoesUp()
	{
		RunTracker run = new RunTracker();
		java.util.Map<Integer, Integer> varbits = new java.util.HashMap<>();
		java.util.Map<Integer, Integer> varps = new java.util.HashMap<>();
		varps.put(4999, 10);
		assertFalse("first read is a baseline", run.onVarsChanged(id -> varbits.getOrDefault(id, 0),
			id -> varps.getOrDefault(id, 0), 0));
		varbits.put(18410, 3);
		assertFalse(run.onVarsChanged(id -> varbits.getOrDefault(id, 0), id -> varps.getOrDefault(id, 0), 0));
		// Finished a Shark-rank Jubbly Jive: the rank varbit is 0 again and the count goes up
		varbits.put(18410, 0);
		varps.put(4999, 11);
		assertTrue(run.onVarsChanged(id -> varbits.getOrDefault(id, 0), id -> varps.getOrDefault(id, 0), 0));
		Map<String, Double> c = run.chances(RunTracker.BARRACUDA_TRIAL, id -> 0, id -> 0, Collections.emptySet());
		assertEquals(1.0 / 5750, c.get("Soup"), 1e-12);
		assertNull("paint only at Marlin", c.get("Barracuda paint"));
	}

	@Test
	public void barracudaPaintOnlyWithinTheMarlinTargetTime()
	{
		java.util.function.BiFunction<Integer, Integer, Map<String, Double>> marlinRun = (startTick, endTick) ->
		{
			RunTracker run = new RunTracker();
			java.util.Map<Integer, Integer> varbits = new java.util.HashMap<>();
			java.util.Map<Integer, Integer> varps = new java.util.HashMap<>();
			java.util.function.IntPredicate read = tick -> run.onVarsChanged(id -> varbits.getOrDefault(id, 0),
				id -> varps.getOrDefault(id, 0), tick);
			varps.put(4998, 5);
			read.test(0);
			// Marlin Tempor Tantrum: in the trial, then its timer starts
			varbits.put(18410, 4);
			read.test(startTick - 5);
			varps.put(4987, 123456);
			read.test(startTick);
			varbits.put(18410, 0);
			varps.put(4998, 6);
			assertTrue(read.test(endTick));
			return run.chances(RunTracker.BARRACUDA_TRIAL, id -> 0, id -> 0, Collections.emptySet());
		};
		// Target 4:30 = 450 ticks
		Map<String, Double> fast = marlinRun.apply(100, 100 + 440);
		assertEquals(1.0 / 240, fast.get("Barracuda paint"), 1e-12);
		assertEquals(1.0 / 5334, fast.get("Soup"), 1e-12);
		Map<String, Double> slow = marlinRun.apply(100, 100 + 470);
		assertNull("over the target time: no paint", slow.get("Barracuda paint"));
		assertEquals("the pet rolls whatever the time", 1.0 / 5334, slow.get("Soup"), 1e-12);

		// A run already timing when the plugin first read it: its length isn't known, so no paint
		RunTracker run = new RunTracker();
		java.util.Map<Integer, Integer> varps = new java.util.HashMap<>();
		varps.put(4998, 5);
		varps.put(4987, 999);
		run.onVarsChanged(id -> id == 18410 ? 4 : 0, id -> varps.getOrDefault(id, 0), 0);
		varps.put(4998, 6);
		assertTrue(run.onVarsChanged(id -> 0, id -> varps.getOrDefault(id, 0), 300));
		assertNull(run.chances(RunTracker.BARRACUDA_TRIAL, id -> 0, id -> 0, Collections.emptySet())
			.get("Barracuda paint"));
	}

	@Test
	public void quartzBadLuckProtectionRisesWithKillCount() throws Exception
	{
		DrynessTracker t;
		try (Reader r = new InputStreamReader(SkillingDrynessPlugin.class.getResourceAsStream("sources.json"),
			StandardCharsets.UTF_8))
		{
			t = new DrynessTracker(new Gson().fromJson(r, SourceDefinitions.class));
		}
		DrynessTracker.Levels kc300 = new DrynessTracker.Levels()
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

			@Override
			public long killCount(String npc)
			{
				return 300;
			}
		};
		t.handleNpcKill("Vardorvis", 1, 4405, kc300);
		assertEquals(1.0 / 51, t.progressFor("Blood quartz").expected, 1e-9);
		t.updateOwned("Blood quartz", true);
		t.handleNpcKill("Vardorvis", 20, 4405, kc300);
		assertEquals("base rate once you have one", 1.0 / 51 + 1.0 / 204, t.progressFor("Blood quartz").expected, 1e-9);
	}


	@Test
	public void maggotKingOpenStomachRollsTheVenatorDrops()
	{
		// wiki Maggot King: Open-stomach also rolls its normal table, venator fang and tooth 2/159 each
		assertEquals(2.0 / 159, RunRewards.maggotStomach().get("Venator fang"), 1e-12);
		assertEquals(2.0 / 159, RunRewards.maggotStomach().get("Venator tooth"), 1e-12);
	}
}
