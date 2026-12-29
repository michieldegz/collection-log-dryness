package com.skillingdryness;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.*;
import org.junit.Test;

/** Rolls whose game text or event order comes from RuneLite, other hub plugins or the wiki (see items/findings). */
public class ConfirmedBySourceTest extends TestSupport
{
	private static final String USED =
		"The @mes_hl_red@%s burns up and Yama breathes a contented sigh...";
	private static final String FULFILLED = "@mes_hl_blu@%s, fulfilled.";
	private static final int YAMA_REGION = 6045;

	@Test
	public void aSeedPackRollsOnceHoweverItIsEmptied()
	{
		SeedPacks packs = new SeedPacks();
		// Take-all: the event, then the pack leaves; or the other way round
		assertTrue(packs.onTake(1));
		packs.onPackGone(1);
		packs.onPackGone(5);
		assertTrue(packs.onTake(5));
		// Take, ten times
		for (int i = 0; i < 10; i++)
		{
			assertEquals("take " + i, i == 0, packs.onTake(10 + i));
		}
		packs.onPackGone(19);
		// The last Take seen after its pack left
		assertTrue(packs.onTake(30));
		packs.onPackGone(33);
		assertFalse(packs.onTake(33));
		assertTrue("the next pack", packs.onTake(40));
	}

	private static double yama(DrynessTracker t, RunTracker run, int tick, String item)
	{
		long before = t.progressFor(item).rolls;
		double sum = before == 0 ? 0 : before * t.progressFor(item).averageOneIn();
		t.handleNpcKill("Yama", tick, 0, new TestLevels()
		{
			@Override
			public String bossContract(String npc)
			{
				return run.bossContract(npc);
			}
		});
		long rolls = t.progressFor(item).rolls - before;
		return rolls == 0 ? 0 : t.progressFor(item).averageOneIn() * t.progressFor(item).rolls - sum;
	}

	@Test
	public void yamaContractsChangeWhatTheFightRolls() throws Exception
	{
		String familiar = "Contract of Familiar Acquisition";
		RunTracker run = new RunTracker();
		run.onRegion(YAMA_REGION);
		run.onChat(String.format(USED, familiar));
		assertEquals(familiar, run.bossContract("Yama"));
		assertNull(run.bossContract("Nex"));
		assertEquals(100, yama(tracker(), run, 1, "Yami"), 1e-6);
		assertTrue("this contract keeps the standard table", yama(tracker(), run, 1, "Chasm teleport scroll") > 0);
		run.onChat(String.format(FULFILLED, familiar));
		assertEquals(familiar, run.bossContract("Yama"));

		run.onChat(String.format(USED, "Contract of Shard Acquisition"));
		assertEquals(2500, yama(tracker(), run, 1, "Yami"), 1e-6);
		assertEquals("no standard table", 0, yama(tracker(), run, 1, "Chasm teleport scroll"), 0);
		assertTrue("uniques can still be obtained", yama(tracker(), run, 1, "Oathplate helm") > 0);
	}

	@Test
	public void aYamaContractEndsWithItsFight()
	{
		String c = "Contract of Familiar Acquisition";
		RunTracker run = new RunTracker();
		run.onRegion(YAMA_REGION);
		run.onChat(String.format(USED, c));
		run.onHit("Yama", 10, true, false, false, 5);
		run.onBossLoot("Yama", 100);
		assertEquals("its loot is still to come", c, run.bossContract("Yama"));
		run.onHit("Yama", 10, true, false, false, 150);
		assertNull("the next fight has none", run.bossContract("Yama"));

		run.onChat(String.format(USED, c));
		run.onHit("Yama", 10, true, false, false, 200);
		assertEquals("a new contract isn't ended by the last fight", c, run.bossContract("Yama"));
		run.onLocalPlayerDeath();
		assertNull(run.bossContract("Yama"));

		run.onChat(String.format(USED, c));
		run.onRegion(YAMA_REGION + 1);
		assertEquals("still in the domain", c, run.bossContract("Yama"));
		run.onRegion(12850);
		assertNull("left", run.bossContract("Yama"));
	}

	@Test
	public void superiorsRollTheirPreRollThreeTimes() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Shadow Wyrm", 1, 0, new TestLevels());
		t.handleNpcKill("Guardian Drake", 2, 0, new TestLevels());
		assertEquals(667, oneIn(t, "Dragon harpoon", "Shadow Wyrm"), 1e-6);
		assertEquals(667, oneIn(t, "Dragon knife", "Shadow Wyrm"), 1e-6);
		assertEquals(667, oneIn(t, "Dragon knife", "Guardian Drake"), 1e-6);
		t.handleNpcKill("Colossal Hydra", 3, 0, new TestLevels());
		assertEquals(334, oneIn(t, "Hydra tail", "Colossal Hydra"), 1e-6);
		assertEquals(120.57, oneIn(t, "Hydra's eye", "Colossal Hydra"), 0.01);
		assertEquals("one part at a time", 0, t.progressFor("Hydra's heart").rolls);
	}

	@Test
	public void cuttingSquidRollsOncePerAction() throws Exception
	{
		List<String> offcuts = Collections.singletonList("Fish offcuts");
		assertEquals(RunTracker.CUT_SWORDTIP_SQUID,
			RunTracker.squidCut(Collections.singletonList("Raw swordtip squid"), offcuts));
		assertEquals(RunTracker.CUT_JUMBO_SQUID,
			RunTracker.squidCut(Collections.singletonList("Raw jumbo squid"), Arrays.asList("Squid beak", "Fine fish offcuts")));
		assertNull("cooked", RunTracker.squidCut(Collections.singletonList("Raw jumbo squid"),
			Collections.singletonList("Jumbo squid")));
		assertNull("another fish", RunTracker.squidCut(Collections.singletonList("Raw haddock"), offcuts));
		assertNull("banked", RunTracker.squidCut(Collections.singletonList("Raw jumbo squid"), Collections.emptyList()));
		assertEquals(1 / 1024.0, chance(RunTracker.CUT_SWORDTIP_SQUID), 1e-12);
		assertEquals(1 / 512.0, chance(RunTracker.CUT_JUMBO_SQUID), 1e-12);
	}

	private static double chance(String model)
	{
		return new RunTracker().chances(model, i -> 0, i -> 0, Collections.emptySet()).get("Squid beak");
	}

	@Test
	public void chompyChickRollsOnTheKillAndOnThePluck() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleMessage("You scratch a notch on your bow for the chompy bird kill.", 1, levels);
		assertEquals("only with the elite diary", 0, t.progressFor("Chompy chick").rolls);
		levels.varbits.put(4474, 1);
		t.handleMessage("You scratch a notch on your bow for the chompy bird kill.", 2, levels);
		t.handleMenuClick("Pluck", "Chompy bird", -1, 5, levels);
		t.handleXpDrop("HUNTER", 8, 0, 0, levels);
		// Whatever loot the pluck gives isn't another kill
		t.handleNpcKill("Chompy bird", 9, 0, levels);
		assertEquals(2, t.progressFor("Chompy chick").rolls);
		assertEquals(500, oneIn(t, "Chompy chick", "Chompy bird"), 1e-6);
		assertEquals(500, oneIn(t, "Chompy chick", "Chompy bird (pluck)"), 1e-6);
	}
}
