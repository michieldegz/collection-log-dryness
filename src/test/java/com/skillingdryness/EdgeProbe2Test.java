package com.skillingdryness;

import java.lang.reflect.Field;
import java.util.*;
import java.util.stream.Collectors;
import static org.junit.Assert.*;
import org.junit.Test;

public class EdgeProbe2Test
{
	@Test
	public void q01_oneOutsideCountNeverImportsAnItemUnderTwoLabels() throws Exception
	{
		DrynessTracker t = EdgeProbeTest.real();
		Field f = DrynessTracker.class.getDeclaredField("byLabel");
		f.setAccessible(true);
		Map<String, ?> byLabel = (Map<String, ?>) f.get(t);
		List<String> problems = new ArrayList<>();
		for (String k : byLabel.keySet())
		{
			Map<String, Set<String>> labels = new HashMap<>();
			for (DrynessTracker.ImportCandidate c : t.importCandidates(Collections.singletonMap(k, 1_000_000L), null, "x", EdgeProbeTest.L))
			{
				labels.computeIfAbsent(c.item, x -> new TreeSet<>()).add(c.label);
			}
			labels.forEach((item, ls) -> { if (ls.size() > 1) problems.add(k + " -> " + item + " " + ls); });
		}
		assertEquals(problems.toString(), 0, problems.size());
	}

	@Test
	public void q02_typicalRateItemsByTrigger() throws Exception
	{
		DrynessTracker t = EdgeProbeTest.real();
		List<String> wrong = new ArrayList<>();
		for (String boss : new String[]{"Duke Sucellus", "The Leviathan", "Vardorvis", "The Whisperer", "Nex", "The Nightmare", "The Hueycoatl", "Branda the Fire Queen"})
		{
			for (DrynessTracker.ImportCandidate c : t.importCandidates(Collections.singletonMap(boss, 100L), null, "x", EdgeProbeTest.L))
			{
				if (c.typicalRate) wrong.add(boss + ":" + c.item);
			}
		}
		System.out.println("typicalRate flagged: " + wrong);
	}
}
