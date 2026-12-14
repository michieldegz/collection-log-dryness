package com.skillingdryness;

import com.google.gson.Gson;
import com.skillingdryness.data.SourceDefinitions;
import java.util.List;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class DrynessTrackerTest
{
	private static final String JSON = "{\"sources\":[{\"id\":\"fishing\",\"name\":\"Fishing\",\"items\":[\"Heron\",\"Big shark\"],"
		+ "\"triggers\":[{\"pattern\":\"^You catch a shark\",\"rolls\":{\"Heron\":{\"base\":82243,\"skill\":\"FISHING\"},"
		+ "\"Big shark\":{\"oneIn\":5000}}},"
		+ "{\"npc\":\"Greater abyssal demon\",\"rolls\":{\"Big shark\":{\"oneIn\":200}}},"
		+ "{\"loot\":\"Spoils of war\",\"rolls\":{\"Big shark\":{\"oneIn\":400}}},"
		+ "{\"pattern\":\"You open (\\\\d+) crates\",\"rollsGroup\":1,\"rolls\":{\"Big shark\":{\"oneIn\":100}}}]}]}";

	private static DrynessTracker.Levels level(int lvl, boolean max)
	{
		return new DrynessTracker.Levels()
		{
			@Override
			public int level(String skill)
			{
				return lvl;
			}

			@Override
			public boolean hasMaxExperience(String skill)
			{
				return max;
			}
		};
	}

	private static DrynessTracker tracker()
	{
		return new DrynessTracker(new Gson().fromJson(JSON, SourceDefinitions.class));
	}

	@Test
	public void petRateUsesLevelFormula()
	{
		DrynessTracker t = tracker();
		t.handleMessage("You catch a shark.", 1, level(99, false));
		assertEquals(1.0 / (82243 - 99 * 25), t.progressFor("Heron").expected, 1e-12);
		assertEquals(1.0 / 5000, t.progressFor("Big shark").expected, 1e-12);
	}

	@Test
	public void levelIsCappedAt99AndMaxXpGives15x()
	{
		DrynessTracker t = tracker();
		t.handleMessage("You catch a shark.", 1, level(126, true));
		assertEquals(15.0 / (82243 - 99 * 25), t.progressFor("Heron").expected, 1e-12);
	}

	@Test
	public void dryness()
	{
		DrynessTracker t = tracker();
		for (int i = 0; i < 5000; i++)
		{
			t.handleMessage("You catch a shark!", i, level(99, false));
		}
		ItemProgress shark = t.progressFor("Big shark");
		assertEquals(5000, shark.rolls);
		assertEquals(1.0, shark.expected, 1e-9);
		// 1 - (1 - 1/5000)^5000 ~= 63.2%
		assertEquals(1 - Math.pow(1 - 1.0 / 5000, 5000), shark.chanceToHaveByNow(), 1e-9);
	}

	@Test
	public void rollsGroupCountsMultipleRolls()
	{
		DrynessTracker t = tracker();
		List<?> rolled = t.handleMessage("You open 3 crates", 1, level(1, false));
		assertEquals(1, rolled.size());
		assertEquals(3, t.progressFor("Big shark").rolls);
	}

	@Test
	public void obtainingResetsStreakAndDedupes()
	{
		DrynessTracker t = tracker();
		t.handleMessage("You catch a shark.", 10, level(99, false));
		ItemProgress before = t.recordObtained("big shark", 11, 10);
		assertNotNull(before);
		assertEquals(1, before.rolls);
		assertNull("second signal for the same drop is ignored", t.recordObtained("Big shark", 12, 10));
		ItemProgress shark = t.progressFor("Big shark");
		assertEquals(0, shark.rolls);
		assertEquals(1, shark.obtained);
		assertEquals(1, shark.lifetimeRolls);
	}

	@Test
	public void petMessageIsAttributedToRecentPetRoll()
	{
		DrynessTracker t = tracker();
		t.handleMessage("You catch a shark.", 100, level(99, false));
		assertEquals("Heron", t.recentPet(102, 5));
		assertNull(t.recentPet(200, 5));
		assertTrue(t.rolledRecently("Big shark", 101, 5));
	}

	@Test
	public void ownedItemsAreTrackedCaseInsensitively()
	{
		DrynessTracker t = tracker();
		assertTrue(t.updateOwned("HERON", true));
		assertTrue(t.isOwned("heron"));
		assertTrue(t.updateOwned("Heron", false));
		assertFalse(t.isOwned("Heron"));
	}

	@Test
	public void eventItemsAreTheItemsOfTheLastKillOrAction()
	{
		DrynessTracker t = miningTracker();
		t.handleNpcKill("Greater abyssal demon", 1, 0, level(99, false));
		assertEquals(java.util.Arrays.asList("Imbued heart", "Long bone"), t.getEventItems());
		t.handleMessage("You manage to mine some gold.", 2, level(99, false));
		assertEquals(java.util.Collections.singletonList("Rock golem"), t.getEventItems());
		t.handleMessage("Nothing relevant happens.", 3, level(99, false));
		assertTrue("a message that rolls nothing clears the event", t.getEventItems().isEmpty());
	}

	@Test
	public void obtainingMarksOwned()
	{
		DrynessTracker t = tracker();
		t.recordObtained("Heron", 1, 10);
		assertTrue(t.isOwned("heron"));
	}

	@Test
	public void npcKillTriggersUseTheMonstersOwnRate()
	{
		DrynessTracker t = tracker();
		assertTrue(t.handleNpcKill("Abyssal demon", 1, 0, level(99, false)).isEmpty());
		assertEquals(1, t.handleNpcKill("greater abyssal demon", 1, 0, level(99, false)).size());
		assertEquals(1.0 / 200, t.progressFor("Big shark").expected, 1e-12);
	}

	@Test
	public void lootEventsRollOncePerInstance()
	{
		DrynessTracker t = tracker();
		assertEquals(1, t.handleLoot("Spoils of War", 3, 1, level(99, false)).size());
		assertEquals(3, t.progressFor("Big shark").rolls);
		assertEquals(3.0 / 400, t.progressFor("Big shark").expected, 1e-12);
	}

	private static final String FARM_RC_JSON = "{\"sources\":[{\"id\":\"rc\",\"name\":\"RC\",\"items\":[\"Rift guardian\",\"Tangleroot\"],\"triggers\":["
		+ "{\"xp\":\"RUNECRAFT\",\"rollsPer\":\"essence\",\"regions\":[12119],\"rolls\":{\"Rift guardian\":{\"oneIn\":1000}}},"
		+ "{\"xp\":\"RUNECRAFT\",\"rollsPer\":\"essence\",\"excludeRegions\":[12119,14484],\"rolls\":{\"Rift guardian\":{\"oneIn\":2000}}},"
		+ "{\"menuOption\":\"Check-health\",\"menuTarget\":\"Yew tree\",\"xp\":\"FARMING\",\"rolls\":{\"Tangleroot\":{\"oneIn\":100}}},"
		+ "{\"menuOption\":\"Pick|Harvest\",\"menuTarget\":\"Herbs\",\"xp\":\"FARMING\",\"whenEmptied\":true,\"rolls\":{\"Tangleroot\":{\"oneIn\":50}}}"
		+ "]}]}";

	private static DrynessTracker farmRcTracker()
	{
		return new DrynessTracker(new Gson().fromJson(FARM_RC_JSON, SourceDefinitions.class));
	}

	@Test
	public void runecraftRollsOncePerEssenceUsingTheAltarRegion()
	{
		DrynessTracker t = farmRcTracker();
		t.handleXpDrop("RUNECRAFT", 1, 26, 12119, level(99, false));
		assertEquals(26, t.progressFor("Rift guardian").rolls);
		assertEquals(26.0 / 1000, t.progressFor("Rift guardian").expected, 1e-12);

		t.handleXpDrop("RUNECRAFT", 2, 28, 10315, level(99, false));
		assertEquals(54, t.progressFor("Rift guardian").rolls);

		assertTrue("Guardians of the Rift gives no pet", t.handleXpDrop("RUNECRAFT", 3, 20, 14484, level(99, false)).isEmpty());
		assertTrue("an XP drop without essence (e.g. a tiara) is no roll",
			t.handleXpDrop("RUNECRAFT", 4, 0, 10315, level(99, false)).isEmpty());
	}

	@Test
	public void checkHealthNeedsTheClickAndAnXpDrop()
	{
		DrynessTracker t = farmRcTracker();
		assertTrue("an XP drop alone is no roll", t.handleXpDrop("FARMING", 1, 0, 0, level(99, false)).isEmpty());
		t.handleMenuClick("Check-health", "Yew tree", 8392, 10, level(99, false));
		// Walking to the patch takes a few ticks; the XP drop size (e.g. with the farmer's outfit) is never used
		assertEquals(1, t.handleXpDrop("FARMING", 18, 0, 0, level(99, false)).size());
		assertEquals(1, t.progressFor("Tangleroot").rolls);
		assertTrue("one click is one roll", t.handleXpDrop("FARMING", 19, 0, 0, level(99, false)).isEmpty());
	}

	@Test
	public void checkHealthClickWithoutXpExpires()
	{
		DrynessTracker t = farmRcTracker();
		t.handleMenuClick("Check-health", "Yew tree", 8392, 10, level(99, false));
		t.expirePending(100);
		assertTrue(t.handleXpDrop("FARMING", 101, 0, 0, level(99, false)).isEmpty());
	}

	@Test
	public void harvestRollsOnceWhenThePatchIsEmptied()
	{
		DrynessTracker t = farmRcTracker();
		t.handleMenuClick("Pick", "Herbs", 8150, 1, level(99, false));
		for (int tick = 2; tick < 10; tick++)
		{
			assertTrue("harvesting is not the roll", t.handleXpDrop("FARMING", tick, 0, 0, level(99, false)).isEmpty());
		}
		assertEquals(1, t.harvestsAwaitingEmpty().size());
		DrynessTracker.PendingAction harvest = t.harvestsAwaitingEmpty().get(0);
		assertEquals(1, t.harvestEmptied(harvest, 11, level(99, false)).size());
		assertEquals(1, t.progressFor("Tangleroot").rolls);
		assertTrue(t.harvestsAwaitingEmpty().isEmpty());
	}

	private static final String MINING_JSON = "{\"sources\":[{\"id\":\"mining\",\"name\":\"Mining\",\"items\":[\"Rock golem\"],\"triggers\":["
		+ "{\"label\":\"Pay-dirt\",\"pattern\":\"pay-dirt\",\"rolls\":{\"Rock golem\":{\"base\":247200,\"skill\":\"MINING\"}}},"
		+ "{\"label\":\"Gold\",\"pattern\":\"gold\",\"rolls\":{\"Rock golem\":{\"base\":296640,\"skill\":\"MINING\"}}}"
		+ "]},{\"id\":\"slayer\",\"name\":\"Slayer\",\"items\":[\"Imbued heart\"],\"triggers\":["
		+ "{\"npc\":\"Greater abyssal demon\",\"rolls\":{\"Imbued heart\":{\"oneIn\":352}}},"
		+ "{\"npc\":\"Nuclear smoke devil\",\"rolls\":{\"Imbued heart\":{\"oneIn\":200}}},"
		+ "{\"npc\":\"Jelly\",\"regions\":[12345],\"rolls\":{\"Imbued heart\":{\"oneIn\":29.2}}}"
		+ "]},{\"id\":\"misc\",\"name\":\"Miscellaneous\",\"items\":[\"Long bone\"],\"triggers\":["
		+ "{\"npc\":\"Greater abyssal demon\",\"rolls\":{\"Long bone\":{\"oneIn\":400}}}"
		+ "]}]}";

	private static DrynessTracker miningTracker()
	{
		return new DrynessTracker(new Gson().fromJson(MINING_JSON, SourceDefinitions.class));
	}

	@Test
	public void breakdownPerActivityCombinesToTheTotal()
	{
		DrynessTracker t = miningTracker();
		for (int i = 0; i < 25; i++)
		{
			t.handleMessage("You manage to mine some pay-dirt.", i, level(90, false));
		}
		t.handleMessage("You manage to mine some gold.", 30, level(90, false));
		t.handleMessage("You manage to mine some gold.", 31, level(90, false));

		ItemProgress golem = t.progressFor("Rock golem");
		ActivityProgress payDirt = golem.breakdown.get("Pay-dirt");
		ActivityProgress gold = golem.breakdown.get("Gold");
		assertEquals(25, payDirt.rolls);
		assertEquals(2, gold.rolls);
		assertEquals(247200 - 25 * 90, payDirt.averageOneIn(), 1e-6);
		assertEquals(296640 - 25 * 90, gold.averageOneIn(), 1e-6);
		// 1 - (1 - a)(1 - b) == total
		double combined = 1 - (1 - payDirt.chanceToHaveByNow()) * (1 - gold.chanceToHaveByNow());
		assertEquals(golem.chanceToHaveByNow(), combined, 1e-12);
		assertEquals(27 / golem.expected, golem.averageOneIn(), 1e-6);
	}

	@Test
	public void obtainingClearsTheBreakdown()
	{
		DrynessTracker t = miningTracker();
		t.handleMessage("pay-dirt", 1, level(90, false));
		t.recordObtained("Rock golem", 2, 10);
		assertTrue(t.progressFor("Rock golem").breakdown.isEmpty());
	}

	@Test
	public void oneKillCountsOnceAcrossSourcesButRollsEveryItem()
	{
		DrynessTracker t = miningTracker();
		t.handleNpcKill("Greater abyssal demon", 1, 0, level(99, false));
		assertEquals(Long.valueOf(1), t.getActivityCounts().get("Greater abyssal demon"));
		assertEquals(1, t.progressFor("Imbued heart").rolls);
		assertEquals(1, t.progressFor("Long bone").rolls);
		assertTrue(t.isKillActivity("Greater abyssal demon"));
	}

	@Test
	public void regionBoundDropsOnlyCountInTheirRegion()
	{
		DrynessTracker t = miningTracker();
		assertTrue(t.handleNpcKill("Jelly", 1, 1, level(99, false)).isEmpty());
		assertEquals(1, t.handleNpcKill("Jelly", 2, 12345, level(99, false)).size());
		assertEquals(1, t.progressFor("Imbued heart").rolls);
	}

	@Test
	public void earlierRollsCountFullyAndCanBeRemovedExactly()
	{
		DrynessTracker t = miningTracker();
		t.handleMessage("pay-dirt", 1, level(90, false));
		ItemProgress before = t.progressFor("Rock golem").copy();

		DrynessTracker.ActivityOption payDirt = t.activitiesFor("Rock golem").get(0);
		assertEquals("Pay-dirt", payDirt.getLabel());
		double p = DrynessTracker.probabilityAtLevel(payDirt, 90);
		t.addEarlierRolls("Rock golem", "Pay-dirt", 9000, p);

		ItemProgress golem = t.progressFor("Rock golem");
		assertEquals(9001, golem.rolls);
		assertEquals(9000, golem.breakdown.get("Pay-dirt").importedRolls);
		assertEquals(1 - Math.pow(1 - p, 9001), golem.chanceToHaveByNow(), 1e-9);

		assertTrue(t.removeEarlierRolls("Rock golem", "Pay-dirt"));
		assertEquals(before.rolls, golem.rolls);
		assertEquals(before.expected, golem.expected, 1e-15);
		assertEquals(before.logNone, golem.logNone, 1e-15);
		assertEquals(1, golem.breakdown.get("Pay-dirt").rolls);
	}

	@Test
	public void importsOnlyAddWhatIsNotCountedYet()
	{
		DrynessTracker t = miningTracker();
		for (int i = 0; i < 50; i++)
		{
			t.handleNpcKill("Greater abyssal demon", i, 0, level(99, false));
		}
		java.util.Map<String, Long> counts = new java.util.HashMap<>();
		counts.put("Greater abyssal demon", 251L);
		counts.put("Unknown monster", 10L);
		java.util.Map<String, java.util.Set<String>> received = new java.util.HashMap<>();
		received.put("Greater abyssal demon", java.util.Collections.singleton("Long bone"));

		java.util.List<DrynessTracker.ImportCandidate> c = t.importCandidates(counts, received, "Loot Tracker", level(99, false));
		assertEquals(2, c.size());
		for (DrynessTracker.ImportCandidate candidate : c)
		{
			assertEquals(201, candidate.getCount());
			assertEquals(candidate.getItem().equals("Long bone"), candidate.isAlreadyHave());
		}
		t.applyImports(c);
		assertEquals(251, t.progressFor("Imbued heart").rolls);
		assertEquals("already-received item only gets lifetime rolls", 50, t.progressFor("Long bone").rolls);
		assertEquals(251, t.progressFor("Long bone").lifetimeRolls);
		assertTrue("a second import adds nothing", t.importCandidates(counts, received, "Loot Tracker", level(99, false)).isEmpty());
	}

	@Test
	public void version1ProgressWithoutBreakdownStillDisplays()
	{
		ItemProgress v1 = new Gson().fromJson("{\"rolls\":100,\"expected\":0.5,\"logNone\":-0.5,\"lifetimeRolls\":100}", ItemProgress.class);
		java.util.Map<String, ActivityProgress> shown = v1.breakdownForDisplay();
		assertEquals(1, shown.size());
		assertEquals(100, shown.get(ItemProgress.NO_BREAKDOWN).rolls);
		v1.addRolls("Pay-dirt", 1, 0.01);
		assertEquals(2, v1.breakdownForDisplay().size());
	}

	@Test
	public void regionTableReplacesTheDefaultRateInsideItsRegion()
	{
		String json = "{\"sources\":[{\"id\":\"misc\",\"name\":\"Misc\",\"items\":[\"Long bone\",\"Mossy key\"],\"triggers\":["
			+ "{\"npc\":\"Moss giant\",\"rolls\":{\"Long bone\":{\"oneIn\":400},\"Mossy key\":{\"oneIn\":150}}},"
			+ "{\"npc\":\"Moss giant\",\"label\":\"Moss giant (Iorwerth Dungeon)\",\"regions\":[12737],"
			+ "\"rolls\":{\"Mossy key\":{\"oneIn\":60}}}]}]}";
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(json, SourceDefinitions.class));
		t.handleNpcKill("Moss giant", 1, 12737, level(99, false));
		assertEquals("one roll per kill, not two", 1, t.progressFor("Mossy key").rolls);
		assertEquals(1.0 / 60, t.progressFor("Mossy key").expected, 1e-12);
		assertEquals("items only on the default table still roll", 1, t.progressFor("Long bone").rolls);

		t.handleNpcKill("Moss giant", 2, 1, level(99, false));
		assertEquals(1.0 / 60 + 1.0 / 150, t.progressFor("Mossy key").expected, 1e-12);
	}

	@Test
	public void manualEntriesCountTowardsImportsAndRemovingThemReopensTheImport()
	{
		DrynessTracker t = miningTracker();
		t.addEarlierRolls("Imbued heart", "Greater abyssal demon", 200, 1.0 / 352);
		java.util.Map<String, Long> counts = java.util.Collections.singletonMap("Greater abyssal demon", 250L);

		java.util.List<DrynessTracker.ImportCandidate> c = t.importCandidates(counts, null, "test", level(99, false));
		for (DrynessTracker.ImportCandidate candidate : c)
		{
			// Per item: the heart had 200 entered by hand, the other items of the same monster had none
			assertEquals("only the 50 not entered by hand", candidate.getItem().equals("Imbued heart") ? 50 : 250,
				candidate.getCount());
		}
		assertTrue(t.removeEarlierRolls("Imbued heart", "Greater abyssal demon"));
		assertEquals(0, t.progressFor("Imbued heart").rolls);
		for (DrynessTracker.ImportCandidate candidate : t.importCandidates(counts, null, "test", level(99, false)))
		{
			assertEquals(250, candidate.getCount());
		}
	}

	@Test
	public void removingEarlierRollsAfterADropTakesThemAllOutOfTheLifetimeTotal()
	{
		DrynessTracker t = miningTracker();
		t.addEarlierRolls("Imbued heart", "Greater abyssal demon", 100, 1.0 / 352);
		t.recordObtained("Imbued heart", 100, 10);
		t.addEarlierRolls("Imbued heart", "Greater abyssal demon", 50, 1.0 / 352);
		assertEquals(150, t.progressFor("Imbued heart").lifetimeRolls);

		assertTrue(t.removeEarlierRolls("Imbued heart", "Greater abyssal demon"));
		assertEquals(0, t.progressFor("Imbued heart").rolls);
		assertEquals("the 100 before the drop as well as the 50 after it", 0,
			t.progressFor("Imbued heart").lifetimeRolls);
	}

	@Test
	public void importsSurviveADropWithoutBeingOfferedAgain()
	{
		DrynessTracker t = miningTracker();
		java.util.Map<String, Long> counts = java.util.Collections.singletonMap("Greater abyssal demon", 100L);
		t.applyImports(t.importCandidates(counts, null, "test", level(99, false)));
		t.recordObtained("Imbued heart", 1, 10);
		assertTrue(t.importCandidates(counts, null, "test", level(99, false)).isEmpty());
	}

	@Test
	public void atMaxExperienceTheClickAloneCounts()
	{
		DrynessTracker t = farmRcTracker();
		assertEquals(1, t.handleMenuClick("Check-health", "Yew tree", 8392, 10, level(99, true)).size());
		assertEquals(1, t.progressFor("Tangleroot").rolls);
		
		assertEquals("fixed rates have no 200m bonus", 1.0 / 100, t.progressFor("Tangleroot").expected, 1e-12);
	}

	@Test
	public void bossPetsAreRecognisedForPetMessages()
	{
		String json = "{\"sources\":[{\"id\":\"zulrah\",\"name\":\"Zulrah\",\"items\":[\"Pet snakeling\"],\"triggers\":["
			+ "{\"npc\":\"Zulrah\",\"rolls\":{\"Pet snakeling\":{\"oneIn\":4000}}}]}]}";
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(json, SourceDefinitions.class));
		t.handleNpcKill("Zulrah", 5, 0, level(99, false));
		assertEquals(null, t.recentPet(6, 5));
		t.addPets(java.util.Collections.singletonList("Pet snakeling"));
		t.handleNpcKill("Zulrah", 7, 0, level(99, false));
		assertEquals("Pet snakeling", t.recentPet(8, 5));
	}

	@Test
	public void bossDeathsOnlyCountThroughLoot()
	{
		String json = "{\"sources\":[{\"id\":\"royal_titans\",\"name\":\"Royal Titans\",\"category\":\"Boss\",\"items\":[\"Bran\"],"
			+ "\"triggers\":[{\"npc\":\"Branda the Fire Queen\",\"rolls\":{\"Bran\":{\"oneIn\":1500}}}]},"
			+ "{\"id\":\"slayer\",\"name\":\"Slayer\",\"category\":\"Slayer\",\"items\":[\"Mithril boots\"],"
			+ "\"triggers\":[{\"npc\":\"Jelly\",\"rolls\":{\"Mithril boots\":{\"oneIn\":32}}}]}]}";
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(json, SourceDefinitions.class));
		assertFalse(t.countsDeathWithoutLoot("Branda the Fire Queen"));
		assertTrue(t.countsDeathWithoutLoot("jelly"));
		assertFalse("untracked NPCs are ignored", t.countsDeathWithoutLoot("Chicken"));
	}

	@Test
	public void valeOfferingsRollOncePerHundredOfferings()
	{
		String json = "{\"sources\":[{\"id\":\"vale\",\"name\":\"Vale Totems\",\"items\":[\"Greenman mask\"],\"triggers\":["
			+ "{\"loot\":\"Vale offerings\",\"amountPerRoll\":100,\"rolls\":{\"Greenman mask\":{\"oneIn\":500}}}]}]}";
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(json, SourceDefinitions.class));
		t.handleLoot("Vale offerings", 500, 1, level(99, false));
		assertEquals("hasty-rummage: 500 offerings = 5 rolls", 5, t.progressFor("Greenman mask").rolls);
		assertTrue("50 offerings is no roll yet", t.handleLoot("Vale offerings", 50, 2, level(99, false)).isEmpty());
		t.handleLoot("Vale offerings", 50, 3, level(99, false));
		assertEquals("remainders add up", 6, t.progressFor("Greenman mask").rolls);

		// The Loot Tracker counts offerings: 9,000 offerings is 90 rolls, minus the 6 already counted
		java.util.List<DrynessTracker.ImportCandidate> c = t.importCandidates(
			java.util.Collections.singletonMap("Vale offerings", 9000L), null, "test", level(99, false));
		assertEquals(84, c.get(0).getCount());
	}

	@Test
	public void wikiDisambiguatedNamesMatchTheGameName()
	{
		String json = "{\"sources\":[{\"id\":\"s\",\"name\":\"S\",\"items\":[\"Crawling hand (item)\","
			+ "\"Chompy bird hat (ogre bowman)\",\"Chompy bird hat (bowman)\"],\"triggers\":[]}]}";
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(json, SourceDefinitions.class));
		assertEquals("Crawling hand (item)", t.canonicalName("Crawling hand"));
		assertTrue(t.updateOwned("Crawling hand", true));
		assertTrue(t.isOwned("Crawling hand (item)"));
		assertEquals("ambiguous base names don't guess", null, t.canonicalName("Chompy bird hat"));
	}

	@Test
	public void lairChestRollsPerOpeningConfirmedByTheKey()
	{
		String json = "{\"sources\":[{\"id\":\"obor\",\"name\":\"Obor\",\"category\":\"Boss\",\"items\":[\"Hill giant club\",\"Giant key\"],\"triggers\":["
			+ "{\"npc\":\"Obor\",\"rolls\":{\"Giant key\":{\"oneIn\":16}}},"
			+ "{\"menuOption\":\"Open\",\"menuTarget\":\"Chest\",\"objectIds\":[56380],\"consumes\":\"Giant key\",\"label\":\"Obor's chest\","
			+ "\"rolls\":{\"Hill giant club\":{\"oneIn\":118},\"Giant key\":{\"oneIn\":16}}}]}]}";
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(json, SourceDefinitions.class));
		t.handleNpcKill("Obor", 1, 0, level(99, false));
		assertEquals("the kill doesn't roll the club", 0, t.progressFor("Hill giant club").rolls);

		t.handleMenuClick("Open", "Chest", 99999, 5, level(99, false));
		assertTrue("another chest isn't Obor's", t.handleItemsRemoved(java.util.Collections.singletonList("Giant key"), 6, level(99, false)).isEmpty());

		t.handleMenuClick("Open", "Chest", 56380, 10, level(99, false));
		assertTrue("no key used: not opened", t.handleItemsRemoved(java.util.Collections.singletonList("Lobster"), 11, level(99, false)).isEmpty());
		assertEquals(1, t.handleItemsRemoved(java.util.Collections.singletonList("Giant key"), 12, level(99, false)).size());
		assertEquals(1, t.progressFor("Hill giant club").rolls);
		assertEquals("kill roll + chest roll", 2, t.progressFor("Giant key").rolls);
		assertTrue("one opening is one roll", t.handleItemsRemoved(java.util.Collections.singletonList("Giant key"), 13, level(99, false)).isEmpty());

		t.handleMenuClick("Open", "Chest", 56380, 20, level(99, false));
		t.expirePending(30);
		assertTrue("a click whose key never left has expired", t.handleItemsRemoved(java.util.Collections.singletonList("Giant key"), 31, level(99, false)).isEmpty());
	}

	@Test
	public void casketRollReportedAfterTheCollectionLogMessageBelongsToThatDrop()
	{
		// Reported in-game: 5 beginner caskets, Mole slippers from the 3rd. The collection log message came before the
		// Loot Tracker's casket event, so the 3rd casket's roll ended up in the new streak, and the slippers moving to
		// the inventory at the 4th casket looked like a second drop.
		String json = "{\"sources\":[{\"id\":\"beginner\",\"name\":\"Beginner Treasure Trails\",\"category\":\"Clue\",\"items\":[\"Mole slippers\"],"
			+ "\"triggers\":[{\"loot\":\"Clue Scroll (Beginner)\",\"rolls\":{\"Mole slippers\":{\"oneIn\":180.33}}}]}]}";
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(json, SourceDefinitions.class));
		t.handleLoot("Clue Scroll (Beginner)", 1, 100, level(99, false));
		t.handleLoot("Clue Scroll (Beginner)", 1, 120, level(99, false));
		// 3rd casket: collection log message first, the casket event one tick later
		ItemProgress before = t.recordObtained("Mole slippers", 140, 10);
		assertEquals(2, before.rolls);
		t.handleLoot("Clue Scroll (Beginner)", 1, 141, level(99, false));
		ItemProgress slippers = t.progressFor("Mole slippers");
		assertEquals("the 3rd casket belongs to the drop, not the new streak", 0, slippers.rolls);
		assertEquals(Long.valueOf(3), slippers.history.get(0));

		// 4th casket: one roll in the new streak; the slippers showing up in the inventory is no new drop
		t.handleLoot("Clue Scroll (Beginner)", 1, 160, level(99, false));
		assertEquals(1, slippers.rolls);
		assertFalse("caskets are read from their loot, not the inventory",
			t.rolledRecentlyBySkilling("Mole slippers", 161, 5));
		assertEquals("2 before + the 3rd + the 4th", 4, slippers.lifetimeRolls);
	}

	@Test
	public void rollBeforeTheDropSignalIsNormal()
	{
		DrynessTracker t = tracker();
		t.handleMessage("You catch a shark.", 10, level(99, false));
		t.recordObtained("Big shark", 10, 10);
		t.handleMessage("You catch a shark.", 12, level(99, false));
		assertEquals("the next catch starts the new streak", 1, t.progressFor("Big shark").rolls);
		assertTrue("skilling drops are still read from the inventory", t.rolledRecentlyBySkilling("Big shark", 13, 5));
	}

	private static final String PATCH_JSON = "{\"sources\":[{\"id\":\"farming\",\"name\":\"Farming\",\"items\":[\"Tangleroot\"],\"triggers\":["
		+ "{\"label\":\"Herb patch\",\"pattern\":\"^The herb patch is now empty\",\"rolls\":{\"Tangleroot\":{\"oneIn\":98364}}},"
		+ "{\"label\":\"Strawberries\",\"pattern\":\"^The (?!herb patch|flower patch).+ is now empty\",\"requiresRecentItem\":[\"Strawberry\"],"
		+ "\"rolls\":{\"Tangleroot\":{\"oneIn\":187360}}},"
		+ "{\"label\":\"Potatoes\",\"pattern\":\"^The (?!herb patch|flower patch).+ is now empty\",\"requiresRecentItem\":[\"Potato\"],"
		+ "\"rolls\":{\"Tangleroot\":{\"oneIn\":281040}}}]}]}";

	@Test
	public void emptiedPatchesRollOnceWithTheHarvestedCrop()
	{
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(PATCH_JSON, SourceDefinitions.class));
		java.util.function.Function<String, java.util.List<String>> one = java.util.Collections::singletonList;

		// The message seen in-game for a herb patch
		t.noteItemsGained(one.apply("Grimy ranarr weed"), 1);
		assertEquals(1, t.handleMessage("The herb patch is now empty.", 5, level(99, false)).size());
		ItemProgress root = t.progressFor("Tangleroot");
		assertEquals(1, root.rolls);
		assertEquals(98364, root.breakdown.get("Herb patch").averageOneIn(), 1e-6);

		// Strawberries, then potatoes right after: each patch rolls once with its own crop
		t.noteItemsGained(one.apply("Strawberry"), 10);
		t.handleMessage("The allotment is now empty.", 12, level(99, false));
		t.noteItemsGained(one.apply("Potato"), 20);
		t.handleMessage("The allotment is now empty.", 22, level(99, false));
		assertEquals(1, root.breakdown.get("Strawberries").rolls);
		assertEquals(1, root.breakdown.get("Potatoes").rolls);
		assertEquals(3, root.rolls);

		// "Empty" without a recent harvest (e.g. clearing dead plants) is no roll
		assertTrue(t.handleMessage("The allotment is now empty.", 400, level(99, false)).isEmpty());
	}

	@Test
	public void gameNamesWithAStateMatchTheCollectionLogName()
	{
		// Reported in-game: owned items that stayed in the panel because the game's name carries a state
		String json = "{\"sources\":[{\"id\":\"s\",\"name\":\"S\",\"items\":[\"Trident of the Seas\",\"Master scroll book\","
			+ "\"Tome of Fire (empty)\",\"Giant egg sac(full)\",\"Black full helm (g)\",\"Black full helm (t)\"],\"triggers\":[]}]}";
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(json, SourceDefinitions.class));
		assertEquals("Trident of the Seas", t.canonicalName("Trident of the seas (full)"));
		assertEquals("Master scroll book", t.canonicalName("Master scroll book (empty)"));
		assertEquals("Tome of Fire (empty)", t.canonicalName("Tome of fire"));
		assertEquals("Tome of Fire (empty)", t.canonicalName("Tome of fire (empty)"));
		assertEquals("Giant egg sac(full)", t.canonicalName("Giant egg sac"));
		assertEquals("exact names still win", "Black full helm (t)", t.canonicalName("Black full helm (t)"));
		assertEquals("a plain item is not its trimmed variant", null, t.canonicalName("Black full helm"));
		assertTrue(t.updateOwned("Trident of the seas (full)", true));
		assertTrue(t.isOwned("Trident of the Seas"));
	}

	@Test
	public void lapCountWithAColourTokenIsRead()
	{
		// RuneLite's ChatCommandsPlugin tests: the number keeps a token that removeTags leaves in
		java.util.regex.Matcher m = SkillingDrynessPlugin.KILL_COUNT.matcher(
			"Your Prifddinas Agility Course lap count is: @mes_hl_red@2,345.");
		assertTrue(m.find());
		assertEquals("Prifddinas Agility Course", m.group(1));
		assertEquals("2,345", m.group(2));

		m = SkillingDrynessPlugin.KILL_COUNT.matcher("Your Zulrah kill count is: 124.");
		assertTrue(m.find());
		assertEquals("Zulrah", m.group(1));
		assertEquals("124", m.group(2));
	}

	@Test
	public void chestOpeningCounterIsReadAndImportsTheDifference()
	{
		// Seen in-game: the Loot Tracker knew 228 openings, the game's own counter 506
		java.util.regex.Matcher m = SkillingDrynessPlugin.CHEST_COUNT.matcher("You have opened the Brimstone chest 506 times.");
		assertTrue(m.find());
		assertEquals("Brimstone chest", m.group(1));
		assertEquals("506", m.group(2));

		String json = "{\"sources\":[{\"id\":\"slayer\",\"name\":\"Slayer\",\"items\":[\"Broken dragon hasta\"],\"triggers\":["
			+ "{\"loot\":\"Brimstone Chest\",\"rolls\":{\"Broken dragon hasta\":{\"oneIn\":200}}}]}]}";
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(json, SourceDefinitions.class));
		t.applyImports(t.importCandidates(java.util.Collections.singletonMap("Brimstone Chest", 228L), null, "Loot Tracker", level(99, false)));
		java.util.List<DrynessTracker.ImportCandidate> c = t.importCandidates(
			java.util.Collections.singletonMap(m.group(1), 506L), null, "game", level(99, false));
		assertEquals(1, c.size());
		assertEquals(278, c.get(0).getCount());
	}

	@Test
	public void chewedBonesCountOnlyWithTheBoneUsed()
	{
		String json = "{\"sources\":[{\"id\":\"misc\",\"name\":\"Miscellaneous\",\"items\":[\"Dragon full helm\"],\"triggers\":["
			+ "{\"npc\":\"Mithril dragon\",\"rolls\":{\"Dragon full helm\":{\"oneIn\":32768}}},"
			+ "{\"label\":\"Chewed bones\",\"pattern\":\"^Total spirits laid to rest: [\\\\d,]+\",\"consumes\":\"Chewed bones\","
			+ "\"rolls\":{\"Dragon full helm\":{\"oneIn\":256}}}]}]}";
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(json, SourceDefinitions.class));
		java.util.List<String> bone = java.util.Collections.singletonList("Chewed bones");

		// Bone leaves the inventory first, message right after
		t.handleItemsRemoved(bone, 10, level(99, false));
		assertEquals(1, t.handleMessage("Total spirits laid to rest: 1.", 10, level(99, false)).size());
		// Message first, bone right after
		t.handleMessage("Total spirits laid to rest: 2.", 20, level(99, false));
		assertEquals(1, t.handleItemsRemoved(bone, 21, level(99, false)).size());
		// The same message without a Chewed bone used is no roll
		assertTrue(t.handleMessage("Total spirits laid to rest: 3.", 40, level(99, false)).isEmpty());
		t.expirePending(60);
		assertTrue(t.handleItemsRemoved(java.util.Collections.singletonList("Lobster"), 61, level(99, false)).isEmpty());

		ItemProgress helm = t.progressFor("Dragon full helm");
		assertEquals(2, helm.breakdown.get("Chewed bones").rolls);
		// The direct kill drop is still its own source
		t.handleNpcKill("Mithril dragon", 70, 0, level(99, false));
		assertEquals(1, helm.breakdown.get("Mithril dragon").rolls);
	}

	@Test
	public void plainItemsAreNotTheirCollectionLogVariants()
	{
		// Seen in-game: a medium casket gave an ordinary Amulet of power and the plugin reported "Amulet of power (t)"
		String json = "{\"sources\":[{\"id\":\"s\",\"name\":\"S\",\"items\":[\"Amulet of power (t)\",\"Rune helm (h3)\","
			+ "\"Mystic hat (dusk)\",\"Crawling hand (item)\",\"Trident of the Seas\"],\"triggers\":[]}]}";
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(json, SourceDefinitions.class));
		assertEquals(null, t.canonicalName("Amulet of power"));
		assertEquals(null, t.canonicalName("Rune helm"));
		assertEquals(null, t.canonicalName("Mystic hat"));
		assertEquals("Amulet of power (t)", t.canonicalName("Amulet of power (t)"));
		assertEquals("wiki disambiguation still works", "Crawling hand (item)", t.canonicalName("Crawling hand"));
		assertEquals("state suffix still works", "Trident of the Seas", t.canonicalName("Trident of the seas (full)"));
		assertEquals("a variant of a tracked item is not that item", null, t.canonicalName("Trident of the seas (e)"));
	}

	@Test
	public void openingAMysteryBoxRollsOnceWhenTheBoxIsUsed()
	{
		String json = "{\"sources\":[{\"id\":\"random_events\",\"name\":\"Random Events\",\"items\":[\"Stale baguette\"],\"triggers\":["
			+ "{\"menuOption\":\"Open\",\"menuTarget\":\"Mystery box\",\"consumes\":\"Mystery box\",\"label\":\"Mystery box\","
			+ "\"rolls\":{\"Stale baguette\":{\"oneIn\":256}}}]}]}";
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(json, SourceDefinitions.class));
		t.handleMenuClick("Open", "Mystery box", 6199, 5, level(99, false));
		assertTrue("an XP drop doesn't confirm it", t.handleXpDrop("FISHING", 6, 0, 0, level(99, false)).isEmpty());
		assertEquals(1, t.handleItemsRemoved(java.util.Collections.singletonList("Mystery box"), 6, level(99, false)).size());
		assertEquals(1, t.progressFor("Stale baguette").rolls);
		// A click without the box being used (e.g. inventory full) is no roll
		t.handleMenuClick("Open", "Mystery box", 6199, 20, level(99, false));
		t.expirePending(40);
		assertTrue(t.handleItemsRemoved(java.util.Collections.singletonList("Mystery box"), 41, level(99, false)).isEmpty());
	}

	@Test
	public void sandwichLadyRollsWhenHerFoodArrives()
	{
		String json = "{\"sources\":[{\"id\":\"random_events\",\"name\":\"Random Events\",\"items\":[\"Stale baguette\"],\"triggers\":["
			+ "{\"menuOption\":\"Talk-to\",\"menuTarget\":\"Sandwich lady\",\"gainsAny\":[\"Baguette\",\"Kebab\",\"Stale baguette\"],"
			+ "\"label\":\"Sandwich lady\",\"rolls\":{\"Stale baguette\":{\"oneIn\":448}}}]}]}";
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(json, SourceDefinitions.class));
		t.handleMenuClick("Talk-to", "Sandwich lady", 1234, 100, level(99, false));
		assertTrue("unrelated items don't confirm it", t.handleItemsGained(java.util.Collections.singletonList("Shark"), 110, level(99, false)).isEmpty());
		assertEquals("her food arrives after the dialogue", 1, t.handleItemsGained(java.util.Collections.singletonList("Kebab"), 130, level(99, false)).size());
		assertEquals(1, t.progressFor("Stale baguette").rolls);
		assertTrue("one event is one roll", t.handleItemsGained(java.util.Collections.singletonList("Baguette"), 131, level(99, false)).isEmpty());
		// Dismissing her: no food, no roll
		t.handleMenuClick("Talk-to", "Sandwich lady", 1234, 200, level(99, false));
		t.expirePending(300);
		assertTrue(t.handleItemsGained(java.util.Collections.singletonList("Kebab"), 301, level(99, false)).isEmpty());
	}

	@Test
	public void removedEarlierRollsAreNotAddedAgainByTheCatchUp()
	{
		DrynessTracker t = miningTracker();
		java.util.Map<String, Long> counts = java.util.Collections.singletonMap("Greater abyssal demon", 100L);
		// Seen in the collection log as not owned
		t.updateOwned("Imbued heart", false);
		t.catchUp("Greater abyssal demon", 100, 0, level(99, false));
		assertEquals(100, t.progressFor("Imbued heart").rolls);
		assertTrue(t.removeEarlierRolls("Imbued heart", "Greater abyssal demon"));
		assertTrue("catch-up leaves them out", t.catchUp("Greater abyssal demon", 101, 0, level(99, false)).stream()
			.noneMatch(c -> c.getItem().equals("Imbued heart") && c.getCount() > 1));
		assertTrue("Import still offers them", t.importCandidates(counts, null, "test", level(99, false)).stream()
			.anyMatch(c -> c.getItem().equals("Imbued heart")));
	}

	@Test
	public void catchUpWaitsUntilTheCollectionLogSlotWasRead()
	{
		DrynessTracker t = miningTracker();
		assertTrue("not seen yet: the player may own it", t.catchUp("Greater abyssal demon", 500, 0, level(99, false))
			.isEmpty());
		// The page is opened: owned, so it never gets the lifetime as rolls since the last drop
		t.updateOwned("Imbued heart", true);
		assertTrue(t.catchUp("Greater abyssal demon", 500, 0, level(99, false)).isEmpty());
		assertEquals(0, t.progressFor("Imbued heart").rolls);
	}

	@Test
	public void countNamesFromOtherPluginsFindTheirActivities()
	{
		String json = "{\"sources\":[{\"id\":\"b\",\"name\":\"Barrows Chests\",\"items\":[\"Dharok's helm\"],"
			+ "\"triggers\":[{\"loot\":\"Barrows\",\"label\":\"Barrows chest\",\"rolls\":{\"Dharok's helm\":{\"oneIn\":350}}}]},"
			+ "{\"id\":\"n\",\"name\":\"The Nightmare\",\"items\":[\"Nightmare staff\"],"
			+ "\"triggers\":[{\"npc\":\"The Nightmare\",\"rolls\":{\"Nightmare staff\":{\"oneIn\":300}}}]}]}";
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(json, SourceDefinitions.class));
		assertTrue(t.hasActivity("barrows chests"));
		assertTrue(t.hasActivity("Barrows"));
		assertTrue(t.hasActivity("nightmare"));
	}

	@Test
	public void raidModesAddUpForImport()
	{
		java.util.Map<String, Long> saved = new java.util.HashMap<>();
		saved.put("tombs of amascut", 5L);
		saved.put("tombs of amascut expert mode", 150L);
		saved.put("tombs of amascut entry mode", 3L);
		saved.put("Chambers of Xeric", 40L);
		saved.put("vorkath", 2000L);
		java.util.Map<String, Long> c = DrynessTracker.combineRaidModes(saved);
		assertEquals("Entry Mode left out (no or far fewer uniques)", 155L, (long) c.get("Tombs of Amascut"));
		assertEquals("no modes: unchanged", 40L, (long) c.get("chambers of xeric"));
		assertEquals(2000L, (long) c.get("vorkath"));
	}

	@Test
	public void savedDataWithNullsAndBadNumbersLoadsAndCanBeSavedAgain()
	{
		DrynessTracker t = miningTracker();
		Gson gson = new Gson().newBuilder().create();
		java.lang.reflect.Type progressType = new com.google.gson.reflect.TypeToken<java.util.LinkedHashMap<String, ItemProgress>>()
		{
		}.getType();
		java.util.Map<String, ItemProgress> saved = new com.google.gson.GsonBuilder().serializeSpecialFloatingPointValues()
			.create().fromJson("{\"Imbued heart\":{\"rolls\":3,\"expected\":NaN,\"logNone\":-Infinity,\"history\":null,"
				+ "\"breakdown\":{\"Greater abyssal demon\":null}},\"Eternal gem\":null}", progressType);
		t.setProgress(saved);
		java.util.Map<String, Long> imported = new java.util.HashMap<>();
		imported.put("Imbued heart|Greater abyssal demon", null);
		t.setImportedCounts(imported);
		java.util.Map<String, Long> counts = new java.util.HashMap<>();
		counts.put("Greater abyssal demon", null);
		t.setActivityCounts(counts);
		java.util.Set<String> owned = new java.util.HashSet<>(java.util.Arrays.asList(null, "An item no longer in the data"));
		t.setOwned(owned);
		// Saving (RuneLite's Gson refuses NaN and Infinity) and using it work
		gson.toJson(t.getProgress());
		t.recordObtained("Imbued heart", 1, 10);
		t.progressFor("Imbued heart").addRolls("Greater abyssal demon", 1, Double.NaN);
		gson.toJson(t.getProgress());
		assertTrue("unknown owned names are kept", t.getOwned().contains("An item no longer in the data"));
		assertNull(t.getProgress().get("Eternal gem"));
	}

	@Test
	public void renamedActivityLabelsKeepTheirCounts()
	{
		DrynessTracker t = miningTracker();
		java.util.Map<String, Long> counts = new java.util.HashMap<>();
		counts.put("Floor 5 run", 12L);
		t.setActivityCounts(counts);
		assertEquals(12L, (long) t.getActivityCounts().get("Floor 5"));
	}

	@Test
	public void twoOpenClicksInOneTickAreTwoRolls()
	{
		String json = "{\"sources\":[{\"id\":\"m\",\"name\":\"M\",\"items\":[\"Stale baguette\"],\"triggers\":["
			+ "{\"menuOption\":\"Open\",\"menuTarget\":\"Mystery box\",\"consumes\":\"Mystery box\","
			+ "\"rolls\":{\"Stale baguette\":{\"oneIn\":256}}}]}]}";
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(json, SourceDefinitions.class));
		t.handleMenuClick("Open", "Mystery box", -1, 10, level(99, false));
		t.handleMenuClick("Open", "Mystery box", -1, 10, level(99, false));
		t.handleItemsRemoved(java.util.Collections.singletonList("Mystery box"), 11, level(99, false));
		t.handleItemsRemoved(java.util.Collections.singletonList("Mystery box"), 12, level(99, false));
		assertEquals(2, t.progressFor("Stale baguette").rolls);
	}

	@Test
	public void aLootCopyAfterTheMessageAndItsLootIsAnotherDrop()
	{
		DrynessTracker t = miningTracker();
		t.recordObtained("Imbued heart", 10, 10, false);
		assertNull("the message's own loot", t.recordObtained("Imbued heart", 10, 10, true));
		assertTrue("the next copy from loot", t.recordObtained("Imbued heart", 14, 10, true) != null);
	}
}
