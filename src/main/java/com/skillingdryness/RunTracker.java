package com.skillingdryness;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.IntUnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;

/**
 * Follows the state of a run that reward chances depend on (raid points, deaths, waves, delve level, egg type) and
 * turns it into chances with {@link RunRewards} when the reward arrives. Game state is read through functions so
 * this stays testable; all calls happen on the client thread.
 */
class RunTracker
{
	static final String BARROWS = "barrows";
	static final String COX = "cox";
	static final String TOB = "tob";
	static final String TOA = "toa";
	static final String DOOM = "doom";
	static final String FORTIS = "fortis";
	static final String MAGGOT_EGG = "maggot_egg";
	/** A Hallowed Sepulchre coffin: the Strange old lockpick's chance depends on the floor. */
	static final String SEPULCHRE_COFFIN = "sepulchre_coffin";
	/** wiki Strange old lockpick: 1/200, 1/120, 1/90, 1/60 and 1/40 on floors 1-5. */
	private static final int[] LOCKPICK_BY_FLOOR = {200, 120, 90, 60, 40};
	private static final Pattern SEPULCHRE_FLOOR_DONE = Pattern.compile(
		"^You have completed Floor (\\d) of the Hallowed Sepulchre");
	private static final int SEPULCHRE_LOBBY_REGION = 9565;
	/** The floor the player is on, 1-5; 0 if unknown (e.g. enabled during a run). */
	private int sepulchreFloor;
	static final String MAGGOT_STOMACH = "maggot_stomach";
	static final String HOUSE_ON_THE_HILL = "house_on_the_hill";
	static final String TFA = "tfa";
	static final String BARRACUDA_TRIAL = "barracuda_trial";
	static final String FOUNTAIN_OF_RUNE = "fountain_of_rune";
	static final String ZALCANO = "zalcano";
	/** One of the player's own deep sea trawling attempts, picked out of the Sailing XP drops ({@link TrawlAttempts}). */
	static final String TRAWL_ATTEMPT = "trawl_attempt";
	/** One cutting action on raw squid: 1 with a knife, 2 to 4 on one tick at a boat's chum facility. */
	static final String CUT_SWORDTIP_SQUID = "cut_swordtip_squid";
	static final String CUT_JUMBO_SQUID = "cut_jumbo_squid";

	/** Barracuda Trials completion count varps: Tempor Tantrum, Jubbly Jive, Gwenith Glide. */
	private static final int[] BT_COUNT_VARPS = {VarPlayerID.SAILING_BT_TRIAL_TEMPOR_TANTRUM_COMPLETED,
		VarPlayerID.SAILING_BT_TRIAL_JUBBLY_JIVE_COMPLETED, VarPlayerID.SAILING_BT_TRIAL_GWENITH_GLIDE_COMPLETED};
	/** Soup 1-in by trial, then rank (Swordfish, Shark, Marlin), and Barracuda paint at Marlin (wiki). */
	private static final int[][] BT_SOUP = {{16000, 8000, 5334}, {11500, 5750, 3834}, {9000, 4500, 3000}};
	private static final int[] BT_PAINT = {240, 220, 400};
	/** Marlin target times in seconds (wiki trial pages): paint only comes from runs within them. */
	private static final int[] BT_MARLIN_TARGET = {4 * 60 + 30, 5 * 60 + 21, 6 * 60 + 9};
	/** SAILING_BT_TIME_START as last read (-1: not read yet), and the tick it was set at (-1: not seen). */
	private int btTimeStart = -1;
	private int btStartTick = -1;
	/** Duration of the trial just completed in ticks; -1 when its start wasn't seen. */
	private int btRunTicks = -1;

	private final int[] btCounts = {-1, -1, -1};
	/** The rank of the run in progress (SAILING_BT_IN_TRIAL: 1 unranked, 2 Swordfish, 3 Shark, 4 Marlin). */
	private int btRank;
	private int btTrialCompleted = -1;

	/** Group bosses whose uniques scale with the player's share of the damage, by NPC name -> fight. */
	private static final Map<String, String> CONTRIBUTION_FIGHTS = new HashMap<>();
	/** NPCs whose damage counts towards a fight but that come and go during it. */
	private static final Set<String> FIGHT_PARTS = new HashSet<>(Arrays.asList("hueycoatl body", "hueycoatl tail",
		"hueycoatl tail (broken)", "fumus", "umbra", "cruor", "glacies"));

