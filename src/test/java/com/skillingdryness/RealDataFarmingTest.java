package com.skillingdryness;

import com.google.gson.Gson;
import com.skillingdryness.data.SourceDefinitions;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** Replays in-game farming messages against the bundled sources.json. */
public class RealDataFarmingTest
{
	private static final DrynessTracker.Levels LEVELS = new DrynessTracker.Levels()
	{
		@Override
		public int level(String skill)
		{
			return 80;
		}

		@Override
		public boolean hasMaxExperience(String skill)
		{
			return false;
		}
	};

	private static DrynessTracker tracker() throws Exception
	{
		try (Reader r = new InputStreamReader(SkillingDrynessPlugin.class.getResourceAsStream("sources.json"),
			StandardCharsets.UTF_8))
		{
			return new DrynessTracker(new Gson().fromJson(r, SourceDefinitions.class));
		}
	}

	@Test
	public void strawberryAllotmentAsSeenInGame() throws Exception
	{
		DrynessTracker t = tracker();
		// 20:54 eating strawberries, 20:55 harvesting: strawberries enter the inventory, then the generic message
		t.noteItemsGained(Collections.singletonList("Strawberry"), 100);
		t.handleMessage("You begin to harvest the allotment.", 101, LEVELS);
		t.handleMessage("You have run out of inventory space.", 110, LEVELS);
		t.handleMessage("The allotment is now empty.", 140, LEVELS);
		ItemProgress root = t.progressFor("Tangleroot");
		assertEquals(1, root.rolls);
		assertEquals(187360 - 25 * 80, root.breakdown.get("Strawberries").averageOneIn(), 1e-6);
	}

