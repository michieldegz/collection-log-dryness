package com.skillingdryness;

import com.skillingdryness.data.SourceDefinition;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Value;

/**
 * What the side panel shows: source → item → activity. Built on the client thread from a snapshot, rendered on
 * the Swing thread, and kept free of Swing so it can be unit tested.
 */
final class PanelModel
{
	private PanelModel()
	{
	}

	/** Drops more common than 1 in this don't count for how dry a page is, nor for the driest items. */
	static final int RARE_ONE_IN = 50;

	static boolean isRare(ItemProgress p)
	{
		return p != null && p.rolls > 0 && Math.round(p.averageOneIn()) >= RARE_ONE_IN;
	}

	@Value
	static class ActivityNode
	{
		String label;
		ActivityProgress progress;
		boolean kills;
	}

	@Value
	static class ItemNode
	{
		String id;
		String name;
		ItemProgress progress;
		boolean kills;
		/** Already in the collection log (only shown when "hide items you have" is off). */
		boolean owned;
		/** Only filled when there are 2 or more activities; with one, the item line says it all. */
		List<ActivityNode> activities;
		/** Every activity that can roll it (e.g. only adept, expert and master loot sacks). */
		List<String> rolledBy;
	}

	/** How much of a page (or group) is in the collection log, like the log's own "3/10". */
	@Value
	static class Completion
	{
		int obtained;
		int total;
		/** Every item's slot has been seen in the collection log (or the item was received): the count is exact. */
		boolean known;

		static Completion of(java.util.Collection<String> items, Set<String> owned, Set<String> logSeen)
		{
			int obtained = 0;
			boolean known = true;
			for (String item : items)
			{
				if (owned.contains(item))
				{
					obtained++;
				}
				else if (!logSeen.contains(item))
				{
					known = false;
				}
			}
			return new Completion(obtained, items.size(), known);
		}
	}

	@Value
	static class SourceNode
	{
		String id;
		String name;
		List<ItemNode> items;
		/** Of its rare items ({@link #isRare}): a very common drop you miss doesn't make a page dry. */
		double highestChance;
		/** How many of its rare items are past their drop rate. */
		int dry;
		Completion completion;
		/** Rolls to get everything still missing; null when unknown (page not seen, or several activities). */
		PageFinish finish;
	}

	/** Top level, like the collection log's tabs: Bosses, Clues, Minigames, ... */
	@Value
	static class GroupNode
	{
		String id;
		String name;
		List<SourceNode> sources;
		double highestChance;
		/** Over every item of the group's sources, shown or not, each item once. */
		Completion completion;

		int itemCount()
		{
			return sources.stream().mapToInt(s -> s.getItems().size()).sum();
		}
	}

	/** Category in sources.json -> group name, in the collection log's tab order. */
	private static final String[][] GROUPS = {
		{"Boss", "Bosses"}, {"Clue", "Clues"}, {"Minigame", "Minigames"}, {"Skilling", "Skilling"},
		{"Slayer", "Slayer"}, {"Sailing", "Sailing"}, {"Other", "Other"},
	};

	static String groupName(String category)
	{
		for (String[] g : GROUPS)
		{
			if (g[0].equalsIgnoreCase(category))
			{
				return g[1];
			}
		}
		return "Other";
	}

	/**
	 * Groups sources by category. The group with the current source comes first, then the driest; sources inside
	 * keep the order from {@link #build}.
	 */
	/**
	 * Rank for ordering: 0 = part of the current activity, on a specific page (a boss, Slayer, a skill...);
	 * 1 = part of the current activity but on the catch-all Miscellaneous/Other pages; 2 = not current.
	 */
	static int rank(boolean current, String category)
	{
		if (!current)
		{
			return 2;
		}
		return "Other".equals(groupName(category)) ? 1 : 0;
	}

	static List<GroupNode> group(DrynessTracker tracker, List<SourceNode> sources, List<String> currentSources)
	{
		return group(tracker, sources, currentSources, tracker.getOwned());
	}

