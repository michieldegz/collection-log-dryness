package com.skillingdryness;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup(SkillingDrynessConfig.GROUP)
public interface SkillingDrynessConfig extends Config
{
	String GROUP = "skillingdryness";

	@ConfigItem(
		keyName = "showInfoBox",
		name = "Show info box",
		description = "Show info boxes for the items your current kill or action rolls for",
		position = 1
	)
	default boolean showInfoBox()
	{
		return true;
	}

	@ConfigItem(
		keyName = "infoBoxTimeout",
		name = "Info box timeout",
		description = "Hide the info boxes after this many minutes without a roll",
		position = 2
	)
	@Units(Units.MINUTES)
	@Range(min = 1)
	default int infoBoxTimeout()
	{
		return 5;
	}

	@ConfigItem(
		keyName = "chatOnObtain",
		name = "Chat message on drop",
		description = "When you get a tracked item, post how dry you were in the chatbox",
		position = 3
	)
	default boolean chatOnObtain()
	{
		return true;
	}

	@ConfigItem(
		keyName = "chatMinOneIn",
		name = "Chat only for drops rarer than 1 in",
		description = "Only post the drop message for items whose rate was at least this rare (e.g. 50 = 1 in 50)",
		position = 4
	)
	@Range(min = 1)
	default int chatMinOneIn()
	{
		return 50;
	}

	@ConfigItem(
		keyName = "showUnrolled",
		name = "Show items without rolls",
		description = "List items you have not rolled for yet in the side panel",
		position = 5
	)
	default boolean showUnrolled()
	{
		return false;
	}

	@ConfigItem(
		keyName = "hideOwned",
		name = "Hide items you have",
		description = "Hide items already in your collection log. Open the collection log pages in-game once so "
			+ "the plugin can see what you have.",
		position = 6
	)
	default boolean hideOwned()
	{
		return true;
	}

	@ConfigItem(
		keyName = "autoExpand",
		name = "Auto-expand active source",
		description = "Expand a source in the side panel when you roll for it",
		position = 7
	)
	default boolean autoExpand()
	{
		return true;
	}

	@ConfigItem(
		keyName = "infoBoxLimit",
		name = "Max info boxes",
		description = "Info boxes show the items your current kill or action rolls for, driest first; at most this many",
		position = 8
	)
	@Range(min = 1, max = 10)
	default int infoBoxLimit()
	{
		return 4;
	}

	@ConfigItem(
		keyName = "dryCommand",
		name = "!dryness command",
		description = "Type !dryness <item>, or just !dryness for your driest item, in any chat. Others see what you typed; "
			+ "only you see the answer",
		position = 9
	)
	default boolean dryCommand()
	{
		return true;
	}

	@ConfigItem(
		keyName = "checkInCollectionLog",
		name = "Dryness when you Check a log item",
		description = "When you Check an item in the collection log, post how dry you are on it",
		position = 10
	)
	default boolean checkInCollectionLog()
	{
		return true;
	}

	@ConfigItem(
		keyName = "catchUpFromCounts",
		name = "Add missed rolls from game counts",
		description = "When the game shows a kill, lap, chest or clue count that is higher than what is tracked (from "
			+ "before you installed the plugin, or on mobile), add the difference as earlier rolls. Only for items the "
			+ "collection log shows you don't have; skilling without a count can't be filled in",
		position = 11
	)
	default boolean catchUpFromCounts()
	{
		return true;
	}

	@ConfigItem(
		keyName = "logOverlay",
		name = "Dryness on collection log slots",
		description = "Show on each collection log slot you don't have yet how many players would have had it by now",
		position = 12
	)
	default boolean logOverlay()
	{
		return false;
	}

	@ConfigItem(
		keyName = "logOverlayRate",
		name = "Collection log slots: show x rate",
		description = "Show the x rate (e.g. 2.3x) on collection log slots instead of the %",
		position = 13
	)
	default boolean logOverlayRate()
	{
		return false;
	}

	@ConfigItem(
		keyName = "compactMode",
		name = "Compact panel",
		description = "One line per item with the % on the right (rolls and x rate in the tooltip), no explanation",
		position = 14
	)
	default boolean compactMode()
	{
		return false;
	}
}
