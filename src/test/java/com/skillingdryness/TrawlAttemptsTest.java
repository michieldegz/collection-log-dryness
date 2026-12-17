package com.skillingdryness;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** Soup per trawling attempt: the player's own attempts picked out of the Sailing XP drops. */
public class TrawlAttemptsTest extends TestSupport
{
	@Test
	public void sailingXpDropsSeenInGame()
	{
		// In-game 2026-12-16 (Trawling Tracker's drop log): 11 a crewmate alone, 7 or 8 the player, 19 the player and
		// a crewmate, 29 the player and two crewmates
		assertFalse(TrawlAttempts.hasOwnAttempt(11));
		assertFalse(TrawlAttempts.hasOwnAttempt(10));
		assertTrue(TrawlAttempts.hasOwnAttempt(7));
		assertTrue(TrawlAttempts.hasOwnAttempt(8));
		assertTrue(TrawlAttempts.hasOwnAttempt(19));
		assertTrue(TrawlAttempts.hasOwnAttempt(29));
	}

	@Test
	public void otherNetsAndCrewSizes()
	{
		// 15 at the right depth with a better net (15.3 with Horizon's Lure), alone or with crewmates
		assertTrue(TrawlAttempts.hasOwnAttempt(15));
		assertTrue(TrawlAttempts.hasOwnAttempt(16));
		assertTrue(TrawlAttempts.hasOwnAttempt(18));
		assertTrue(TrawlAttempts.hasOwnAttempt(26));
		// Crewmates only: two or three on one tick
		assertFalse(TrawlAttempts.hasOwnAttempt(21));
		assertFalse(TrawlAttempts.hasOwnAttempt(22));
		assertFalse(TrawlAttempts.hasOwnAttempt(32));
		// The player and three crewmates
		assertTrue(TrawlAttempts.hasOwnAttempt(39));
	}

	@Test
	public void onlyWhileTrawlingAndNotWithASailTrim()
	{
		TrawlAttempts trawl = new TrawlAttempts();
		trawl.onSailingXp(8);
		assertFalse("no catch yet: not trawling", trawl.endTick(10));

		assertTrue(TrawlAttempts.CATCH.matcher("You catch three haddock!").find());
		assertTrue(TrawlAttempts.CATCH.matcher("Jolly Jim catches a golden haddock!").find());
		assertFalse(TrawlAttempts.CATCH.matcher("You catch a shark.").find());
		trawl.onCatch(20);
		trawl.onSailingXp(7);
		assertTrue(trawl.endTick(21));
		trawl.onSailingXp(11);
		assertFalse("a crewmate's attempt", trawl.endTick(22));
		trawl.onSailingXp(4);
		trawl.onSailingXp(15);
		assertTrue("one tick's drops add up: 4 + 15 is the player and a crewmate", trawl.endTick(23));
		trawl.onSailingXp(8);
		trawl.onOtherSailingXp();
		assertFalse("a sail trim's XP on the same tick", trawl.endTick(24));
		trawl.onSailingXp(8);
		assertFalse("a minute after the last catch: sailing on", trawl.endTick(20 + TrawlAttempts.WINDOW_TICKS + 1));
	}

	@Test
	public void theNearestShoalThatYieldsTheFishDecides()
	{
		Map<String, Integer> near = new HashMap<>();
		near.put("shimmering", 3);
		near.put("giant krill", 20);
		assertEquals("a haddock catch next to a shimmering shoal", "shimmering", TrawlAttempts.mixedShoal("haddock", near));
		assertEquals("big fish too", "shimmering", TrawlAttempts.mixedShoal("golden haddock", near));
		near.put("giant krill", 2);
		assertEquals("a regular shoal nearer", null, TrawlAttempts.mixedShoal("giant krill", near));
		// A shimmering shoal yields no marlin: a marlin catch is from elsewhere
		assertEquals(null, TrawlAttempts.mixedShoal("marlin", near));
		near.put("glistening", 8);
		assertEquals("glistening", TrawlAttempts.mixedShoal("marlin", near));
		assertEquals("no shoal seen: a regular one", null, TrawlAttempts.mixedShoal("haddock", new HashMap<>()));
		assertEquals("shimmering", TrawlAttempts.SHOAL_OBJECTS.get(59740));
	}