	static
	{
		CONTRIBUTION_FIGHTS.put("nex", "nex");
		CONTRIBUTION_FIGHTS.put("the nightmare", "the nightmare");
		CONTRIBUTION_FIGHTS.put("the hueycoatl", "the hueycoatl");
		// Both Titans together: the share is of the damage to the Titans
		CONTRIBUTION_FIGHTS.put("branda the fire queen", "royal titans");
		CONTRIBUTION_FIGHTS.put("eldric the ice king", "royal titans");
		// Scurry goes to the top-damage player (wiki); the damage share gives the right average in a group
		CONTRIBUTION_FIGHTS.put("scurrius", "scurrius");
		CONTRIBUTION_FIGHTS.put("yama", "yama");
		// wiki The Hueycoatl: the share is of damage to its body, tail and head
		CONTRIBUTION_FIGHTS.put("hueycoatl body", "the hueycoatl");
		CONTRIBUTION_FIGHTS.put("hueycoatl tail", "the hueycoatl");
		CONTRIBUTION_FIGHTS.put("hueycoatl tail (broken)", "the hueycoatl");
		// wiki Nex: damage to her minions counts too
		CONTRIBUTION_FIGHTS.put("fumus", "nex");
		CONTRIBUTION_FIGHTS.put("umbra", "nex");
		CONTRIBUTION_FIGHTS.put("cruor", "nex");
		CONTRIBUTION_FIGHTS.put("glacies", "nex");
		CONTRIBUTION_FIGHTS.put("callisto", "callisto");
		CONTRIBUTION_FIGHTS.put("vet'ion", "vet'ion");
		CONTRIBUTION_FIGHTS.put("venenatis", "venenatis");
		CONTRIBUTION_FIGHTS.put(ZALCANO, ZALCANO);
	}

	/** The player's damage to Zalcano's health and to her shield in this fight. */
	private final long[] zalcanoDamage = new long[2];
	/** Fight -> {own damage, all damage}. */
	private final Map<String, long[]> fightDamage = new HashMap<>();
	/** Fight -> tick its loot came; hits more than FIGHT_END_DELAY ticks later are a new fight. */
	private final Map<String, Integer> fightEnded = new HashMap<>();
	/** Fight -> players seen around its start, and the tick it started (only fights where the team size matters) */
	private final Map<String, Integer> fightTeam = new HashMap<>();
	private final Map<String, Integer> fightStart = new HashMap<>();
	/** wiki: Little Nightmare by team size at the start; Scurry only for the top damager */
	private static final Set<String> TEAM_FIGHTS = new HashSet<>(Arrays.asList("the nightmare", "scurrius"));
	private static final int TEAM_COUNT_TICKS = 20;
	private static final int FIGHT_END_DELAY = 10;
	/** The Fractured Archive: own and all damage on NPCs during the raid. */
	private final long[] tfaDamage = new long[2];

	private static final String YAMA = "yama";
	/**
	 * "The @mes_hl_red@Contract of Forfeit Breath burns up and Yama breathes a contented sigh..." as the fight starts and
	 * "@mes_hl_blu@Contract of Forfeit Breath, fulfilled." on the kill (radiant-blorva-tracker plugin, from a client log).
	 */
	private static final Pattern YAMA_CONTRACT_USED = Pattern.compile(
		"^The (?:@[a-z_]+@)?(Contract of [^@]+?)(?:@[a-z_]+@)? burns up");
	private static final Pattern YAMA_CONTRACT_FULFILLED = Pattern.compile(
		"^(?:@[a-z_]+@)?(Contract of [^@]+?), fulfilled");
	/** The contract of the current (or just finished) Yama fight, and the map region it was started in. */
	private String yamaContract;
	private int yamaContractRegion;

	/** "Wave 'The Maiden of Sugadinti' (Hard Mode) complete!" (tob-point-tracker plugin). */
	private static final Pattern TOB_WAVE = Pattern.compile("^Wave '.+' \\((\\w+) Mode\\) complete!");
	/** "Congratulations - your raid is complete! Team size: 3 players Duration: 25:30 ..." (ChatCommandsPlugin). */
	private static final Pattern COX_DURATION = Pattern.compile(
		"Congratulations - your raid is complete!.*?Duration: ?([0-9:.]+)");
	/** "Your completed Tombs of Amascut: Expert Mode count is: 1." (ChatCommandsPluginTest): one count per mode. */
	private static final Pattern TOA_COUNT = Pattern.compile(
		"^Your completed Tombs of Amascut(?:: (\\w+) Mode)? count is: ?([\\d,]+)");
	/** Fortis Colosseum (fortis-colosseum plugin): wave starts contain "Wave: N", completions "Wave N completed!". */
	private static final Pattern FORTIS_WAVE_START = Pattern.compile("Wave: (\\d+)");
	private static final Pattern FORTIS_WAVE_DONE = Pattern.compile("^Wave (\\d+) completed!");

	/** Tombs of Amascut map regions (toa-points-tracker plugin): rooms where damage earns points. */
	private static final Set<Integer> TOA_REGIONS = new HashSet<>(Arrays.asList(
		14160, 14672, 15186, 15698, 14162, 14674, 15188, 15700, 14164, 14676, 15184, 15696));
	/** Theatre of Blood rooms: Maiden, Bloat, Nylocas, Sotetseg (and maze), Xarpus, Verzik. */
	private static final Set<Integer> TOB_REGIONS = new HashSet<>(Arrays.asList(
		12613, 13125, 13122, 13123, 13379, 12612, 12611));
	private static final int TOB_MAIDEN_REGION = 12613;

