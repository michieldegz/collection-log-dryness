package com.skillingdryness;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Chances per item for rewards that depend on the run itself, from the OSRS Wiki's reward mechanics. Each method
 * returns the chance that one reward (chest, claim, egg) contains the item. Game-independent, so it can be tested.
 */
final class RunRewards
{
	private RunRewards()
	{
	}

	// ---------------------------------------------------------------------------------------------------------
	// Barrows (wiki "Chest (Barrows)": P(N) = 1/(450 - 58N), 1 + N rolls, only pieces of killed brothers;
	// reward potential R = min(combat levels killed, 1000) + 2N, bolt racks on 881-1005 of 1..R)
	// ---------------------------------------------------------------------------------------------------------

	static final List<String> BROTHERS = Arrays.asList("Ahrim", "Dharok", "Guthan", "Karil", "Torag", "Verac");
	private static final Map<String, List<String>> BROTHER_ITEMS = new LinkedHashMap<>();

	static
	{
		BROTHER_ITEMS.put("Ahrim", Arrays.asList("Ahrim's hood", "Ahrim's robetop", "Ahrim's robeskirt", "Ahrim's staff"));
		BROTHER_ITEMS.put("Dharok", Arrays.asList("Dharok's helm", "Dharok's platebody", "Dharok's platelegs",
			"Dharok's greataxe"));
		BROTHER_ITEMS.put("Guthan", Arrays.asList("Guthan's helm", "Guthan's platebody", "Guthan's chainskirt",
			"Guthan's warspear"));
		BROTHER_ITEMS.put("Karil", Arrays.asList("Karil's coif", "Karil's leathertop", "Karil's leatherskirt",
			"Karil's crossbow"));
		BROTHER_ITEMS.put("Torag", Arrays.asList("Torag's helm", "Torag's platebody", "Torag's platelegs",
			"Torag's hammers"));
		BROTHER_ITEMS.put("Verac", Arrays.asList("Verac's helm", "Verac's brassard", "Verac's plateskirt", "Verac's flail"));
	}

	/**
	 * @param killed          brothers killed this run (names from {@link #BROTHERS})
	 * @param monsterPotential combat levels of everything killed (varbit BARROWS_KILLED_MONSTER)
	 */
	static Map<String, Double> barrows(Set<String> killed, int monsterPotential)
	{
		Map<String, Double> chances = new LinkedHashMap<>();
		int n = killed.size();
		int potential = Math.min(Math.max(monsterPotential, 0), 1000) + 2 * n;
		if (potential <= 0)
		{
			// Nothing killed: no loot at all
			return chances;
		}
		int rolls = 1 + n;
		double unique = n == 0 ? 0 : 1.0 / (450 - 58 * n);
		for (String brother : killed)
		{
			for (String item : BROTHER_ITEMS.getOrDefault(brother, java.util.Collections.emptyList()))
			{
				// Each roll that hits the unique table picks one of the 4N pieces of the killed brothers, never one
				// already chosen in this chest (4N >= 1 + N, so the pieces never run out): rolls x P(N) / 4N
				chances.put(item, rolls * unique / (4.0 * n));
			}
		}
		int rackSlots = Math.max(0, Math.min(potential, 1005) - 880);
		double rack = (1 - unique) * rackSlots / potential;
		if (rack > 0)
		{
			chances.put("Bolt rack", atLeastOnce(rack, rolls));
		}
		return chances;
	}

	// ---------------------------------------------------------------------------------------------------------
	// Chambers of Xeric (wiki "Ancient chest"; weights since 12 August 2026)
	// ---------------------------------------------------------------------------------------------------------

	private static final Map<String, Integer> COX_WEIGHTS = new LinkedHashMap<>();
	private static final Map<String, Integer> COX_CM_WEIGHTS = new LinkedHashMap<>();

