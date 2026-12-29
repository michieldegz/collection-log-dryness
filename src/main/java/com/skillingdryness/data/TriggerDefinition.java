package com.skillingdryness.data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Something that represents one (or rollsGroup) roll(s) for the listed items. Exactly one of these is set:
 * <ul>
 * <li>{@code pattern}: a game chat message matching this regex</li>
 * <li>{@code npc}: killing an NPC with this exact name</li>
 * <li>{@code loot}: a non-NPC Loot Tracker event with this name (chests, crates, reward pools, pickpockets...),
 * rolling once per loot instance</li>
 * <li>{@code menuOption} + {@code menuTarget} + {@code xp}: clicking that option on that object, confirmed by an XP
 * drop in the skill. With {@code whenEmptied} the roll waits until the object no longer shows that name (e.g. the
 * final harvest of a patch).</li>
 * <li>{@code xp} alone: any XP drop in that skill, optionally limited to {@code regions} or outside
 * {@code excludeRegions}. With {@code rollsPer} "essence", it rolls once per essence used that tick.</li>
 * </ul>
 * XP drops only confirm that an action happened; their size is never used, so bonus-XP equipment can't skew counts.
 */
public class TriggerDefinition
{
	/** Activity name shown in the per-activity breakdown, e.g. "Pay-dirt". Derived when missing. */
	public String label;
	public String pattern;
	/** The pattern is matched against NPC dialogue ("TzHaar-Mej-Jal|You not lucky. ..."), not game messages. */
	public boolean dialogue;
	public String npc;
	public String loot;
	/**
	 * For loot triggers whose Loot Tracker amount counts items used rather than openings: this many make one roll
	 * (e.g. 100 Vale offerings per rummage).
	 */
	public Integer amountPerRoll;
	/**
	 * Reward caskets opened on Entrana: factor on every item's 1-in-N there (the items that can't drop there are left out by
	 * the plugin, which makes the others about twice as common).
	 */
	public Double entranaFactor;
	/** One roll per Loot Tracker event, whatever its amount (e.g. Courier tasks reports the reward quantity). */
	public Boolean onePerEvent;
	/**
	 * For rates that depend on game state, e.g. the Pyramid Plunder room: the varbit to read when the roll happens,
	 * and the rolls per varbit value. No roll happens for a value that isn't listed. {@link #rolls} still lists every
	 * item (at one of the rates), for the panel and for entering earlier rolls.
	 */
	public Integer varbit;
	/**
	 * For chances that come from the run itself (Barrows brothers killed, raid points, delve level): the name of the
	 * model the plugin computes them with when the roll happens. {@link #rolls} lists the items (at typical rates).
	 * With {@link #loot} the roll happens on that Loot Tracker event; without it the plugin starts it (e.g. popping
	 * a maggot egg).
	 */
	public String computed;
	/** For XP triggers: another skill's XP counts instead once {@link #xp} is at 200m (no XP drops), e.g. Hunter. */
	public String xpFallback;
	/**
	 * Items of a group boss whose chance scales with the player's share of the damage (Nex, The Nightmare, ...):
	 * {@link #rolls} are the rates for doing all the damage.
	 */
	public java.util.List<String> contributionItems;
	/**
	 * With more players than this at the start, each player over it adds 1% chance (at most 75%) that the unique tables are
	 * rolled a second time (The Nightmare: 5): {@link #contributionItems} get that second chance.
	 */
	public Integer secondRollAbove;
	/** Items only rolled when the share-scaled rolls before them missed: likelier with a smaller share (a Yama duo). */
	public AfterContribution afterContribution;
	public static final class AfterContribution
	{
		public java.util.List<String> items;
		/** 1 in this, doing all the damage, for each roll that comes before them; {@link #rolls} include them missing. */
		public java.util.List<Double> before;
	}
	/** For {@link #contributionItems}: the rarest the share-scaled rate gets (Little Nightmare: 1/4,000). */
	public java.util.Map<String, Double> contributionMaxOneIn;
	/**
	 * Items whose chance rises with kill count until the first one (Desert Treasure II quartz: 1/200 to 1/50 at
	 * 300 kills): item -> the best rate and the kill count it is reached at. {@link #rolls} is the base rate.
	 */
	public java.util.Map<String, BadLuck> badLuckProtection;
	/**
	 * A Slayer task (as the game names it, e.g. "Drakes") with better rates while on it: {@link #onTaskRolls}
	 * replace those {@link #rolls} then.
	 */
	/** Desert Treasure II bosses: items 3 times as likely in the awakened fight (the unique table is 3/136). */
	public java.util.List<String> awakenedItems;
	/** While skulled: item -> factor on its 1-in-N (revenants: 0.55 for uniques and artefacts, 3.3 for the emblem). */
	public java.util.Map<String, Double> skulledFactor;
	/**
	 * Superior Slayer monsters: item -> 1 in this from the superior unique tables, the part of {@link #rolls} that
	 * Mortimer's "Superior unique chance" task modifier raises.
	 */
	public java.util.Map<String, Double> superiorUniques;
	public String slayerTask;
	public java.util.Map<String, RollDefinition> onTaskRolls;
	/**
	 * A task from this Slayer master (varbit SLAYER_MASTER) doesn't count for {@link #onTaskRolls}: Krystilia's moss giant
	 * task only raises the Mossy key in the Wilderness.
	 */
	public Integer exceptSlayerMaster;
	/** Rates while this varbit is set (an achievement diary reward) */
	public VarbitRolls varbitRolls;