	/** Damage multipliers for Tombs of Amascut points (wiki "Chest (Tombs of Amascut)"), Wardens by phase. */
	private static final Map<Integer, Double> TOA_WARDEN_FACTORS = new HashMap<>();
	private static final Map<Integer, Integer> MAGGOT_EGGS = new HashMap<>();

	static
	{
		for (int id : new int[]{NpcID.TOA_WARDEN_ELIDINIS_PHASE2_MAGE, NpcID.TOA_WARDEN_ELIDINIS_PHASE2_RANGE,
			NpcID.TOA_WARDEN_TUMEKEN_PHASE2_MAGE, NpcID.TOA_WARDEN_TUMEKEN_PHASE2_RANGE})
		{
			TOA_WARDEN_FACTORS.put(id, 2.0);
		}
		for (int id : new int[]{NpcID.TOA_WARDEN_ELIDINIS_PHASE3, NpcID.TOA_WARDEN_TUMEKEN_PHASE3,
			NpcID.TOA_WARDEN_ELIDINIS_PHASE3_CHARGING, NpcID.TOA_WARDEN_TUMEKEN_PHASE3_CHARGING})
		{
			TOA_WARDEN_FACTORS.put(id, 2.5);
		}
		// Pet chance per egg popped (wiki "Maggot King")
		MAGGOT_EGGS.put(ItemID.MAGGOT_EGG, 3000);
		MAGGOT_EGGS.put(ItemID.SICKLY_MAGGOT_EGG, 2500);
		MAGGOT_EGGS.put(ItemID.WARM_MAGGOT_EGG, 1250);
		MAGGOT_EGGS.put(ItemID.PULSATING_MAGGOT_EGG, 500);
		MAGGOT_EGGS.put(ItemID.WRIGGLING_MAGGOT_EGG, 10);
		MAGGOT_EGGS.put(ItemID.WRITHING_MAGGOT_EGG, 2);
	}

	private boolean tobHard;
	private boolean tobEntry;
	private int tobDeaths;
	private int lastRegion = -1;

	private int coxDurationSec = -1;

	private double toaTotalPoints = 5000;
	private double toaRoomPoints;
	/** Completions per mode ("", "entry", "expert"), from chat or RuneLite's saved kill counts. */
	private final Map<String, Long> toaModeCounts = new HashMap<>();

	/** RuneLite's saved kill counts ("tombs of amascut", "... entry mode", "... expert mode") at login. */
	void seedToaCounts(Map<String, Long> savedKillCounts)
	{
		String[][] keys = {{"tombs of amascut", ""}, {"tombs of amascut entry mode", "entry"},
			{"tombs of amascut expert mode", "expert"}};
		for (String[] k : keys)
		{
			Long n = savedKillCounts.get(k[0]);
			if (n != null)
			{
				toaModeCounts.merge(k[1], n, Math::max);
			}
		}
	}

	/** The raid state that outlives a client restart or an account switch (a reward waiting in a reclaim chest). */
	static final class SavedState
	{
		boolean tobRewardRolled;
		boolean toaRewardRolled;
		boolean tfaRewardRolled;
		int tobTeamSeen;
		int tfaTeamSeen;
		boolean tobHard;
		boolean tobEntry;
		int tobDeaths;
		double toaTotalPoints = 5000;
		double toaRoomPoints;
		String toaLastMode;
	}

	SavedState savedState()
	{
		SavedState st = new SavedState();
		st.tobRewardRolled = tobRewardRolled;
		st.toaRewardRolled = toaRewardRolled;
		st.tfaRewardRolled = tfaRewardRolled;
		st.tobTeamSeen = tobTeamSeen;
		st.tfaTeamSeen = tfaTeamSeen;
		st.tobHard = tobHard;
		st.tobEntry = tobEntry;
		st.tobDeaths = tobDeaths;
		st.toaTotalPoints = toaTotalPoints;
		st.toaRoomPoints = toaRoomPoints;
		st.toaLastMode = toaLastMode;
		return st;
	}

	/** An account's saved raid state, after {@link #clearAccount()}; null keeps the cleared state. */
	void restore(SavedState st)
	{
		if (st == null)
		{
			return;
		}
		tobRewardRolled = st.tobRewardRolled;
		toaRewardRolled = st.toaRewardRolled;
		tfaRewardRolled = st.tfaRewardRolled;
		tobTeamSeen = Math.max(0, st.tobTeamSeen);
		tfaTeamSeen = Math.max(0, st.tfaTeamSeen);
		tobHard = st.tobHard;
		tobEntry = st.tobEntry;
		tobDeaths = Math.max(0, st.tobDeaths);
		toaTotalPoints = Double.isFinite(st.toaTotalPoints) ? st.toaTotalPoints : 5000;
		toaRoomPoints = Double.isFinite(st.toaRoomPoints) ? st.toaRoomPoints : 0;
		toaLastMode = st.toaLastMode;
	}

