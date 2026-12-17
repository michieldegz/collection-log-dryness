package com.skillingdryness;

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
import java.util.stream.Collectors;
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
	/** When each item last rolled, for the timeout. */
	private final Map<String, Instant> lastRolled = new HashMap<>();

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
	}

	/**
	 * Items the current kill or action just rolled for. The boxes show the items rolled for most recently, at most
	 * the set number, each until the timeout after its own last roll; so a kill doesn't push out the boxes of what
	 * you were doing a minute ago, unless there are more than fit.
	 */
	void show(List<String> items, DrynessTracker tracker, Plugin plugin, Function<String, Integer> itemId,
		BufferedImage fallbackIcon)
	{
		if (!config.showInfoBox() || items.isEmpty())
		{
			return;
		}
		Instant now = Instant.now();
		for (String item : items)
		{
			lastRolled.put(item, now);
		}
		refresh(now, tracker, plugin, itemId, fallbackIcon);
	}

	/** Each tick: an item's box goes once it hasn't rolled for the timeout (an older one may take its place). */
	void expire(DrynessTracker tracker, Plugin plugin, Function<String, Integer> itemId, BufferedImage fallbackIcon)
	{
		if (!lastRolled.isEmpty())
		{
			refresh(Instant.now(), tracker, plugin, itemId, fallbackIcon);
		}
	}

	/**
	 * The items to show: those rolled within the timeout, the most recently rolled first (driest first among those
	 * rolled together), at most {@code limit}; then in the order shown, driest first.
	 */
	static List<String> choose(Map<String, Instant> lastRolled, Instant now, Duration timeout, int limit,
		Predicate<String> showable, ToDoubleFunction<String> chance)
	{
		Instant cutoff = now.minus(timeout);
		List<String> chosen = lastRolled.entrySet().stream()
			.filter(e -> !e.getValue().isBefore(cutoff) && showable.test(e.getKey()))
			.sorted(Comparator.comparing((Map.Entry<String, Instant> e) -> e.getValue()).reversed()
				.thenComparing(e -> -chance.applyAsDouble(e.getKey())))
			.limit(Math.max(0, limit))
			.map(Map.Entry::getKey)
			.collect(Collectors.toCollection(ArrayList::new));
		chosen.sort(Comparator.comparingDouble(item -> -chance.applyAsDouble(item)));
		return chosen;
	}

	private void refresh(Instant now, DrynessTracker tracker, Plugin plugin, Function<String, Integer> itemId,
		BufferedImage fallbackIcon)
	{
		Duration timeout = Duration.ofMinutes(config.infoBoxTimeout());
		lastRolled.values().removeIf(at -> at.isBefore(now.minus(timeout)));
		List<String> shown = choose(lastRolled, now, timeout, config.infoBoxLimit(), item ->
		{
			ItemProgress p = tracker.getProgress().get(item);
			return p != null && p.rolls > 0 && !(config.hideOwned() && tracker.isOwned(item));
		}, item -> tracker.progressFor(item).chanceToHaveByNow());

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