	@Test
	public void crewXpMessageTickIsNotAnAttempt()
	{
		// In-game: a 7 came with "You gain some experience by watching your crew work."
		TrawlAttempts trawl = new TrawlAttempts();
		trawl.onCatch(1);
		trawl.onSailingXp(7);
		trawl.onOtherSailingXp();
		assertFalse(trawl.endTick(2));
	}

	@Test
	public void aCatchAtAShimmeringShoalRollsItsWholeTable() throws Exception
	{
		// wiki Shimmering shoal: per catch, Giant blue krill 45/100,000, Golden haddock 40/100,000, Orangefin
		// 10/100,000, Huge halibut 5/100,000, angler's paint 1/16,200
		DrynessTracker t = tracker();
		TestLevels shimmering = new TestLevels()
		{
			@Override
			public String trawlShoal()
			{
				return "shimmering";
			}
		};
		t.handleMessage("You catch three haddock!", 1, shimmering);
		// Counted under the shoal, not the fish the message names
		assertEquals(2500, oneIn(t, "Golden haddock", "Shimmering shoal"), 1e-6);
		assertEquals(2222.22, oneIn(t, "Giant blue krill", "Shimmering shoal"), 1e-6);
		assertEquals(10000, oneIn(t, "Orangefin", "Shimmering shoal"), 1e-6);
		assertEquals(20000, oneIn(t, "Huge halibut", "Shimmering shoal"), 1e-6);
		assertEquals(16200, oneIn(t, "Angler's paint", "Shimmering shoal"), 1e-6);
		assertEquals(null, t.progressFor("Orangefin").breakdown.get("Haddock"));
		assertEquals("the Heron as for haddock", 1, t.progressFor("Heron").rolls);
		t.handleMessage("Jolly Jim catches two haddock!", 2, shimmering);
		assertEquals("a crewmate's catch rolls the table too", 2, t.progressFor("Orangefin").rolls);
		assertEquals(1, t.progressFor("Orangefin").breakdown.get("Shimmering shoal (crew)").rolls);
		// "Counted from" lists the mixed shoals too
		assertTrue(t.rolledBy("Orangefin").contains("Shimmering shoal"));
		assertTrue(t.rolledBy("Orangefin").contains("Glistening shoal (crew)"));
		assertTrue(t.rolledBy("Orangefin").contains("Yellowfin"));
		assertEquals("but not the paint", 1, t.progressFor("Angler's paint").rolls);
		// A regular haddock shoal: only the golden haddock, at 1/2,000
		t.handleMessage("You catch a haddock!", 3, new TestLevels());
		assertEquals(2, t.progressFor("Orangefin").rolls);
		assertEquals(3, t.progressFor("Golden haddock").rolls);
	}

	@Test
	public void soupAttemptsKeepTheCatchsInfoBoxes()
	{
		// In-game 2026-12-17: only Soup's info box showed while trawling, the attempts (every 3 ticks) replaced the rest
		java.util.List<String> shown = java.util.Arrays.asList("Heron", "Golden haddock", "Angler's paint");
		java.util.List<String> soup = Collections.singletonList("Soup");
		assertEquals(java.util.Arrays.asList("Heron", "Golden haddock", "Angler's paint", "Soup"),
			InfoBoxes.candidates(soup, shown, true));
		assertEquals("a new activity replaces them", soup, InfoBoxes.candidates(soup, shown, false));
	}

	@Test
	public void soupRollsPerAttemptNotPerCatch() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleMessage("You catch three haddock!", 1, new TestLevels());
		assertEquals("catches keep the rare fish", 1, t.progressFor("Golden haddock").rolls);
		assertEquals("but no longer roll Soup", 0, t.progressFor("Soup").rolls);

		Map<String, Double> chances = new RunTracker().chances(RunTracker.TRAWL_ATTEMPT, v -> 0, v -> 0,
			Collections.emptySet());
		assertEquals(Collections.singletonMap("Soup", 1.0 / 360_000), chances);
		t.handleComputed(RunTracker.TRAWL_ATTEMPT, 2, with(chances, 1, -1));
		t.handleComputed(RunTracker.TRAWL_ATTEMPT, 3, with(chances, 1, -1));
		assertEquals(2, t.progressFor("Soup").breakdown.get("Trawling attempt").rolls);
		assertEquals(360_000, oneIn(t, "Soup", "Trawling attempt"), 1e-6);
	}
}