	/** Another account: its completions come from its own counts. */
	void clearAccount()
	{
		toaModeCounts.clear();
		// The other account's raids and reclaim chests are its own
		tobRewardRolled = false;
		toaRewardRolled = false;
		tfaRewardRolled = false;
		tobTeamSeen = 0;
		tfaTeamSeen = 0;
		tfaDamage[0] = 0;
		tfaDamage[1] = 0;
		tobHard = false;
		tobEntry = false;
		tobDeaths = 0;
		resetToa();
		toaLastMode = null;
	}

	private long toaCompletions()
	{
		return toaModeCounts.values().stream().mapToLong(Long::longValue).sum();
	}
	private int[] toaMetadata;

	private int fortisWaveStarted;
	private int fortisWaveCompleted;

	private int doomLevel;
	private int eggOneIn;

	void reset()
	{
		sepulchreFloor = 0;
		clearFights();
		// Raid state (ToB, ToA, TFA) is kept over a logout or hop: a rejoined raid or a reclaim is the same raid
		coxDurationSec = -1;
		fortisWaveStarted = 0;
		fortisWaveCompleted = 0;
		doomLevel = 0;
		eggOneIn = 0;
		// Unknown again after logging in: the first values read are a baseline, not completions
		java.util.Arrays.fill(btCounts, -1);
		btRank = 0;
		btTrialCompleted = -1;
		btTimeStart = -1;
		btStartTick = -1;
		btRunTicks = -1;
		lastRegion = -1;
	}

	private void resetToa()
	{
		toaTotalPoints = 5000;
		toaRoomPoints = 0;
		toaMetadata = null;
	}

	/** A game message, tags removed. */
	void onChat(String message)
	{
		Matcher contractUsed = YAMA_CONTRACT_USED.matcher(message);
		Matcher contractFulfilled = YAMA_CONTRACT_FULFILLED.matcher(message);
		if (contractUsed.find())
		{
			// A new fight: the last one's damage and end are over
			clearFight(YAMA);
			yamaContract = contractUsed.group(1);
			yamaContractRegion = lastRegion;
		}
		else if (contractFulfilled.find())
		{
			yamaContract = contractFulfilled.group(1);
			yamaContractRegion = lastRegion;
		}
		Matcher floorDone = SEPULCHRE_FLOOR_DONE.matcher(message);
		if (floorDone.find())
		{
			sepulchreFloor = Math.min(5, Integer.parseInt(floorDone.group(1)) + 1);
		}
		Matcher tob = TOB_WAVE.matcher(message);
		if (tob.find())
		{
			tobHard = tob.group(1).equalsIgnoreCase("Hard");
			tobEntry = tob.group(1).equalsIgnoreCase("Entry");
		}
		Matcher cox = COX_DURATION.matcher(message);
		if (cox.find())
		{
			coxDurationSec = seconds(cox.group(1));
		}
		Matcher toaCount = TOA_COUNT.matcher(message);
		if (toaCount.find())
		{
			// The wiki's bad-luck protection counts "the player's total raid completion count": all modes
			String mode = toaCount.group(1) == null ? "" : toaCount.group(1).toLowerCase(java.util.Locale.ROOT);
			toaModeCounts.put(mode, Long.parseLong(toaCount.group(2).replace(",", "")));
			// This raid's mode: Entry Mode has no uniques
			toaLastMode = mode;
		}
		if (message.startsWith("You enter the Tombs of Amascut"))
		{
			resetToa();
			toaRewardRolled = false;
			toaLastMode = null;
		}
		else if (message.startsWith("Challenge complete"))
		{
			toaTotalPoints = Math.min(64_000, toaTotalPoints + Math.min(20_000, toaRoomPoints));
			toaRoomPoints = 0;
		}
		else if (message.startsWith("Your party failed to complete"))
		{
			toaRoomPoints = 0;
		}
		else if (message.startsWith("You have died") && lastRegion >= 0 && TOA_REGIONS.contains(lastRegion))
		{
			toaTotalPoints = Math.max(0, toaTotalPoints - Math.max(0.2 * toaTotalPoints, 1000));
		}
		if (message.contains("Sol Heredit jumps down from his seat"))
		{
			fortisWaveStarted = 12;
		}
		else
		{
			Matcher start = FORTIS_WAVE_START.matcher(message);
			if (start.find())
			{
				fortisWaveStarted = Integer.parseInt(start.group(1));
				if (fortisWaveStarted == 1)
				{
					// A new run: waves of a run that ended without a claim (death, leaving) don't count
					fortisWaveCompleted = 0;
				}
			}
		}
		Matcher done = FORTIS_WAVE_DONE.matcher(message);
		if (done.find())
		{
			fortisWaveCompleted = Math.max(fortisWaveCompleted, Integer.parseInt(done.group(1)));
		}
	}

