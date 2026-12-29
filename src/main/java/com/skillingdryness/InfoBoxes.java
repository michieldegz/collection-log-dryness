package com.skillingdryness;

import com.skillingdryness.data.SourceDefinition;
import java.awt.image.BufferedImage;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import javax.inject.Inject;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.ui.overlay.infobox.InfoBoxManager;
import net.runelite.client.util.ColorUtil;

/** One info box per item the current kill or action rolled for, driest first. Runs on the client thread. */
class InfoBoxes
{
	private final InfoBoxManager infoBoxManager;
	private final ItemManager itemManager;
	private final SkillingDrynessConfig config;
	/** Shown boxes, in the order they were added (the order they appear in). */
	private final Map<String, DrynessInfoBox> boxes = new java.util.LinkedHashMap<>();
	/** Log pages that unrelated monsters or caskets share: they don't make two kills the same activity. */
	private static final Set<String> SHARED_PAGES = new HashSet<>(java.util.Arrays.asList("miscellaneous", "slayer",
		"champions_challenge", "superiors", "skotizo", "revenants", "king_black_dragon", "shared_treasure_trail_rewards"));
	/** What the shown boxes belong to ({@link #activityKeys}): a roll with one of these is the same activity. */
	private final Set<String> currentActivity = new HashSet<>();
	/** When each item last rolled, for the timeout. */
	private final Map<String, Instant> lastRolled = new HashMap<>();
	/** How specific each item is to what it last rolled for ({@link #priorities}). */
	private final Map<String, Integer> priority = new HashMap<>();

	@Inject
	InfoBoxes(InfoBoxManager infoBoxManager, ItemManager itemManager, SkillingDrynessConfig config)
	{
		this.infoBoxManager = infoBoxManager;
		this.itemManager = itemManager;
		this.config = config;
	}

	boolean isEmpty()
	{
		return boxes.isEmpty();
	}

	void removeAll()
	{
		boxes.values().forEach(infoBoxManager::removeInfoBox);
		boxes.clear();
		lastRolled.clear();
		priority.clear();
		currentActivity.clear();
	}

	/**
	 * Items the current kill or action just rolled for. Shown boxes stay where they are (a roll only updates their %),
	 * so they don't swap or flicker: new items of the same activity only take free slots, a different activity takes
	 * the slots of the items that rolled longest ago. Each box goes the timeout after its item's own last roll.
	 *
	 * @param activity what this roll belongs to ({@link #activityKeys}): one in common with the shown boxes is the same
	 *                 activity
	 * @param priorities which items get a slot first ({@link #priorities})
	 */
	void show(List<String> items, Set<String> activity, Map<String, Integer> priorities, DrynessTracker tracker, Plugin plugin,
		Function<String, Integer> itemId, BufferedImage fallbackIcon)
	{
		if (!config.showInfoBox() || items.isEmpty())
		{
			return;
		}
		Instant now = Instant.now();
		priority.putAll(priorities);
		for (String item : items)
		{
			lastRolled.put(item, now);
		}
		boolean sameActivity = !java.util.Collections.disjoint(currentActivity, activity);
		refresh(now, items, sameActivity, tracker, plugin, itemId, fallbackIcon);
		if (!sameActivity)
		{
			currentActivity.clear();
		}
		currentActivity.addAll(activity);
	}

	/**
	 * Which items get a free slot first: 0 for those of the page itself (Cerberus's crystals), 1 for those of a page like
	 * Slayer, 2 for what many monsters drop (Shield left half, on Miscellaneous only).
	 */
	static Map<String, Integer> priorities(List<String> items, List<SourceDefinition> rolled, DrynessTracker tracker)
	{
		Map<String, Integer> result = new HashMap<>();
		for (SourceDefinition page : rolled)
		{
			int rank = "miscellaneous".equals(page.id) ? 2 : SHARED_PAGES.contains(page.id) ? 1 : 0;
			Set<String> onPage = new HashSet<>(tracker.itemsOf(page));
			items.stream().filter(onPage::contains).forEach(i -> result.merge(i, rank, Math::min));
		}
		return result;
	}