	static List<GroupNode> group(DrynessTracker tracker, List<SourceNode> sources, List<String> currentSources,
		Set<String> owned)
	{
		Map<String, String> categoryOf = new java.util.HashMap<>();
		for (SourceDefinition s : tracker.getSources())
		{
			categoryOf.put(s.id, groupName(s.category));
		}
		Map<String, List<SourceNode>> byGroup = new java.util.LinkedHashMap<>();
		for (String[] g : GROUPS)
		{
			byGroup.put(g[1], new ArrayList<>());
		}
		for (SourceNode source : sources)
		{
			byGroup.get(categoryOf.getOrDefault(source.getId(), "Other")).add(source);
		}
		List<GroupNode> result = new ArrayList<>();
		Set<String> currentGroups = new java.util.HashSet<>();
		for (String id : currentSources)
		{
			currentGroups.add(categoryOf.get(id));
		}
		Map<String, Set<String>> groupItems = new java.util.HashMap<>();
		for (SourceDefinition s : tracker.getSources())
		{
			groupItems.computeIfAbsent(groupName(s.category), g -> new java.util.LinkedHashSet<>())
				.addAll(tracker.itemsOf(s));
		}
		for (Map.Entry<String, List<SourceNode>> e : byGroup.entrySet())
		{
			if (!e.getValue().isEmpty())
			{
				double highest = e.getValue().stream().mapToDouble(SourceNode::getHighestChance).max().orElse(0);
				result.add(new GroupNode("group:" + e.getKey(), e.getKey(), e.getValue(), highest,
					Completion.of(groupItems.getOrDefault(e.getKey(), Collections.emptySet()), owned,
						tracker.getLogSeen())));
			}
		}
		// Groups of the current activity first (Other last among them), then driest first
		result.sort(Comparator
			.comparingInt((GroupNode g) -> !currentGroups.contains(g.getName()) ? 2
				: "Other".equals(g.getName()) ? 1 : 0)
			.thenComparing(g -> -g.getHighestChance()));
		return result;
	}

	static List<SourceNode> build(DrynessTracker tracker, Map<String, ItemProgress> progress, Set<String> owned,
		boolean showUnrolled, boolean hideOwned)
	{
		return build(tracker, progress, owned, showUnrolled, hideOwned, tracker.getCurrentSources(),
			tracker.getLastActivity());
	}

	/**
	 * @param currentSources  ids of the sources the last kill or action rolled for, shown first
	 * @param currentActivity label of the activity rolled most recently, shown first within its item (may be null)
	 */
	static List<SourceNode> build(DrynessTracker tracker, Map<String, ItemProgress> progress, Set<String> owned,
		boolean showUnrolled, boolean hideOwned, List<String> currentSources, String currentActivity)
	{
		Map<String, String> categories = new java.util.HashMap<>();
		for (SourceDefinition s : tracker.getSources())
		{
			categories.put(s.id, s.category);
		}
		List<SourceNode> result = new ArrayList<>();
		for (SourceDefinition source : tracker.getSources())
		{
			List<ItemNode> items = new ArrayList<>();
			double highest = 0;
			int dry = 0;
			for (String item : tracker.itemsOf(source))
			{
				ItemProgress p = progress.get(item);
				if (hideOwned && owned.contains(item))
				{
					continue;
				}
				if (!showUnrolled && (p == null || p.lifetimeRolls == 0))
				{
					continue;
				}
				if ((p == null || p.lifetimeRolls == 0) && !tracker.canRoll(item))
				{
					// Listed on its page but nothing rolls it (bought, guaranteed)
					continue;
				}
				List<ActivityNode> activities = new ArrayList<>();
				boolean allKills = p != null && p.rolls > 0;
				if (p != null)
				{
					for (Map.Entry<String, ActivityProgress> e : p.breakdownForDisplay().entrySet())
					{
						boolean kills = tracker.isKillActivity(e.getKey());
						allKills &= kills;
						activities.add(new ActivityNode(e.getKey(), e.getValue(), kills));
					}
					activities.sort(Comparator
						.comparing((ActivityNode a) -> !a.getLabel().equals(currentActivity))
						.thenComparing(a -> -a.getProgress().chanceToHaveByNow()));
					if (!owned.contains(item) && isRare(p) && Double.isFinite(p.chanceToHaveByNow()))
					{
						highest = Math.max(highest, p.chanceToHaveByNow());
						dry += p.chanceToHaveByNow() >= Format.DROP_RATE_CHANCE ? 1 : 0;
					}
				}
				items.add(new ItemNode(nodeId(source, item), item, p, allKills, owned.contains(item),
					activities.size() >= 2 ? activities : Collections.emptyList(), tracker.rolledBy(item)));
			}
			if (!items.isEmpty())
			{
				items.sort(Comparator.comparing((ItemNode i) -> -chance(i.getProgress())));
				Completion completion = Completion.of(tracker.itemsOf(source), owned, tracker.getLogSeen());
				// Only once the page has been seen: otherwise items already owned would count as missing
				PageFinish finish = completion.isKnown() ? tracker.finishEstimate(source, owned, progress) : null;
				result.add(new SourceNode(source.id, source.name, items, highest, dry, completion, finish));
			}
		}
		// Current activity first, then driest first. The sort is stable, so ties keep the data order.
		// The current activity's sources first, specific pages before Miscellaneous; then driest first
		result.sort(Comparator
			.comparingInt((SourceNode n) -> rank(currentSources.contains(n.getId()), categories.get(n.getId())))
			.thenComparing(n -> -n.getHighestChance()));
		return result;
	}

	private static double chance(ItemProgress p)
	{
		return p == null ? 0 : p.chanceToHaveByNow();
	}

	static String nodeId(SourceDefinition source, String item)
	{
		return source.id + "/" + item;
	}
}