	/**
	 * Varbits or varps changed: a Barracuda Trial is complete when its completion count goes up (as the sailing
	 * plugin detects it). The rank is read while the run is on: the varbit is 0 again by then.
	 *
	 * @return true if a trial was just completed
	 */
	boolean onVarsChanged(IntUnaryOperator varbit, IntUnaryOperator varp, int tick)
	{
		// The run's timer starts when this changes to a new value (as the sailing plugin times its splits); one that
		// was already set when first read started before the plugin saw it
		int start = varp.applyAsInt(VarPlayerID.SAILING_BT_TIME_START);
		if (start != btTimeStart)
		{
			if (btTimeStart >= 0 && start != 0)
			{
				btStartTick = tick;
			}
			btTimeStart = start;
		}
		int rank = varbit.applyAsInt(VarbitID.SAILING_BT_IN_TRIAL);
		if (rank > 0)
		{
			btRank = rank;
		}
		boolean completed = false;
		for (int i = 0; i < BT_COUNT_VARPS.length; i++)
		{
			int count = varp.applyAsInt(BT_COUNT_VARPS[i]);
			if (btCounts[i] >= 0 && count > btCounts[i] && btRank > 0)
			{
				// Only after a run was seen (a count that loads after login isn't a completion)
				btTrialCompleted = i;
				completed = true;
				btRunTicks = btStartTick >= 0 ? tick - btStartTick : -1;
				btStartTick = -1;
			}
			btCounts[i] = count;
		}
		if (completed && rank == 0)
		{
			// Read by chances() right after; the next run sets it again
			pendingRankClear = true;
		}
		return completed;
	}

	private boolean pendingRankClear;

	/** The player's map region, every tick. A new Theatre of Blood run starts in the Maiden's room. */
	void onRegion(int region)
	{
		if (yamaContract != null && !sameOrNextRegion(region, yamaContractRegion))
		{
			// Left Yama's domain: the contract is used up
			yamaContract = null;
		}
		if (region == SEPULCHRE_LOBBY_REGION)
		{
			// Every run starts at floor 1 from the lobby
			sepulchreFloor = 1;
		}
		// Leaving the raid keeps its points: the reward can still be claimed at the Rewards Niche (wiki: until the next
		// raid starts, which resets them)
		if (TOA_REGIONS.contains(region) && !TOA_REGIONS.contains(lastRegion) && lastRegion != -1)
		{
			// Into a new raid: a reward from now on is a new one (a Rewards Niche reclaim before it is the old raid)
			toaRewardRolled = false;
		}
		if (region == TOB_MAIDEN_REGION && lastRegion != TOB_MAIDEN_REGION && !TOB_REGIONS.contains(lastRegion))
		{
			tobDeaths = 0;
			tobRewardRolled = false;
		}
		lastRegion = region;
	}

	private static boolean sameOrNextRegion(int a, int b)
	{
		return Math.abs((a >> 8) - (b >> 8)) <= 1 && Math.abs((a & 0xFF) - (b & 0xFF)) <= 1;
	}

	/** The contract the fight with this boss was started with, or null. */
	String bossContract(String npcName)
	{
		return YAMA.equalsIgnoreCase(npcName) ? yamaContract : null;
	}

	void onLocalPlayerDeath()
	{
		endFights();
		if (TOB_REGIONS.contains(lastRegion))
		{
			tobDeaths++;
		}
	}

	/**
	 * Any hitsplat on an NPC, the player's or another player's: group bosses' uniques and Fractured Archive points
	 * go by the share of the damage.
	 *
	 * @param inFractured whether the player is in a Fractured Archive raid
	 */
	void onHit(String npcName, int amount, boolean mine, boolean others, boolean inFractured, int tick)
	{
		onHit(npcName, amount, mine, others, inFractured, tick, null);
	}

	/** @param players the number of players around (counted only at the start of fights where the team matters) */
	void onHit(String npcName, int amount, boolean mine, boolean others, boolean inFractured, int tick,
		java.util.function.IntSupplier players)
	{
		// Only players' hits: heals, venom, poison and burn splats aren't anyone's share
		if (amount <= 0 || npcName == null || (!mine && !others))
		{
			return;
		}
		String fight = CONTRIBUTION_FIGHTS.get(npcName.toLowerCase(java.util.Locale.ROOT));
		if (fight != null)
		{
			Integer ended = fightEnded.get(fight);
			if (ended != null && tick - ended > FIGHT_END_DELAY)
			{
				// A new fight
				clearFight(fight);
				if (YAMA.equals(fight))
				{
					yamaContract = null;
				}
			}
			long[] d = fightDamage.computeIfAbsent(fight, k -> new long[2]);
			int start = fightStart.computeIfAbsent(fight, k -> tick);
			// Scurrius's room is open: players can join during the fight, so the most seen in the whole fight
			if (players != null && TEAM_FIGHTS.contains(fight)
				&& (tick - start <= TEAM_COUNT_TICKS || "scurrius".equals(fight)))
			{
				// The most players seen as the fight starts (some arrive a little later)
				fightTeam.merge(fight, Math.max(1, players.getAsInt()), Math::max);
			}
			d[1] += amount;
			if (mine)
			{
				d[0] += amount;
			}
		}
		if (inFractured)
		{
			tfaDamage[1] += amount;
			if (mine)
			{
				tfaDamage[0] += amount;
			}
		}
	}