	/**
	 * What tells one activity from another: its log pages (all fishing is one activity), but not the pages many
	 * unrelated monsters or caskets share, plus the names of what was killed or done.
	 */
	static Set<String> activityKeys(Set<String> sources, Set<String> activities)
	{
		Set<String> keys = new HashSet<>(sources);
		keys.removeAll(SHARED_PAGES);
		activities.forEach(a -> keys.add("activity:" + a));
		return keys;
	}

	/** Each tick: an item's box goes once it hasn't rolled for the timeout; a free slot goes to a recent item. */
	void expire(DrynessTracker tracker, Plugin plugin, Function<String, Integer> itemId, BufferedImage fallbackIcon)
	{
		if (!lastRolled.isEmpty())
		{
			refresh(Instant.now(), java.util.Collections.emptyList(), true, tracker, plugin, itemId, fallbackIcon);
		}
	}

	/**
	 * The items to show, in the order shown: those already shown first, in their place, while they rolled within the
	 * timeout; then this roll's new items (driest first) in free slots, or, for a different activity, in the slots of
	 * the shown items that rolled longest ago; then free slots for other recent items (most recent first).
	 */
	static List<String> next(List<String> shown, Map<String, Instant> lastRolled, List<String> rolledNow,
		boolean sameActivity, int limit, Instant now, Duration timeout, Predicate<String> showable,
		ToDoubleFunction<String> chance, ToIntFunction<String> priority)
	{
		Comparator<String> ownThenDriest = Comparator.comparingInt(priority).thenComparingDouble(i -> -chance.applyAsDouble(i));
		Instant cutoff = now.minus(timeout);
		Predicate<String> recent = item -> lastRolled.containsKey(item) && !lastRolled.get(item).isBefore(cutoff)
			&& showable.test(item);
		List<String> result = new ArrayList<>();
		for (String item : shown)
		{
			if (recent.test(item))
			{
				result.add(item);
			}
		}
		List<String> incoming = rolledNow.stream().distinct().filter(i -> !result.contains(i) && recent.test(i))
			.sorted(ownThenDriest).collect(Collectors.toList());
		for (String item : incoming)
		{
			if (result.size() < limit)
			{
				result.add(item);
				continue;
			}
			if (sameActivity)
			{
				break;
			}
			// A different activity: replace the shown item that rolled longest ago (not one rolled just now)
			String oldest = null;
			for (String candidate : result)
			{
				if (!rolledNow.contains(candidate)
					&& (oldest == null || lastRolled.get(candidate).isBefore(lastRolled.get(oldest))))
				{
					oldest = candidate;
				}
			}
			if (oldest == null)
			{
				break;
			}
			result.set(result.indexOf(oldest), item);
		}
		if (result.size() < limit)
		{
			lastRolled.entrySet().stream()
				.filter(e -> !result.contains(e.getKey()) && recent.test(e.getKey()))
				.sorted(Map.Entry.<String, Instant>comparingByValue().reversed()
					.thenComparing(Map.Entry::getKey, ownThenDriest))
				.limit(limit - result.size())
				.forEach(e -> result.add(e.getKey()));
		}
		while (result.size() > limit)
		{
			result.remove(result.size() - 1);
		}
		return result;
	}

