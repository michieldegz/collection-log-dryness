package com.skillingdryness;

import com.skillingdryness.data.SourceDefinition;
import com.skillingdryness.data.TriggerDefinition;
import java.util.*;
import static org.junit.Assert.*;
import org.junit.Test;

/** Raids and runs: raid state, reward chances against the bundled run data, completion messages. */
public class RunTrackerTest extends TestSupport
{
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

	@Test
	public void r01_runRewardKeysAreAllRolledByTheirTrigger() throws Exception
	{
		DrynessTracker t = real();
		Map<String, Set<String>> rollsByModel = new HashMap<>();
		for (SourceDefinition s : t.getSources())
			for (TriggerDefinition d : s.triggers)
				if (d.computed != null) rollsByModel.computeIfAbsent(d.computed, k -> new HashSet<>()).addAll(d.rolls.keySet());
		Map<String, Map<String, Double>> out = new LinkedHashMap<>();
		out.put("barrows", RunRewards.barrows(new HashSet<>(RunRewards.BROTHERS), 1000));
		Map<String, Double> cox = new HashMap<>(RunRewards.cox(500000, 100000, true, 1, 60));
		cox.putAll(RunRewards.cox(500000, 100000, false, 1, 60));
		out.put("cox", cox);
		Map<String, Double> tob = new HashMap<>(RunRewards.tob(true, 3, 0)); tob.putAll(RunRewards.tob(false, 3, 0));
		out.put("tob", tob);
		out.put("toa", RunRewards.toa(500, 1, 30000, 0, new HashSet<>()));
		out.put("doom", RunRewards.doom(9));
		out.put("fortis", RunRewards.fortis(12));
		out.put("maggot_egg", RunRewards.maggotEgg(2));
		out.put("maggot_stomach", RunRewards.maggotStomach());
		out.put("tfa", RunRewards.tfa(1, 1, new HashSet<>()));
		out.put("barracuda_trial", RunRewards.barracudaTrial(0, 4, new int[][]{{1, 1, 1}}, new int[]{1}, 0, new int[]{270}));
		out.put("house_on_the_hill", RunRewards.houseOnTheHill(new HashSet<>()));
		List<String> missing = new ArrayList<>();
		out.forEach((m, ch) -> ch.keySet().forEach(i -> { if (!rollsByModel.getOrDefault(m, Collections.emptySet()).contains(i)) missing.add(m + ":" + i); }));
		for (String note : RunRewards.FOSSIL_NOTES)
			if (!rollsByModel.get("house_on_the_hill").contains(note)) missing.add("house:" + note);
		assertEquals(missing.toString(), 0, missing.size());
	}

	@Test
	public void r03_toaRaidLevelZeroAndHugePoints()
	{
		Map<String, Double> c = RunRewards.toa(0, 8, 1e9, 1000, new HashSet<>());
		c.values().forEach(p -> assertTrue(p >= 0 && p <= 1));
		Map<String, Double> d = RunRewards.cox(Integer.MAX_VALUE, Integer.MAX_VALUE, true, 100, 1);
		d.values().forEach(p -> assertTrue(p >= 0 && p <= 1));
		Map<String, Double> b = RunRewards.tob(true, 0, 99);
		b.values().forEach(p -> assertTrue(p >= 0 && p <= 1));
	}

	@Test
	public void r04_coxDurationParse()
	{
		assertEquals(25 * 60 + 30, RunTracker.seconds("25:30"));
		assertEquals(3723, RunTracker.seconds("1:02:03.40"));
	}

	@Test
	public void r05_fortisNewRunAfterUnclaimedDeathAtSol()
	{
		RunTracker r = new RunTracker();
		r.onChat("Wave 11 completed!");
		r.onChat("Sol Heredit jumps down from his seat");
		// died, new run
		r.onChat("Wave: 1");
		r.onChat("Wave 1 completed!");
		Map<String, Double> c = r.chances(RunTracker.FORTIS, v -> 0, v -> 0, new HashSet<>());
		assertTrue(c.isEmpty());
	}

	@Test
	public void r06_contributionNewFightAfterDelay()
	{
		RunTracker r = new RunTracker();
		r.onHit("Nex", 100, true, false, false, 1);
		r.onHit("Nex", 300, false, true, false, 2);
		assertEquals(0.25, r.contribution("Nex"), 1e-9);
		r.onBossLoot("Nex", 10);
		r.onHit("Nex", 50, true, false, false, 100);
		assertEquals(1.0, r.contribution("Nex"), 1e-9);
	}

	@Test
	public void toaEntryModeStillRollsUniquesPetThreadAndJewels()
	{
		// wiki Chest (Tombs of Amascut): uniques below raid level 150 need an extra 1/50 roll (so they can drop);
		// wiki Tumeken's guardian: "It is possible for it to be obtained in Entry mode, although at a much lower rate."
		RunTracker rt = new RunTracker();
		rt.onChat("Your completed Tombs of Amascut: Entry Mode count is: 3.");
		assertFalse(rt.isEntryRun(RunTracker.TOA));
		rt.onLootMetadata("Tombs of Amascut", new int[]{100, 1, 0});
		java.util.function.IntUnaryOperator none = id -> 0;
		Map<String, Double> c = rt.chances(RunTracker.TOA, none, none, java.util.Collections.emptySet());
		assertEquals(0.1 * (1 + 2.0 * 3 / 15), c.get("Thread of Elidinis"), 1e-12);
	}

	@Test
	public void toaCacheOfRunesIsACommonRoll()
	{
		// wiki Chest (Tombs of Amascut): Cache of runes 1/27 on each of three common rolls, made only without a unique
		Map<String, Double> c = RunRewards.toa(300, 1, 25_000, 0, java.util.Collections.emptySet());
		double unique = 25_000 / (100.0 * (10_500 - 20 * 300));
		assertEquals((1 - unique) * (1 - Math.pow(26 / 27.0, 3)), c.get("Cache of runes"), 1e-12);
		// Fossilised dung below 1,500 points: no common rewards
		assertNull(RunRewards.toa(300, 1, 1_000, 0, java.util.Collections.emptySet()).get("Cache of runes"));
	}
}