	static
	{
		String[] items = {"Dexterous prayer scroll", "Arcane prayer scroll", "Twisted buckler", "Dragon hunter crossbow",
			"Dinh's bulwark", "Ancestral hat", "Ancestral robe top", "Ancestral robe bottom", "Dragon claws",
			"Elder maul", "Kodai insignia", "Twisted bow"};
		int[] normal = {14, 14, 4, 4, 3, 4, 4, 4, 3, 2, 2, 2};
		int[] cm = {12, 12, 4, 4, 3, 4, 4, 4, 3, 2, 2, 2};
		for (int i = 0; i < items.length; i++)
		{
			COX_WEIGHTS.put(items[i], normal[i]);
			COX_CM_WEIGHTS.put(items[i], cm[i]);
		}
	}

	/** Challenge Mode time limits for the dust and kit, in seconds, by team size (wiki "Metamorphic dust"). */
	static int coxCmTimeLimit(int teamSize)
	{
		if (teamSize <= 1)
		{
			return 70 * 60;
		}
		if (teamSize == 2)
		{
			return 65 * 60;
		}
		if (teamSize == 3)
		{
			return 50 * 60;
		}
		if (teamSize == 4)
		{
			return 45 * 60;
		}
		if (teamSize <= 10)
		{
			return 42 * 60;
		}
		if (teamSize <= 15)
		{
			return 45 * 60;
		}
		if (teamSize <= 23)
		{
			return 60 * 60;
		}
		return 80 * 60;
	}

	/**
	 * @param teamPoints     total points of the party (varbit RAIDS_CLIENT_PARTYSCORE)
	 * @param personalPoints the player's points (varp RAIDS_PLAYERSCORE)
	 * @param durationSec    raid duration, or -1 if unknown (only matters for Challenge Mode)
	 */
	static Map<String, Double> cox(int teamPoints, int personalPoints, boolean challengeMode, int teamSize,
		int durationSec)
	{
		Map<String, Double> chances = new LinkedHashMap<>();
		if (teamPoints <= 0 || personalPoints <= 0)
		{
			return chances;
		}
		// Up to six unique rolls: every 570,000 team points is one roll at up to 570,000/867,600
		double teamUniques = 0;
		for (int k = 0; k < 6; k++)
		{
			teamUniques += Math.min(570_000, Math.max(0, teamPoints - 570_000L * k)) / 867_600.0;
		}
		// Each unique goes to a player with a chance equal to their share of the points
		double share = Math.min(1.0, (double) personalPoints / teamPoints);
		double mine = teamUniques * share;
		Map<String, Integer> weights = challengeMode ? COX_CM_WEIGHTS : COX_WEIGHTS;
		int total = weights.values().stream().mapToInt(Integer::intValue).sum();
		for (Map.Entry<String, Integer> e : weights.entrySet())
		{
			chances.put(e.getKey(), Math.min(1, mine * e.getValue() / total));
		}
		double gotUnique = Math.min(1, mine);
		chances.put("Olmlet", gotUnique / 53);
		// Without a unique: two rolls on a 33-entry table that "cannot end on the same drop" (wiki)
		chances.put("Torn prayer scroll", (1 - gotUnique) * 2.0 / 33);
		chances.put("Dark relic", (1 - gotUnique) * 2.0 / 33);
		if (challengeMode && durationSec > 0 && durationSec <= coxCmTimeLimit(teamSize))
		{
			chances.put("Metamorphic dust", 1.0 / 400);
			chances.put("Twisted ancestral colour kit", 1.0 / 75);
		}
		return chances;
	}

	// ---------------------------------------------------------------------------------------------------------
	// Theatre of Blood (wiki "Monumental chest"). MVP points and other players' deaths can't be seen, so the
	// player's points are estimated: 18 for the rooms plus an average share of the 14 MVP points, minus 4 per death.
	// ---------------------------------------------------------------------------------------------------------