	private void refresh(Instant now, List<String> rolledNow, boolean sameActivity, DrynessTracker tracker,
		Plugin plugin, Function<String, Integer> itemId, BufferedImage fallbackIcon)
	{
		Duration timeout = Duration.ofMinutes(config.infoBoxTimeout());
		lastRolled.values().removeIf(at -> at.isBefore(now.minus(timeout)));
		List<String> shown = next(new ArrayList<>(boxes.keySet()), lastRolled, rolledNow, sameActivity,
			config.infoBoxLimit(), now, timeout, item ->
			{
				ItemProgress p = tracker.getProgress().get(item);
				return p != null && p.rolls > 0 && !(config.hideOwned() && tracker.isOwned(item));
			}, item -> tracker.progressFor(item).chanceToHaveByNow(),
			item -> priority.getOrDefault(item, 0));

		Set<String> keep = new HashSet<>(shown);
		boxes.entrySet().removeIf(e ->
		{
			if (!keep.contains(e.getKey()))
			{
				infoBoxManager.removeInfoBox(e.getValue());
				return true;
			}
			return false;
		});
		if (boxes.isEmpty())
		{
			currentActivity.clear();
		}
		for (String item : shown)
		{
			DrynessInfoBox box = boxes.get(item);
			if (box == null)
			{
				Integer id = itemId.apply(item);
				box = new DrynessInfoBox(id != null ? itemManager.getImage(id) : fallbackIcon, plugin, item);
				boxes.put(item, box);
				infoBoxManager.addInfoBox(box);
			}
			update(box, tracker);
		}
	}

	/** The item was obtained: its box shows the reset streak, or goes once the item is in the collection log. */
	void onObtained(String name, DrynessTracker tracker)
	{
		DrynessInfoBox box = name == null ? null : boxes.get(name);
		if (box == null)
		{
			return;
		}
		if (config.hideOwned() && tracker.isOwned(name))
		{
			infoBoxManager.removeInfoBox(box);
			boxes.remove(name);
		}
		else
		{
			update(box, tracker);
		}
	}

	private static void update(DrynessInfoBox box, DrynessTracker tracker)
	{
		ItemProgress p = tracker.progressFor(box.getItem());
		box.setText(Format.infoBox(p.chanceToHaveByNow()));
		box.setChance(p.chanceToHaveByNow());
		box.setTitle(box.getItem());
		box.setLines(lines(p, tracker.rollNoun(p), tracker.isOwned(box.getItem())));
	}

	/** Activities named in a tooltip; the panel lists them all. */
	private static final int TOOLTIP_ACTIVITIES = 3;

	/** Tooltip: how dry first, in its colour, then one fact per line, then where the rolls came from. */
	static List<String> lines(ItemProgress p, String noun, boolean owned)
	{
		List<String> lines = new ArrayList<>();
		if (p.rolls <= 0)
		{
			lines.add("No rolls since your last drop");
			return lines;
		}
		double chance = p.chanceToHaveByNow();
		String word = PanelRows.word(chance);
		lines.add(ColorUtil.wrapWithColorTag(Format.infoBox(chance) + " would have " + (p.obtained > 0 || owned ? "another" : "it")
			+ " by now" + (word.isEmpty() ? "" : " (" + word + ")"), DrynessPanel.colorFor(chance)));
		lines.add(Format.count(p.rolls, noun) + (p.expected > 0 ? " at " + Format.approxOneIn(p.averageOneIn()) : ""));
		if (p.expected > 0)
		{
			lines.add("Next " + PanelOverview.NEXT + " " + noun + "s: "
				+ Format.infoBox(p.chanceInNext(PanelOverview.NEXT, p.expected / p.rolls)));
		}
		Map<String, ActivityProgress> breakdown = p.breakdownForDisplay();
		if (breakdown.size() < 2)
		{
			return lines;
		}
		breakdown.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue().rolls, a.getValue().rolls))
			.limit(TOOLTIP_ACTIVITIES).forEach(e -> lines.add(muted(e.getKey() + ": " + Format.rolls(e.getValue().rolls)
				+ (e.getValue().expected > 0 ? " at " + Format.oneIn(e.getValue().averageOneIn()).replace("1 in ", "1/") : ""))));
		if (breakdown.size() > TOOLTIP_ACTIVITIES)
		{
			lines.add(muted("and " + (breakdown.size() - TOOLTIP_ACTIVITIES) + " more"));
		}
		return lines;
	}

	private static String muted(String text)
	{
		return ColorUtil.wrapWithColorTag(text, PanelRows.MUTED);
	}
}
