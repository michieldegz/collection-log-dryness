package com.skillingdryness;

import com.skillingdryness.data.SourceDefinition;
import com.skillingdryness.data.TriggerDefinition;
import java.util.*;
import static org.junit.Assert.*;
import org.junit.Test;

public class EdgeProbe3Test
{
	@Test
	public void r01_runRewardKeysAreAllRolledByTheirTrigger() throws Exception
	{
		DrynessTracker t = EdgeProbeTest.real();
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
		out.put("barracuda_trial", RunRewards.barracudaTrial(0, 4, new int[][]{{1, 1, 1}}, new int[]{1}));
		out.put("house_on_the_hill", RunRewards.houseOnTheHill(new HashSet<>()));
		List<String> missing = new ArrayList<>();
		out.forEach((m, ch) -> ch.keySet().forEach(i -> { if (!rollsByModel.getOrDefault(m, Collections.emptySet()).contains(i)) missing.add(m + ":" + i); }));
		for (String note : RunRewards.FOSSIL_NOTES)
			if (!rollsByModel.get("house_on_the_hill").contains(note)) missing.add("house:" + note);
		assertEquals(missing.toString(), 0, missing.size());
	}

	@Test
	public void r02_lootAmountZeroStillOneRoll()
	{
		DrynessTracker t = EdgeProbeTest.synth();
		t.handleLoot("Small salvage", 0, 1, EdgeProbeTest.L);
		t.handleLoot("Small salvage", -3, 2, EdgeProbeTest.L);
		assertEquals(2, t.progressFor("Hand").rolls);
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
}
