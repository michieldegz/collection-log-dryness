package com.skillingdryness;

import com.skillingdryness.data.SourceDefinition;
import com.skillingdryness.data.TriggerDefinition;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.Value;

/**
 * The side panel from top to bottom: what the player is doing now, their driest items from anywhere, and the pages they
 * have done. Built on the client thread, free of Swing like {@link PanelModel}.
 */
@Value
class PanelOverview
{
	static final int DRIEST = 5;
	/** A page with more activities of its own than this is a list of unrelated ones (Slayer, Fishing). */
	private static final int ONE_ACTIVITY_PAGE = 3;
	static final int NEXT = 100;

	/** The page's boss under another name than the page's. */
	private static final Set<String> OTHER_PAGE_BOSSES = new HashSet<>(Arrays.asList("branda the fire queen",
		"eldric the ice king", "phosani's nightmare", "demonic brutus"));

	@Value
	static class Now
	{
		/** The page ("Vorkath"), or the monster or action on a page of many ("Gargoyle"). */
		String title;
		/** The page, when the title isn't it; else null. */
		String page;
		/** "640 kills", or null when a sum would say nothing. */
		String count;
		/** What was rolled for on this page and is still shown, driest first; owned and very common items last. */
		List<PanelModel.ItemNode> items;
		boolean kills;
		/** The chance of at least one missing item in the next {@link #NEXT} rolls; negative when not known. */
		double nextAny;
		PageFinish finish;
	}

	@Value
	static class DryItem
	{
		PanelModel.ItemNode item;
		String page;
	}

	/** Null before the first roll of the session, or when everything it rolls for is hidden. */
	Now now;
	List<DryItem> driest;
	List<PanelModel.GroupNode> groups;

	/** @param allPages also list pages the player never did ("List items you haven't tried for yet") */
	static PanelOverview of(DrynessTracker tracker, List<PanelModel.GroupNode> groups, CurrentActivity current,
		boolean allPages)
	{
		Builder b = new Builder(tracker);
		List<PanelModel.GroupNode> done = allPages ? groups : b.done(groups);
		return new PanelOverview(b.now(groups, current), b.driest(done), done);
	}

	/** An activity of the page itself: any chest, lap or skill, and on a boss page only that boss's kills. */
	static boolean isOwn(SourceDefinition page, TriggerDefinition t)
	{
		return t.npc == null || !"Boss".equals(page.category) || DrynessTracker.isBossOf(page.name, t.npc)
			|| OTHER_PAGE_BOSSES.contains(t.npc.toLowerCase(Locale.ROOT));
	}

	/**
	 * How well a page says what the player does when they do these activities, best first: the page of the activity
	 * itself (Vorkath, Fishing), Slayer, another list of monsters, Miscellaneous, and last a boss page that only shares
	 * the item (the data has abyssal demons on the Abyssal Sire's page).
	 */
	private static int pageRank(SourceDefinition page, Set<String> activities)
	{
		if ("Miscellaneous".equals(page.name))
		{
			return 3;
		}
		if ("Slayer".equals(page.category))
		{
			return 1;
		}
		boolean own = page.triggers.stream().anyMatch(t -> activities.contains(DrynessTracker.labelOf(t)) && isOwn(page, t));
		return !own ? 4 : "Other".equals(page.category) ? 2 : 0;
	}

	private static final class Builder
	{
		private final DrynessTracker tracker;
		private final Map<String, SourceDefinition> definitions = new HashMap<>();
		/** Activity -> how often it was done, counted live or added from before. */
		private final Map<String, Long> counts;

		Builder(DrynessTracker tracker)
		{
			this.tracker = tracker;
			tracker.getSources().forEach(s -> definitions.put(s.id, s));
			counts = tracker.lifetimeCounts();
		}

		private long count(String label)
		{
			return counts.getOrDefault(label, 0L);
		}

		/** The page's own activities, in the data's order. */
		private Set<String> ownLabels(SourceDefinition page)
		{
			Set<String> own = new LinkedHashSet<>();
			page.triggers.stream().filter(t -> isOwn(page, t)).forEach(t -> own.add(DrynessTracker.labelOf(t)));
			return own;
		}

		/** The rare items with the highest %, each once, on the page where the player rolls for them. */
		List<DryItem> driest(List<PanelModel.GroupNode> groups)
		{
			Map<String, DryItem> unique = new LinkedHashMap<>();
			Map<String, Integer> ranks = new HashMap<>();
			for (PanelModel.GroupNode g : groups)
			{
				for (PanelModel.SourceNode s : g.getSources())
				{
					for (PanelModel.ItemNode i : s.getItems())
					{
						if (i.isOwned() || !PanelModel.isRare(i.getProgress()))
						{
							continue;
						}
						int rank = pageRank(definitions.get(s.getId()), i.getProgress().breakdown().keySet());
						if (rank < ranks.getOrDefault(i.getName(), Integer.MAX_VALUE))
						{
							ranks.put(i.getName(), rank);
							unique.put(i.getName(), new DryItem(i, s.getName()));
						}
					}
				}
			}
			return unique.values().stream()
				.sorted(Comparator.comparingDouble(d -> -d.getItem().getProgress().chanceToHaveByNow()))
				.limit(DRIEST).collect(Collectors.toList());
		}

