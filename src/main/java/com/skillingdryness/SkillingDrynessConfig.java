package com.skillingdryness;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup(SkillingDrynessConfig.GROUP)
public interface SkillingDrynessConfig extends Config
{
	String GROUP = "skillingdryness";

	@ConfigSection(name = "Side panel", description = "What the side panel lists and how", position = 0)
	String panelSection = "panel";

	@ConfigSection(name = "Info boxes", description = "The info boxes for what your current kill or action rolls for",
		position = 1)
	String infoBoxSection = "infoBoxes";

	@ConfigSection(name = "Chat", description = "Chat messages and the !dryness command", position = 2)
	String chatSection = "chat";

	@ConfigSection(name = "Collection log", description = "Dryness on the collection log and earlier rolls",
		position = 3)
	String logSection = "collectionLog";

	@ConfigItem(
		keyName = "showInfoBox",
		name = "Show info boxes",
		description = "Show info boxes for the items your current kill or action rolls for",
		position = 1,
		section = infoBoxSection
	)
	default boolean showInfoBox()
	{
		return true;
	}

	@ConfigItem(
		keyName = "infoBoxTimeout",
		name = "Info box timeout",
		description = "Hide the info boxes after this many minutes without a roll",
		position = 3,
		section = infoBoxSection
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
		position = 1,
		section = chatSection
	)
	default boolean chatOnObtain()
	{
		return true;
	}

	@ConfigItem(
		keyName = "chatMinOneIn",
		name = "Only for drops of 1 in ... or rarer",
		description = "Post the drop message only for items with a rate of 1 in this many or rarer (50: not for a 1 in 20 drop)",
		position = 2,
		section = chatSection
	)
	@Range(min = 1)
	default int chatMinOneIn()
	{
		return 50;
	}

	@ConfigItem(
		keyName = "showUnrolled",
		name = "List items you haven't tried for yet",
		description = "List items you have not rolled for yet in the side panel",
		position = 3,
		section = panelSection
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
		position = 2,
		section = panelSection
	)
	default boolean hideOwned()
	{
		return true;
	}

	@ConfigItem(
		keyName = "autoExpand",
		name = "Open what you're working on",
		description = "Expand a source in the side panel when you roll for it",
		position = 4,
		section = panelSection
	)
	default boolean autoExpand()
	{
		return true;
	}

	@ConfigItem(
		keyName = "infoBoxLimit",
		name = "Max info boxes",
		description = "Info boxes show the items your current kill or action rolls for, driest first; at most this many",
		position = 2,
		section = infoBoxSection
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
		position = 3,
		section = chatSection
	)
	default boolean dryCommand()
	{
		return true;
	}

	@ConfigItem(
		keyName = "checkInCollectionLog",
		name = "Dryness on right-click > Check in the log",
		description = "When you Check an item in the collection log, post how dry you are on it",
		position = 4,
		section = chatSection
	)
	default boolean checkInCollectionLog()
	{
		return true;
	}

	@ConfigItem(
		keyName = "catchUpFromCounts",
		name = "Fill in earlier kills from game counts",
		description = "When the game shows a kill, lap, chest or clue count that is higher than what is tracked (from "
			+ "before you installed the plugin, or on mobile), add the difference as earlier rolls. Only for items the "
			+ "collection log shows you don't have. Skilling without a count can't be filled in; run rewards, group-boss "
			+ "uniques, quartz, on-task rates and partly collected outfits are left to Import...",
		position = 3,
		section = logSection
	)
	default boolean catchUpFromCounts()
	{
		return true;
	}

	@ConfigItem(
		keyName = "logOverlay",
		name = "Dryness on collection log slots",
		description = "Show on each collection log slot you don't have yet how many players would have had it by now",
		position = 1,
		section = logSection
	)
	default boolean logOverlay()
	{
		return false;
	}

	@ConfigItem(
		keyName = "logOverlayRate",
		name = "Collection log slots: show x rate",
		description = "Show the x rate (e.g. 2.3x) on collection log slots instead of the %",
		position = 2,
		section = logSection
	)
	default boolean logOverlayRate()
	{
		return false;
	}

	@ConfigItem(
		keyName = "compactMode",
		name = "Compact panel (one line per item)",
		description = "One line per item with the % on the right (rolls and rate in the tooltip), no explanation",
		position = 1,
		section = panelSection
	)
	default boolean compactMode()
	{
		return false;
	}
}
