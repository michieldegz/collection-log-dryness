package com.skillingdryness;

import com.google.gson.Gson;
import com.skillingdryness.data.SourceDefinition;
import com.skillingdryness.data.SourceDefinitions;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class PageFinishTest
{
	@Test
	public void oneItemTakesItsRateOnAverageAndHalfOfPlayersHaveItByTheMedian()
	{
		double[] e = PageFinish.estimate(new double[]{1.0 / 1000}, new int[]{1});
		// Geometric: mean 1/p (counted from 0, so about half a roll less), median ln 2 / -ln(1 - p)
		assertEquals(1000, e[0], 2);
		assertEquals(Math.log(2) / -Math.log1p(-1.0 / 1000), e[1], 1);
	}

	@Test
	public void vorkathsFourMissingItems()
	{
		// Vorki and Jar of Decay 1/3,000, both visages 1/5,000: checked by summing the chance of not done roll by roll
		double[] e = PageFinish.estimate(new double[]{1.0 / 3000, 1.0 / 3000, 1.0 / 5000, 1.0 / 5000},
			new int[]{1, 1, 1, 1});
		assertEquals(8597, e[0], 10);
		assertEquals(7404, e[1], 5);
	}

	@Test
	public void anItemOfThreeHiddenSuccessesTakesThreeTimesAsLong()
	{
		double[] e = PageFinish.estimate(new double[]{3.0 / 720}, new int[]{3});
		// Three successes at 1/240 each: 720 rolls on average
		assertEquals(720, e[0], 3);
	}

	@Test
	public void anItemThatCantDropHasNoEstimate()
	{
		assertNull(PageFinish.estimate(new double[]{0.01, 0}, new int[]{1, 1}));
	}

	private static final String JSON = "{\"sources\":["
		+ "{\"id\":\"vorkath\",\"name\":\"Vorkath\",\"category\":\"Boss\",\"items\":[\"Vorki\",\"Jar of decay\",\"Skeletal visage\"],"
		+ "\"triggers\":[{\"npc\":\"Vorkath\",\"rolls\":{\"Vorki\":{\"oneIn\":3000},\"Jar of decay\":{\"oneIn\":3000},"
		+ "\"Skeletal visage\":{\"oneIn\":5000}}}]},"
		+ "{\"id\":\"slayer\",\"name\":\"Slayer\",\"category\":\"Slayer\",\"items\":[\"Imbued heart\",\"Mithril boots\"],\"triggers\":["
		+ "{\"npc\":\"Greater abyssal demon\",\"rolls\":{\"Imbued heart\":{\"oneIn\":352}}},"
		+ "{\"npc\":\"Jelly\",\"rolls\":{\"Mithril boots\":{\"oneIn\":32}}}]}"
		+ "]}";

	private static final DrynessTracker.Levels LEVELS = new DrynessTracker.Levels()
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
	};

	private static SourceDefinition source(DrynessTracker t, String id)
	{
		return t.getSources().stream().filter(s -> s.id.equals(id)).findFirst().get();
	}

	@Test
	public void aPageOneMonsterRollsGetsKillsToFinishForWhatIsMissing()
	{
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(JSON, SourceDefinitions.class));
		Map<String, ItemProgress> none = new HashMap<>();
		PageFinish f = t.finishEstimate(source(t, "vorkath"), Collections.singleton("Vorki"), none);
		assertNotNull(f);
		assertEquals("Vorkath", f.getActivity());
		assertTrue(f.isKills());
		double[] e = PageFinish.estimate(new double[]{1.0 / 3000, 1.0 / 5000}, new int[]{1, 1});
		assertEquals(e[0], f.getExpected(), 1e-9);
		assertEquals(" · ~6,100 kills to finish", DrynessPanel.finishText(f));

		assertNull("nothing missing", t.finishEstimate(source(t, "vorkath"),
			new HashSet<>(Arrays.asList("Vorki", "Jar of decay", "Skeletal visage")), none));
		assertNull("no single monster rolls both", t.finishEstimate(source(t, "slayer"), Collections.emptySet(), none));
	}

	@Test
	public void theOwnAverageAtTheActivityIsUsedOnceThereAreRolls()
	{
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(JSON, SourceDefinitions.class));
		for (int i = 0; i < 10; i++)
		{
			t.handleNpcKill("Vorkath", i, 0, LEVELS);
		}
		Map<String, ItemProgress> progress = new HashMap<>(t.getProgress());
		// As if those kills had been at twice the rate (a boost the data doesn't know)
		ItemProgress visage = progress.get("Skeletal visage");
		visage.breakdown().get("Vorkath").expected *= 2;
		PageFinish f = t.finishEstimate(source(t, "vorkath"), new HashSet<>(Arrays.asList("Vorki", "Jar of decay")),
			progress);
		assertEquals(2500, f.getExpected(), 5);
	}

	@Test
	public void eachDropKeepsHowDryItCameAndWhen()
	{
		ItemProgress p = new ItemProgress();
		p.addRolls("Vorkath", 3000, 1.0 / 3000);
		p.markObtained(1_700_000_000_000L);
		assertEquals(Collections.singletonList(3000L), p.history);
		assertEquals(-Math.expm1(3000 * Math.log1p(-1.0 / 3000)), p.dropChance.get(0), 1e-12);
		assertEquals(Long.valueOf(1_700_000_000_000L), p.dropTime.get(0));

		// The roll that made the drop, reported just after it, belongs to it
		double before = p.dropChance.get(0);
		p.addLateRoll(1, 1.0 / 3000);
		assertEquals(3001L, (long) p.history.get(0));
		assertEquals(1 - (1 - before) * (1 - 1.0 / 3000), p.dropChance.get(0), 1e-12);

		// A drop the plugin didn't see: rolls known, how dry and when not
		p.addRolls("Vorkath", 10, 1.0 / 3000);
		p.markObtained();
		assertEquals(-1, p.dropChance.get(1), 0);
		assertEquals(Long.valueOf(0), p.dropTime.get(1));

		ItemProgress c = p.copy();
		assertEquals(p.dropChance, c.dropChance);
		assertEquals(p.dropTime, c.dropTime);
	}

	@Test
	public void dropsSavedBeforeThisHaveNoDetailsAndLaterOnesLineUpWithTheEnd()
	{
		ItemProgress p = new Gson().fromJson("{\"rolls\":0,\"history\":[120,450]}", ItemProgress.class).sanitized();
		assertTrue(p.dropChance.isEmpty());
		p.addRolls("Vorkath", 100, 0.01);
		p.markObtained(1L);
		assertEquals(3, p.history.size());
		assertEquals(1, p.dropChance.size());

		// Never more details than drops
		ItemProgress broken = new Gson().fromJson("{\"history\":[5],\"dropChance\":[0.1,0.2],\"dropTime\":[1,2]}",
			ItemProgress.class).sanitized();
		assertEquals(Collections.singletonList(0.2), broken.dropChance);
		assertEquals(Collections.singletonList(2L), broken.dropTime);
	}

	@Test
	public void dropDetailsSayHowDryAndWhen()
	{
		assertEquals(" · at 61.0%", DrynessPanel.dropDetails(0.61, 0));
		assertEquals("", DrynessPanel.dropDetails(-1, 0));
		long now = System.currentTimeMillis();
		String withDate = DrynessPanel.dropDetails(0.14, now);
		assertTrue(withDate, withDate.startsWith(" · at 14.0% · "));
	}

	private static PageFinish finish(DrynessTracker t, String page)
	{
		SourceDefinition s = t.getSources().stream().filter(x -> x.name.equals(page)).findFirst().get();
		return t.finishEstimate(s, t.getOwned(), t.getProgress());
	}

	@Test
	public void setsGivenAPieceAtATimeAreOneRoll() throws Exception
	{
		// wiki Lunar Chest: "approximately 320 openings in order to receive all uniques"
		assertEquals(320, finish(TestSupport.tracker(), "Moons of Peril").getExpected(), 6);
		// wiki Angler's outfit: "about a 50% chance of acquiring the full angler's outfit within 44 trips"
		PageFinish angler = finish(TestSupport.tracker(), "Fishing Trawler");
		assertEquals(48, angler.getExpected(), 1);
		assertEquals(44, angler.getMedian(), 1);
	}

	@Test
	public void theLastPieceRollsAtTheSetsRateWhateverItWasBefore() throws Exception
	{
		DrynessTracker t = TestSupport.tracker();
		for (int i = 0; i < 150; i++)
		{
			t.handleLoot("Lunar Chest", 1, i * 10, new TestSupport.TestLevels());
		}
		SourceDefinition moons = t.getSources().stream().filter(x -> x.name.equals("Moons of Peril")).findFirst().get();
		t.itemsOf(moons).forEach(i -> t.updateOwned(i, !i.equals("Blood Moon helm")));
		assertEquals(56, finish(t, "Moons of Peril").getExpected(), 1);
	}

	@Test
	public void hiddenSuccessesSoFarCount()
	{
		double[] p = {3.0 / 1088};
		int[] hits = {3};
		double fresh = PageFinish.estimate(p, hits, new double[]{0})[0];
		assertEquals(1088, fresh, 3);
		// 1,088 rolls without it: exact, (3 e0 + 2 e1 + 1 e2) / (e0 + e1 + e2) successes to go, with Poisson weights at 3
		double w0 = 1;
		double w1 = 3;
		double w2 = 4.5;
		double toGo = (3 * w0 + 2 * w1 + w2) / (w0 + w1 + w2) * 1088 / 3;
		assertEquals(toGo, PageFinish.estimate(p, hits, new double[]{3})[0], 3);
	}
}