	/** A hit on Zalcano. Her drops go by points: damage to her health, and twice the damage to her shield (wiki). */
	void onZalcanoHit(int amount, boolean shield, boolean mine, boolean others, int tick)
	{
		onHit(ZALCANO, shield ? 2 * amount : amount, mine, others, false, tick);
		if (mine)
		{
			zalcanoDamage[shield ? 1 : 0] += amount;
		}
	}

	/** The player's share of the damage of the fight with this boss; 1 if no hits were seen. */
	double contribution(String npcName)
	{
		String fight = npcName == null ? null : CONTRIBUTION_FIGHTS.get(npcName.toLowerCase(java.util.Locale.ROOT));
		long[] d = fight == null ? null : fightDamage.get(fight);
		double share = d == null || d[1] <= 0 ? 1 : (double) d[0] / d[1];
		if ("scurrius".equals(fight))
		{
			// wiki Scurrius: only the top damager rolls the pet. More than half the damage is always the most; in a
			// duo less than half never is; in bigger teams who did the most isn't known, so the share is the estimate
			if (share > 0.5)
			{
				return 1;
			}
			return teamSize(npcName) <= 2 ? 0 : share;
		}
		return share;
	}

	/** Players in the fight at its start (1 when not counted) */
	int teamSize(String npcName)
	{
		String fight = npcName == null ? null : CONTRIBUTION_FIGHTS.get(npcName.toLowerCase(java.util.Locale.ROOT));
		return fight == null ? 1 : fightTeam.getOrDefault(fight, 1);
	}

	/**
	 * After a group boss's loot was rolled: the next fight starts from zero. Not straight away: both Royal Titans
	 * drop loot for one fight.
	 */
	void onBossLoot(String npcName, int tick)
	{
		String fight = npcName == null ? null : CONTRIBUTION_FIGHTS.get(npcName.toLowerCase(java.util.Locale.ROOT));
		if (fight != null)
		{
			fightEnded.putIfAbsent(fight, tick);
		}
	}

	/** The player died, or a boss left without dying: that fight's damage doesn't belong to the next one. */
	void endFights()
	{
		clearFights();
	}

	private void clearFights()
	{
		fightDamage.clear();
		Arrays.fill(zalcanoDamage, 0);
		fightEnded.clear();
		fightTeam.clear();
		fightStart.clear();
		yamaContract = null;
	}

	private void clearFight(String fight)
	{
		fightDamage.remove(fight);
		if (ZALCANO.equals(fight))
		{
			Arrays.fill(zalcanoDamage, 0);
		}
		fightEnded.remove(fight);
		fightTeam.remove(fight);
		fightStart.remove(fight);
	}

	/** NPCs that count towards a fight but die or leave during it (Nex's mages, Hueycoatl segments). */
	boolean isFightPart(String npcName)
	{
		return npcName != null && FIGHT_PARTS.contains(npcName.toLowerCase(java.util.Locale.ROOT));
	}

	void onBossGone(String npcName)
	{
		if (npcName != null && FIGHT_PARTS.contains(npcName.toLowerCase(java.util.Locale.ROOT)))
		{
			// A body segment moving away or a minion leaving isn't the boss leaving
			return;
		}
		String fight = npcName == null ? null : CONTRIBUTION_FIGHTS.get(npcName.toLowerCase(java.util.Locale.ROOT));
		if (fight != null && !fightEnded.containsKey(fight))
		{
			clearFight(fight);
		}
	}

	/** Entering a Fractured Archive raid: earlier raids' damage doesn't count. */
	void onFracturedStart()
	{
		tfaDamage[0] = 0;
		tfaDamage[1] = 0;
		tfaRewardRolled = false;
	}

	/** A hitsplat the player dealt to an NPC: in the Tombs of Amascut damage earns room points. */
	void onOwnHit(int npcId, String npcName, int amount)
	{
		if (amount <= 0 || !TOA_REGIONS.contains(lastRegion))
		{
			return;
		}
		toaRoomPoints += amount * toaFactor(npcId, npcName == null ? "" : npcName);
	}

	static double toaFactor(int npcId, String name)
	{
		Double warden = TOA_WARDEN_FACTORS.get(npcId);
		if (warden != null)
		{
			return warden;
		}
		String n = name.toLowerCase(java.util.Locale.ROOT);
		if (n.contains("warden") || n.equals("core") || n.contains("energy siphon") || n.equals("boulder"))
		{
			return 0;
		}
		if (n.contains("baboon"))
		{
			return 1.2;
		}
		if (n.equals("ba-ba"))
		{
			return 2.0;
		}
		if (n.startsWith("zebak"))
		{
			return 1.5;
		}
		if (n.contains("scarab"))
		{
			return 0.5;
		}
		if (n.contains("het's seal"))
		{
			return 2.5;
		}
		if (n.equals("obelisk"))
		{
			return 1.5;
		}
		return 1.0;
	}

