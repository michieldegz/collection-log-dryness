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
	private static void counts(TrawlNet net, int... drops)
	{
		for (int xp : drops)
		{
			assertTrue(net + " " + xp, TrawlAttempts.hasOwnAttempt(xp, net, false));
		}
	}

	private static void doesNotCount(TrawlNet net, int... drops)
	{
		for (int xp : drops)
		{
			assertFalse(net + " " + xp, TrawlAttempts.hasOwnAttempt(xp, net, false));
		}
	}

	@Test
	public void hempSeenInGame()
	{
		// In-game 2026-12-20, hemp net, crewmate Jolly Jim (Deckhandiness 4) taken off the other net: 11 the player
		// alone, 7 or 8 the crewmate alone (7.7), 18 or 19 both (18.7)
		counts(TrawlNet.HEMP, 11, 18, 19);
		// The wrong depth: the player's 5.5 (5 or 6), 5.5 + 3.8 = 9.3
		counts(TrawlNet.HEMP, 5, 6, 9);
		// The crewmate alone (7.7, 3.8 at the wrong depth); two crewmates never on a sloop's two nets with the player
		doesNotCount(TrawlNet.HEMP, 7, 8, 3, 4, 29);
	}

	@Test
	public void cotton()
	{
		// 15 the player; 7.5 at the wrong depth; 15 + 10.5 = 25.5; 7.5 + 10.5 = 18 arrives whole
		counts(TrawlNet.COTTON, 15, 7, 8, 25, 26, 18);
		// 18 is whole, so never 19; 10.5 and 5.2 are the crewmate alone
		doesNotCount(TrawlNet.COTTON, 19, 10, 11, 5);
	}

	@Test
	public void sizesThatClashWithACrewmateAloneDontCount()
	{
		// Linen: the player's 7.5 + 3.1 at the wrong depth = 7.6, but a crewmate's 6.3 also arrives as 7
		doesNotCount(TrawlNet.LINEN, 7);
		// Rope: the player's 3.5 at the wrong depth, but a crewmate's 4.9 also arrives as 4
		doesNotCount(TrawlNet.ROPE, 4);
	}

	@Test
	public void netSizesInTenths()
	{
		assertEquals(110, TrawlNet.HEMP.playerTenths(true));
		assertEquals(55, TrawlNet.HEMP.playerTenths(false));
		assertEquals(77, TrawlNet.HEMP.crewTenths(true));
		assertEquals(38, TrawlNet.HEMP.crewTenths(false));
		// The wiki's cotton crewmate at Deckhandiness 4: 10.5, 5.2 at the wrong depth
		assertEquals(105, TrawlNet.COTTON.crewTenths(true));
		assertEquals(52, TrawlNet.COTTON.crewTenths(false));
	}

	@Test
	public void onlyWhileTrawlingAndNotWithASailTrim()
	{
		TrawlAttempts trawl = new TrawlAttempts();
		trawl.onSailingXp(11);
		assertFalse("no catch yet: not trawling", trawl.endTick(10, TrawlNet.HEMP, false));

		assertTrue(TrawlAttempts.CATCH.matcher("You catch three haddock!").find());
		assertTrue(TrawlAttempts.CATCH.matcher("Jolly Jim catches a golden haddock!").find());
		assertFalse(TrawlAttempts.CATCH.matcher("You catch a shark.").find());
		trawl.onCatch(20);
		trawl.onSailingXp(11);
		assertTrue(trawl.endTick(21, TrawlNet.HEMP, false));
		trawl.onSailingXp(8);
		assertFalse("a crewmate's attempt", trawl.endTick(22, TrawlNet.HEMP, false));
		trawl.onSailingXp(4);
		trawl.onSailingXp(15);
		assertTrue("one tick's drops add up: 4 + 15 is the player and a crewmate", trawl.endTick(23, TrawlNet.HEMP, false));
		trawl.onSailingXp(11);
		trawl.onOtherSailingXp();
		assertFalse("a sail trim's XP on the same tick", trawl.endTick(24, TrawlNet.HEMP, false));
		trawl.onSailingXp(11);
		assertFalse("a minute after the last catch: sailing on",
			trawl.endTick(20 + TrawlAttempts.WINDOW_TICKS + 1, TrawlNet.HEMP, false));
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
		// In-game: a drop came with "You gain some experience by watching your crew work."
		TrawlAttempts trawl = new TrawlAttempts();
		trawl.onCatch(1);
		trawl.onSailingXp(11);
		trawl.onOtherSailingXp();
		assertFalse(trawl.endTick(2, TrawlNet.HEMP, false));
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

	@Test
	public void twoCrewmatesWhileThePlayerSteersDontCount()
	{
		// wiki Sailing experience: 10.5 each on a cotton net, 21 on one tick
		doesNotCount(TrawlNet.COTTON, 21);
	}

	@Test
	public void kegOfHorizonsLure()
	{
		// wiki: +2.5%, so cotton's 15 is 15.3 and arrives as 15 or 16; hemp's 11 is 11.2
		assertTrue(TrawlAttempts.hasOwnAttempt(15, TrawlNet.COTTON, true));
		assertTrue(TrawlAttempts.hasOwnAttempt(16, TrawlNet.COTTON, true));
		assertTrue(TrawlAttempts.hasOwnAttempt(12, TrawlNet.HEMP, true));
		assertFalse(TrawlAttempts.hasOwnAttempt(16, TrawlNet.COTTON, false));
	}
}
