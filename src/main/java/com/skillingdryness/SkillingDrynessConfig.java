package com.skillingdryness;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Units;

@ConfigGroup(SkillingDrynessConfig.GROUP)
public interface SkillingDrynessConfig extends Config
{
	String GROUP = "skillingdryness";

	@ConfigItem(
		keyName = "showInfoBox",
		name = "Show info box",
		description = "Show an info box with your dryness for the activity you are currently doing",
		position = 1
	)
	default boolean showInfoBox()
	{
		return true;
	}

	@ConfigItem(
		keyName = "infoBoxTimeout",
		name = "Info box timeout",
		description = "Hide the info box after this many minutes without a roll",
		position = 2
	)
	@Units(Units.MINUTES)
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
		keyName = "showUnrolled",
		name = "Show items without rolls",
		description = "List items you have not rolled for yet in the side panel",
		position = 4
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
		position = 5
	)
	default boolean hideOwned()
	{
		return true;
	}

	@ConfigItem(
		keyName = "autoExpand",
		name = "Auto-expand active source",
		description = "Expand a source in the side panel when you roll for it",
		position = 6
	)
	default boolean autoExpand()
	{
		return true;
	}
}