	/** Loot Tracker metadata of an event, before it is rolled: Tombs of Amascut and Doom of Mokhaiotl use it. */
	void onLootMetadata(String event, Object metadata)
	{
		if ("Tombs of Amascut".equals(event) && metadata instanceof int[] && ((int[]) metadata).length >= 2)
		{
			toaMetadata = (int[]) metadata;
		}
		else if ("Doom of Mokhaiotl".equals(event) && metadata instanceof Integer)
		{
			doomLevel = (Integer) metadata;
		}
	}

	/** After a reward was rolled: its run is over. */
	/** A reward of this run was rolled already: a second one (a reclaim) is the same run. */
	boolean alreadyRolled(String model)
	{
		return (TOB.equals(model) && tobRewardRolled) || (TOA.equals(model) && toaRewardRolled)
			|| (TFA.equals(model) && tfaRewardRolled);
	}

	/** The ToB party size while in the raid (TOB_CLIENT_P* varbits), kept for a reward claimed outside it. */
	void onTobParty(int size)
	{
		if (size > 0)
		{
			tobTeamSeen = size;
		}
	}

	private boolean tobRewardRolled;
	private boolean toaRewardRolled;
	private boolean tfaRewardRolled;
	private int tfaTeamSeen;
	/** The mode of the last ToA kill count message ("", "entry", "expert"); null before one this raid. */
	private String toaLastMode;

	/**
	 * Entry Mode raids give no uniques, and the outside counts leave them out: their reward is not a roll (nor an
	 * activity for imports to subtract).
	 */
	boolean isEntryRun(String model)
	{
		// ToA's Entry Mode (raid level 0-149) still rolls: uniques behind an extra 1/50, the pet, thread and jewels
		return TOB.equals(model) && tobEntry;
	}

	/** The TFA party size while in the raid, kept for a reward claimed from the Loot Wheelbarrow outside it. */
	void onTfaParty(int size)
	{
		if (size > 0)
		{
			tfaTeamSeen = size;
		}
	}
	private int tobTeamSeen;

	void onRewardRolled(String model)
	{
		switch (model)
		{
			case TOB:
				tobDeaths = 0;
				// Rewards left in the vault can be claimed again outside the bank (wiki Monumental chest): the
				// same raid, not another roll
				tobRewardRolled = true;
				break;
			case COX:
				coxDurationSec = -1;
				break;
			case TOA:
				toaRewardRolled = true;
				break;
			case FORTIS:
				fortisWaveStarted = 0;
				fortisWaveCompleted = 0;
				break;
			case DOOM:
				doomLevel = 0;
				break;
			case TFA:
				// Loot left in the room is held in the Loot Wheelbarrow: the same raid
				tfaRewardRolled = true;
				break;
			default:
				break;
		}
	}

	/** Popping a maggot egg: returns false for other items. */
	static boolean isMaggotEgg(int itemId)
	{
		return MAGGOT_EGGS.containsKey(itemId);
	}

	boolean onEggPopped(int itemId)
	{
		Integer oneIn = MAGGOT_EGGS.get(itemId);
		eggOneIn = oneIn == null ? 0 : oneIn;
		return oneIn != null;
	}

