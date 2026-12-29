package com.skillingdryness;

import com.google.gson.Gson;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.client.chat.ChatColorType;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;

/**
 * Lifetime counts from the game and RuneLite (kill counts, lap counts, Loot Tracker records) and the rolls they fill in
 * that the plugin didn't see: before it was installed, on mobile, or a kill whose loot went unseen.
 */
@Slf4j
class CountCatchUp
{
	private static final String LOOT_TRACKER_GROUP = "loottracker";
	private static final String CORE_KILLCOUNT_GROUP = ProgressStore.CORE_KILLCOUNT_GROUP;

	/** Loot Tracker raid records -> RuneLite's saved Entry Mode count, which they include. */
	private static final Map<String, String> ENTRY_MODE_COUNTS = new HashMap<>();

	static
	{
		ENTRY_MODE_COUNTS.put("Theatre of Blood", "theatre of blood entry mode");
		ENTRY_MODE_COUNTS.put("Tombs of Amascut", "tombs of amascut entry mode");
	}

	private final ConfigManager configManager;
	private final Gson gson;
	private final ChatMessageManager chatMessageManager;
	private final SkillingDrynessConfig config;

	/** The unseen-items count the login hint last showed (-1: not shown yet this run). */
	private long unseenHinted = -1;
	/** Counts already explained this session. */
	private final Set<String> explainedCounts = new HashSet<>();

	@Inject
	CountCatchUp(ConfigManager configManager, Gson gson, ChatMessageManager chatMessageManager,
		SkillingDrynessConfig config)
	{
		this.configManager = configManager;
		this.gson = gson;
		this.chatMessageManager = chatMessageManager;
		this.config = config;
	}

	/** Another account: its login hint is shown again. */
	void newAccount()
	{
		unseenHinted = -1;
	}

	/**
	 * After logging in: the kill and lap counts RuneLite's chat commands plugin saved for this account (it keeps the
	 * last count it saw of every boss and course), plus the counts this plugin saw, fill in missed rolls.
	 *
	 * @return whether rolls were added
	 */
	boolean catchUpFromSavedCounts(DrynessTracker tracker, DrynessTracker.Levels levels, RunTracker runTracker,
		Map<String, Long> gameCounts, boolean loadFailed, boolean tracksThisWorld)
	{
		if (loadFailed)
		{
			// Without the saved counts, catching up would count everything again
			console("Collection Log Dryness: some saved kill counts couldn't be read and were kept as a backup. "
				+ "Missed rolls aren't filled in from game counts and Import... is off, so nothing is counted twice; "
				+ "right-click an item and use Add earlier rolls... instead.");
			return false;
		}
		if (!tracksThisWorld)
		{
			return false;
		}
		if ("false".equals(configManager.getConfiguration("runelite", "loottrackerplugin")))
		{
			// Chests, caskets, crates, reward pools and pickpockets are counted from its events
			console("Collection Log Dryness: turn on RuneLite's Loot Tracker plugin, or clue "
				+ "caskets, chests, raids and reward pools won't be counted.");
		}
		if (!config.catchUpFromCounts())
		{
			return false;
		}
		long unseen = tracker.getProgress().entrySet().stream()
			.filter(e -> e.getValue().rolls > 0 && !tracker.getLogSeen().contains(e.getKey()))
			.count();
		// Once per client run, and again only when more items wait to be seen
		if ((tracker.getLogSeen().isEmpty() || unseen > 0) && unseen > unseenHinted)
		{
			unseenHinted = unseen;
			console("Collection Log Dryness: open each collection log page you're working on once "
				+ "(bosses, Slayer, clues...)" + (unseen > 0 ? ": " + unseen + " items with rolls haven't been seen yet" : "")
				+ ". Then items you already have are hidden, and earlier kills can be added for the others.");
		}
		Map<String, Long> counts = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		readCoreKillCounts(counts, tracker, runTracker);
		gameCounts.forEach((name, n) -> counts.merge(name, n, Math::max));
		long total = 0;
		for (Map.Entry<String, Long> e : counts.entrySet())
		{
			total += tracker.catchUp(e.getKey(), e.getValue(), 0, levels).stream()
				.mapToLong(DrynessTracker.ImportCandidate::getCount).max().orElse(0);
		}
		if (total <= 0)
		{
			return false;
		}
		console(new ChatMessageBuilder().append(ChatColorType.NORMAL)
			.append("Collection Log Dryness: added " + Format.count(total, "earlier roll")
				+ " from your saved kill and lap counts (right-click an item to remove them).").build());
		return true;
	}

	/** Kill and lap counts saved by RuneLite's chat commands plugin ("killcount" group, lower-case names). */
	void readCoreKillCounts(Map<String, Long> counts, DrynessTracker tracker, RunTracker runTracker)
	{
		String profile = configManager.getRSProfileKey();
		if (profile == null)
		{
			return;
		}
		Map<String, Long> saved = new HashMap<>();
		for (String key : configManager.getRSProfileConfigurationKeys(CORE_KILLCOUNT_GROUP, profile, ""))
		{
			String value = configManager.getRSProfileConfiguration(CORE_KILLCOUNT_GROUP, key);
			try
			{
				if (value != null)
				{
					saved.put(key, Long.parseLong(value.trim()));
				}
			}
			catch (NumberFormatException e)
			{
				log.debug("Unreadable kill count {}={}", key, value);
			}
		}
		// Raid modes are saved separately ("tombs of amascut expert mode"): one chest activity for all of them
		// RuneLite saves "guardians of the rift" from "Amount of Rifts you have closed": not the reward searches
		saved.remove("guardians of the rift");
		// "doom of mokhaiotl" is the deepest delve level reached (DOM_LEVEL_HIGHSCORES): not a number of claims
		saved.remove("doom of mokhaiotl");
		// The thread and jewel protection counts every ToA mode together
		runTracker.seedToaCounts(saved);
		DrynessTracker.combineRaidModes(saved).forEach((key, n) ->
		{
			if (tracker.hasActivity(key))
			{
				counts.merge(key, n, Math::max);
			}
		});
	}