	static Map<String, Double> tob(boolean hardMode, int teamSize, int deaths)
	{
		Map<String, Double> chances = new LinkedHashMap<>();
		int n = Math.max(1, Math.min(5, teamSize));
		double points = Math.max(0, 18 + 14.0 / n - 4 * deaths);
		double teamMax = 18.0 * n + 14;
		double base = hardMode ? 1 / 7.7 : 1 / 9.1;
		double unique = Math.min(1, base * points / teamMax);
		int hilt = hardMode ? 7 : 8;
		int total = hardMode ? 18 : 19;
		chances.put("Avernic defender hilt", unique * hilt / total);
		for (String item : new String[]{"Ghrazi rapier", "Sanguinesti staff (uncharged)", "Justiciar faceguard",
			"Justiciar chestguard", "Justiciar legguards"})
		{
			chances.put(item, unique * 2 / total);
		}
		chances.put("Scythe of Vitur (uncharged)", unique / total);
		// wiki Monumental chest: "If the player obtains a unique reward, it will replace all common rewards. If not,
		// the common reward table is rolled three times"; Vial of blood is 2/30 on it
		chances.put("Vial of blood", (1 - unique) * (1 - Math.pow(28.0 / 30, 3)));
		// Pet and hard mode extras: full rate at 10+ points, a tenth of it at 0 (in between assumed linear)
		double performance = 0.1 + 0.9 * Math.min(points, 10) / 10;
		chances.put("Lil' Zik", performance / (hardMode ? 500 : 650));
		if (hardMode)
		{
			chances.put("Holy ornament kit", performance / 100);
			chances.put("Sanguine ornament kit", performance / 150);
			chances.put("Sanguine dust", performance / 275);
		}
		return chances;
	}

	// ---------------------------------------------------------------------------------------------------------
	// Tombs of Amascut (wiki "Chest (Tombs of Amascut)")
	// ---------------------------------------------------------------------------------------------------------

	static final String[] TOA_UNIQUES = {"Osmumten's fang", "Lightbearer", "Elidinis' ward", "Masori mask",
		"Masori body", "Masori chaps", "Tumeken's shadow (uncharged)"};
	/** Chance of each unique given a unique, at raid levels 300 (and below), 350, 400, 450 and 500. */
	private static final int[] TOA_LEVELS = {300, 350, 400, 450, 500};
	private static final double[][] TOA_SHARES = {
		{1 / 3.43, 1 / 3.43, 1 / 8.0, 1 / 12.0, 1 / 12.0, 1 / 12.0, 1 / 24.0},
		{1 / 3.67, 1 / 3.67, 1 / 7.33, 1 / 11.0, 1 / 11.0, 1 / 11.0, 1 / 22.0},
		{1 / 4.75, 1 / 3.8, 1 / 6.33, 1 / 9.5, 1 / 9.5, 1 / 9.5, 1 / 19.0},
		{1 / 4.5, 1 / 4.5, 1 / 6.0, 1 / 9.0, 1 / 9.0, 1 / 9.0, 1 / 18.0},
		{1 / 5.5, 1 / 4.71, 1 / 5.5, 1 / 8.25, 1 / 8.25, 1 / 8.25, 1 / 16.5},
	};
	static final String[] TOA_JEWELS = {"Eye of the Corruptor", "Breach of the Scarab", "Jewel of the Sun",
		"Jewel of Amascut"};

	static double toaUniqueLevel(int raidLevel)
	{
		if (raidLevel <= 310)
		{
			return raidLevel;
		}
		if (raidLevel <= 430)
		{
			return 310 + (raidLevel - 310) / 3.0;
		}
		return 350 + (raidLevel - 430) / 6.0;
	}

	static double toaPetLevel(int raidLevel)
	{
		if (raidLevel <= 400)
		{
			return raidLevel;
		}
		if (raidLevel <= 550)
		{
			return 400 + (raidLevel - 400) / 3.0;
		}
		return 450;
	}

