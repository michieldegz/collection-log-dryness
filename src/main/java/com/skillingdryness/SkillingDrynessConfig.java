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

	@ConfigSection(name = "Earlier runs (Import...)", description = "Your usual raid runs and share at group bosses. "
		+ "Import... adds earlier raids and group-boss kills at these rates: how past runs went isn't known. "
		+ "Runs while the plugin is on use what happened in them.", position = 4, closedByDefault = true)
	String importSection = "importRuns";

	@ConfigSection(name = "Deep sea trawling", description = "Telling your own trawling attempts (which roll Soup) "
		+ "from your crewmates' by their Sailing XP", position = 5)
	String trawlingSection = "trawling";

	@ConfigItem(
		keyName = "trawlingNet",
		name = "Your trawling net",
		description = "The net you trawl with: it sets the Sailing XP of your own attempts, which roll Soup, and "
			+ "your crewmates'",
		position = 1,
		section = trawlingSection
	)
	default TrawlNet trawlingNet()
	{
		return TrawlNet.HEMP;
	}

	@ConfigItem(
		keyName = "trawlingKeg",
		name = "Keg of horizon's lure aboard",
		description = "Turn on when your boat has a Keg of horizon's lure: it gives 2.5% more Sailing XP, which changes "
			+ "the XP your own attempts are recognised by",
		position = 2,
		section = trawlingSection
	)
	default boolean trawlingKeg()
	{
		return false;
	}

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
		description = "An item's info box goes this many minutes after its last roll",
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
		name = "Show what you're working on",
		description = "\"Now\" at the top of the side panel: the items your current kill or action rolls for",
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
		description = "Info boxes show the items you rolled for most recently, at most this many; a box keeps its place",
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
		name = "Dryness when you Check a log item",
		description = "In the collection log, right-click an item you have and choose Check: a chat line then says "
			+ "how dry you are on it (only you see it)",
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
		keyName = "logHeader",
		name = "Kills to finish on log pages",
		description = "In the collection log, add a line to a page's header with the kills or rolls it takes on "
			+ "average to get everything you're missing there, and how dry your driest item is",
		position = 3,
		section = logSection
	)
	default boolean logHeader()
	{
		return true;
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
		description = "One line per item: rolls, rate and the word \"dry\" are left out (hover an item for them)",
		position = 1,
		section = panelSection
	)
	default boolean compactMode()
	{
		return false;
	}

	@ConfigItem(
		keyName = "importCoxTeamPoints",
		name = "CoX: team points",
		description = "Total points of your usual Chambers of Xeric raid",
		position = 0,
		section = importSection
	)
	@Range(min = 1, max = 2000000)
	default int importCoxTeamPoints()
	{
		return 30000;
	}

	@ConfigItem(
		keyName = "importCoxPoints",
		name = "CoX: your points",
		description = "Your own points in your usual Chambers of Xeric raid",
		position = 1,
		section = importSection
	)
	@Range(min = 1, max = 2000000)
	default int importCoxPoints()
	{
		return 30000;
	}

	@ConfigItem(
		keyName = "importCoxChallenge",
		name = "CoX: Challenge Mode",
		description = "Your usual Chambers of Xeric raids are Challenge Mode",
		position = 2,
		section = importSection
	)
	default boolean importCoxChallenge()
	{
		return false;
	}

	@ConfigItem(
		keyName = "importTobTeam",
		name = "ToB: team size",
		description = "Players in your usual Theatre of Blood raid",
		position = 3,
		section = importSection
	)
	@Range(min = 1, max = 5)
	default int importTobTeam()
	{
		return 4;
	}

	@ConfigItem(
		keyName = "importTobHard",
		name = "ToB: Hard Mode",
		description = "Your usual Theatre of Blood raids are Hard Mode",
		position = 4,
		section = importSection
	)
	default boolean importTobHard()
	{
		return false;
	}

	@ConfigItem(
		keyName = "importToaLevel",
		name = "ToA: raid level",
		description = "Raid level of your usual Tombs of Amascut raid",
		position = 5,
		section = importSection
	)
	@Range(min = 0, max = 600)
	default int importToaLevel()
	{
		return 300;
	}

	@ConfigItem(
		keyName = "importToaPoints",
		name = "ToA: your points",
		description = "Your points in your usual Tombs of Amascut raid (after the starting 5,000)",
		position = 6,
		section = importSection
	)
	@Range(min = 0, max = 64000)
	default int importToaPoints()
	{
		return 25000;
	}

	@ConfigItem(
		keyName = "importToaTeam",
		name = "ToA: team size",
		description = "Players in your usual Tombs of Amascut raid",
		position = 7,
		section = importSection
	)
	@Range(min = 1, max = 8)
	default int importToaTeam()
	{
		return 1;
	}

	@ConfigItem(
		keyName = "importTfaTeam",
		name = "Fractured Archive: team size",
		description = "Players in your usual Fractured Archive raid",
		position = 8,
		section = importSection
	)
	@Range(min = 1, max = 8)
	default int importTfaTeam()
	{
		return 2;
	}

	@ConfigItem(
		keyName = "importTfaShare",
		name = "Fractured Archive: your share",
		description = "Your usual share of the damage in the Fractured Archive",
		position = 9,
		section = importSection
	)
	@Units(Units.PERCENT)
	@Range(min = 1, max = 100)
	default int importTfaShare()
	{
		return 50;
	}

	@ConfigItem(
		keyName = "importNightmareTeam",
		name = "Nightmare: team size",
		description = "Players in your usual Nightmare fight (the pet chance depends on it)",
		position = 10,
		section = importSection
	)
	@Range(min = 1, max = 80)
	default int importNightmareTeam()
	{
		return 1;
	}

	@ConfigItem(
		keyName = "importShareNightmare",
		name = "The Nightmare: your share",
		description = "Your usual share of the damage at The Nightmare",
		position = 11,
		section = importSection
	)
	@Units(Units.PERCENT)
	@Range(min = 1, max = 100)
	default int importShareNightmare()
	{
		return 100;
	}

	@ConfigItem(
		keyName = "importShareNex",
		name = "Nex: your share",
		description = "Your usual share of the damage at Nex",
		position = 12,
		section = importSection
	)
	@Units(Units.PERCENT)
	@Range(min = 1, max = 100)
	default int importShareNex()
	{
		return 100;
	}

	@ConfigItem(
		keyName = "importShareHueycoatl",
		name = "The Hueycoatl: your share",
		description = "Your usual share of the damage at The Hueycoatl",
		position = 13,
		section = importSection
	)
	@Units(Units.PERCENT)
	@Range(min = 1, max = 100)
	default int importShareHueycoatl()
	{
		return 100;
	}

	@ConfigItem(
		keyName = "importShareRoyalTitans",
		name = "Royal Titans: your share",
		description = "Your usual share of the damage at Royal Titans",
		position = 14,
		section = importSection
	)
	@Units(Units.PERCENT)
	@Range(min = 1, max = 100)
	default int importShareRoyalTitans()
	{
		return 100;
	}

	@ConfigItem(
		keyName = "importShareCallisto",
		name = "Callisto: your share",
		description = "Your usual share of the damage at Callisto",
		position = 15,
		section = importSection
	)
	@Units(Units.PERCENT)
	@Range(min = 1, max = 100)
	default int importShareCallisto()
	{
		return 100;
	}

	@ConfigItem(
		keyName = "importShareVenenatis",
		name = "Venenatis: your share",
		description = "Your usual share of the damage at Venenatis",
		position = 16,
		section = importSection
	)
	@Units(Units.PERCENT)
	@Range(min = 1, max = 100)
	default int importShareVenenatis()
	{
		return 100;
	}

	@ConfigItem(
		keyName = "importShareVetion",
		name = "Vet'ion: your share",
		description = "Your usual share of the damage at Vet'ion",
		position = 17,
		section = importSection
	)
	@Units(Units.PERCENT)
	@Range(min = 1, max = 100)
	default int importShareVetion()
	{
		return 100;
	}

	@ConfigItem(
		keyName = "importShareYama",
		name = "Yama: your share",
		description = "Your usual share of the damage at Yama",
		position = 18,
		section = importSection
	)
	@Units(Units.PERCENT)
	@Range(min = 1, max = 100)
	default int importShareYama()
	{
		return 100;
	}

	@ConfigItem(
		keyName = "importShareScurrius",
		name = "Scurrius: your share",
		description = "Your usual share of the damage at Scurrius",
		position = 19,
		section = importSection
	)
	@Units(Units.PERCENT)
	@Range(min = 1, max = 100)
	default int importShareScurrius()
	{
		return 100;
	}
}
