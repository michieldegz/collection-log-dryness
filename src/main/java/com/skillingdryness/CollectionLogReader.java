package com.skillingdryness;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.util.Text;

/**
 * Reads the open collection log page: which tracked items on it the player has, and the counts in its header. Only
 * the player's own log: another player's, opened through their Adventure Log, is ignored. Runs on the client thread.
 */
class CollectionLogReader
{
	/** Count lines in a collection log page header, e.g. "Zulrah kills: 123" or "Easy clues completed: 45". */
	private static final Pattern CLOG_COUNT = Pattern.compile(
		"^(.+?) (?:kills|kill count|completion count|completions|completed|chests opened|opened|count|rewards claimed|games)"
			+ "\\s*:\\s*([\\d,]+)$",
		Pattern.CASE_INSENSITIVE);
	/** Collection log headers without a usable name, or named differently from the activity. */
	private static final Pattern CLOG_UNNAMED = Pattern.compile(
		"^(Rifts searches|Reward permits claimed|Rewards claimed|High-level Gambles)\\s*:\\s*([\\d,]+)$", Pattern.CASE_INSENSITIVE);
	/** Header names that differ from the activity (collection-log-luck plugin's list of headers). */
	private static final Map<String, String> CLOG_HEADER_NAMES = new HashMap<>();

	static
	{
		CLOG_HEADER_NAMES.put("rifts searches", "Guardians of the Rift");
		CLOG_HEADER_NAMES.put("reward permits claimed", "Reward pool (Tempoross)");
		// The Wintertodt page: "Rewards claimed: N"
		CLOG_HEADER_NAMES.put("rewards claimed", "Reward cart (Wintertodt)");
		CLOG_HEADER_NAMES.put("high-level gambles", "Barbarian Assault high gamble");
		CLOG_HEADER_NAMES.put("grotesque guardian", "Grotesque Guardians");
		CLOG_HEADER_NAMES.put("grand hallowed coffins", "Grand Hallowed Coffin");
		CLOG_HEADER_NAMES.put("lunar", "Lunar Chest");
	}

	private static final Pattern CLOG_CLUE = Pattern.compile("^(beginner|easy|medium|hard|elite|master) clues?$",
		Pattern.CASE_INSENSITIVE);
	private static final Pattern ADVENTURE_LOG_TITLE = Pattern.compile("The Exploits of (.+)");

	private final Client client;

	/** Whose Adventure Log is open (null when none), as in RuneLite's ChatCommandsPlugin. */
	private String adventureLogOwner;
	private boolean adventureLogLoaded;

	@Inject
	CollectionLogReader(Client client)
	{
		this.client = client;
	}

	/** The Loot Tracker event name of a clue tier, e.g. "Clue Scroll (Easy)". */
	static String clueEvent(String tier)
	{
		String t = tier.toLowerCase(Locale.ROOT);
		return "Clue Scroll (" + Character.toUpperCase(t.charAt(0)) + t.substring(1) + ")";
	}

	static Long parseCount(String s)
	{
		return Long.parseLong(s.replace(",", ""));
	}

	void onGameStateChanged(GameState state)
	{
		if (state == GameState.LOADING || state == GameState.HOPPING)
		{
			adventureLogOwner = null;
		}
	}

	void onWidgetLoaded(int groupId)
	{
		if (groupId == InterfaceID.MENU || groupId == InterfaceID.MENU_NEW)
		{
			adventureLogLoaded = true;
		}
	}

	/** Once per tick: reads whose Adventure Log was opened. */
	void onTick()
	{
		if (!adventureLogLoaded)
		{
			return;
		}
		adventureLogLoaded = false;
		for (int componentId : new int[]{InterfaceID.MenuNew.TITLE, InterfaceID.Menu.LJ_LAYER2})
		{
			Widget container = client.getWidget(componentId);
			if (container == null)
			{
				continue;
			}
			List<Widget> parts = new ArrayList<>();
			parts.add(container);
			if (container.getChildren() != null)
			{
				parts.addAll(Arrays.asList(container.getChildren()));
			}
			for (Widget part : parts)
			{
				Matcher m = part == null || part.getText() == null ? null
					: ADVENTURE_LOG_TITLE.matcher(Text.removeTags(part.getText()));
				if (m != null && m.find())
				{
					adventureLogOwner = Text.sanitize(m.group(1));
					return;
				}
			}
		}
	}

	/** Whether the collection log on screen is the player's own (not another player's, through their Adventure Log). */
	boolean showsOwnLog()
	{
		Player me = client.getLocalPlayer();
		return me != null && (adventureLogOwner == null || adventureLogOwner.equals(Text.sanitize(me.getName())));
	}

	/**
	 * The tracked items on the page just drawn, and whether the player has each. Items the player doesn't have are
	 * drawn faded; an opacity of 0 means the item is in the log. This is how RuneLite's own chat commands plugin reads
	 * the log (ChatCommandsPlugin, "All Pets"). Null when the page has no items.
	 */
	Map<String, Boolean> readItems(IntFunction<String> itemName, Predicate<String> tracked)
	{
		Widget items = client.getWidget(InterfaceID.Collection.ITEMS_CONTENTS);
		Widget[] children = items == null ? null : items.getChildren();
		if (children == null)
		{
			return null;
		}
		// Some items have several slots under one name (Mysterious page: one per floor): owned once all are
		Map<String, Boolean> slots = new LinkedHashMap<>();
		for (Widget child : children)
		{
			if (child == null || child.getItemId() <= 0)
			{
				continue;
			}
			String name = itemName.apply(child.getItemId());
			if (tracked.test(name))
			{
				slots.merge(name, child.getOpacity() == 0, Boolean::logicalAnd);
			}
		}
		return slots;
	}

	/** The open page's name, the header's first line (e.g. "Vorkath"); null when there is none. */
	String readPageTitle()
	{
		Widget header = client.getWidget(InterfaceID.Collection.HEADER_TEXT);
		Widget[] lines = header == null ? null : header.getChildren();
		if (lines == null || lines.length == 0 || lines[0] == null || lines[0].getText() == null)
		{
			return null;
		}
		String title = Text.removeTags(lines[0].getText()).trim();
		return title.isEmpty() ? null : title;
	}

	/** The count lines in the header of the open page, e.g. "Zulrah kills: 123", by activity name. */
	List<Map.Entry<String, Long>> readHeaderCounts()
	{
		List<Map.Entry<String, Long>> counts = new ArrayList<>();
		Widget header = client.getWidget(InterfaceID.Collection.HEADER_TEXT);
		Widget[] lines = header == null ? null : header.getChildren();
		if (lines == null)
		{
			return counts;
		}
		for (Widget line : lines)
		{
			if (line == null)
			{
				continue;
			}
			String text = line.getText() == null ? "" : Text.removeTags(line.getText()).trim();
			Matcher m = CLOG_COUNT.matcher(text);
			if (!m.matches())
			{
				m = CLOG_UNNAMED.matcher(text);
				if (!m.matches())
				{
					continue;
				}
			}
			String name = m.group(1).trim();
			name = CLOG_HEADER_NAMES.getOrDefault(name.toLowerCase(Locale.ROOT), name);
			Matcher clue = CLOG_CLUE.matcher(name);
			if (clue.matches())
			{
				name = clueEvent(clue.group(1));
			}
			counts.add(new AbstractMap.SimpleEntry<>(name, parseCount(m.group(2))));
		}
		return counts;
	}
}
