package com.skillingdryness;

import java.util.Collections;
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