		/** Whether the player did the page itself, not just something else that shares an item with it. */
		private boolean isDone(PanelModel.SourceNode node)
		{
			SourceDefinition page = definitions.get(node.getId());
			if ("Slayer".equals(page.category) || "Miscellaneous".equals(page.name))
			{
				// Lists of what all kinds of monsters drop: anything with rolls belongs there
				return true;
			}
			Set<String> own = ownLabels(page);
			if (own.isEmpty())
			{
				page.triggers.forEach(t -> own.add(DrynessTracker.labelOf(t)));
			}
			return own.stream().anyMatch(l -> count(l) > 0);
		}

		/**
		 * Without the pages the player never did: whip rolls from abyssal demons don't make the Abyssal Sire dry. An
		 * item that is on no other page keeps its page, so nothing with rolls disappears.
		 */
		List<PanelModel.GroupNode> done(List<PanelModel.GroupNode> groups)
		{
			Set<String> onDonePages = new HashSet<>();
			Set<String> donePages = new HashSet<>();
			for (PanelModel.GroupNode g : groups)
			{
				for (PanelModel.SourceNode s : g.getSources())
				{
					if (isDone(s))
					{
						donePages.add(s.getId());
						s.getItems().forEach(i -> onDonePages.add(i.getName()));
					}
				}
			}
			List<PanelModel.GroupNode> result = new ArrayList<>();
			for (PanelModel.GroupNode g : groups)
			{
				List<PanelModel.SourceNode> pages = g.getSources().stream().filter(s -> donePages.contains(s.getId())
					|| s.getItems().stream().anyMatch(i -> !onDonePages.contains(i.getName()))).collect(Collectors.toList());
				if (!pages.isEmpty())
				{
					result.add(new PanelModel.GroupNode(g.getId(), g.getName(), pages,
						pages.stream().mapToDouble(PanelModel.SourceNode::getHighestChance).max().orElse(0), g.getCompletion()));
				}
			}
			return result;
		}

		Now now(List<PanelModel.GroupNode> groups, CurrentActivity current)
		{
			if (current.getItems().isEmpty())
			{
				return null;
			}
			// Stable, so of equal pages the one the panel lists first
			List<PanelModel.SourceNode> pages = groups.stream().flatMap(g -> g.getSources().stream())
				.sorted(Comparator.comparingInt(s -> pageRank(definitions.get(s.getId()), current.getLastLabels())))
				.collect(Collectors.toList());
			for (PanelModel.SourceNode page : pages)
			{
				List<PanelModel.ItemNode> items = page.getItems().stream()
					.filter(i -> current.getItems().contains(i.getName()))
					.sorted(Comparator.comparing(i -> i.isOwned() || !PanelModel.isRare(i.getProgress())))
					.collect(Collectors.toList());
				if (!items.isEmpty())
				{
					return now(page, items, current);
				}
			}
			return null;
		}

		private Now now(PanelModel.SourceNode page, List<PanelModel.ItemNode> items, CurrentActivity current)
		{
			Set<String> own = ownLabels(definitions.get(page.getId()));
			Set<String> last = current.getLastLabels();
			String title = page.getName();
			Set<String> counted = Collections.emptySet();
			long total = 0;
			if (own.size() <= ONE_ACTIVITY_PAGE)
			{
				counted = own.stream().filter(l -> count(l) > 0).collect(Collectors.toSet());
				total = counted.stream().mapToLong(this::count).sum();
			}
			else
			{
				Set<String> names = current.getLabels().stream().map(Builder::withoutPlace).collect(Collectors.toSet());
				if (names.size() == 1)
				{
					// "Abyssal demon" and "Abyssal demon (Catacombs of Kourend)" are one kill
					title = names.iterator().next();
					counted = last;
					total = last.stream().mapToLong(this::count).max().orElse(0);
				}
			}
			boolean kills = !last.isEmpty() && last.stream().allMatch(tracker::isKillActivity);
			boolean oneActivity = counted.size() == 1 || counted.equals(last);
			return new Now(title, title.equals(page.getName()) ? null : page.getName(),
				total > 0 ? Format.count(total, kills ? "kill" : "roll") : null, items, kills,
				!counted.isEmpty() && oneActivity ? nextAny(items, last) : -1, page.getFinish());
		}

		private static String withoutPlace(String label)
		{
			int bracket = label.indexOf(" (");
			return bracket > 0 ? label.substring(0, bracket) : label;
		}

		/** At the average rate of each missing item in these activities. */
		private static double nextAny(List<PanelModel.ItemNode> items, Set<String> labels)
		{
			double none = 1;
			for (PanelModel.ItemNode i : items)
			{
				if (i.isOwned() || i.getProgress() == null)
				{
					continue;
				}
				for (String label : labels)
				{
					ActivityProgress a = i.getProgress().breakdown().get(label);
					if (a != null && a.rolls > 0 && a.expected > 0)
					{
						double each = Math.min(a.expected / a.rolls, ItemProgress.MAX_P);
						none *= 1 - ItemProgress.chanceOfDrop(NEXT * each, NEXT * Math.log1p(-each),
							i.getProgress().hitsPerDrop);
					}
				}
			}
			return none < 1 ? 1 - none : -1;
		}
	}
}
