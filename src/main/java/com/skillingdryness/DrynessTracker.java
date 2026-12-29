package com.skillingdryness;

import com.skillingdryness.data.RollDefinition;
import com.skillingdryness.data.SourceDefinition;
import com.skillingdryness.data.SourceDefinitions;
import com.skillingdryness.data.TriggerDefinition;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

/**
 * Game-independent dryness logic: matches chat messages against the source definitions, applies rolls and records
 * drops. Kept free of RuneLite client types so it can be unit tested.
 */
@Slf4j
public class DrynessTracker
{
	/** Pets that are not rolled with the skilling pet formula but should still react to the pet chat messages. */
	private static final Set<String> NON_SKILLING_PETS = new HashSet<>(Arrays.asList(
		"phoenix", "tiny tempor", "smolcano", "abyssal protector", "lil' creator", "quetzin", "herbi", "soup",
		"mr mcgroot", "chompy chick"));

	/** Game names of a tracked item that no rule derives (the casket glory, the hammer as the crusher gives it). */
	private static final Map<String, String> NAME_ALIASES = new HashMap<>();

	static
	{
		for (String t : new String[]{"t1", "t2", "t3", "t4", "t5", "t6"})
		{
			NAME_ALIASES.put("amulet of glory (" + t + ")", "Amulet of glory (t)");
		}
		NAME_ALIASES.put("imcando hammer (broken)", "Imcando hammer");
	}

	/** Skilling pets roll 15x more often with 200m experience in the skill. */
	private static final double MAX_XP_MULTIPLIER = 15;

	public interface Levels
	{
		/** Real (unboosted) level in the skill named by its {@code net.runelite.api.Skill} enum name. */
		int level(String skill);

		boolean hasMaxExperience(String skill);

		/** Current value of a varbit, for rates that depend on game state (e.g. the Pyramid Plunder room). */
		default int varbit(int id)
		{
			return 0;
		}

		/** The player's kill count of an NPC, as the game showed it; -1 if unknown. */
		default long killCount(String npc)
		{
			return -1;
		}

		/** The player's share of the damage on this boss in the fight just finished, 0-1; 1 if unknown. */
		default double contribution(String npc)
		{
			return 1;
		}

		/** Whether this kill of the boss was its awakened version (from its kill count message). */
		default boolean awakened(String npc)
		{
			return false;
		}

		/** The contract this boss was fought under ("Contract of Familiar Acquisition"), or null for none. */
		default String bossContract(String npc)
		{
			return null;
		}

		/** The mixed shoal being trawled ("shimmering", "glistening", "vibrant"), or null for a regular shoal. */
		default String trawlShoal()
		{
			return null;
		}

		/** Whether the player is skulled (not the high-risk world skull). */
		default boolean skulled()
		{
			return false;
		}

		/** Players in the fight with this boss at its start (1 when not known). */
		default int teamSize(String npc)
		{
			return 1;
		}

		/** Whether the player wears a ring of wealth (charged or not). */
		default boolean ringOfWealth()
		{
			return false;
		}

		/** Whether the player's current Slayer task is this one (e.g. "Drakes"). */
		default boolean onSlayerTask(String task)
		{
			return false;
		}

		/** Whether kills of this monster ("Orca") get a Sailing bounty task's boosted rates right now. */
		default boolean onBountyTask(String npc)
		{
			return false;
		}

		/** Whether the player is on Entrana, where caskets roll another table. */
		default boolean onEntrana()
		{
			return false;
		}

		/** The player's quest points; more than any requirement when not known. */
		default int questPoints()
		{
			return Integer.MAX_VALUE;
		}

		/** The combat level of the monster whose kill is being rolled; -1 when not known. */
		default int combatLevel()
		{
			return -1;
		}

		/** The level of the port task just finished, or 0 when not known. */
		default int portTaskLevel()
		{
			return 0;
		}

		/** Chance per item for a computed model (e.g. "barrows"), from the current run; null or empty if unknown. */
		default Map<String, Double> computedChances(String model)
		{
			return null;
		}

		/**
		 * For Import...: the chances of the player's usual run of a computed model (their settings), or null for the
		 * typical run the data shows.
		 */
		default Map<String, Double> usualRunChances(String model)
		{
			return null;
		}

		/** For Import...: the player's usual share of the damage at this group boss, 0-1. */
		default double usualContribution(String npc)
		{
			return 1;
		}

		/** For Import...: the player's usual team size at this boss. */
		default int usualTeamSize(String npc)
		{
			return 1;
		}
	}

	private static final class CompiledTrigger
	{
		final SourceDefinition source;
		final TriggerDefinition definition;
		final Pattern pattern;
		/** Activity name shown in the breakdown, e.g. "Pay-dirt" or "Greater abyssal demon". */
		final String label;

		CompiledTrigger(SourceDefinition source, TriggerDefinition definition, Pattern pattern)
		{
			this.source = source;
			this.definition = definition;
			this.pattern = pattern;
			this.label = labelOf(definition);
		}
	}

	static String labelOf(TriggerDefinition d)
	{
		if (d.label != null && !d.label.isEmpty())
		{
			return d.label;
		}
		if (d.npc != null)
		{
			return d.npc;
		}
		if (d.loot != null)
		{
			return d.loot;
		}
		if (d.menuTarget != null)
		{
			return d.menuTarget;
		}
		if (d.xp != null)
		{
			return d.xp.charAt(0) + d.xp.substring(1).toLowerCase(Locale.ROOT);
		}
		return d.pattern;
	}

	/** One activity that can roll an item, for the "add earlier rolls" dialog. */
	public static final class ActivityOption
	{
		@Getter
		final String label;
		final RollDefinition roll;

		ActivityOption(String label, RollDefinition roll)
		{
			this.label = label;
			this.roll = roll;
		}

		/** Whether the chance depends on the player's level (a skilling pet). */
		public boolean levelDependent()
		{
			return roll.base != null;
		}

