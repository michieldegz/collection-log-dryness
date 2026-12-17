package com.skillingdryness;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import javax.inject.Inject;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.ui.overlay.infobox.InfoBoxManager;

/** One info box per item the current kill or action rolled for, driest first. Runs on the client thread. */
class InfoBoxes
{
	private final InfoBoxManager infoBoxManager;
	private final ItemManager itemManager;
	private final SkillingDrynessConfig config;
	private final Map<String, DrynessInfoBox> boxes = new HashMap<>();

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
	}

	/**
	 * Shows one info box per item the current kill or action rolled for (driest first, owned items left out), and
	 * removes the boxes of items from the previous activity.
	 */
	void show(List<String> items, DrynessTracker tracker, Plugin plugin, Function<String, Integer> itemId,
		BufferedImage fallbackIcon)
	{
		show(items, false, tracker, plugin, itemId, fallbackIcon);
	}

	/** The items to consider: this roll's, plus those already shown when the roll belongs to the same activity. */
	static List<String> candidates(List<String> items, java.util.Collection<String> shown, boolean keepOthers)
	{
		if (!keepOthers)
		{
			return items;
		}
		Set<String> all = new java.util.LinkedHashSet<>(shown);
		all.addAll(items);
		return new ArrayList<>(all);
	}

	/**
	 * @param keepOthers add these items' boxes and keep those already shown: a roll that is part of the same activity,
	 *                   e.g. Soup on every trawling attempt beside the catch's rare fish, paint and Heron
	 */
	void show(List<String> items, boolean keepOthers, DrynessTracker tracker, Plugin plugin,
		Function<String, Integer> itemId, BufferedImage fallbackIcon)
	{
		if (!config.showInfoBox() || items.isEmpty())
		{
			return;
		}
		items = candidates(items, boxes.keySet(), keepOthers);
		List<String> shown = new ArrayList<>();
		for (String item : items)
		{
			ItemProgress p = tracker.getProgress().get(item);
			if (p != null && p.rolls > 0 && !(config.hideOwned() && tracker.isOwned(item)))
			{
				shown.add(item);
			}
		}
		shown.sort((a, b) -> Double.compare(tracker.progressFor(b).chanceToHaveByNow(),
			tracker.progressFor(a).chanceToHaveByNow()));
		if (shown.size() > config.infoBoxLimit())
		{
			shown = new ArrayList<>(shown.subList(0, config.infoBoxLimit()));
		}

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

	/** Tooltip: the item's totals, then where the rolls came from (up to 5 activities). */
	private static List<String> lines(ItemProgress p, String noun, boolean owned)
	{
		List<String> lines = new ArrayList<>();
		lines.add(Format.count(p.rolls, noun) + " · " + (p.expected > 0 ? Format.approxOneIn(p.averageOneIn()) + " · " : "")
			+ Format.percent(p.chanceToHaveByNow()) + (p.obtained > 0 || owned ? " would have another" : " would have it"));
		Map<String, ActivityProgress> breakdown = p.breakdownForDisplay();
		if (breakdown.size() < 2)
		{
			return lines;
		}
		List<Map.Entry<String, ActivityProgress>> sorted = new ArrayList<>(breakdown.entrySet());
		sorted.sort((a, b) -> Long.compare(b.getValue().rolls, a.getValue().rolls));
		for (int i = 0; i < sorted.size() && i < 5; i++)
		{
			ActivityProgress a = sorted.get(i).getValue();
			lines.add("  " + sorted.get(i).getKey() + ": " + Format.rolls(a.rolls) + " ("
				+ Format.oneIn(a.averageOneIn()) + ") · " + Format.percent(a.chanceToHaveByNow()));
		}
		if (sorted.size() > 5)
		{
			lines.add("  + " + (sorted.size() - 5) + " more");
		}
		return lines;
	}
}