	/**
	 * @param personalPoints the player's reward points after the starting 5,000 are subtracted (estimated)
	 * @param completions    Tombs of Amascut completions, for the thread and jewel bad-luck protection
	 * @param owned          items the player already has
	 */
	static Map<String, Double> toa(int raidLevel, int teamSize, double personalPoints, long completions,
		Set<String> owned)
	{
		Map<String, Double> chances = new LinkedHashMap<>();
		// Without the points (started mid-raid, a relog, a Rewards Niche reclaim) only the uniques and the pet
		// can't be worked out: thread and jewels depend on completions only
		if (personalPoints > 0)
		{
			toaUniques(chances, raidLevel, teamSize, personalPoints);
		}
		toaRest(chances, completions, owned);
		return chances;
	}

	private static void toaUniques(Map<String, Double> chances, int raidLevel, int teamSize, double personalPoints)
	{
		int n = Math.max(1, teamSize);
		double perPercent = 10_500 - 20 * toaUniqueLevel(raidLevel);
		// The party chance is capped at 55%; other players' points are unknown, so the party is assumed to have
		// scored like the player. Below the cap the player's chance only depends on their own points.
		double party = Math.min(0.55, personalPoints * n / (perPercent * 100));
		double unique = party / n;
		double[] shares = toaShares(raidLevel);
		for (int i = 0; i < TOA_UNIQUES.length; i++)
		{
			double p = unique * shares[i];
			// Low raid levels need an extra 1/50 roll: fang and Lightbearer below 50, the others below 150
			boolean gated = i < 2 ? raidLevel < 50 : raidLevel < 150;
			chances.put(TOA_UNIQUES[i], gated ? p / 50 : p);
		}
		chances.put("Tumeken's guardian", Math.min(1, personalPoints / (100 * (350_000 - 700 * toaPetLevel(raidLevel)))));
		// Without a unique for you: three common rolls, 1/27 each a Cache of runes; below 1,500 points Fossilised dung
		// replaces the commons (wiki "Chest (Tombs of Amascut)")
		if (personalPoints >= 1500)
		{
			chances.put("Cache of runes", (1 - unique) * -Math.expm1(3 * Math.log1p(-1.0 / 27)));
		}
	}

	private static void toaRest(Map<String, Double> chances, long completions, Set<String> owned)
	{
		double boost = 1 + 2.0 * Math.min(completions, 15) / 15;
		chances.put("Thread of Elidinis", owned.contains("Thread of Elidinis") ? 1.0 / 50 : Math.min(1, boost / 10));
		int missing = 0;
		for (String jewel : TOA_JEWELS)
		{
			if (!owned.contains(jewel))
			{
				missing++;
			}
		}
		double jewelBoost = 1 + 2.0 * Math.min(completions, 75) / 75;
		for (String jewel : TOA_JEWELS)
		{
			if (missing == 0)
			{
				chances.put(jewel, 1.0 / 50);
			}
			else if (!owned.contains(jewel))
			{
				// A jewel roll (4/50, rising with completions) always gives one you don't have yet
				chances.put(jewel, Math.min(1, 4.0 / 50 * jewelBoost) / missing);
			}
		}
	}

	static double[] toaShares(int raidLevel)
	{
		if (raidLevel <= TOA_LEVELS[0])
		{
			return TOA_SHARES[0];
		}
		for (int i = 1; i < TOA_LEVELS.length; i++)
		{
			if (raidLevel <= TOA_LEVELS[i])
			{
				double t = (raidLevel - TOA_LEVELS[i - 1]) / (double) (TOA_LEVELS[i] - TOA_LEVELS[i - 1]);
				double[] result = new double[TOA_UNIQUES.length];
				for (int j = 0; j < result.length; j++)
				{
					result[j] = TOA_SHARES[i - 1][j] + t * (TOA_SHARES[i][j] - TOA_SHARES[i - 1][j]);
				}
				return result;
			}
		}
		return TOA_SHARES[TOA_SHARES.length - 1];
	}

	// ---------------------------------------------------------------------------------------------------------
	// Doom of Mokhaiotl (wiki "Doom of Mokhaiotl", unique rates): every delve level completed rolls, up to the
	// claimed level; level 9 and deeper use the level 9 rates
	// ---------------------------------------------------------------------------------------------------------