		public String getSkill()
		{
			return roll.skill;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	/** Something the player could import as earlier rolls, e.g. 201 Greater abyssal demon kills for Imbued heart. */
	public static final class ImportCandidate
	{
		@Getter
		final String item;
		@Getter
		final String label;
		@Getter
		final long count;
		final double p;
		/** The player already has the item (or received it from this source): their dryness since then is unknown. */
		@Getter
		final boolean alreadyHave;
		@Getter
		final String origin;
		/** The chance depends on the run (raids, Barrows): past runs can only be counted at a typical rate. */
		@Getter
		final boolean typicalRate;
		/** The player removed these earlier rolls before. */
		@Getter
		final boolean removedBefore;
		/** The item's collection log slot hasn't been read: the player may have it. */
		@Getter
		boolean notSeenInLog;

		ImportCandidate(String item, String label, long count, double p, boolean alreadyHave, String origin)
		{
			this(item, label, count, p, alreadyHave, origin, false, false);
		}

		ImportCandidate(String item, String label, long count, double p, boolean alreadyHave, String origin,
			boolean typicalRate, boolean removedBefore)
		{
			this.item = item;
			this.label = label;
			this.count = count;
			this.p = p;
			this.alreadyHave = alreadyHave;
			this.origin = origin;
			this.typicalRate = typicalRate;
			this.removedBefore = removedBefore;
		}

		/** Ticked in the Import dialog unless there's a reason to look first. */
		public boolean suggested()
		{
			return !alreadyHave && !typicalRate && !removedBefore && !notSeenInLog;
		}
	}

	@Getter
	private final List<SourceDefinition> sources;
	private final List<CompiledTrigger> triggers = new ArrayList<>();
	/** Every compiled trigger exactly once. */
	private final List<CompiledTrigger> all = new ArrayList<>();
	/** Running-total messages (trigger countPattern) and the activity label each one counts. */
	private final Map<Pattern, String> countMessages = new LinkedHashMap<>();
	/** Lower-case activity label -> triggers with that label. */
	private final Map<String, List<CompiledTrigger>> byLabel = new HashMap<>();
	/** Lower-case NPC name -> triggers rolled when that NPC is killed. */
	private final Map<String, List<CompiledTrigger>> npcTriggers = new HashMap<>();
	/** "option|objectId" (lower case) -> triggers on a specific object, confirmed by an item leaving the inventory. */
	private final Map<String, List<CompiledTrigger>> objectTriggers = new HashMap<>();
	/** An Open click on an object must be followed by the item leaving the inventory within this many ticks. */
	private static final int CONSUME_WINDOW = 5;
	/** A Talk-to click must be followed by the reward within this many ticks (dialogue takes a while). */
	private static final int GAIN_WINDOW = 60;
	/** "option|target" (lower case) -> triggers that wait for an XP drop after that menu click. */
	private final Map<String, List<CompiledTrigger>> menuTriggers = new HashMap<>();
	/** Upper-case skill name -> triggers rolled on any XP drop in that skill. */
	private final Map<String, List<CompiledTrigger>> xpTriggers = new HashMap<>();
	private final List<PendingAction> pendingActions = new ArrayList<>();
	/** Loot amounts not yet making a whole roll, per activity (see amountPerRoll). */
	private final Map<String, Integer> leftover = new HashMap<>();

	/** A check-health or harvest click that is waiting for its XP drop (and, for harvests, for the patch to empty). */
	public static final class PendingAction
	{
		final CompiledTrigger trigger;
		@Getter
		final int objectId;
		@Getter
		final String target;
		int lastTick;
		boolean xpSeen;
		/** Clicks waiting for their item (two Opens on two boxes in one tick are two actions). */
		int clicks = 1;

		PendingAction(CompiledTrigger trigger, int objectId, String target, int tick)
		{
			this.trigger = trigger;
			this.objectId = objectId;
			this.target = target;
			this.lastTick = tick;
		}
	}

	/** A check-health click must be followed by its XP drop within this many ticks (allows walking to the patch). */
	private static final int MENU_XP_WINDOW = 30;
	/**
	 * A continuous action (Ascension rocks, the engorged bloodwood) can go a while between successes: it ends on the
	 * next click, or after this long without one (an Ascension rock lasts 295 ticks).
	 */
	private static final int CONTINUOUS_IDLE = 100;
	/** At 200m, repeated clicks on one object within this many ticks are one action. */
	private static final int MAXED_CLICK_WINDOW = 4;
	private final Map<String, Integer> maxedClicks = new HashMap<>();
	/** A harvest is abandoned when nothing happened for this many ticks. */
	private static final int HARVEST_IDLE_TIMEOUT = 100;

	/** Lower-case Loot Tracker event name -> triggers rolled once per loot instance. */
	private final Map<String, List<CompiledTrigger>> lootTriggers = new HashMap<>();
	/** Computed triggers without a Loot Tracker event, started by the plugin, by model name. */
	private final Map<String, List<CompiledTrigger>> computedTriggers = new HashMap<>();
	/** Loot triggers whose label is also a chat trigger's (salvage): only the chat trigger counts the activity. */
	private final Set<CompiledTrigger> sharedWithLoot = new HashSet<>();
	/** Lower-case item name -> the spelling used in the definitions. */
	private final Map<String, String> trackedItems = new HashMap<>();
	private final Set<String> petItems = new HashSet<>();

	@Getter
	private Map<String, ItemProgress> progress = new LinkedHashMap<>();
	/** Items given on the n-th hidden success (Desert Treasure II vestiges), from the data. */
	private final Map<String, Integer> hitsPerDrop = new HashMap<>();
	/** Canonical names of tracked items the player already has in their collection log. */
	@Getter
	private Set<String> owned = new HashSet<>();
	private Set<String> logSeen = new HashSet<>();
	private final Map<String, Integer> lastRollTick = new HashMap<>();
	/**
	 * Lifetime count per activity label (kills of a monster, chests opened...), including imports. Used so imports
	 * from the Loot Tracker or kill counts only add what isn't counted yet.
	 */
	@Getter
	private Map<String, Long> activityCounts = new HashMap<>();
	/** Lower-case name of any item that left the inventory -> tick, for chat triggers that consume an item. */
	private final Map<String, Integer> recentRemovals = new HashMap<>();
	/** Lower-case name of any item that entered the inventory -> tick, for requiresRecentItem. */
	private final Map<String, Integer> recentGains = new HashMap<>();
	/** How long an item counts as recently gained (a harvest can take a while). */
	private static final int RECENT_ITEM_WINDOW = 100;
	/** A message waiting for its item, which can come in a tick or two after it. */
	private static final int ITEM_AFTER_MESSAGE_WINDOW = 2;
	private List<CompiledTrigger> pendingItemMessage;
	private Map<CompiledTrigger, Integer> pendingItemMessageCounts = new HashMap<>();
	private int pendingItemMessageTick;
	/** Items whose last roll came from an NPC kill or Loot Tracker event: their drops are read from that loot. */
	private final Set<String> lastRollFromLoot = new HashSet<>();
	/** A roll this many ticks after a drop of the same item belongs to that drop (reported late). */
	private static final int LATE_ROLL_WINDOW = 5;
	/** Items rolled in the current event (one kill, one chest, one catch...), for the info boxes. */
	private final Set<String> eventItems = new java.util.LinkedHashSet<>();
	/** Activity labels already counted in the current event, so one kill counts once across sources. */
	private final Set<String> countedThisEvent = new HashSet<>();
	/** Activity labels whose rolls are kills (shown as "kills" instead of "rolls"). */
	private final Set<String> killLabels = new HashSet<>();
	/** Lower-case names of NPCs in boss sources: they always drop loot, so their kills only count through loot. */
	private final Set<String> bossNpcs = new HashSet<>();
	/** NPCs listed on boss pages, and NPCs listed on other pages: boss pages also list ordinary monsters. */
	private final Set<String> bossPageNpcs = new HashSet<>();
	private final Set<String> otherPageNpcs = new HashSet<>();
	private final Map<String, Integer> lastObtainTick = new HashMap<>();
	/** Items whose last drop was read from loot items. */
	private final Set<String> lastObtainFromLoot = new HashSet<>();
	/** Items whose one late roll after a drop has been used (see LATE_ROLL_WINDOW). */
	private final Set<String> lateRollUsed = new HashSet<>();
	/** The sources and activity of the most recent roll: the player's current activity. */
	private final List<String> currentSources = new ArrayList<>();
	/** Whether the current event has rolled anything yet (the first roll replaces the current sources). */
	private boolean eventHasRolled;
	@Getter
	private String lastActivity;
	private String lastPetRolled;
	private int lastPetRollTick = Integer.MIN_VALUE;

	public DrynessTracker(SourceDefinitions definitions)
	{
		this.sources = definitions.sources;
		for (SourceDefinition source : sources)
		{
			for (String item : source.items)
			{
				trackedItems.put(key(item), item);
				if (NON_SKILLING_PETS.contains(key(item)))
				{
					petItems.add(item);
				}
			}
			for (TriggerDefinition trigger : source.triggers)
			{
				if (trigger.hitsPerDrop != null)
				{
					hitsPerDrop.putAll(trigger.hitsPerDrop);
				}
				if (trigger.countPattern != null)
				{
					try
					{
						countMessages.put(Pattern.compile(trigger.countPattern), labelOf(trigger));
					}
					catch (PatternSyntaxException e)
					{
						log.warn("Bad count pattern for {}: {}", labelOf(trigger), e.getMessage());
					}
				}
				try
				{
					if (trigger.menuOption != null && trigger.objectIds != null)
					{
						CompiledTrigger compiled = new CompiledTrigger(source, trigger, null);
						for (String option : trigger.menuOption.split("\\|"))
						{
							for (Integer id : trigger.objectIds)
							{
								objectTriggers.computeIfAbsent(key(option) + "|" + id, k -> new ArrayList<>()).add(compiled);
							}
						}
						index(compiled);
					}
					else if (trigger.menuOption != null)
					{
						CompiledTrigger compiled = new CompiledTrigger(source, trigger, null);
						for (String option : trigger.menuOption.split("\\|"))
						{
							menuTriggers.computeIfAbsent(key(option) + "|" + key(trigger.menuTarget),
								k -> new ArrayList<>()).add(compiled);
						}
						index(compiled);
					}
					else if (trigger.loot == null && trigger.npc == null && trigger.pattern == null && trigger.xp != null)
					{
						CompiledTrigger compiled = new CompiledTrigger(source, trigger, null);
						xpTriggers.computeIfAbsent(trigger.xp.toUpperCase(Locale.ROOT), k -> new ArrayList<>()).add(compiled);
						if (trigger.xpFallback != null)
						{
							xpTriggers.computeIfAbsent(trigger.xpFallback.toUpperCase(Locale.ROOT), k -> new ArrayList<>())
								.add(compiled);
						}
						index(compiled);
					}
					else if (trigger.loot != null)
					{
						CompiledTrigger compiled = new CompiledTrigger(source, trigger, null);
						lootTriggers.computeIfAbsent(key(trigger.loot), k -> new ArrayList<>()).add(compiled);
						index(compiled);
					}
					else if (trigger.computed != null && trigger.pattern == null)
					{
						CompiledTrigger compiled = new CompiledTrigger(source, trigger, null);
						computedTriggers.computeIfAbsent(key(trigger.computed), k -> new ArrayList<>()).add(compiled);
						index(compiled);
					}
					else if (trigger.npc != null)
					{
						CompiledTrigger compiled = new CompiledTrigger(source, trigger, null);
						npcTriggers.computeIfAbsent(key(trigger.npc), k -> new ArrayList<>()).add(compiled);
						index(compiled);
					}
					else
					{
						CompiledTrigger compiled = new CompiledTrigger(source, trigger,
							Pattern.compile(trigger.pattern, Pattern.CASE_INSENSITIVE));
						triggers.add(compiled);
						index(compiled);
					}
				}
				catch (PatternSyntaxException e)
				{
					log.warn("Skipping invalid pattern for {}: {}", source.id, trigger.pattern, e);
					continue;
				}
				if (trigger.npc != null)
				{
					killLabels.add(labelOf(trigger));
					if ("Boss".equalsIgnoreCase(source.category))
					{
						bossPageNpcs.add(key(trigger.npc));
						if (isBossOf(source.name, trigger.npc))
						{
							bossNpcs.add(key(trigger.npc));
						}
					}
					else
					{
						otherPageNpcs.add(key(trigger.npc));
					}
				}
				for (Map.Entry<String, RollDefinition> roll : trigger.rolls.entrySet())
				{
					trackedItems.putIfAbsent(key(roll.getKey()), roll.getKey());
					if (roll.getValue().base != null)
					{
						petItems.add(roll.getKey());
					}
				}
			}
		}
		indexBaseNames();
		for (CompiledTrigger t : all)
		{
			// The chat message always comes; the Loot Tracker event only with its plugin on: the chat one counts
			if (t.definition.loot != null && byLabel.getOrDefault(key(t.label), Collections.emptyList()).stream()
				.anyMatch(o -> o.definition.pattern != null))
			{
				sharedWithLoot.add(t);
			}
		}
	}

	/** "^Your Ape Atoll Agility lap count is": the name the game uses in its own count message. */
	/** importedCounts suffix: earlier rolls the player removed, which the automatic catch-up leaves out. */
	private static final String DISMISSED = "|dismissed";

	private static final Pattern COUNT_MESSAGE_TRIGGER = Pattern.compile(
		"^\\^(?:Your (.+?) (?:(?:kill|harvest|lap|completion|success|Total Ticket) )?count is"
			+ "|You have opened (?:the )?(.+?) \\[)");

	private void index(CompiledTrigger compiled)
	{
		all.add(compiled);
		byLabel.computeIfAbsent(key(compiled.label), k -> new ArrayList<>()).add(compiled);
		// Counts read from the game are by the game's name ("Gnome Stronghold Agility" for "Gnome Stronghold")
		String countName = countName(compiled.definition);
		if (countName != null && !key(countName).equals(key(compiled.label)))
		{
			byLabel.computeIfAbsent(key(countName), k -> new ArrayList<>()).add(compiled);
		}
	}

	static String countName(TriggerDefinition d)
	{
		if (d.pattern == null)
		{
			return null;
		}
		Matcher m = COUNT_MESSAGE_TRIGGER.matcher(d.pattern);
		if (!m.find())
		{
			return null;
		}
		String name = m.group(1) != null ? m.group(1) : m.group(2);
		return name.replace("\\", "");
	}

	/** Whether this name's rolls come from its count message itself (laps), so the count already includes them. */
	public boolean countedByItsMessage(String name)
	{
		for (CompiledTrigger t : named(name))
		{
			// Also a roll's own message that carries the total (Hallowed Sepulchre floors): already rolled
			if (countName(t.definition) != null || (t.definition.countPattern != null && t.definition.pattern != null))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * A count the game showed (kill count, lap count, chest openings): rolls it has that the tracker doesn't (done
	 * before installing the plugin, or on mobile) are added as earlier rolls, for items you don't have. {@code slack}
	 * leaves room for the roll of the kill the count belongs to, when that arrives after the count.
	 */
	public List<ImportCandidate> catchUp(String name, long count, long slack, Levels levels)
	{
		List<ImportCandidate> added = new ArrayList<>();
		if (count - slack <= 0)
		{
			return added;
		}
		// Activities already tracked live: what's missing is recent (e.g. mobile play since the last session). Not
		// when only a few were tracked (the first lap after installing): the rest are mostly older.
		Set<String> labels = new HashSet<>();
		named(name).forEach(t -> labels.add(t.label));
		long trackedLive = labels.stream().mapToLong(l -> activityCounts.getOrDefault(l, 0L)).max().orElse(0);
		// Rolls an earlier catch-up or import added aren't missing
		long imported = importedCounts.entrySet().stream()
			.filter(e -> !e.getKey().endsWith(DISMISSED) && labels.stream().anyMatch(l -> e.getKey().endsWith("|" + l)))
			.mapToLong(Map.Entry::getValue).max().orElse(0);
		boolean recent = trackedLive > 0 && trackedLive >= count - slack - trackedLive - imported;
		for (ImportCandidate c : importCandidates(Collections.singletonMap(name, count - slack), null, "game count",
			levels, recent))
		{
			long dismissed = importedCounts.getOrDefault(c.item + "|" + c.label + DISMISSED, 0L);
			long rest = c.count - dismissed;
			// Only items the collection log shows the player doesn't have: an item they own but whose page wasn't
			// opened yet would otherwise get the whole lifetime as rolls since its last drop. Run-based chances
			// (raids, Barrows) are left to Import..., because past runs can only be imported at typical rates.
			if (!c.alreadyHave && rest > 0 && logSeen.contains(c.item) && !c.typicalRate)
			{
				added.add(new ImportCandidate(c.item, c.label, rest, c.p, false, c.origin, false, false));
			}
		}
		// Not on purpose: rolls the player removed stay removed
		applyImports(added, false);
		return added;
	}

	/** Marks more items as pets, so the pet chat messages are attributed to them (e.g. boss pets). */
	public void addPets(java.util.Collection<String> names)
	{
		for (String name : names)
		{
			String item = canonicalName(name);
			if (item != null)
			{
				petItems.add(item);
			}
		}
	}

	/** Forgets per-session state (pending clicks, current activity) when switching account. */
	public void clearSession()
	{
		clearSession(true);
	}

	/** @param accountChanged a different account: per-account partial counts (offerings) don't carry over */
	public void clearSession(boolean accountChanged)
	{
		pendingActions.clear();
		eventItems.clear();
		countedThisEvent.clear();
		lastRollTick.clear();
		lastObtainTick.clear();
		lastObtainFromLoot.clear();
		lateRollUsed.clear();
		lastRollFromLoot.clear();
		recentGains.clear();
		recentRemovals.clear();
		lastPetRolled = null;
		currentSources.clear();
		lastActivity = null;
		if (accountChanged)
		{
			leftover.clear();
		}
		pendingItemMessage = null;
		maxedClicks.clear();
	}

	/** @return the saved names that were moved to their current name (only those saved keys can go) */
	public Set<String> setProgress(Map<String, ItemProgress> progress)
	{
		Set<String> moved = new HashSet<>();
		this.progress = new LinkedHashMap<>();
		if (progress != null)
		{
			progress.forEach((item, p) ->
			{
				if (item != null && p != null)
				{
					this.progress.put(item, p.sanitized());
				}
			});
		}
		// An item renamed in the data (e.g. "Sailors' amulet (inert)" to its collection log name "Sailors' amulet")
		// keeps its progress
		for (String saved : new ArrayList<>(this.progress.keySet()))
		{
			// Case-only renames too ("Trident of the seas" to "Trident of the Seas")
			String now = canonicalName(saved);
			if (now != null && !now.equals(saved) && !this.progress.containsKey(now))
			{
				this.progress.put(now, this.progress.remove(saved));
				touched.add(now);
				moved.add(saved);
			}
			// Both names saved (another client wrote the old one): both are kept, nothing is deleted
		}
		this.progress.forEach((item, p) -> p.setHitsPerDrop(hitsPerDrop.getOrDefault(item, 1)));
		return moved;
	}

	/** Changes that aren't item progress (activity counts of runs with nothing to roll) are waiting to be saved. */
	public boolean takeCountsChanged()
	{
		boolean c = countsChanged;
		countsChanged = false;
		return c;
	}

	private boolean countsChanged;

	/** Items in the player's collection log, read-only. */
	public Set<String> getOwnedItems()
	{
		return Collections.unmodifiableSet(owned);
	}

	public void setOwned(Set<String> owned)
	{
		this.owned = new HashSet<>();
		if (owned != null)
		{
			for (String item : owned)
			{
				if (item == null)
				{
					continue;
				}
				// Names the data doesn't know (any more) are kept, so a save doesn't drop them
				String name = canonicalName(item);
				this.owned.add(name != null ? name : item);
			}
		}
	}

	public boolean isOwned(String item)
	{
		String name = canonicalName(item);
		return name != null && owned.contains(name);
	}

	/**
	 * Updates whether the player has an item, as read from the collection log.
	 *
	 * @return true if this changed anything
	 */
	public boolean updateOwned(String item, boolean has)
	{
		return updateOwned(item, has, true);
	}

	/**
	 * @param fromLog read from the collection log itself (not the player's own Mark as in my collection log): only
	 *                then can a slot that showed missing and now shows owned mean a drop that wasn't seen
	 */
	public boolean updateOwned(String item, boolean has, boolean fromLog)
	{
		String name = canonicalName(item);
		if (name == null)
		{
			return false;
		}
		if (!fromLog && !has)
		{
			// Un-marked by hand: the log's own state is unknown again, so its next read can't end a streak
			boolean was = owned.remove(name);
			return logSeen.remove(name) || was;
		}
		boolean newlySeen = logSeen.add(name);
		Integer lastObtain = lastObtainTick.get(key(name));
		if (fromLog && has && !newlySeen && !owned.contains(name) && lastObtain == null)
		{
			// Seen missing before, owned now, with no drop seen (got on mobile, or the message was off): the streak
			// ended somewhere since; start a new one rather than count the old rolls as still dry
			ItemProgress p = progress.get(name);
			if (p != null && p.rolls > 0)
			{
				progressFor(name).markObtained();
			}
		}
		return (has ? owned.add(name) : owned.remove(name)) || newlySeen;
	}

	/** Items whose collection log slot has been read (owned or not): only those are caught up automatically. */
	/** How many tracked items there are, and how many of them the player's collection log pages showed. */
	public int[] logSeenProgress()
	{
		int seen = 0;
		for (String item : trackedItems.values())
		{
			if (logSeen.contains(item))
			{
				seen++;
			}
		}
		return new int[]{seen, trackedItems.size()};
	}

	public Set<String> getLogSeen()
	{
		return logSeen;
	}

	public void setLogSeen(Set<String> seen)
	{
		logSeen = new HashSet<>();
		if (seen != null)
		{
			for (String item : seen)
			{
				String now = canonicalName(item);
				logSeen.add(now == null ? item : now);
			}
		}
		// Items known to be owned were seen (or marked by hand)
		logSeen.addAll(owned);
	}

	public ItemProgress progressFor(String item)
	{
		// Every change goes through here: those items are the ones to save
		touched.add(item);
		ItemProgress p = progress.computeIfAbsent(item, k -> new ItemProgress());
		p.setHitsPerDrop(hitsPerDrop.getOrDefault(item, 1));
		return p;
	}

	/** An activity that happened without its own rolls (e.g. a destroyed Araxxor), so counts don't import it again. */
	public void countActivity(String label)
	{
		CompiledTrigger t = byLabel.getOrDefault(key(label), Collections.emptyList()).stream().findFirst().orElse(null);
		activityCounts.merge(t != null ? t.label : label, 1L, Long::sum);
		countsChanged = true;
	}

	/** Activity -> how often the player did it: counted live, plus what was imported, caught up or entered by hand. */
	Map<String, Long> lifetimeCounts()
	{
		Map<String, Long> earlier = new HashMap<>();
		importedCounts.forEach((key, n) ->
		{
			if (!key.endsWith(DISMISSED))
			{
				// "item|label": the items of an activity were mostly added together, so the most of any item
				earlier.merge(key.substring(key.indexOf('|') + 1), n, Math::max);
			}
		});
		Map<String, Long> all = new HashMap<>(activityCounts);
		earlier.forEach((label, n) -> all.merge(label, n, Long::sum));
		return all;
	}

	/** Items whose progress may have changed since the last call (a superset: reads through progressFor count too). */
	public Set<String> takeTouched()
	{
		Set<String> t = new HashSet<>(touched);
		touched.clear();
		return t;
	}

	private final Set<String> touched = new HashSet<>();

	/** The tracked item a player typed, ignoring case; an exact name first, else the only name containing it. */
	/** How many tracked item names contain the query (to tell "not tracked" from "too vague"). */
	public int countMatches(String query)
	{
		String q = query.toLowerCase(Locale.ROOT);
		return (int) trackedItems.values().stream().filter(n -> n.toLowerCase(Locale.ROOT).contains(q)).count();
	}

	public String findItem(String query)
	{
		String exact = canonicalName(query);
		if (exact != null)
		{
			return exact;
		}
		String q = query.toLowerCase(Locale.ROOT);
		String found = null;
		for (String name : trackedItems.values())
		{
			if (name.toLowerCase(Locale.ROOT).contains(q))
			{
				if (found != null)
				{
					return null;
				}
				found = name;
			}
		}
		return found;
	}

	/** The item with the highest chance that a player would have had it by now, among items not owned. */
	public String driestItem()
	{
		String driest = null;
		double best = -1;
		for (Map.Entry<String, ItemProgress> e : progress.entrySet())
		{
			// Items no longer tracked (saved by an older version) aren't offered
			if (e.getValue().rolls > 0 && canonicalName(e.getKey()) != null && !isOwned(e.getKey())
				&& e.getValue().chanceToHaveByNow() > best)
			{
				best = e.getValue().chanceToHaveByNow();
				driest = e.getKey();
			}
		}
		return driest;
	}

	/** Whether any trigger can roll this item (a source can list items nothing rolls, e.g. bought ones). */
	public boolean canRoll(String item)
	{
		if (rollable == null)
		{
			Set<String> all = new HashSet<>();
			for (CompiledTrigger t : allTriggers())
			{
				all.addAll(t.definition.rolls.keySet());
			}
			rollable = all;
		}
		return rollable.contains(item);
	}

	private Set<String> rollable;
	private Map<String, List<String>> rolledBy;

	/** The activities that can roll an item, by label: what counts towards it (and what doesn't). */
	public List<String> rolledBy(String item)
	{
		if (rolledBy == null)
		{
			Map<String, List<String>> by = new HashMap<>();
			for (CompiledTrigger t : allTriggers())
			{
				for (String i : t.definition.rolls.keySet())
				{
					List<String> labels = by.computeIfAbsent(i, k -> new ArrayList<>());
					if (!labels.contains(t.label))
					{
						labels.add(t.label);
					}
				}
				if (t.definition.shoalRolls != null)
				{
					// A mixed shoal rolls more items than the fish's own trigger lists
					t.definition.shoalRolls.forEach((shoal, rolls) ->
					{
						String label = shoalLabel(shoal, t.label);
						for (String i : rolls.keySet())
						{
							List<String> labels = by.computeIfAbsent(i, k -> new ArrayList<>());
							if (!labels.contains(label))
							{
								labels.add(label);
							}
						}
					});
				}
			}
			rolledBy = by;
		}
		return rolledBy.getOrDefault(item, Collections.emptyList());
	}

	/** "Shimmering shoal", or "Shimmering shoal (crew)" for a crewmate's catch trigger. */
	static String shoalLabel(String shoal, String triggerLabel)
	{
		String name = Character.toUpperCase(shoal.charAt(0)) + shoal.substring(1) + " shoal";
		return triggerLabel != null && triggerLabel.endsWith(" (crew)") ? name + " (crew)" : name;
	}

	/**
	 * The activity a roll is counted under: the trigger's, except for a trawl catch at a mixed shoal, which is counted
	 * under the shoal ("Shimmering shoal"), whatever fish the catch message names.
	 */
	private static String activityLabel(CompiledTrigger trigger, Levels levels)
	{
		Map<String, Map<String, RollDefinition>> byShoal = trigger.definition.shoalRolls;
		String shoal = byShoal == null ? null : levels.trawlShoal();
		return shoal != null && byShoal.containsKey(shoal) ? shoalLabel(shoal, trigger.label) : trigger.label;
	}

	public boolean isTracked(String itemName)
	{
		return canonicalName(itemName) != null;
	}

	public String canonicalName(String itemName)
	{
		if (itemName == null)
		{
			return null;
		}
		String exact = trackedItems.get(key(itemName));
		if (exact != null)
		{
			return exact;
		}
		String alias = NAME_ALIASES.get(key(itemName));
		if (alias != null && trackedItems.containsKey(key(alias)))
		{
			return trackedItems.get(key(alias));
		}
		// The wiki disambiguates some names, e.g. "Crawling hand (item)" is "Crawling hand" in the game
		List<String> byBase = baseNames.get(key(itemName));
		if (byBase != null && byBase.size() == 1)
		{
			return byBase.get(0);
		}
		// The other way round: the game adds a state the collection log name doesn't have, e.g. "Trident of the seas
		// (full)" or "Master scroll book (empty)" for "Trident of the Seas" and "Master scroll book"
		String stripped = stripSuffix(itemName);
		if (stripped != null)
		{
			exact = trackedItems.get(key(stripped));
			if (exact != null)
			{
				return exact;
			}
			byBase = baseNames.get(key(stripped));
			if (byBase != null && byBase.size() == 1)
			{
				return byBase.get(0);
			}
		}
		return null;
	}

	/**
	 * Suffixes that only describe a state or are the wiki's disambiguation, so the item is the same with or without
	 * them. Anything else, such as (t), (g), (h3) or (dusk), is a different item in the game and must match exactly:
	 * an ordinary "Amulet of power" is not the collection log's "Amulet of power (t)" (seen in-game).
	 */
	private static final Set<String> STATE_SUFFIXES = new HashSet<>(Arrays.asList(
		"empty", "full", "uncharged", "charged", "inert", "item", "treasure trails", "pet"));

	/** "Name (empty)" or "Name(full)" -> "Name" for state suffixes only; null otherwise. */
	static String stripSuffix(String name)
	{
		int open = name.lastIndexOf('(');
		if (open > 0 && name.endsWith(")"))
		{
			String suffix = name.substring(open + 1, name.length() - 1).trim().toLowerCase(Locale.ROOT);
			String base = name.substring(0, open).trim();
			return base.isEmpty() || !STATE_SUFFIXES.contains(suffix) ? null : base;
		}
		return null;
	}

	/** Lower-case name without a trailing "(...)" -> tracked items with that base name. */
	private final Map<String, List<String>> baseNames = new HashMap<>();

	private void indexBaseNames()
	{
		for (String item : trackedItems.values())
		{
			String stripped = stripSuffix(item);
			if (stripped != null)
			{
				String base = key(stripped);
				if (!trackedItems.containsKey(base))
				{
					baseNames.computeIfAbsent(base, k -> new ArrayList<>()).add(item);
				}
			}
		}
	}

	/**
	 * Applies the rolls of every trigger matching {@code message}.
	 *
	 * @return the sources that rolled, empty if the message is not a trigger
	 */
	/**
	 * Running totals in a chat message that aren't kill counts ("You have made 22 offerings."): activity label to
	 * total, for the catch-up from game counts.
	 */
	public Map<String, Long> countsIn(String message)
	{
		Map<String, Long> found = new LinkedHashMap<>();
		for (Map.Entry<Pattern, String> e : countMessages.entrySet())
		{
			Matcher m = e.getKey().matcher(message);
			if (m.find() && m.groupCount() >= 1 && m.group(1) != null)
			{
				try
				{
					// The first one is written out: "You have made one offering."
					String n = m.group(1);
					found.put(e.getValue(), "one".equalsIgnoreCase(n) ? 1L : Long.parseLong(n.replace(",", "")));
				}
				catch (NumberFormatException ex)
				{
					// not a count
				}
			}
		}
		return found;
	}

	public List<SourceDefinition> handleMessage(String message, int tick, Levels levels)
	{
		return handleMessage(message, false, tick, levels);
	}

	/** @param dialogue what an NPC says ("Name|text"): only the triggers for dialogue match, and only those */
	public List<SourceDefinition> handleMessage(String message, boolean dialogue, int tick, Levels levels)
	{
		List<SourceDefinition> rolled = new ArrayList<>();
		startEvent();
		// Of the triggers that need a recent item (e.g. one per allotment crop), only the one whose item came in last
		// fires, and its items are used up: the next patch needs its own harvest.
		CompiledTrigger byItem = null;
		Matcher byItemMatch = null;
		int latest = Integer.MIN_VALUE;
		List<CompiledTrigger> waiting = new ArrayList<>();
		for (CompiledTrigger trigger : triggers)
		{
			Matcher m = trigger.pattern.matcher(message);
			if (trigger.definition.dialogue != dialogue || !m.find())
			{
				continue;
			}
			if (trigger.definition.consumes != null)
			{
				// A generic message ("Total spirits laid to rest: 12.") only counts when the item it uses left the
				// inventory now; the inventory change can come just before or just after the message
				Integer removedAt = recentRemovals.get(key(trigger.definition.consumes));
				if (removedAt != null && tick - removedAt <= 1)
				{
					recentRemovals.remove(key(trigger.definition.consumes));
					applyRolls(trigger, 1, tick, levels, rolled);
				}
				else
				{
					pendingActions.add(new PendingAction(trigger, -1, trigger.label, tick));
				}
				continue;
			}
			if (trigger.definition.requiresRecentItem == null)
			{
				applyRolls(trigger, rollCount(trigger.definition, m), tick, levels, rolled);
				continue;
			}
			int at = lastGain(trigger.definition, tick);
			waiting.add(trigger);
			if (at > latest)
			{
				latest = at;
				byItem = trigger;
				byItemMatch = m;
			}
		}
		if (byItem != null && latest != Integer.MIN_VALUE)
		{
			applyRolls(byItem, rollCount(byItem.definition, byItemMatch), tick, levels, rolled);
			byItem.definition.requiresRecentItem.forEach(i -> recentGains.remove(key(i)));
		}
		else if (!waiting.isEmpty())
		{
			// The item can enter the inventory just after the message (e.g. "You reel in some salvage.")
			pendingItemMessage = waiting;
			pendingItemMessageTick = tick;
			pendingItemMessageCounts = new HashMap<>();
			for (CompiledTrigger w : waiting)
			{
				Matcher wm = w.pattern.matcher(message);
				pendingItemMessageCounts.put(w, wm.find() ? rollCount(w.definition, wm) : 1);
			}
		}
		return rolled;
	}

	/** Tick the most recent of the trigger's items came in, or MIN_VALUE if none did recently. */
	private int lastGain(TriggerDefinition d, int tick)
	{
		int best = Integer.MIN_VALUE;
		int window = d.recentItemWindow != null ? d.recentItemWindow : RECENT_ITEM_WINDOW;
		for (String item : d.requiresRecentItem)
		{
			Integer at = recentGains.get(key(item));
			if (at != null && tick - at <= window)
			{
				best = Math.max(best, at);
			}
		}
		return best;
	}

	/** Remembers items that entered the inventory (any item, tracked or not). */
	public void noteItemsGained(java.util.Collection<String> names, int tick)
	{
		for (String name : names)
		{
			recentGains.put(key(name), tick);
		}
		recentGains.values().removeIf(t -> tick - t > RECENT_ITEM_WINDOW);
	}

	/**
	 * Applies the rolls for killing an NPC, e.g. a superior Slayer monster.
	 *
	 * @return the sources that rolled, empty if the NPC is not tracked
	 */
	public List<SourceDefinition> handleNpcKill(String npcName, int tick, int region, Levels levels)
	{
		return handleNpcKill(npcName, -1, tick, region, levels, null);
	}

	/** The Nightmare Zone's dream (RuneLite's Nightmare Zone plugin). */
	private static final int NIGHTMARE_ZONE_REGION = 9033;
	/** The Chambers of Xeric (RuneLite's Discord plugin). */
	private static final Set<Integer> CHAMBERS_REGIONS = new HashSet<>(Arrays.asList(12889, 13136, 13137, 13138, 13139,
		13140, 13141, 13145, 13393, 13394, 13395, 13396, 13397, 13401));
	private static final Set<String> BONES = new HashSet<>(Arrays.asList("Long bone", "Curved bone"));

	/**
	 * Monsters that share their name with a surface one but not its drops: Nightmare Zone bosses and the Chambers'
	 * lizardman shamans drop at most the long and curved bone (wiki "... (Nightmare Zone)" pages, "Lizardman shaman
	 * (Chambers of Xeric)").
	 *
	 * @return the items that can roll here, null for all of them
	 */
	private static Set<String> onlyDropsHere(String npcName, int region, Set<String> onlyItems)
	{
		boolean dream = region == NIGHTMARE_ZONE_REGION;
		if (!dream && !(CHAMBERS_REGIONS.contains(region) && "Lizardman shaman".equalsIgnoreCase(npcName)))
		{
			return onlyItems;
		}
		if (dream && "Headless Beast".equalsIgnoreCase(npcName))
		{
			// The one with bones on the surface but not in the dream
			return Collections.emptySet();
		}
		Set<String> bones = new HashSet<>(BONES);
		if (onlyItems != null)
		{
			bones.retainAll(onlyItems);
		}
		return bones;
	}

	/**
	 * @param combatLevel the NPC's combat level, for tables of one level only; -1 if unknown (every table rolls)
	 * @param onlyItems when not null, only these items roll (e.g. a Royal Titans kill that only gave pages)
	 */
	public List<SourceDefinition> handleNpcKill(String npcName, int combatLevel, int tick, int region, Levels levels,
		Set<String> onlyItems)
	{
		List<SourceDefinition> rolled = new ArrayList<>();
		if (npcName == null)
		{
			return rolled;
		}
		startEvent();
		onlyItems = onlyDropsHere(npcName, region, onlyItems);
		List<CompiledTrigger> candidates = new ArrayList<>();
		for (CompiledTrigger trigger : npcTriggers.getOrDefault(key(npcName), Collections.emptyList()))
		{
			List<Integer> only = trigger.definition.combatLevels;
			// Another version of the NPC under the same name (wiki TzHaar-Ket: only level 221 drops obsidian armour)
			if (only == null || combatLevel < 0 || only.contains(combatLevel))
			{
				candidates.add(trigger);
			}
		}
		// A location-specific drop table replaces the default rate for its items while inside its regions
		Set<String> regional = new HashSet<>();
		for (CompiledTrigger trigger : candidates)
		{
			if (trigger.definition.regions != null && trigger.definition.regions.contains(region)
				&& (membersWorld || F2P_ACTIVITIES.contains(trigger.label)))
			{
				// Only a table that rolls here replaces the default one (a members' table on a free world doesn't)
				regional.addAll(trigger.definition.rolls.keySet());
				applyRolls(trigger, 1, tick, levels, rolled, notOnly(trigger, onlyItems, Collections.emptySet()));
			}
		}
		for (CompiledTrigger trigger : candidates)
		{
			if (trigger.definition.regions == null)
			{
				applyRolls(trigger, 1, tick, levels, rolled, notOnly(trigger, onlyItems, regional));
			}
		}
		return rolled;
	}

	/**
	 * Applies the rolls for a Loot Tracker event such as opening a chest; {@code amount} is how many were opened.
	 *
	 * @return the sources that rolled, empty if the event is not tracked
	 */
	public List<SourceDefinition> handleLoot(String eventName, int amount, int tick, Levels levels)
	{
		return handleLoot(eventName, amount, tick, levels, null);
	}

	/** @param allowed when not null, only items it accepts roll (e.g. a casket opened on Entrana) */
	public List<SourceDefinition> handleLoot(String eventName, int amount, int tick, Levels levels,
		java.util.function.Predicate<String> allowed)
	{
		List<SourceDefinition> rolled = new ArrayList<>();
		if (eventName == null)
		{
			return rolled;
		}
		startEvent();
		for (CompiledTrigger trigger : lootTriggers.getOrDefault(key(eventName), Collections.emptyList()))
		{
			Integer per = trigger.definition.amountPerRoll;
			int rolls = Boolean.TRUE.equals(trigger.definition.onePerEvent) ? 1 : Math.max(1, amount);
			if (per != null && per > 1)
			{
				// e.g. 100 offerings per roll; carry the remainder so 150 + 50 still makes 2 rolls
				int total = Math.max(0, amount) + leftover.getOrDefault(trigger.label, 0);
				rolls = total / per;
				leftover.put(trigger.label, total % per);
				if (rolls == 0)
				{
					continue;
				}
			}
			Set<String> skip = Collections.emptySet();
			if (allowed != null)
			{
				skip = new HashSet<>();
				for (String item : trigger.definition.rolls.keySet())
				{
					if (!allowed.test(item))
					{
						skip.add(item);
					}
				}
			}
			applyRolls(trigger, rolls, tick, levels, rolled, skip);
		}
		return rolled;
	}

	/** Rolls the computed triggers of a model the plugin starts itself, e.g. popping a maggot egg. */
	public List<SourceDefinition> handleComputed(String model, int tick, Levels levels)
	{
		return handleComputed(model, 1, tick, levels);
	}

	/** @param count rolls at once, e.g. every glory charged at the Fountain of Rune */
	public List<SourceDefinition> handleComputed(String model, int count, int tick, Levels levels)
	{
		List<SourceDefinition> rolled = new ArrayList<>();
		List<CompiledTrigger> matched = computedTriggers.get(key(model));
		if (matched == null)
		{
			return rolled;
		}
		startEvent();
		if (count <= 0)
		{
			return rolled;
		}
		for (CompiledTrigger trigger : matched)
		{
			applyRolls(trigger, count, tick, levels, rolled);
		}
		return rolled;
	}

	/**
	 * Remembers a menu click (e.g. Check-health on "Yew tree") that rolls once the matching XP drop arrives.
	 */
	public List<SourceDefinition> handleMenuClick(String option, String target, int objectId, int tick, Levels levels)
	{
		List<SourceDefinition> rolled = new ArrayList<>();
		if (option == null || target == null)
		{
			return rolled;
		}
		List<CompiledTrigger> matched = new ArrayList<>(menuTriggers.getOrDefault(key(option) + "|" + key(target),
			Collections.emptyList()));
		matched.addAll(objectTriggers.getOrDefault(key(option) + "|" + objectId, Collections.emptyList()));
		if (matched.isEmpty())
		{
			return rolled;
		}
		startEvent();
		for (CompiledTrigger trigger : matched)
		{
			// At 200m experience no XP drop follows, so the click itself has to do
			boolean maxed = trigger.definition.consumes == null && trigger.definition.gainsAny == null
				&& trigger.definition.xp != null && levels.hasMaxExperience(trigger.definition.xp);
			if (maxed && !Boolean.TRUE.equals(trigger.definition.whenEmptied))
			{
				// Clicking the same stall or trap again while the action runs isn't another action
				String clickKey = trigger.label + "|" + objectId;
				Integer last = maxedClicks.get(clickKey);
				// Only one object can be told apart (NPC and item clicks have no id here: each counts)
				if (objectId < 0 || last == null || tick - last > MAXED_CLICK_WINDOW)
				{
					applyRolls(trigger, 1, tick, levels, rolled);
				}
				maxedClicks.put(clickKey, tick);
				continue;
			}
			PendingAction existing = null;
			for (PendingAction p : pendingActions)
			{
				if (p.trigger == trigger && p.objectId == objectId)
				{
					existing = p;
				}
			}
			if (existing == null)
			{
				existing = new PendingAction(trigger, objectId, target, tick);
				pendingActions.add(existing);
			}
			else if (trigger.definition.consumes != null || trigger.definition.gainsAny != null)
			{
				existing.clicks++;
			}
			existing.lastTick = tick;
			existing.xpSeen |= maxed;
		}
		return rolled;
	}

	/**
	 * Clicking somewhere else in the game world cancels the action a click was waiting on (the player walks off), so
	 * a later XP drop from that other action must not confirm it. Harvests that wait for the patch to empty, and
	 * clicks confirmed by an item, are left alone.
	 */
	public void cancelPendingXpClicks()
	{
		pendingActions.removeIf(p -> p.trigger.definition.xp != null && p.trigger.definition.consumes == null
			&& p.trigger.definition.gainsAny == null && !Boolean.TRUE.equals(p.trigger.definition.whenEmptied));
	}

	/**
	 * Handles an XP drop. Only the fact that XP was gained matters, never the amount.
	 *
	 * @param essenceUsed essence that left the inventory on this tick, for triggers rolling per essence
	 * @param region      the player's current map region
	 */
	public List<SourceDefinition> handleXpDrop(String skill, int tick, int essenceUsed, int region, Levels levels)
	{
		List<SourceDefinition> rolled = new ArrayList<>();
		String skillKey = skill.toUpperCase(Locale.ROOT);
		startEvent();

		for (java.util.Iterator<PendingAction> it = pendingActions.iterator(); it.hasNext(); )
		{
			PendingAction p = it.next();
			if (p.trigger.definition.consumes != null || p.trigger.definition.gainsAny != null
				|| !skillKey.equalsIgnoreCase(p.trigger.definition.xp))
			{
				continue;
			}
			if (Boolean.TRUE.equals(p.trigger.definition.whenEmptied))
			{
				p.xpSeen = true;
				p.lastTick = tick;
			}
			else if (tick - p.lastTick <= (Boolean.TRUE.equals(p.trigger.definition.continuous) ? CONTINUOUS_IDLE
				: MENU_XP_WINDOW))
			{
				applyRolls(p.trigger, 1, tick, levels, rolled);
				if (Boolean.TRUE.equals(p.trigger.definition.continuous))
				{
					// Still the same action: the next XP drop is the next success
					p.lastTick = tick;
				}
				else
				{
					it.remove();
				}
			}
		}

		for (CompiledTrigger trigger : xpTriggers.getOrDefault(skillKey, Collections.emptyList()))
		{
			TriggerDefinition d = trigger.definition;
			if (!skillKey.equalsIgnoreCase(d.xp) && !levels.hasMaxExperience(d.xp))
			{
				// The fallback skill only counts once the trigger's own skill gives no more XP drops
				continue;
			}
			if (d.regions != null && !d.regions.contains(region))
			{
				continue;
			}
			if (d.excludeRegions != null && d.excludeRegions.contains(region))
			{
				continue;
			}
			int count = "essence".equalsIgnoreCase(d.rollsPer) ? essenceUsed : 1;
			if (count > 0)
			{
				applyRolls(trigger, count, tick, levels, rolled);
			}
		}
		return rolled;
	}

	/**
	 * Items that left the inventory this tick. Confirms object clicks waiting for that item, e.g. opening Obor's chest
	 * uses a Giant key.
	 */
	public List<SourceDefinition> handleItemsRemoved(java.util.Collection<String> itemNames, int tick, Levels levels)
	{
		List<SourceDefinition> rolled = new ArrayList<>();
		startEvent();
		for (String name : itemNames)
		{
			recentRemovals.put(key(name), tick);
		}
		recentRemovals.values().removeIf(t -> tick - t > 1);
		for (java.util.Iterator<PendingAction> it = pendingActions.iterator(); it.hasNext(); )
		{
			PendingAction p = it.next();
			String consumes = p.trigger.definition.consumes;
			if (consumes != null && tick - p.lastTick <= CONSUME_WINDOW
				&& itemNames.stream().anyMatch(consumes::equalsIgnoreCase))
			{
				applyRolls(p.trigger, 1, tick, levels, rolled);
				recentRemovals.remove(key(consumes));
				if (--p.clicks <= 0)
				{
					it.remove();
				}
				else
				{
					// The next click's item can leave on a later tick
					p.lastTick = tick;
				}
			}
		}
		return rolled;
	}

	/** Items that entered the inventory this tick. Confirms clicks waiting for a reward (gainsAny). */
	public List<SourceDefinition> handleItemsGained(java.util.Collection<String> itemNames, int tick, Levels levels)
	{
		List<SourceDefinition> rolled = new ArrayList<>();
		startEvent();
		if (pendingItemMessage != null && tick - pendingItemMessageTick <= ITEM_AFTER_MESSAGE_WINDOW)
		{
			for (CompiledTrigger t : pendingItemMessage)
			{
				if (itemNames.stream().anyMatch(n -> t.definition.requiresRecentItem.stream().anyMatch(n::equalsIgnoreCase)))
				{
					applyRolls(t, pendingItemMessageCounts.getOrDefault(t, 1), tick, levels, rolled);
					t.definition.requiresRecentItem.forEach(i -> recentGains.remove(key(i)));
					pendingItemMessage = null;
					break;
				}
			}
		}
		for (java.util.Iterator<PendingAction> it = pendingActions.iterator(); it.hasNext(); )
		{
			PendingAction p = it.next();
			List<String> rewards = p.trigger.definition.gainsAny;
			if (rewards != null && tick - p.lastTick <= GAIN_WINDOW
				&& itemNames.stream().anyMatch(n -> rewards.stream().anyMatch(n::equalsIgnoreCase)))
			{
				applyRolls(p.trigger, 1, tick, levels, rolled);
				if (--p.clicks > 0)
				{
					p.lastTick = tick;
					continue;
				}
				it.remove();
			}
		}
		return rolled;
	}

	/** Harvests that have given XP and are waiting for the patch to empty. */
	public List<PendingAction> harvestsAwaitingEmpty()
	{
		List<PendingAction> waiting = new ArrayList<>();
		for (PendingAction p : pendingActions)
		{
			if (p.xpSeen && Boolean.TRUE.equals(p.trigger.definition.whenEmptied))
			{
				waiting.add(p);
			}
		}
		return waiting;
	}

	/** The patch of a pending harvest no longer shows the crop: that was the final harvest, which rolls. */
	public List<SourceDefinition> harvestEmptied(PendingAction action, int tick, Levels levels)
	{
		List<SourceDefinition> rolled = new ArrayList<>();
		startEvent();
		if (pendingActions.remove(action))
		{
			applyRolls(action.trigger, 1, tick, levels, rolled);
		}
		return rolled;
	}

	/** Drops clicks whose XP drop never came and harvests that were abandoned. */
	public void expirePending(int tick)
	{
		pendingActions.removeIf(p -> Boolean.TRUE.equals(p.trigger.definition.whenEmptied)
			? tick - p.lastTick > HARVEST_IDLE_TIMEOUT
			: tick - p.lastTick > (p.trigger.definition.gainsAny != null ? GAIN_WINDOW
				: p.trigger.definition.consumes != null ? CONSUME_WINDOW
				: Boolean.TRUE.equals(p.trigger.definition.continuous) ? CONTINUOUS_IDLE : MENU_XP_WINDOW));
	}

	private void startEvent()
	{
		countedThisEvent.clear();
		eventItems.clear();
		eventHasRolled = false;
	}

	/**
	 * Every source the last kill or action rolled for, e.g. Slayer, Skotizo and Miscellaneous for one Warped Jelly.
	 * They are the player's current activity and go first in the panel.
	 */
	public List<String> getCurrentSources()
	{
		return new ArrayList<>(currentSources);
	}

	/** The items the last handled event rolled for, e.g. everything one Warped Jelly kill can drop. */
	public List<String> getEventItems()
	{
		return new ArrayList<>(eventItems);
	}

	/** The activities the last handled event counted, e.g. "Abyssal demon". */
	Set<String> getEventActivities()
	{
		return new HashSet<>(countedThisEvent);
	}

	/** The activities with collection log items on free-to-play worlds; nothing else rolls there. */
	static final Set<String> F2P_ACTIVITIES = new HashSet<>(Arrays.asList("Obor", "Obor's chest", "Bryophyta",
		"Bryophyta's chest", "Hill Giant", "Moss giant", "Clue Scroll (Beginner)", "Scurrius",
		// The Lava Maze, Bone Yard and Wilderness Pond giants are free-to-play (wiki: members = No)
		"Hill Giant (Wilderness)", "Moss giant (Wilderness)",
		// The Ruins of Camdozaal are free-to-play (wiki: members = No)
		"Barronite deposit", "Guppy", "Cavefish", "Tetra", "Catfish", "Mind Golem", "Flawed Golem", "Body Golem",
		// The Stronghold of Security's skull and sceptre pieces (wiki: monsters and pieces members = No)
		"Minotaur", "Flesh Crawler", "Catablepon", "Ankou (Stronghold of Security)",
		// wiki Brutus: free-to-play, "The mooleta's rarity is the same on both members' and free-to-play worlds"
		"Brutus",
		// wiki Stale baguette: "still obtainable on free-to-play worlds" (Mystery box and Sandwich lady: members = No)
		"Mystery box", "Sandwich lady"));
	/** Members' items on those tables: they can't drop on a free-to-play world. */
	static final Set<String> MEMBERS_ITEMS = new HashSet<>(Arrays.asList("Long bone", "Curved bone",
		"Giant champion scroll", "Dragon spear", "Shield left half", "Scurry", "Heron", "Imcando hammer",
		// Brutus's members' drops (wiki: members = Yes)
		"Bottomless milk bucket (empty)", "Cow slippers", "Beef"));

	/** wiki Champion's scroll (Mod Ash): "You need 32+ QP, and to be on a members' world." */
	private static final int CHAMPION_SCROLL_QUEST_POINTS = 32;

	private boolean membersWorld = true;

	/** False on a free-to-play world: only {@link #F2P_ACTIVITIES} roll there. */
	public void setMembersWorld(boolean membersWorld)
	{
		this.membersWorld = membersWorld;
	}

	private void applyRolls(CompiledTrigger trigger, int count, int tick, Levels levels,
		List<SourceDefinition> rolled)
	{
		applyRolls(trigger, count, tick, levels, rolled, Collections.emptySet());
	}

	private static Set<String> notOnly(CompiledTrigger trigger, Set<String> onlyItems, Set<String> skip)
	{
		if (onlyItems == null)
		{
			return skip;
		}
		Set<String> all = new HashSet<>(skip);
		for (String item : trigger.definition.rolls.keySet())
		{
			if (!onlyItems.contains(item))
			{
				all.add(item);
			}
		}
		return all;
	}

	/** The rolls of a trigger right now, after every {@link RollModifier} step. */
	Map<String, RollDefinition> rollsNow(TriggerDefinition d, Levels levels)
	{
		return RollModifier.rollsNow(d, levels, this::isOwned);
	}

	/** The rolls with the on-task rates, for imports of kills that were mostly on task (Hydra pieces). */
	private static Map<String, RollDefinition> withOnTask(TriggerDefinition d)
	{
		if (d.onTaskRolls == null)
		{
			return d.rolls;
		}
		Map<String, RollDefinition> rolls = new LinkedHashMap<>(d.rolls);
		rolls.putAll(d.onTaskRolls);
		return rolls;
	}

	private void applyRolls(CompiledTrigger trigger, int count, int tick, Levels levels,
		List<SourceDefinition> rolled, Set<String> skipItems)
	{
		if (!membersWorld && !F2P_ACTIVITIES.contains(trigger.label))
		{
			// Pets and members' items can't be rolled on a free-to-play world (e.g. a swordfish caught there)
			return;
		}
		if (!membersWorld)
		{
			Set<String> skip = new HashSet<>(skipItems);
			skip.addAll(MEMBERS_ITEMS);
			skipItems = skip;
		}
		Map<String, RollDefinition> rollsNow = rollsNow(trigger.definition, levels);
		if (trigger.definition.varbit != null && rollsNow.isEmpty())
		{
			// Outside the state the rates are for (e.g. a Sarcophagus that isn't in Pyramid Plunder)
			return;
		}
		// The same activity can appear in several sources (a monster in Slayer and Miscellaneous): count it once.
		// A chat trigger sharing its label with a Loot Tracker event (salvage) is the same action counted twice.
		if (!sharedWithLoot.contains(trigger) && countedThisEvent.add(trigger.label))
		{
			activityCounts.merge(trigger.label, (long) count, Long::sum);
			countsChanged = true;
		}
		if (rollsNow.isEmpty())
		{
			// A run with no chance at anything (e.g. a Barrows chest without brothers killed): it still happened,
			// so a later count doesn't import it again
			return;
		}
		for (Map.Entry<String, RollDefinition> entry : rollsNow.entrySet())
		{
			double p = probability(entry.getValue(), levels);
			if (p <= 0)
			{
				continue;
			}
			String item = entry.getKey();
			if (skipItems.contains(item) || (item.endsWith(" champion scroll")
				&& levels.questPoints() < CHAMPION_SCROLL_QUEST_POINTS))
			{
				continue;
			}
			Integer obtainedAt = lastObtainTick.get(key(item));
			if (obtainedAt != null && tick >= obtainedAt && tick - obtainedAt <= LATE_ROLL_WINDOW
				&& !lateRollUsed.contains(key(item)))
			{
				// The roll that produced the drop, reported after the drop itself
				lateRollUsed.add(key(item));
				progressFor(item).addLateRoll(count, p);
			}
			else
			{
				progressFor(item).addRolls(activityLabel(trigger, levels), count, p);
			}
			if (trigger.definition.loot != null || trigger.definition.npc != null)
			{
				lastRollFromLoot.add(key(item));
			}
			else
			{
				lastRollFromLoot.remove(key(item));
			}
			lastRollTick.put(key(item), tick);
			eventItems.add(item);
			if (petItems.contains(item))
			{
				lastPetRolled = item;
				lastPetRollTick = tick;
			}
		}
		if (!rolled.contains(trigger.source))
		{
			rolled.add(trigger.source);
		}
		if (!eventHasRolled)
		{
			currentSources.clear();
			eventHasRolled = true;
		}
		if (!currentSources.contains(trigger.source.id))
		{
			currentSources.add(trigger.source.id);
		}
		lastActivity = trigger.label;
	}

	/** Every activity name a count can be imported under (lower-case). */
	Set<String> activityNames()
	{
		return Collections.unmodifiableSet(byLabel.keySet());
	}

	/** Whether any trigger counts this NPC or Loot Tracker event name. */
	public boolean hasActivity(String name)
	{
		return !named(name).isEmpty();
	}

	/**
	 * Count names that differ from our labels: RuneLite's chat commands save "barrows chests" and "nightmare", the
	 * Loot Tracker records "Barrows", the Sepulchre's coffin count is "Hallowed Sepulchre".
	 */
	private static final Map<String, String> COUNT_ALIASES = new HashMap<>();

	static
	{
		COUNT_ALIASES.put("barrows", "barrows chest");
		COUNT_ALIASES.put("barrows chests", "barrows chest");
		COUNT_ALIASES.put("nightmare", "the nightmare");
		COUNT_ALIASES.put("hallowed sepulchre", "grand hallowed coffin");
		// The chat commands plugin's names for running totals
		COUNT_ALIASES.put("bird's egg offerings", "bird's egg offering");
		for (int floor = 1; floor <= 5; floor++)
		{
			COUNT_ALIASES.put("hallowed sepulchre floor " + floor, "floor " + floor);
		}
		// The Loot Tracker's names for the run rewards
		COUNT_ALIASES.put("fortis colosseum", "colosseum claim");
		COUNT_ALIASES.put("doom of mokhaiotl", "delve claim");
	}

	private static final String[] RAIDS = {"Chambers of Xeric", "Theatre of Blood", "Tombs of Amascut"};
	/** "Tombs of Amascut: Expert Mode", "tombs of amascut expert mode", "Chambers of Xeric Challenge Mode". */
	private static final Pattern RAID_MODE = Pattern.compile(
		"^(chambers of xeric|theatre of blood|tombs of amascut):? (?:challenge mode|cm|hard mode|hard|expert mode|expert)$",
		Pattern.CASE_INSENSITIVE);

	/**
	 * Raid counts are saved per mode (normal, Challenge/Hard/Expert, Entry); the raid's chest is one activity for
	 * the modes with uniques, so those are added up into the raid's name (Entry Mode has none, or far fewer). The Loot Tracker's own raid count already covers
	 * every mode, so callers take the highest of the two.
	 */
	public static Map<String, Long> combineRaidModes(Map<String, Long> counts)
	{
		Map<String, Long> result = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		result.putAll(counts);
		for (String raid : RAIDS)
		{
			long total = 0;
			boolean anyMode = false;
			for (Map.Entry<String, Long> e : counts.entrySet())
			{
				if (e.getKey().equalsIgnoreCase(raid))
				{
					total += e.getValue();
				}
				else if (RAID_MODE.matcher(e.getKey()).matches() && e.getKey().toLowerCase(Locale.ROOT)
					.startsWith(raid.toLowerCase(Locale.ROOT)))
				{
					total += e.getValue();
					anyMode = true;
				}
			}
			if (anyMode)
			{
				result.put(raid, total);
			}
		}
		return result;
	}

	/** The triggers an outside count name belongs to, by label or the game's own name for it. */
	private List<CompiledTrigger> named(String name)
	{
		String k = key(name);
		List<CompiledTrigger> found = byLabel.get(COUNT_ALIASES.getOrDefault(k, k));
		if (found == null)
		{
			// "The Leviathan" / "Leviathan"
			found = byLabel.get(k.startsWith("the ") ? k.substring(4) : "the " + k);
		}
		List<CompiledTrigger> result = found == null ? new ArrayList<>() : new ArrayList<>(found);
		if (result.isEmpty())
		{
			// An NPC name that isn't its label ("Hole in the wall" for the Wall beast). Not region-gated tables: a
			// Loot Tracker record doesn't say where the kills were.
			for (CompiledTrigger t : npcTriggers.getOrDefault(k, Collections.emptyList()))
			{
				if (t.definition.regions == null)
				{
					result.add(t);
				}
			}
		}
		if ("obor".equals(k) || "bryophyta".equals(k))
		{
			// wiki: the chest is opened once per kill
			result.addAll(byLabel.getOrDefault(k + "'s chest", Collections.emptyList()));
		}
		if ("fishing trawler".equals(k))
		{
			// The Heron is rolled by its own trigger for the same games
			result.addAll(byLabel.getOrDefault("fishing trawler (heron)", Collections.emptyList()));
		}
		return result;
	}

	/**
	 * Whether a death of this NPC without a loot event should still count as a kill. Not for bosses: they always drop
	 * loot, and some have several NPCs or forms per kill (Royal Titans, Kalphite Queen, Phantom Muspah) that would
	 * otherwise count as extra kills.
	 */
	public boolean countsDeathWithoutLoot(String npcName)
	{
		if (npcName == null || !npcTriggers.containsKey(key(npcName)))
		{
			return false;
		}
		String k = key(npcName);
		// Bosses always drop loot and some have several forms that each die, so they only count through loot. Ordinary
		// monsters on a boss page (e.g. jellies for Skotizo's ancient shard) still count kills without loot.
		boolean bossOnly = bossPageNpcs.contains(k) && !otherPageNpcs.contains(k);
		// Sea creatures leave a corpse that is netted up to two minutes later (wiki Boat combat): the loot report then
		// is the kill, so the death alone mustn't count it too
		return !bossNpcs.contains(k) && !bossOnly && !SEA_CREATURES.contains(k);
	}

	private static final Set<String> SEA_CREATURES = new HashSet<>(Arrays.asList("pygmy kraken", "spined kraken",
		"armoured kraken", "vampyre kraken", "veiled kraken", "great white shark", "orca", "narwhal", "dolphin",
		"butterfly ray", "eagle ray", "manta ray", "stingray", "albatross"));

	/**
	 * Bosses whose names differ from their collection log page, and bodyguards that always drop bones: a death
	 * without loot means another player got the loot (multi-combat), not a kill without a drop.
	 */
	private static final Set<String> NAMED_BOSSES = new HashSet<>(Arrays.asList(
		"dagannoth prime", "dagannoth rex", "dagannoth supreme",
		"sergeant grimspike", "sergeant steelwill", "sergeant strongstack",
		"zakl'n gritch", "tstanon karlak", "balfrug kreeyath",
		"flight kilisa", "wingman skree", "flockleader geerin",
		"starlight", "bree", "growler"));

	/** Whether the NPC is the boss a page is named after: "Zulrah", "The Leviathan", "Callisto and Artio". */
	static boolean isBossOf(String page, String npc)
	{
		String p = page.toLowerCase(Locale.ROOT);
		String n = npc.toLowerCase(Locale.ROOT);
		if (NAMED_BOSSES.contains(n))
		{
			return true;
		}
		if (p.equals(n) || p.equals("the " + n) || n.equals("the " + p))
		{
			return true;
		}
		for (String part : p.split(" and "))
		{
			if (part.trim().equals(n))
			{
				return true;
			}
		}
		return false;
	}

	/** "kill" when every roll of the item came from kills, else "roll": the noun for its counts. */
	public String rollNoun(ItemProgress p)
	{
		if (p == null || p.breakdown == null || p.breakdown.isEmpty())
		{
			return "roll";
		}
		for (String label : p.breakdown.keySet())
		{
			if (!isKillActivity(label))
			{
				return "roll";
			}
		}
		return "kill";
	}

	public boolean isKillActivity(String label)
	{
		return killLabels.contains(label);
	}

	/** Activity labels renamed in the data: old saved counts and breakdowns follow them. */
	private static final Map<String, String> RENAMED_LABELS = new HashMap<>();

	static
	{
		RENAMED_LABELS.put("Magic axe", "Magic axe (Catacombs of Kourend)");
		RENAMED_LABELS.put("Floor 5 run", "Floor 5");
		RENAMED_LABELS.put("Extra supply crate", "Supply crate (Wintertodt)");
		RENAMED_LABELS.put("Bakery stall", "Baker's stall");
		RENAMED_LABELS.put("Vegetable stall", "Veg stall");
		RENAMED_LABELS.put("Bloodwood logs", "Bloodwood tree");
	}

	static String currentLabel(String label)
	{
		return RENAMED_LABELS.getOrDefault(label, label);
	}

	public void setActivityCounts(Map<String, Long> counts)
	{
		this.activityCounts = new HashMap<>();
		if (counts != null)
		{
			counts.forEach((label, n) ->
			{
				if (label != null && n != null)
				{
					activityCounts.merge(currentLabel(label), n, Long::sum);
				}
			});
		}
	}

	/**
	 * "item|activity" -> rolls added by hand or imported. Kept apart from the streak so it survives drops and can
	 * be undone, and so imports know what was already added.
	 */
	@Getter
	private Map<String, Long> importedCounts = new HashMap<>();

	public void setImportedCounts(Map<String, Long> counts)
	{
		this.importedCounts = new HashMap<>();
		if (counts == null)
		{
			return;
		}
		// "item|label" or "item|label|dismissed": an item renamed in the data keeps its imports
		counts.forEach((k, v) ->
		{
			if (k == null || v == null)
			{
				return;
			}
			int bar = k.indexOf('|');
			String item = bar < 0 ? null : canonicalName(k.substring(0, bar));
			String rest = bar < 0 ? "" : k.substring(bar + 1);
			int bar2 = rest.indexOf('|');
			String label = bar2 < 0 ? rest : rest.substring(0, bar2);
			String suffix = bar2 < 0 ? "" : rest.substring(bar2);
			String key = bar < 0 ? k : (item == null ? k.substring(0, bar) : item) + "|" + currentLabel(label) + suffix;
			importedCounts.merge(key, v, Long::sum);
		});
	}

	/** The most rolls imported or entered for any item of this activity. */

	/** Every activity that can roll this item, for entering earlier rolls by hand. */
	/** An outfit piece's rate when it is the piece that can come next: the set's chance, not the average. */
	private static RollDefinition pieceRate(TriggerDefinition d, String item, RollDefinition roll)
	{
		if (d.pieceSets != null)
		{
			for (TriggerDefinition.PieceSet set : d.pieceSets)
			{
				double setOneIn = set.items == null ? 0 : RollModifier.setOneIn(set, d.rolls);
				if (set.items.contains(item) && setOneIn > 0)
				{
					RollDefinition r = new RollDefinition();
					r.oneIn = set.anyUnowned ? setOneIn * set.items.size() : setOneIn;
					return r;
				}
			}
		}
		return roll;
	}

	public List<ActivityOption> activitiesFor(String itemName)
	{
		String item = canonicalName(itemName);
		Map<String, ActivityOption> options = new LinkedHashMap<>();
		for (CompiledTrigger trigger : allTriggers())
		{
			RollDefinition roll = trigger.definition.rolls.get(item);
			if (roll != null)
			{
				options.putIfAbsent(trigger.label, new ActivityOption(trigger.label, pieceRate(trigger.definition, item,
					roll)));
			}
			if (trigger.definition.shoalRolls != null)
			{
				trigger.definition.shoalRolls.forEach((shoal, rolls) ->
				{
					if (rolls.get(item) != null)
					{
						String label = shoalLabel(shoal, trigger.label);
						options.putIfAbsent(label, new ActivityOption(label, rolls.get(item)));
					}
				});
			}
		}
		return new ArrayList<>(options.values());
	}

	/** Chance per roll of an activity, at the given level for skilling pets. */
	public static double probabilityAtLevel(ActivityOption option, int level)
	{
		return probabilityAtLevel(option, level, false);
	}

	/** @param maxExperience done with 200m experience in the skill (15x the pet chance) */
	public static double probabilityAtLevel(ActivityOption option, int level, boolean maxExperience)
	{
		return probability(option.roll, new Levels()
		{
			@Override
			public int level(String skill)
			{
				return level;
			}

			@Override
			public boolean hasMaxExperience(String skill)
			{
				return maxExperience;
			}
		});
	}

	/** Adds earlier rolls the player entered by hand or imported. */
	public void addEarlierRolls(String itemName, String label, long count, double p)
	{
		String item = canonicalName(itemName);
		if (item == null || count <= 0 || p <= 0)
		{
			return;
		}
		progressFor(item).addImported(label, count, p);
		importedCounts.merge(item + "|" + label, count, Long::sum);
		// Entered by hand: they count instead of as many removed before; the rest stays removed
		importedCounts.computeIfPresent(item + "|" + label + DISMISSED, (k, n) -> n > count ? n - count : null);
	}

	/**
	 * Starts an item's streak over. Its earlier rolls count as removed: the catch-up doesn't add them again, and
	 * rolls entered by hand afterwards take their place.
	 */
	public void reset(String itemName)
	{
		String item = canonicalName(itemName);
		if (item == null)
		{
			return;
		}
		progressFor(item).resetStreak();
		for (String key : new ArrayList<>(importedCounts.keySet()))
		{
			if (key.startsWith(item + "|") && !key.endsWith(DISMISSED))
			{
				importedCounts.merge(key + DISMISSED, importedCounts.remove(key), Long::sum);
			}
		}
	}

	public boolean removeEarlierRolls(String itemName, String label)
	{
		String item = canonicalName(itemName);
		if (item == null)
		{
			return false;
		}
		Long imported = importedCounts.remove(item + "|" + label);
		if (imported != null)
		{
			// The automatic catch-up must not add them again; Import... still offers them
			importedCounts.merge(item + "|" + label + DISMISSED, imported, Long::sum);
		}
		ItemProgress p = progressFor(item);
		long sinceDrop = p.removeImported(label);
		if (imported != null && imported > sinceDrop)
		{
			// Imported as lifetime only, or a drop has reset the streak since (and more were added after it): the
			// part before the drop only counts in the lifetime total
			p.lifetimeRolls = Math.max(0, p.lifetimeRolls - (imported - sinceDrop));
		}
		return sinceDrop > 0 || imported != null;
	}

	/**
	 * Works out what could be imported from outside counts (Loot Tracker records, the collection log's kill counts,
	 * kill-count messages). Only the part not already counted for that activity is offered.
	 *
	 * @param counts      activity name (NPC or Loot Tracker event name) -> lifetime count
	 * @param received    activity name -> item names the source says were already received from it
	 * @param origin      where the counts came from, for display
	 */
	public List<ImportCandidate> importCandidates(Map<String, Long> counts, Map<String, Set<String>> received,
		String origin, Levels levels)
	{
		return importCandidates(counts, received, origin, levels, false);
	}

	/**
	 * @param recent the counts are recent (the automatic catch-up of activities tracked live): rolls missed since
	 *               were done at the player's current experience, 200m included; for an Import of years of history
	 *               they weren't
	 */
	private List<ImportCandidate> importCandidates(Map<String, Long> counts, Map<String, Set<String>> received,
		String origin, Levels levels, boolean recent)
	{
		List<ImportCandidate> result = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		Levels past = new Levels()
		{
			@Override
			public int level(String skill)
			{
				return levels.level(skill);
			}

			@Override
			public boolean hasMaxExperience(String skill)
			{
				return recent && levels.hasMaxExperience(skill);
			}

			// How past runs and fights went isn't known: the player's usual ones (settings)
			@Override
			public Map<String, Double> computedChances(String model)
			{
				return levels.usualRunChances(model);
			}

			@Override
			public double contribution(String npc)
			{
				return levels.usualContribution(npc);
			}

			@Override
			public int teamSize(String npc)
			{
				return levels.usualTeamSize(npc);
			}
		};
		// Several names can lead to one activity (Barrows, Barrows chest, barrows chests): the highest count first
		List<Map.Entry<String, Long>> byCount = new ArrayList<>(counts.entrySet());
		byCount.sort((x, y) -> Long.compare(y.getValue(), x.getValue()));
		for (Map.Entry<String, Long> count : byCount)
		{
			// One count imports an item once, under its first activity (Obor's key: the kill, not also the chest)
			Set<String> offeredForCount = new HashSet<>();
			for (CompiledTrigger trigger : named(count.getKey()))
			{
				if (trigger.definition.npc == null && trigger.definition.loot == null
					&& trigger.definition.pattern == null && trigger.definition.consumes == null
					&& trigger.definition.countPattern == null)
				{
					// Clicks and XP drops have no outside count (a chest opened with a key does: one per kill), unless
					// the game prints a running total for them (shrine offerings)
					continue;
				}
				if (Boolean.TRUE.equals(trigger.definition.onePerEvent))
				{
					// The outside amount isn't a number of events (Courier tasks counts reward items)
					continue;
				}
				// Outside counts are in loot amounts (e.g. offerings); convert to rolls
				Integer per = trigger.definition.amountPerRoll;
				long external = per != null && per > 1 ? count.getValue() / per : count.getValue();
				long tracked = external - activityCounts.getOrDefault(trigger.label, 0L);
				if (tracked <= 0)
				{
					continue;
				}
				Set<String> got = received == null ? null : received.get(count.getKey());
				TriggerDefinition d = trigger.definition;
				// Outfits given a piece at a time: only the piece that can come next, at the set's chance. With part
				// of a set owned, when the current piece started rolling isn't known.
				Map<String, RollDefinition> setRates = d.pieceSets == null ? null
					: RollModifier.pieceSetRolls(d.pieceSets, withOnTask(d), past, this::isOwned);
				Set<String> setItems = new HashSet<>();
				Set<String> partlyOwnedSets = new HashSet<>();
				if (d.pieceSets != null)
				{
					for (TriggerDefinition.PieceSet set : d.pieceSets)
					{
						if (set.items == null)
						{
							continue;
						}
						setItems.addAll(set.items);
						if (set.items.stream().anyMatch(this::isOwned))
						{
							partlyOwnedSets.addAll(set.items);
						}
					}
				}
				if (d.minContribution != null && d.npc != null && past.contribution(d.npc) < d.minContribution)
				{
					// Below the minimum share there is no roll at all (wiki Yama)
					continue;
				}
				// Raids and group bosses: at the player's usual run and share; the data's typical run without them
				Map<String, RollDefinition> usual = d.computed != null || d.contributionItems != null
					|| d.teamSizeOneIn != null ? rollsNow(d, past) : Collections.emptyMap();
				for (Map.Entry<String, RollDefinition> roll : d.rolls.entrySet())
				{
					String item = roll.getKey();
					RollDefinition rate = usual.getOrDefault(item, roll.getValue());
					// A key chest reached through its boss's kill count: opening it after a kill is optional
					boolean unsure = d.pastRateUnknown
						|| (d.consumes != null && !key(trigger.label).equals(key(count.getKey())));
					if (setItems.contains(item))
					{
						rate = setRates.get(item);
						if (rate == null)
						{
							// Can't have rolled yet: an earlier piece is still missing
							continue;
						}
						// With part of a set owned the start is unknown; on-task rates (Hydra) aren't known for the past
						unsure = partlyOwnedSets.contains(item)
							|| (d.onTaskRolls != null && d.onTaskRolls.containsKey(item));
					}
					else if (d.onTaskRolls != null && d.onTaskRolls.containsKey(item) && d.importOffTask)
					{
						// Nearly all of these are done off task: the base rate (a few on-task ones aren't known)
					}
					else if (d.onTaskRolls != null && d.onTaskRolls.containsKey(item))
					{
						// Most of these kills are done on task, but past tasks aren't known
						rate = d.onTaskRolls.get(item);
						unsure = true;
					}
					// Per item: earlier rolls entered by hand for one item don't cover the others
					long missing = tracked - importedCounts.getOrDefault(item + "|" + trigger.label, 0L);
					// Before the others: an item this count already filled in isn't offered under its next activity
					if (!offeredForCount.add(item) || missing <= 0 || !seen.add(item + "|" + trigger.label))
					{
						continue;
					}
					// The Loot Tracker's names are the game's ("Trident of the seas (full)"), ours the log's
					boolean have = isOwned(item) || (got != null && got.stream().anyMatch(n -> n.equalsIgnoreCase(item)
						|| item.equals(canonicalName(n))));
					// Past rolls weren't at 200m experience (15x pet chance), whatever the player has now
					ImportCandidate candidate = new ImportCandidate(item, trigger.label, missing,
						probability(rate, past),
						// Group bosses (team kills) and kill-count scaled rates can't be known for past kills either
						have, origin, unsure || trigger.definition.computed != null
							|| (trigger.definition.contributionItems != null && trigger.definition.contributionItems.contains(item))
							|| (trigger.definition.teamSizeOneIn != null && trigger.definition.teamSizeOneIn.containsKey(item))
							|| (trigger.definition.varbitRolls != null && trigger.definition.varbitRolls.rolls != null
							&& trigger.definition.varbitRolls.rolls.containsKey(item))
							|| (trigger.definition.badLuckProtection != null
							&& trigger.definition.badLuckProtection.containsKey(item)),
						importedCounts.containsKey(item + "|" + trigger.label + DISMISSED));
					candidate.notSeenInLog = !have && !logSeen.contains(item);
					result.add(candidate);
				}
			}
		}
		return result;
	}

	/** Applies the import candidates the player ticked. Activity counts go up once per activity. */
	public void applyImports(List<ImportCandidate> chosen)
	{
		applyImports(chosen, true);
	}

	/** @param onPurpose an Import... the player ticked: rolls they removed before may come back */
	private void applyImports(List<ImportCandidate> chosen, boolean onPurpose)
	{
		for (ImportCandidate c : chosen)
		{
			if (c.alreadyHave)
			{
				// Kills since the last drop are unknown: count them as lifetime rolls only
				progressFor(c.item).lifetimeRolls += c.count;
			}
			else
			{
				progressFor(c.item).addImported(c.label, c.count, c.p);
			}
			importedCounts.merge(c.item + "|" + c.label, c.count, Long::sum);
			if (onPurpose)
			{
				importedCounts.remove(c.item + "|" + c.label + DISMISSED);
			}
		}
	}

	private List<CompiledTrigger> allTriggers()
	{
		return all;
	}



	private static int rollCount(TriggerDefinition trigger, Matcher m)
	{
		if (trigger.rollsGroup == null)
		{
			return 1;
		}
		try
		{
			return Math.max(0, Integer.parseInt(m.group(trigger.rollsGroup).replace(",", "")));
		}
		catch (RuntimeException e)
		{
			return 1;
		}
	}

	static double probability(RollDefinition roll, Levels levels)
	{
		if (roll.oneIn != null)
		{
			double p = roll.oneIn > 0 ? 1.0 / roll.oneIn : 0;
			// A fixed-rate pet with a skill (Phoenix, Quetzin): 15x at 200m experience too (wiki "Pet")
			if (roll.skill != null && levels.hasMaxExperience(roll.skill))
			{
				p *= MAX_XP_MULTIPLIER;
			}
			return Math.min(1, p);
		}
		if (roll.base != null)
		{
			int level = Math.min(99, Math.max(1, levels.level(roll.skill)));
			double p = 1.0 / Math.max(1, roll.base - level * 25);
			if (levels.hasMaxExperience(roll.skill))
			{
				p *= MAX_XP_MULTIPLIER;
			}
			return Math.min(1, p);
		}
		return 0;
	}

	/** The pet that was rolled most recently, if it was within {@code window} ticks. */
	public boolean isPet(String itemName)
	{
		String item = canonicalName(itemName);
		return item != null && petItems.contains(item);
	}

	public String recentPet(int tick, int window)
	{
		return lastPetRolled != null && tick - lastPetRollTick <= window ? lastPetRolled : null;
	}

	/** Every pet rolled within the window, most recent first (one action can roll two pets: Heron and Soup). */
	public List<String> recentPets(int tick, int window)
	{
		List<String> pets = new ArrayList<>();
		for (String pet : petItems)
		{
			Integer t = lastRollTick.get(key(pet));
			if (t != null && tick - t <= window)
			{
				pets.add(pet);
			}
		}
		pets.sort((a, b) -> Integer.compare(lastRollTick.get(key(b)), lastRollTick.get(key(a))));
		return pets;
	}

	/**
	 * Like {@link #rolledRecently}, but only for rolls from chat messages, clicks or XP drops (skilling). Drops from
	 * kills and Loot Tracker events are read from their loot instead, because an item showing up in the inventory
	 * later (e.g. a clue reward from an earlier casket) would otherwise count as a new drop.
	 */
	public boolean rolledRecentlyBySkilling(String item, int tick, int window)
	{
		String name = canonicalName(item);
		return name != null && !lastRollFromLoot.contains(key(name)) && rolledRecently(name, tick, window);
	}

	public boolean rolledRecently(String item, int tick, int window)
	{
		Integer last = lastRollTick.get(key(item));
		return last != null && tick - last <= window;
	}

	/**
	 * Records a drop. Several signals (collection log message, pet message, inventory) can report the same drop, so
	 * repeats within {@code dedupeWindow} ticks are ignored.
	 *
	 * @return the progress before the reset, or null if this was a duplicate signal or the item is not tracked
	 */
	/** Whether a drop of the item was recorded in the last {@code window} ticks. */
	public boolean obtainedWithin(String itemName, int tick, int window)
	{
		String item = canonicalName(itemName);
		Integer last = item == null ? null : lastObtainTick.get(key(item));
		return last != null && tick - last <= window;
	}

	public ItemProgress recordObtained(String itemName, int tick, int dedupeWindow)
	{
		return recordObtained(itemName, tick, dedupeWindow, false);
	}

	/**
	 * @param fromLoot the drop was read from a kill's or Loot Tracker event's items: two such stacks are two copies
	 *                 (e.g. two kills of a barrage), while a message about the same drop is not
	 */
	public ItemProgress recordObtained(String itemName, int tick, int dedupeWindow, boolean fromLoot)
	{
		String item = canonicalName(itemName);
		if (item == null)
		{
			return null;
		}
		Integer last = lastObtainTick.get(key(item));
		boolean anotherCopy = fromLoot && lastObtainFromLoot.contains(key(item));
		if (last != null && tick - last <= dedupeWindow && !anotherCopy)
		{
			if (fromLoot)
			{
				// The message came first; this is its loot. A further loot copy is another drop.
				lastObtainFromLoot.add(key(item));
			}
			return null;
		}
		lastObtainTick.put(key(item), tick);
		if (fromLoot)
		{
			lastObtainFromLoot.add(key(item));
		}
		else
		{
			lastObtainFromLoot.remove(key(item));
		}
		// A roll can come in just before (normal) or just after (late) the drop signal: allow one late roll
		boolean rolledJustBefore = lastRollTick.containsKey(key(item)) && tick - lastRollTick.get(key(item)) <= 1;
		if (rolledJustBefore)
		{
			lateRollUsed.add(key(item));
		}
		else
		{
			lateRollUsed.remove(key(item));
		}

		ItemProgress itemProgress = progressFor(item);
		ItemProgress before = new ItemProgress();
		before.rolls = itemProgress.rolls;
		before.expected = itemProgress.expected;
		before.logNone = itemProgress.logNone;
		before.hitsPerDrop = itemProgress.hitsPerDrop;
		// For the chat line's noun ("kills" when every roll was a kill)
		before.breakdown = new LinkedHashMap<>(itemProgress.breakdown);
		itemProgress.markObtained(System.currentTimeMillis());
		owned.add(item);
		// Owned is only known from the log or a drop: a drop counts as seen
		logSeen.add(item);
		return before;
	}

	/**
	 * Rolls of one activity it takes to get every missing item of a source, for "~8,600 kills to finish". Only when
	 * one activity can roll all of them (Vorkath, not the Slayer page's many monsters); of several, the one done most.
	 * Each item's chance is the player's own average at that activity when they have rolls there (Slayer task, ring
	 * of wealth...), otherwise the data's rate.
	 *
	 * @return null when nothing is missing, or no single activity can roll everything missing
	 */
	public PageFinish finishEstimate(SourceDefinition source, Set<String> owned, Map<String, ItemProgress> progress)
	{
		List<String> missing = new ArrayList<>();
		for (String item : itemsOf(source))
		{
			if (!owned.contains(item))
			{
				missing.add(item);
			}
		}
		if (missing.isEmpty())
		{
			return null;
		}
		PageFinish best = null;
		long bestDone = -1;
		for (CompiledTrigger t : allTriggers())
		{
			if (t.source != source || t.definition.computed != null || !t.definition.rolls.keySet().containsAll(missing))
			{
				continue;
			}
			double[] perRoll = new double[missing.size()];
			int[] hits = new int[missing.size()];
			// Successes of its hidden roll an item has had on average (Desert Treasure II vestiges)
			double[] had = new double[missing.size()];
			boolean usable = true;
			// A set given a piece at a time is one roll that has to succeed once per missing piece
			List<String> single = new ArrayList<>(missing);
			int n = 0;
			if (t.definition.pieceSets != null)
			{
				for (TriggerDefinition.PieceSet set : t.definition.pieceSets)
				{
					double setOneIn = set.items == null ? 0 : RollModifier.setOneIn(set, t.definition.rolls);
					if (setOneIn > 0 && !Collections.disjoint(single, set.items))
					{
						int before = single.size();
						single.removeAll(set.items);
						hits[n] = before - single.size();
						perRoll[n++] = Math.min(1, 1 / setOneIn);
					}
				}
			}
			for (int j = 0; j < single.size() && usable; j++)
			{
				int i = n++;
				String item = single.get(j);
				hits[i] = hitsPerDrop.getOrDefault(item, 1);
				ItemProgress p = progress.get(item);
				ActivityProgress a = p == null ? null : p.breakdown().get(t.label);
				RollDefinition roll = t.definition.rolls.get(item);
				double chance;
				if (a != null && a.rolls > 0 && a.expected > 0)
				{
					chance = a.expected / a.rolls;
				}
				else if (roll.oneIn != null && roll.oneIn > 0)
				{
					chance = 1.0 / roll.oneIn;
				}
				else
				{
					// A skilling pet's chance depends on the level: only known once rolled
					usable = false;
					continue;
				}
				// An item made of several hidden successes: its expected drops are per drop, the hidden roll is more likely
				perRoll[i] = Math.min(1, chance * hits[i]);
				had[i] = hits[i] > 1 && p != null ? p.expected * hits[i] : 0;
			}
			long done = activityCounts.getOrDefault(t.label, 0L);
			if (!usable || done <= bestDone)
			{
				continue;
			}
			double[] estimate = PageFinish.estimate(Arrays.copyOf(perRoll, n), Arrays.copyOf(hits, n), Arrays.copyOf(had, n));
			if (estimate != null)
			{
				best = new PageFinish(t.label, isKillActivity(t.label), estimate[0], estimate[1]);
				bestDone = done;
			}
		}
		return best;
	}

	public List<String> itemsOf(SourceDefinition source)
	{
		Set<String> items = new java.util.LinkedHashSet<>(source.items);
		for (TriggerDefinition trigger : source.triggers)
		{
			items.addAll(trigger.rolls.keySet());
		}
		return Collections.unmodifiableList(new ArrayList<>(items));
	}

	private static String key(String name)
	{
		return name.toLowerCase(Locale.ROOT).trim();
	}
}