	@Test
	public void herbPatchAsSeenInGame() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleMessage("You begin to harvest the herb patch.", 1, LEVELS);
		t.handleMessage("The herb patch is now empty.", 30, LEVELS);
		assertEquals(1, t.progressFor("Tangleroot").rolls);
	}

	@Test
	public void aerialFishingCountsFishingXpAtLakeMolch() throws Exception
	{
		DrynessTracker t = tracker();
		// Seen in-game: no "Your cormorant returns with its catch." message, but every catch gives Fishing XP
		t.handleXpDrop("FISHING", 10, 0, 5432, LEVELS);
		t.handleXpDrop("FISHING", 20, 0, 5432, LEVELS);
		t.handleXpDrop("COOKING", 25, 0, 5432, LEVELS);
		assertEquals(2, t.progressFor("Heron").breakdown.get("Aerial fishing").rolls);
		assertEquals(636833 - 25 * 80, t.progressFor("Heron").breakdown.get("Aerial fishing").averageOneIn(), 1e-6);
		assertEquals(2, t.progressFor("Golden tench").rolls);
		// Fishing XP elsewhere isn't aerial fishing
		t.handleXpDrop("FISHING", 30, 0, 12345, LEVELS);
		assertEquals(2, t.progressFor("Golden tench").rolls);
	}

	@Test
	public void ordinaryMonstersOnBossPagesCountKillsWithoutLoot() throws Exception
	{
		DrynessTracker t = tracker();
		// Listed on Skotizo's and the Kalphite Queen's pages, but ordinary monsters that can drop nothing
		assertTrue(t.countsDeathWithoutLoot("Warped Jelly"));
		assertTrue(t.countsDeathWithoutLoot("Dust devil"));
		// The bosses themselves only count through loot (several forms, long death animations)
		assertFalse(t.countsDeathWithoutLoot("Kalphite Queen"));
		assertFalse(t.countsDeathWithoutLoot("Zulrah"));
		assertFalse(t.countsDeathWithoutLoot("Callisto"));
		assertFalse(t.countsDeathWithoutLoot("Branda the Fire Queen"));
		assertFalse(t.countsDeathWithoutLoot("Skotizo"));
	}

	@Test
	public void chinchompasCountPerCaughtTrapCheckedWithHunterXp() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleMenuClick("Check", "Shaking box", 9383, 10, LEVELS);
		t.handleXpDrop("HUNTER", 11, 0, 9773, LEVELS);
		// An empty or failed trap gives no XP, so it doesn't count
		t.handleMenuClick("Reset", "Box trap", 9380, 20, LEVELS);
		assertEquals(1, t.progressFor("Baby chinchompa").rolls);
		assertEquals(98373 - 25 * 80, t.progressFor("Baby chinchompa").breakdown.get("Red chinchompa").averageOneIn(),
			1e-6);
	}

	@Test
	public void anyPortTaskRollsSharkPaintOnce() throws Exception
	{
		DrynessTracker t = tracker();
		// Wiki Bounty tasks: "1 in 36 from completing any Port Task"; the courier reward event no longer rolls it
		t.handleLoot("Courier tasks", 2500, 1, LEVELS);
		assertEquals(0, t.progressFor("Shark paint").rolls);
		t.handleMessage("You have finished the Bounty: Giant crabs port task.", 2, LEVELS);
		assertEquals(1, t.progressFor("Shark paint").rolls);
	}

	@Test
	public void guardiansOfTheRiftRollsPouchContentsOnlyWhenThePouchIsOpened() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleLoot("Guardians of the Rift", 1, 1, LEVELS);
		assertEquals(0, t.progressFor("Lost bag") == null ? 0 : t.progressFor("Lost bag").rolls);
		t.handleLoot("Intricate pouch", 1, 2, LEVELS);
		assertEquals(1, t.progressFor("Lost bag").rolls);
	}

	private static DrynessTracker.Levels inRoom(int room)
	{
		return new DrynessTracker.Levels()
		{
			@Override
			public int level(String skill)
			{
				return 80;
			}

			@Override
			public boolean hasMaxExperience(String skill)
			{
				return false;
			}

			@Override
			public int varbit(int id)
			{
				return id == 2377 ? room : 0;
			}
		};
	}

	@Test
	public void pyramidPlunderRatesFollowTheRoom() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleMenuClick("Search", "Grand Gold Chest", 0, 10, inRoom(8));
		t.handleXpDrop("THIEVING", 12, 0, 7749, inRoom(8));
		ItemProgress sceptre = t.progressFor("Pharaoh's sceptre (uncharged)");
		assertEquals(1, sceptre.rolls);
		assertEquals(1.0 / 650, sceptre.expected, 1e-12);
		assertEquals(1.0 / (6893 - 25 * 80), t.progressFor("Rocky").expected, 1e-12);

		t.handleMenuClick("Open", "Sarcophagus", 0, 20, inRoom(1));
		t.handleXpDrop("STRENGTH", 22, 0, 7749, inRoom(1));
		assertEquals(2, sceptre.rolls);
		assertEquals(1.0 / 650 + 1.0 / 4200, sceptre.expected, 1e-12);
	}

	@Test
	public void sarcophagiOutsidePyramidPlunderDoNotRoll() throws Exception
	{
		DrynessTracker t = tracker();
		// e.g. searching a sarcophagus at Barrows, then fighting: room varbit is 0
		t.handleMenuClick("Search", "Sarcophagus", 0, 10, inRoom(0));
		t.handleXpDrop("STRENGTH", 12, 0, 14231, inRoom(0));
		ItemProgress sceptre = t.progressFor("Pharaoh's sceptre (uncharged)");
		assertEquals(0, sceptre == null ? 0 : sceptre.rolls);
	}

	@Test
	public void clickingElsewhereCancelsAWaitingClick() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleMenuClick("Search", "Grand Gold Chest", 0, 10, inRoom(5));
		// The player clicks an urn instead; its Thieving XP must not count as the chest
		t.cancelPendingXpClicks();
		t.handleXpDrop("THIEVING", 14, 0, 7749, inRoom(5));
		ItemProgress sceptre = t.progressFor("Pharaoh's sceptre (uncharged)");
		assertEquals(0, sceptre == null ? 0 : sceptre.rolls);
	}

	@Test
	public void sepulchreRunsAddUpToTheirHighestFloorsRate() throws Exception
	{
		DrynessTracker t = tracker();
		for (int floor = 1; floor <= 3; floor++)
		{
			t.handleMessage("You have completed Floor " + floor + " of the Hallowed Sepulchre! Total completions: 9.",
				floor * 100, LEVELS);
		}
		assertEquals(1.0 / 8000, t.progressFor("Giant Squirrel").expected, 1e-7);
	}

	@Test
	public void dryCommandFindsItemsByNameOrPart() throws Exception
	{
		DrynessTracker t = tracker();
		assertEquals("Tangleroot", t.findItem("tangleroot"));
		assertEquals("Pharaoh's sceptre (uncharged)", t.findItem("pharaoh's sceptre"));
		assertEquals(null, t.findItem("zzz not an item"));
		t.handleMessage("The herb patch is now empty.", 30, LEVELS);
		assertEquals("Tangleroot", t.driestItem());
	}

	@Test
	public void aerialFishingAtMaxFishingCountsHunterXp() throws Exception
	{
		DrynessTracker t = tracker();
		DrynessTracker.Levels maxedFishing = new DrynessTracker.Levels()
		{
			@Override
			public int level(String skill)
			{
				return 99;
			}

			@Override
			public boolean hasMaxExperience(String skill)
			{
				return skill.equals("FISHING");
			}
		};
		t.handleXpDrop("HUNTER", 10, 0, 5432, maxedFishing);
		assertEquals(1, t.progressFor("Heron").rolls);
		// Below 200m a catch gives both: Hunter XP must not count a second time
		t.handleXpDrop("FISHING", 20, 0, 5432, LEVELS);
		t.handleXpDrop("HUNTER", 20, 0, 5432, LEVELS);
		assertEquals(2, t.progressFor("Heron").rolls);
	}

	@Test
	public void birdsEggOnTheShrineRollsTheEvilChickenOutfit() throws Exception
	{
		DrynessTracker t = tracker();
		// wiki Shrine: after one Use, the eggs are offered automatically every 4 ticks, 100 Prayer XP each
		t.handleMenuClick("Use", "Bird's egg -> Shrine", 29088, 10, LEVELS);
		t.handleXpDrop("PRAYER", 12, 0, 0, LEVELS);
		t.handleXpDrop("PRAYER", 16, 0, 0, LEVELS);
		t.handleXpDrop("PRAYER", 20, 0, 0, LEVELS);
		assertEquals("one roll per egg offered", 3, t.progressFor("Evil chicken head").rolls);
	}

	@Test
	public void shrineOfferingCountFillsInEarlierOfferings() throws Exception
	{
		// In-game 2026-12-15: "You offer your bird's egg to the shrine and receive a reward." then "You have made 22
		// offerings." The plugin had counted 2 of them
		DrynessTracker t = tracker();
		for (String piece : new String[]{"Evil chicken head", "Evil chicken wings", "Evil chicken legs", "Evil chicken feet"})
		{
			t.updateOwned(piece, false);
		}
		t.handleMenuClick("Use", "Bird's egg -> Shrine", 29088, 10, LEVELS);
		t.handleXpDrop("PRAYER", 12, 0, 0, LEVELS);
		t.handleXpDrop("PRAYER", 16, 0, 0, LEVELS);
		assertEquals(2, t.progressFor("Evil chicken head").rolls);

		java.util.Map<String, Long> counts = t.countsIn("You have made 22 offerings.");
		assertEquals(java.util.Collections.singletonMap("Bird's egg offering", 22L), counts);
		t.catchUp("Bird's egg offering", 22, 0, LEVELS);
		assertEquals("the 20 earlier offerings are filled in", 22, t.progressFor("Evil chicken head").rolls);
		assertEquals(22, t.progressFor("Evil chicken feet").rolls);

		t.catchUp("Bird's egg offering", 22, 0, LEVELS);
		assertEquals("the same total again adds nothing", 22, t.progressFor("Evil chicken head").rolls);
		assertTrue("other messages aren't counts", t.countsIn("You offer your bird's egg to the shrine.").isEmpty());
	}

	@Test
	public void otherRunningTotalsAreRead() throws Exception
	{
		DrynessTracker t = tracker();
		// The first offering is written out, and the game can leave a colour code before the number
		assertEquals(Long.valueOf(1), t.countsIn("You have made one offering.").get("Bird's egg offering"));
		assertEquals(Long.valueOf(22), t.countsIn("You have made @mes_hl_red@22 offerings.").get("Bird's egg offering"));
		// Barbarian Assault: "<reward>!<br>High level gamble count: N", tags removed
		assertEquals(Long.valueOf(1234),
			t.countsIn("Dragon chainbody!High level gamble count: 1,234").get("Barbarian Assault high gamble"));
		assertEquals(Long.valueOf(41), t.countsIn(
			"You have completed Floor 3 of the Hallowed Sepulchre! Total completions: 41.").get("Floor 3"));
	}

	@Test
	public void sepulchreFloorTotalIncludesTheRunItCameWith() throws Exception
	{
		// The floor's roll and its total come in one message: the total already includes that run
		DrynessTracker t = tracker();
		t.updateOwned("Giant Squirrel", false);
		String message = "You have completed Floor 3 of the Hallowed Sepulchre! Total completions: 41.";
		t.handleMessage(message, 1, LEVELS);
		assertTrue(t.countedByItsMessage("Floor 3"));
		t.catchUp("Floor 3", t.countsIn(message).get("Floor 3"), 0, LEVELS);
		assertEquals(41, t.progressFor("Giant Squirrel").breakdown.get("Floor 3").rolls);
	}

	/**
	 * Every collection log page header count (names from the collection-log-luck plugin's list) that counts rolls
	 * must find its activity. Left out on purpose: clue totals (read separately), other modes, minigames whose count
	 * isn't rolls, and Royal Titans / Revenants / Sol Heredit / Maggot King.
	 */
	@Test
	public void collectionLogHeaderNamesFindTheirActivities() throws Exception
	{
		DrynessTracker t = tracker();
		DrynessTracker runs;
		try (Reader r = new InputStreamReader(SkillingDrynessPlugin.class.getResourceAsStream("run_sources.json"),
			StandardCharsets.UTF_8))
		{
			runs = new DrynessTracker(new Gson().fromJson(r, SourceDefinitions.class));
		}
		String[] names = {
			"Abyssal Sire",
			"Alchemical Hydra",
			"Amoxliatl",
			"Araxxor",
			"Artio",
			"Barrows",
			"Brutus",
			"Bryophyta",
			"Callisto",
			"Calvar'ion",
			"Cerberus",
			"Chambers of Xeric",
			"Chaos Elemental",
			"Chaos Fanatic",
			"Commander Zilyana",
			"Corporeal Beast",
			"Corrupted Gauntlet",
			"Crazy Archaeologist",
			"Dagannoth Prime",
			"Dagannoth Rex",
			"Dagannoth Supreme",
			"Demonic Brutus",
			"Demonic Gorilla",
			"Deranged Archaeologist",
			"Duke Sucellus",
			"Gauntlet",
			"General Graardor",
			"Giant Mole",
			"Grand Hallowed Coffin",
			"Grotesque Guardians",
			"Hespori",
			"Barbarian Assault high gamble",
			"Hueycoatl",
			"Kalphite Queen",
			"King Black Dragon",
			"Kraken",
			"Kree'arra",
			"K'ril Tsutsaroth",
			"Leviathan",
			"Lunar Chest",
			"Mad Angel",
			"Nex",
			"Nightmare",
			"Obor",
			"Phantom Muspah",
			"Phosani's Nightmare",
			"Reward pool (Tempoross)",
			"Guardians of the Rift",
			"Sarachnis",
			"Scorpia",
			"Scurrius",
			"Shellbane Gryphon",
			"Skotizo",
			"Spindel",
			"Spoils of war",
			"Theatre of Blood",
			"Thermonuclear Smoke Devil",
			"Tombs of Amascut",
			"Tormented Demon",
			"Tortured Gorilla",
			"TzKal-Zuk",
			"TzTok-Jad",
			"Vardorvis",
			"Venenatis",
			"Vet'ion",
			"Vorkath",
			"Whisperer",
			"Yama",
			"Zalcano",
			"Zulrah",
		};
		java.util.List<String> missing = new java.util.ArrayList<>();
		for (String name : names)
		{
			if (!t.hasActivity(name) && !runs.hasActivity(name))
			{
				missing.add(name);
			}
		}
		assertEquals("headers without an activity", java.util.Collections.emptyList(), missing);
	}

	@Test
	public void shipwreckSalvageRollsSoupByTheSalvageReeledIn() throws Exception
	{
		DrynessTracker t = tracker();
		// As seen in-game: cast, reel in (the salvage enters the inventory), and the crew's catches
		t.handleMessage("You cast out your salvaging hook towards the shipwreck...", 1, LEVELS);
		t.noteItemsGained(Collections.singletonList("Plundered salvage"), 5);
		t.handleMessage("You reel in some salvage.", 5, LEVELS);
		t.handleMessage("You gain some experience by watching your crew work.", 6, LEVELS);
		assertEquals(1, t.progressFor("Soup").rolls);
		assertEquals(1.0 / 275000, t.progressFor("Soup").expected, 1e-12);
	}

	@Test
	public void shipwreckSalvageAlsoWhenTheItemComesAfterTheMessage() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleMessage("You reel in some salvage.", 5, LEVELS);
		t.noteItemsGained(Collections.singletonList("Opulent salvage"), 6);
		t.handleItemsGained(Collections.singletonList("Opulent salvage"), 6, LEVELS);
		assertEquals(1, t.progressFor("Soup").rolls);
		assertEquals(1.0 / 160000, t.progressFor("Soup").expected, 1e-12);
		// The next reel: one roll each, not two
		t.noteItemsGained(Collections.singletonList("Opulent salvage"), 9);
		t.handleItemsGained(Collections.singletonList("Opulent salvage"), 9, LEVELS);
		t.handleMessage("You reel in some salvage.", 9, LEVELS);
		assertEquals(2, t.progressFor("Soup").rolls);
	}

	@Test
	public void namedPickpocketsRollOnceAtTheirOwnRate() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleMessage("You pick the hero's pocket.", 1, LEVELS);
		assertEquals("not also the general pickpocket trigger", 1, t.progressFor("Rocky").rolls);
		t.handleMessage("You pick the man's pocket.", 5, LEVELS);
		assertEquals(2, t.progressFor("Rocky").rolls);
	}

	@Test
	public void phoenixIsFifteenTimesAsLikelyAt200mFiremaking() throws Exception
	{
		DrynessTracker t = tracker();
		DrynessTracker.Levels maxed = new DrynessTracker.Levels()
		{
			@Override
			public int level(String skill)
			{
				return 99;
			}

			@Override
			public boolean hasMaxExperience(String skill)
			{
				return "FIREMAKING".equals(skill);
			}
		};
		t.handleLoot("Reward cart (Wintertodt)", 1, 1, maxed);
		assertEquals(15.0 / 5000, t.progressFor("Phoenix").expected, 1e-9);
	}
}
