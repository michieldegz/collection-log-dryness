package com.skillingdryness;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;
import org.junit.Test;

/**
 * Info boxes: at most the set number, shown boxes keep their place (no flicker), new items of the same activity fill
 * free slots, a different activity replaces the items that rolled longest ago, and each box goes the timeout after
 * its own last roll.
 */
public class InfoBoxChoiceTest
{
	private static final Instant T0 = Instant.parse("2026-12-17T12:00:00Z");
	private static final Duration FIVE_MIN = Duration.ofMinutes(5);
	private final Map<String, Double> chance = new HashMap<>();
	private final Map<String, Instant> rolled = new HashMap<>();
	private final Map<String, Integer> priority = new HashMap<>();

	private List<String> roll(List<String> shown, List<String> items, boolean sameActivity, Instant at)
	{
		items.forEach(i -> rolled.put(i, at));
		return InfoBoxes.next(shown, rolled, items, sameActivity, 4, at, FIVE_MIN, i -> true,
			i -> chance.getOrDefault(i, 0.0), i -> priority.getOrDefault(i, 0));
	}

	@Test
	public void soupAttemptsDontMoveTheTrawlingBoxes()
	{
		chance.put("Golden haddock", 0.13);
		chance.put("Heron", 0.049);
		chance.put("Soup", 0.029);
		chance.put("Angler's paint", 0.013);
		chance.put("Orangefin", 0.001);
		chance.put("Giant blue krill", 0.002);
		// The first catch at a shimmering shoal: six items, four slots, driest first
		List<String> boxes = roll(Collections.emptyList(), Arrays.asList("Heron", "Golden haddock", "Angler's paint",
			"Orangefin", "Giant blue krill"), false, T0);
		assertEquals(Arrays.asList("Golden haddock", "Heron", "Angler's paint", "Giant blue krill"), boxes);
		// A Soup attempt (same activity, no free slot): nothing moves
		boxes = roll(boxes, Collections.singletonList("Soup"), true, T0.plusSeconds(2));
		assertEquals(Arrays.asList("Golden haddock", "Heron", "Angler's paint", "Giant blue krill"), boxes);
		// The next catch and attempts: still nothing moves
		for (int i = 1; i <= 20; i++)
		{
			boxes = roll(boxes, Arrays.asList("Heron", "Golden haddock", "Angler's paint", "Orangefin",
				"Giant blue krill"), true, T0.plusSeconds(4 * i));
			boxes = roll(boxes, Collections.singletonList("Soup"), true, T0.plusSeconds(4 * i + 2));
			assertEquals(Arrays.asList("Golden haddock", "Heron", "Angler's paint", "Giant blue krill"), boxes);
		}
	}

	@Test
	public void aFreeSlotTakesANewItemOfTheSameActivity()
	{
		List<String> boxes = roll(Collections.emptyList(), Arrays.asList("Heron", "Golden haddock"), false, T0);
		boxes = roll(boxes, Collections.singletonList("Soup"), true, T0.plusSeconds(2));
		assertEquals("added at the end, the others stay in place", Arrays.asList("Heron", "Golden haddock", "Soup"),
			boxes);
	}

	@Test
	public void aDifferentActivityReplacesTheOldestAndEachBoxTimesOutOnItsOwn()
	{
		chance.put("A", 0.9);
		chance.put("B", 0.5);
		chance.put("C", 0.4);
		chance.put("D", 0.3);
		List<String> boxes = roll(Collections.emptyList(), Arrays.asList("A", "B"), false, T0);
		boxes = roll(boxes, Arrays.asList("C"), true, T0.plusSeconds(60));
		boxes = roll(boxes, Arrays.asList("D"), true, T0.plusSeconds(120));
		assertEquals(Arrays.asList("A", "B", "C", "D"), boxes);
		// A kill elsewhere: its item takes the slot of the one that rolled longest ago (A and B tie; driest order
		// doesn't matter, A is replaced in place)
		chance.put("Kill", 0.2);
		boxes = roll(boxes, Arrays.asList("Kill"), false, T0.plusSeconds(130));
		assertEquals(4, boxes.size());
		assertEquals("in the replaced box's place", "Kill", boxes.get(0));
		// Five minutes after B's last roll it goes; C, D and the kill stay until theirs
		boxes = InfoBoxes.next(boxes, rolled, Collections.emptyList(), true, 4, T0.plus(FIVE_MIN).plusSeconds(1),
			FIVE_MIN, i -> true, i -> chance.getOrDefault(i, 0.0), i -> 0);
		assertEquals(Arrays.asList("Kill", "C", "D"), boxes);
	}

	@Test
	public void aSharedPageDoesntMakeTwoMonstersOneActivity()
	{
		java.util.Set<String> zulrah = keys("Zulrah", "zulrah", "miscellaneous");
		assertTrue(java.util.Collections.disjoint(zulrah, keys("Cerberus", "cerberus", "slayer", "miscellaneous")));
		java.util.Set<String> demon = keys("Abyssal demon", "slayer", "miscellaneous");
		assertTrue(java.util.Collections.disjoint(demon, keys("Gargoyle", "slayer", "miscellaneous")));
		assertFalse(java.util.Collections.disjoint(demon, keys("Abyssal demon", "slayer")));
		// All fishing is one activity
		assertFalse(java.util.Collections.disjoint(keys("Shark", "fishing"), keys("Lobster", "fishing")));
	}

	private static java.util.Set<String> keys(String activity, String... sources)
	{
		return InfoBoxes.activityKeys(new java.util.HashSet<>(java.util.Arrays.asList(sources)),
			java.util.Collections.singleton(activity));
	}

	@Test
	public void aBosssOwnItemsGoBeforeWhatManyMonstersDrop() throws Exception
	{
		DrynessTracker t = TestSupport.tracker();
		List<com.skillingdryness.data.SourceDefinition> pages = null;
		for (int i = 0; i < 60; i++)
		{
			t.handleNpcKill("Zulrah", i, 0, new TestSupport.TestLevels());
		}
		for (int i = 0; i < 10; i++)
		{
			pages = t.handleNpcKill("Cerberus", 100 + i, 0, new TestSupport.TestLevels());
		}
		t.getProgress().forEach((item, p) -> chance.put(item, p.chanceToHaveByNow()));
		priority.putAll(InfoBoxes.priorities(t.getEventItems(), pages, t));
		assertEquals(Integer.valueOf(0), priority.get("Primordial crystal"));
		assertEquals(Integer.valueOf(2), priority.get("Shield left half"));
		List<String> boxes = roll(Collections.emptyList(), t.getEventItems(), false, T0);
		assertEquals(4, boxes.size());
		assertTrue(boxes.toString(), boxes.stream().allMatch(i -> priority.get(i) == 0));
	}
}