	public static final class VarbitRolls
	{
		public int varbit;
		/** These items roll only while the varbit is set (otherwise not at all) */
		public boolean only;
		public java.util.Map<String, RollDefinition> rolls;
	}
	/** Below this share of the damage nothing tracked rolls (Yama: 15%) */
	public Double minContribution;
	/** Rates by how many of these varbits are set (Lunar Chest: Moons defeated): item -> 1 in, for 1, 2, ... set */
	public VarbitCountRolls varbitCountRolls;

	public static final class VarbitCountRolls
	{
		public java.util.List<Integer> varbits;
		public java.util.Map<String, java.util.List<Double>> oneIn;
		/**
		 * When given, the varbits are tiers in order and the highest one with this value picks the rate (Combat
		 * Achievements: 2 is a claimed reward tier), instead of how many are set.
		 */
		public Integer tierValue;
	}
	/** 1 in this many per player in the team (Little Nightmare), capped by contributionMaxOneIn */
	public java.util.Map<String, Double> teamSizeOneIn;
	/** Rates with a ring of wealth worn (the rare drop table's mega-rare items) */
	public java.util.Map<String, RollDefinition> ringOfWealthRolls;
	/** Imported and caught-up kills use the base rates, not the on-task ones (most kills are done off task) */
	public boolean importOffTask;
	/**
	 * The chance was changed and the earlier one isn't known (Colossal Wyrm laps before 19 August 2026): a count of past
	 * rolls isn't filled in automatically, only offered in Import... as a typical rate.
	 */
	public boolean pastRateUnknown;

	public static class BadLuck
	{
		public double bestOneIn;
		public long killCount;
	}

	/**
	 * Outfits that give one piece per success, from a set chance. {@link #rolls} hold the average rate per piece
	 * (used for imports); the roll itself follows these sets.
	 */
	public java.util.List<PieceSet> pieceSets;