	static Map<String, Double> doom(int claimedLevel)
	{
		double cloth = 1;
		double eye = 1;
		double treads = 1;
		double dom = 1;
		for (int level = 2; level <= claimedLevel; level++)
		{
			cloth *= 1 - doomStandard(level, 2);
			eye *= 1 - doomStandard(level, 3);
			treads *= 1 - doomStandard(level, 4);
			dom *= 1 - doomPet(level);
		}
		Map<String, Double> chances = new LinkedHashMap<>();
		putIfPositive(chances, "Mokhaiotl cloth", 1 - cloth);
		putIfPositive(chances, "Eye of Ayak (uncharged)", 1 - eye);
		putIfPositive(chances, "Avernic treads", 1 - treads);
		putIfPositive(chances, "Dom", 1 - dom);
		return chances;
	}

	private static double doomStandard(int level, int firstLevel)
	{
		if (level < firstLevel)
		{
			return 0;
		}
		switch (level)
		{
			case 2:
				return 1.0 / 2500;
			case 3:
				return 1.0 / 2000;
			case 4:
				return 1.0 / 1350;
			case 5:
				return 1.0 / 810;
			case 6:
				return 1.0 / 765;
			case 7:
				return 1.0 / 720;
			case 8:
				return 1.0 / 630;
			default:
				return 1.0 / 540;
		}
	}

	private static double doomPet(int level)
	{
		switch (level)
		{
			case 6:
				return 1.0 / 1000;
			case 7:
				return 1.0 / 750;
			case 8:
				return 1.0 / 500;
			default:
				return level >= 9 ? 1.0 / 250 : 0;
		}
	}

	// ---------------------------------------------------------------------------------------------------------
	// Fortis Colosseum (wiki "Rewards Chest (Fortis Colosseum)"): every wave from 4 to the last one completed rolls
	// a unique at 1/(124 - 14(w - 4)); the pet is rolled for completing wave 12
	// ---------------------------------------------------------------------------------------------------------

	static final String[] SUNFIRE = {"Sunfire fanatic helm", "Sunfire fanatic cuirass", "Sunfire fanatic chausses"};

	static Map<String, Double> fortis(int lastWaveCompleted)
	{
		return fortis(lastWaveCompleted, Collections.emptySet());
	}

	/** Wiki Sunfire fanatic armour: "Players will receive one of each piece before receiving duplicates." */
	static Map<String, Double> fortis(int lastWaveCompleted, Set<String> owned)
	{
		int missingArmour = 0;
		for (String piece : SUNFIRE)
		{
			if (!owned.contains(piece))
			{
				missingArmour++;
			}
		}
		int split = missingArmour == 0 ? SUNFIRE.length : missingArmour;
		double crystal = 1;
		double armourPiece = 1;
		double tonalztics = 1;
		for (int wave = 4; wave <= Math.min(lastWaveCompleted, 12); wave++)
		{
			double unique = 1.0 / (124 - 14 * (wave - 4));
			if (wave <= 6)
			{
				crystal *= 1 - unique * 4 / 10;
				armourPiece *= 1 - unique * 6 / 10 / split;
			}
			else
			{
				crystal *= 1 - unique * 6 / 16;
				armourPiece *= 1 - unique * 9 / 16 / split;
				tonalztics *= 1 - unique / 16;
			}
		}
		Map<String, Double> chances = new LinkedHashMap<>();
		putIfPositive(chances, "Echo crystal", 1 - crystal);
		for (String piece : SUNFIRE)
		{
			if (missingArmour == 0 || !owned.contains(piece))
			{
				putIfPositive(chances, piece, 1 - armourPiece);
			}
		}
		putIfPositive(chances, "Tonalztics of Ralos (uncharged)", 1 - tonalztics);
		if (lastWaveCompleted >= 12)
		{
			chances.put("Smol Heredit", 1.0 / 200);
			// Only the wave 12 chest has it (wiki Rewards Chest (Fortis Colosseum))
			chances.put("Uncut onyx", 110.0 / 4800);
		}
		return chances;
	}