	/**
	 * Adds rolls a game count has that the tracker doesn't: done before installing the plugin, or on mobile.
	 *
	 * @param fromChat a kill count can arrive before the kill's loot, so one roll is left for it to fill
	 * @return whether rolls were added
	 */
	boolean catchUp(String name, long count, boolean fromChat, boolean loadFailed, DrynessTracker tracker,
		DrynessTracker.Levels levels)
	{
		// Without the saved counts, every kill the game counts would be added again
		if (loadFailed || !config.catchUpFromCounts())
		{
			return false;
		}
		long slack = fromChat && !tracker.countedByItsMessage(name) ? 1 : 0;
		List<DrynessTracker.ImportCandidate> added = tracker.catchUp(name, count, slack, levels);
		if (added.isEmpty())
		{
			explainSkippedCount(name, count, tracker);
			return false;
		}
		long rolls = added.stream().mapToLong(DrynessTracker.ImportCandidate::getCount).max().orElse(0);
		if (rolls >= 10)
		{
			// Fewer: a kill or two whose loot wasn't seen (e.g. a team kill), filled in quietly
			console(new ChatMessageBuilder().append(ChatColorType.NORMAL)
				.append("Collection Log Dryness: added " + Format.count(rolls, "earlier roll") + " for ")
				.append(ChatColorType.HIGHLIGHT).append(name).append(ChatColorType.NORMAL)
				.append(" from your count (right-click an item to remove them).").build());
		}
		return true;
	}

	/** Counts that can't fill in earlier rolls, explained once per session so they don't look ignored. */
	private void explainSkippedCount(String name, long count, DrynessTracker tracker)
	{
		String text = null;
		if ("rumours".equalsIgnoreCase(name))
		{
			text = "Hunter Guild: rolls count per loot sack opened (adept and up for the outfit, expert and master "
				+ "for Quetzin). Rumours from before you installed aren't filled in: their sack tiers aren't known.";
		}
		else if (SkillingDrynessPlugin.RUN_EVENTS.containsKey(name))
		{
			Long tracked = tracker.getActivityCounts().get(name);
			long earlier = count - (tracked == null ? 0 : tracked);
			if (earlier >= 10)
			{
				text = name + ": " + Format.count(earlier, "earlier completion") + " weren't added, because their "
					+ "chance depends on the run (points, team). Import... adds them at a typical rate.";
			}
		}
		if (text != null && explainedCounts.add(name.toLowerCase(Locale.ROOT)))
		{
			console("Collection Log Dryness: " + text);
		}
	}

	/** Reads every Loot Tracker record of the current account: kills/openings and which items they gave. */
	void readLootTracker(Map<String, Long> counts, Map<String, Set<String>> received, List<String> skipped,
		DrynessTracker tracker, IntFunction<String> itemName)
	{
		String profile = configManager.getRSProfileKey();
		if (profile == null)
		{
			return;
		}
		for (String key : configManager.getRSProfileConfigurationKeys(LOOT_TRACKER_GROUP, profile, "drops_"))
		{
			String json = configManager.getConfiguration(LOOT_TRACKER_GROUP, profile, key);
			LootTrackerRecord record;
			try
			{
				record = json == null ? null : gson.fromJson(json, LootTrackerRecord.class);
			}
			catch (RuntimeException e)
			{
				log.debug("Unreadable loot tracker record {}", key, e);
				continue;
			}
			if (record == null || record.name == null || record.kills <= 0)
			{
				continue;
			}
			if (!tracker.hasActivity(record.name))
			{
				skipped.add(record.name);
				continue;
			}
			long kills = record.kills;
			String entry = ENTRY_MODE_COUNTS.get(record.name);
			if (entry != null)
			{
				// The Loot Tracker's one count includes Entry Mode, which has no uniques (RuneLite saves its own count)
				String saved = configManager.getRSProfileConfiguration(CORE_KILLCOUNT_GROUP, entry);
				try
				{
					kills -= saved == null ? 0 : Long.parseLong(saved.trim());
				}
				catch (NumberFormatException e)
				{
					log.debug("Unreadable kill count {}={}", entry, saved);
				}
			}
			// Seed packs: the Loot Tracker counts every Take, up to 10 per pack
			if (!SkillingDrynessPlugin.REWARD_SEARCH_EVENTS.contains(record.name)
				&& !SeedPacks.EVENT.equals(record.name) && kills > 0)
			{
				// A Big-search is one Loot Tracker event for 5 rewards: those counts come from the collection log
				// headers ("Rewards claimed", "Reward permits claimed", "Rifts searches") instead
				counts.merge(record.name, kills, Math::max);
			}
			Set<String> items = received.computeIfAbsent(record.name, k -> new HashSet<>());
			if (record.drops != null)
			{
				for (int i = 0; i + 1 < record.drops.length; i += 2)
				{
					items.add(itemName.apply(record.drops[i]));
				}
			}
		}
	}

	private void console(String message)
	{
		chatMessageManager.queue(QueuedMessage.builder()
			.type(ChatMessageType.CONSOLE)
			.runeLiteFormattedMessage(message)
			.build());
	}
}
