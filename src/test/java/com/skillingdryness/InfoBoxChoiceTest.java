package com.skillingdryness;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

/** Info boxes: the items rolled for most recently, at most the set number, each until its own timeout. */
public class InfoBoxChoiceTest
{
	private static final Instant T0 = Instant.parse("2026-12-17T12:00:00Z");
	private static final Duration FIVE_MIN = Duration.ofMinutes(5);
	private final Map<String, Double> chance = new HashMap<>();

	private java.util.List<String> choose(Map<String, Instant> rolled, Instant now, int limit)
	{
		return InfoBoxes.choose(rolled, now, FIVE_MIN, limit, item -> true, item -> chance.getOrDefault(item, 0.0));
	}

	@Test
	public void trawlingKeepsTheCatchBesideSoupAttempts()
	{
		// In-game 2026-12-17: only Soup showed, because each attempt (every 3 ticks) replaced the boxes
		chance.put("Heron", 0.049);
		chance.put("Soup", 0.029);
		chance.put("Angler's paint", 0.013);
		chance.put("Golden haddock", 0.13);
		Map<String, Instant> rolled = new HashMap<>();
		Instant catchAt = T0;
		Arrays.asList("Heron", "Golden haddock", "Angler's paint").forEach(i -> rolled.put(i, catchAt));
		rolled.put("Soup", T0.plusSeconds(2));
		assertEquals(Arrays.asList("Golden haddock", "Heron", "Soup", "Angler's paint"), choose(rolled, T0.plusSeconds(3), 4));
	}

	@Test
	public void theMostRecentRollsFillTheLimitAndEachTimesOutOnItsOwn()
	{
		Map<String, Instant> rolled = new HashMap<>();
		rolled.put("A", T0);
		rolled.put("B", T0.plusSeconds(60));
		rolled.put("C", T0.plusSeconds(120));
		chance.put("A", 0.9);
		chance.put("B", 0.5);
		chance.put("C", 0.1);
		assertEquals("the two most recent, driest first", Arrays.asList("B", "C"), choose(rolled, T0.plusSeconds(130), 2));
		assertEquals("all three fit", Arrays.asList("A", "B", "C"), choose(rolled, T0.plusSeconds(130), 4));
		// Five minutes after A's last roll A goes, the others stay until theirs
		assertEquals(Arrays.asList("B", "C"), choose(rolled, T0.plus(FIVE_MIN).plusSeconds(1), 4));
		assertEquals(Arrays.asList("C"), choose(rolled, T0.plus(FIVE_MIN).plusSeconds(61), 4));
	}

	@Test
	public void aKillWithManyItemsShowsItsDriest()
	{
		Map<String, Instant> rolled = new HashMap<>();
		for (String item : new String[]{"w", "x", "y", "z", "v"})
		{
			rolled.put(item, T0);
		}
		chance.put("w", 0.1);
		chance.put("x", 0.5);
		chance.put("y", 0.3);
		chance.put("z", 0.9);
		chance.put("v", 0.2);
		assertEquals(Arrays.asList("z", "x", "y"), choose(rolled, T0, 3));
	}
}