	// ---------------------------------------------------------------------------------------------------------
	// Maggot King (wiki "Maggot King"): the pet per egg popped, by egg type; Open-stomach rolls the drop table
	// ---------------------------------------------------------------------------------------------------------

	static Map<String, Double> maggotEgg(int oneIn)
	{
		Map<String, Double> chances = new LinkedHashMap<>();
		if (oneIn > 0)
		{
			chances.put("Maggot marquess", 1.0 / oneIn);
		}
		return chances;
	}

	static Map<String, Double> maggotStomach()
	{
		Map<String, Double> chances = new LinkedHashMap<>();
		chances.put("Elder venator fang", 1.0 / 340);
		chances.put("Crimson kisten", 1.0 / 520);
		chances.put("Maggot marquess", 1.0 / 3500);
		// Its normal drop table, rolled by Open-stomach too: venator fangs and teeth 2/159 each (wiki Maggot King)
		chances.put("Venator fang", 2.0 / 159);
		chances.put("Venator tooth", 2.0 / 159);
		return chances;
	}

	// ---------------------------------------------------------------------------------------------------------
	// Stone chest, House on the Hill (Mod Ash on the wiki: 1/3 a note per 100 numulites); the notes come in item
	// order, so only the first one the player doesn't have can drop
	// ---------------------------------------------------------------------------------------------------------

	static final List<String> FOSSIL_NOTES = Arrays.asList("Scribbled note", "Partial note", "Ancient note",
		"Ancient writings", "Experimental note", "Paragraph of text", "Musty smelling note", "Hastily scrawled note",
		"Old writing", "Short note");

	static Map<String, Double> houseOnTheHill(Set<String> owned)
	{
		Map<String, Double> chances = new LinkedHashMap<>();
		for (String note : FOSSIL_NOTES)
		{
			if (!owned.contains(note))
			{
				chances.put(note, 1.0 / 3);
				break;
			}
		}
		return chances;
	}

	// ---------------------------------------------------------------------------------------------------------
	// The Fractured Archive (wiki "Chest (The Fractured Archive)", November 2026): the team's unique chance by team
	// size, yours by your share of the 700 points (damage); weights out of 15; Orion 1/750; the folio 1/15 until
	// you have one; a fragment 1/14, always one you don't have yet
	// ---------------------------------------------------------------------------------------------------------

	private static final double[] TFA_TEAM_RATE = {1 / 17.0, 1 / 17.0, 1 / 12.5, 1 / 10.5, 1 / 9.5, 1 / 8.5, 1 / 8.0,
		1 / 7.5};
	private static final Map<String, Integer> TFA_WEIGHTS = new LinkedHashMap<>();
	static final List<String> TFA_FRAGMENTS = Arrays.asList("Fragment of whispering wind", "Fragment of burning fire",
		"Fragment of deep water", "Fragment of living earth");

	static
	{
		TFA_WEIGHTS.put("Rondache", 5);
		TFA_WEIGHTS.put("Zorya's tome (uncharged)", 4);
		TFA_WEIGHTS.put("Horn of Bran", 3);
		TFA_WEIGHTS.put("Ascension crossbows", 2);
		TFA_WEIGHTS.put("Obligator (uncharged)", 1);
	}

	/**
	 * @param share your share of the team's damage, 0-1 (1 when solo)
	 */
	/**
	 * wiki Chest (The Fractured Archive): "If players perform poorly they receive only cabbage" and "If a cabbage is
	 * rolled, the player is not eligible for any other tertiary drops": such a reward rolls nothing tracked.
	 */
	static boolean onlyCabbage(java.util.Collection<String> lootNames)
	{
		return !lootNames.isEmpty() && lootNames.stream().allMatch("Cabbage"::equals);
	}