	/**
	 * Chances for a model right now.
	 *
	 * @param varbit reads a varbit, {@code varp} a varp
	 * @param owned  items the player has in their collection log
	 */
	Map<String, Double> chances(String model, IntUnaryOperator varbit, IntUnaryOperator varp, Set<String> owned)
	{
		switch (model)
		{
			case SEPULCHRE_COFFIN:
			{
				Map<String, Double> c = new HashMap<>();
				int floor = sepulchreFloor >= 1 && sepulchreFloor <= 5 ? sepulchreFloor : 5;
				c.put("Strange old lockpick", 1.0 / LOCKPICK_BY_FLOOR[floor - 1]);
				c.put("Mysterious page", 1.0 / 10);
				return c;
			}
			case BARROWS:
			{
				Set<String> killed = new LinkedHashSet<>();
				int[] flags = {VarbitID.BARROWS_KILLED_AHRIM, VarbitID.BARROWS_KILLED_DHAROK,
					VarbitID.BARROWS_KILLED_GUTHAN, VarbitID.BARROWS_KILLED_KARIL, VarbitID.BARROWS_KILLED_TORAG,
					VarbitID.BARROWS_KILLED_VERAC};
				for (int i = 0; i < flags.length; i++)
				{
					if (varbit.applyAsInt(flags[i]) > 0)
					{
						killed.add(RunRewards.BROTHERS.get(i));
					}
				}
				return RunRewards.barrows(killed, varbit.applyAsInt(VarbitID.BARROWS_KILLED_MONSTER));
			}
			case COX:
				return RunRewards.cox(varbit.applyAsInt(VarbitID.RAIDS_CLIENT_PARTYSCORE),
					varp.applyAsInt(VarPlayerID.RAIDS_PLAYERSCORE), varbit.applyAsInt(VarbitID.RAIDS_CHALLENGE_MODE) > 0,
					varbit.applyAsInt(VarbitID.RAIDS_CLIENT_PARTYSIZE), coxDurationSec);
			case TOB:
			{
				if (tobEntry)
				{
					return Collections.emptyMap();
				}
				int team = 0;
				for (int id : new int[]{VarbitID.TOB_CLIENT_P0, VarbitID.TOB_CLIENT_P1, VarbitID.TOB_CLIENT_P2,
					VarbitID.TOB_CLIENT_P3, VarbitID.TOB_CLIENT_P4})
				{
					if (varbit.applyAsInt(id) > 0)
					{
						team++;
					}
				}
				// Outside the raid (the reclaim chest) the party varbits are empty: the team seen in the raid
				return RunRewards.tob(tobHard, Math.max(1, team > 0 ? team : tobTeamSeen), tobDeaths);
			}
			case TOA:
			{
				int raidLevel = toaMetadata != null ? toaMetadata[0] : varbit.applyAsInt(VarbitID.TOA_CLIENT_RAID_LEVEL);
				int team = toaMetadata != null ? toaMetadata[1] : 1;
				// Room points of a room that didn't print "Challenge complete" yet (the Wardens) still count
				double points = Math.min(64_000, toaTotalPoints + Math.min(20_000, toaRoomPoints)) - 5000;
				return RunRewards.toa(raidLevel, team, points, toaCompletions(), owned);
			}
			case DOOM:
				return RunRewards.doom(doomLevel);
			case FORTIS:
			{
				// Claiming after Sol Heredit (wave 12) is only possible once he is defeated
				int last = fortisWaveStarted >= 12 ? 12 : fortisWaveCompleted;
				return RunRewards.fortis(last, owned);
			}
			case MAGGOT_EGG:
				return RunRewards.maggotEgg(eggOneIn);
			case MAGGOT_STOMACH:
				return RunRewards.maggotStomach();
			case BARRACUDA_TRIAL:
			{
				Map<String, Double> c = RunRewards.barracudaTrial(btTrialCompleted, btRank, BT_SOUP, BT_PAINT,
					btRunTicks, BT_MARLIN_TARGET);
				if (pendingRankClear)
				{
					btRank = 0;
					pendingRankClear = false;
				}
				return c;
			}
			case FOUNTAIN_OF_RUNE:
				return Collections.singletonMap("Amulet of eternal glory", 1.0 / 25_000);
			case ZALCANO:
				// No hits seen (the plugin was just turned on): the rates of doing all the damage
				return fightDamage.containsKey(ZALCANO)
					? RunRewards.zalcano(contribution(ZALCANO), zalcanoDamage[0], zalcanoDamage[1])
					: RunRewards.zalcano(1, 400, 300);
			case TRAWL_ATTEMPT:
				// wiki Soup: 1/360,000 per "fishing attempt", i.e. per Sailing experience drop
				return Collections.singletonMap("Soup", 1.0 / 360_000);
			case CUT_SWORDTIP_SQUID:
				// wiki Squid beak: "at a rate of 1/1,024 and 1/512 respectively per cutting action"
				return Collections.singletonMap("Squid beak", 1.0 / 1024);
			case CUT_JUMBO_SQUID:
				return Collections.singletonMap("Squid beak", 1.0 / 512);
			case HOUSE_ON_THE_HILL:
				return RunRewards.houseOnTheHill(owned);
			case TFA:
			{
				int team = 0;
				for (int id : SkillingDrynessPlugin.TFA_PARTY_SLOTS)
				{
					if (varbit.applyAsInt(id) > 0)
					{
						team++;
					}
				}
				team = Math.max(1, team > 0 ? team : tfaTeamSeen);
				// Solo: all points are yours; in a team your share of the damage (no varbit shows the points)
				double share = team == 1 || tfaDamage[1] <= 0 ? (team == 1 ? 1 : 1.0 / team)
					: (double) tfaDamage[0] / tfaDamage[1];
				return RunRewards.tfa(team, share, owned);
			}
			default:
				return Collections.emptyMap();
		}
	}

	/**
	 * The squid cut in one inventory change: raw squid out and offcuts in (not cooked, banked or dropped), or null. All
	 * squid a chum facility cuts in one action leave on one tick, and roll once (wiki Squid beak).
	 */
	static String squidCut(java.util.Collection<String> removed, java.util.Collection<String> gained)
	{
		if (removed.contains("Raw swordtip squid") && gained.contains("Fish offcuts"))
		{
			return CUT_SWORDTIP_SQUID;
		}
		return removed.contains("Raw jumbo squid") && gained.contains("Fine fish offcuts") ? CUT_JUMBO_SQUID : null;
	}

	static int seconds(String duration)
	{
		String[] parts = duration.split("\\.")[0].split(":");
		int total = 0;
		for (String part : parts)
		{
			total = total * 60 + Integer.parseInt(part);
		}
		return total;
	}
}