	public static class PieceSet
	{
		/** The pieces, in the order they are given unless {@link #anyUnowned}. */
		public java.util.List<String> items;
		/** The chance of a piece at all, 1 in this. */
		public double oneIn;
		/** True: a random piece the player doesn't have (Angler); false: the next missing piece in order. */
		public boolean anyUnowned;
		/** Only with this varbit set, e.g. the Moon defeated (when no set of the trigger has its varbit set, all roll). */
		public Integer varbit;
		/** The piece after the best one owned, or that one again once it's the last (Warriors' Guild defenders) */
		public boolean afterHighestOwned;
	}
	public java.util.Map<String, java.util.Map<String, RollDefinition>> rollsByVarbit;
	/**
	 * For pattern triggers: only fire when one of these items entered the inventory recently. Picks the right crop
	 * for "The allotment is now empty." (Strawberry, Potato, ...), whose chance differs per crop.
	 */
	public java.util.List<String> requiresRecentItem;
	/** For {@link #requiresRecentItem}: how many ticks back the item may have come (default 100, a crop harvest). */
	public Integer recentItemWindow;
	/** Menu option, or several separated by "|", e.g. "Pick|Harvest". */
	public String menuOption;
	public String menuTarget;
	/** For menu triggers on a specific object (e.g. a lair chest): its object ids. Matched instead of the target. */
	public java.util.List<Integer> objectIds;
	/**
	 * For menu triggers confirmed by an item leaving the inventory instead of an XP drop, e.g. the Giant key used to
	 * open Obor's chest.
	 */
	public String consumes;
	/**
	 * For menu triggers confirmed by receiving one of these items, e.g. the Sandwich lady's foods after Talk-to.
	 */
	public java.util.List<String> gainsAny;
	public String xp;
	public Boolean whenEmptied;
	/**
	 * For menu + xp triggers on actions that keep going after one click (Ascension rocks, the engorged bloodwood
	 * tree, stealing valuables): every XP drop in the skill rolls until the player clicks something else.
	 */
	public Boolean continuous;
	public String rollsPer;
	public java.util.List<Integer> regions;
	/**
	 * Only kills of an NPC with one of these combat levels roll (e.g. only the level 221 TzHaar-Ket drops obsidian
	 * armour); null for every level.
	 */
	public java.util.List<Integer> combatLevels;
	/**
	 * Monsters whose levels have different rates: combat level -> item -> factor on its 1-in-N ({"146": {"Aranea boots":
	 * 0.5}}: twice as common from the level 146 Araxyte). {@link #rolls} hold the rate of the other levels.
	 */
	public Map<String, Map<String, Double>> combatLevelFactor;
	public java.util.List<Integer> excludeRegions;
	public Map<String, RollDefinition> rolls = new LinkedHashMap<>();
	public Integer rollsGroup;
	/**
	 * Rates once the player owns an item (wiki Unsired: "If the player has obtained the abyssal orphan, a roll out of
	 * 123 is performed"): they replace those in {@link #rolls}.
	 */
	public OwnedRolls ownedRolls;
	public static final class OwnedRolls
	{
		public String item;
		public Map<String, RollDefinition> rolls;
	}
	/**
	 * The game's running total for this activity, when it isn't a kill count, e.g. "^You have made ([\\d,]+)
	 * offerings?\\." at the Woodcutting Guild shrine. Group 1 is the total, one roll per unit: rolls from before the
	 * plugin was installed are filled in from it, like a kill count.
	 */
	public String countPattern;
	/**
	 * Deep sea trawling: a catch at a mixed shoal rolls that shoal's whole rare-fish table instead of the fish's own
	 * (wiki Shimmering, Glistening and Vibrant shoal): shoal ("shimmering"...) -> all rolls of the catch there.
	 */
	public Map<String, Map<String, RollDefinition>> shoalRolls;
	/** Items guaranteed once a kill count is reached, until owned (wiki Dossier: the rite at 100 Yama kills). */
	public Map<String, KillCountGuarantee> guaranteedAtKillCount;
	public static final class KillCountGuarantee
	{
		public String npc;
		public long killCount;
	}
	/**
	 * Items given on the n-th success of a hidden roll (wiki Desert Treasure II vestiges: the third): item -> n.
	 * {@link #rolls} hold the rate per item (the hidden roll's rate divided by n).
	 */
	public Map<String, Integer> hitsPerDrop;
	/**
	 * Sailing bounty tasks: the rates while on a bounty task for this monster, until the task's items are collected
	 * (wiki Bounty tasks, and each monster's "increased while on a ... bounty task"). They replace {@link #rolls}.
	 */
	public Map<String, RollDefinition> bountyRolls;
	/** Yama's contracts, which change what a fight rolls (wiki Yama, Contracts). */
	public BossContracts bossContracts;
	public static final class BossContracts
	{
		/** Contract -> the rates that replace {@link #rolls} (Yami from the Contract of Familiar Acquisition). */
		public Map<String, Map<String, RollDefinition>> rolls;
		/** Items of the standard table, which contract fights don't roll... */
		public java.util.List<String> standardTable;
		/** ...except under these contracts. */
		public java.util.List<String> keepsStandardTable;
	}
	/**
	 * Rates that scale with the finished port task's level (wiki Soup: 1 in 6000 - 2850/98 x (level - 1)): item ->
	 * the rate at level 1 and at level 99. {@link #rolls} hold the rate assumed when the level isn't known.
	 */
	public Map<String, LevelRange> portTaskLevelRolls;
	public static final class LevelRange
	{
		public double atLevel1;
		public double atLevel99;
	}
}