	static Map<String, Double> tfa(int teamSize, double share, Set<String> owned)
	{
		Map<String, Double> chances = new LinkedHashMap<>();
		if (share <= 0)
		{
			return chances;
		}
		int n = Math.max(1, Math.min(8, teamSize));
		double unique = TFA_TEAM_RATE[n - 1] * Math.min(1, share);
		for (Map.Entry<String, Integer> e : TFA_WEIGHTS.entrySet())
		{
			chances.put(e.getKey(), unique * e.getValue() / 15);
		}
		chances.put("Orion", 1.0 / 750);
		if (!owned.contains("Archivist's folio (inert)"))
		{
			chances.put("Archivist's folio (inert)", 1.0 / 15);
		}
		int missing = 0;
		for (String f : TFA_FRAGMENTS)
		{
			if (!owned.contains(f))
			{
				missing++;
			}
		}
		for (String f : TFA_FRAGMENTS)
		{
			// Wiki: "Once all four fragments have been obtained, they will no longer drop."
			if (!owned.contains(f))
			{
				chances.put(f, 1.0 / 14 / missing);
			}
		}
		return chances;
	}

	/**
	 * @param trial 0 Tempor Tantrum, 1 Jubbly Jive, 2 Gwenith Glide
	 * @param rank  SAILING_BT_IN_TRIAL: 1 unranked (as Swordfish), 2 Swordfish, 3 Shark, 4 Marlin
	 * @param runTicks the run's duration in game ticks, -1 when unknown
	 * @param marlinTarget each trial's Marlin target time in seconds
	 */
	static Map<String, Double> barracudaTrial(int trial, int rank, int[][] soup, int[] paint, int runTicks,
		int[] marlinTarget)
	{
		Map<String, Double> chances = new LinkedHashMap<>();
		// Unranked (1) rolls like Swordfish (sailing plugin, BarracudaDifficulty)
		if (rank == 1)
		{
			rank = 2;
		}
		if (trial < 0 || trial >= soup.length || rank < 2 || rank > 4)
		{
			return chances;
		}
		// Soup comes whatever the time (wiki "Soup")
		chances.put("Soup", 1.0 / soup[trial][rank - 2]);
		// Paint only within the Marlin target time (wiki "Barracuda paint", news 3 December 2025). Timed from the
		// client's ticks, so one tick of slack; a run whose start wasn't seen isn't counted.
		if (rank == 4 && runTicks >= 0 && runTicks * 0.6 <= marlinTarget[trial] + 0.6)
		{
			chances.put("Barracuda paint", 1.0 / paint[trial]);
		}
		return chances;
	}

	/**
	 * wiki Zalcano: every kill has a 1/200 chance at the tool seed table (1/40 of it the onyx), given to one player,
	 * likelier with more points; the shard is every player's own roll, "between 1/750 and 1/1500 depending on
	 * contribution". Points are health damage + 2 x shield damage, for the shard at most 400 and 300 of each. The shard's
	 * rate goes straight between the two, as the pet's did in Mod Lenny's example (550 of 1,000 points: 1/2,175).
	 *
	 * @param share the player's share of everyone's points
	 */
	static Map<String, Double> zalcano(double share, long healthDamage, long shieldDamage)
	{
		Map<String, Double> chances = new LinkedHashMap<>();
		if (healthDamage + shieldDamage < 31)
		{
			// wiki: "31 combined damage to be eligible for uniques and pet"
			return chances;
		}
		double points = Math.min(healthDamage, 400) + 2.0 * Math.min(shieldDamage, 300);
		putIfPositive(chances, "Crystal tool seed", share * 39 / 8000);
		putIfPositive(chances, "Uncut onyx", share / 8000);
		chances.put("Zalcano shard", 1 / (1500 - 750 * points / 1000));
		return chances;
	}

	// ---------------------------------------------------------------------------------------------------------

	static double atLeastOnce(double p, int rolls)
	{
		return -Math.expm1(rolls * Math.log1p(-Math.min(p, 1 - 1e-12)));
	}

	private static void putIfPositive(Map<String, Double> chances, String item, double p)
	{
		if (p > 0)
		{
			chances.put(item, p);
		}
	}
}
