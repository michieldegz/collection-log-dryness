package com.skillingdryness;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.google.inject.Provides;
import com.skillingdryness.data.SourceDefinition;
import com.skillingdryness.data.SourceDefinitions;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.inject.Inject;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Experience;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.NPC;
import net.runelite.api.MenuAction;
import net.runelite.api.ObjectComposition;
import net.runelite.api.Player;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.ItemContainer;
import net.runelite.api.Skill;
import net.runelite.api.SkullIcon;
import net.runelite.api.WorldType;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.ScriptID;
import net.runelite.api.events.StatChanged;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.gameval.DBTableID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.gameval.InventoryID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatColorType;
import net.runelite.client.chat.ChatCommandManager;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.NpcLootReceived;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.http.api.loottracker.LootRecordType;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.infobox.InfoBoxManager;
import net.runelite.client.util.Text;

@Slf4j
@PluginDescriptor(
	name = "Collection Log Dryness",
	description = "How dry you are on collection log items: pets, bosses, raids, clues, Slayer and minigames",
	tags = {"collection", "log", "clog", "dry", "dryness", "luck", "pet", "drop", "rate", "chance", "skilling",
		"slayer", "boss", "raid", "clue", "barrows"}
)
public class SkillingDrynessPlugin extends Plugin
{
	private static final String PROGRESS_KEY = "progress";
	private static final String OWNED_KEY = "owned";
	private static final String ITEM_KEY_PREFIX = "item_";
	/** Items whose collection log slot was read, owned or not. */
	private static final String LOG_SEEN_KEY = "logSeen";
	private static final String ACTIVITY_COUNTS_KEY = "activityCounts";
	private static final String GAME_COUNTS_KEY = "gameCounts";
	/** Raid state per account (a reward waiting in a reclaim chest survives a restart or an account switch). */
	private static final String RUN_STATE_KEY = "runState";
	/** The account whose raid state the run tracker holds, and that state as last saved */
	private String runStateProfile;
	private String savedRunState;
	private static final String IMPORTED_COUNTS_KEY = "importedCounts";
	private static final String EXPANDED_KEY = "expanded";
	/** Groups and sources the player collapsed by hand; auto-expand leaves those closed. */
	private static final String COLLAPSED_KEY = "collapsed";
	private static final Type COUNTS_TYPE = new TypeToken<HashMap<String, Long>>()
	{
	}.getType();
	private static final Type STRING_SET_TYPE = new TypeToken<HashSet<String>>()
	{
	}.getType();
	private static final String LOOT_TRACKER_GROUP = "loottracker";
	private static final String CORE_KILLCOUNT_GROUP = "killcount";

	/** "Your Zulrah kill count is: 124." and the other count messages. */
	private static final Pattern KILL_COUNT = Pattern.compile(
		"Your (?:completion count for |subdued |completed )?(.+?) (?:(?:kill|harvest|lap|completion|success|Total Ticket) )?"
			+ "count is: ?([\\d,]+)");
	/** "You have opened the Brimstone chest 506 times." (seen in-game) and other chests with an opening counter. */
	static final Pattern CHEST_COUNT = Pattern.compile(
		"You have opened (?:the )?(.+?) ([\\d,]+) times?", Pattern.CASE_INSENSITIVE);
	private static final Pattern CLUE_COUNT = Pattern.compile(
		"You have completed ([\\d,]+) (beginner|easy|medium|hard|elite|master) Treasure Trails?", Pattern.CASE_INSENSITIVE);
	/** Count lines in a collection log page header, e.g. "Zulrah kills: 123" or "Easy clues completed: 45". */
	private static final Pattern CLOG_COUNT = Pattern.compile(
		"^(.+?) (?:kills|kill count|completion count|completions|completed|chests opened|opened|count|rewards claimed|games)"
			+ "\\s*:\\s*([\\d,]+)$",
		Pattern.CASE_INSENSITIVE);
	/** Collection log headers without a usable name, or named differently from the activity. */
	private static final Pattern CLOG_UNNAMED = Pattern.compile(
		"^(Rifts searches|Reward permits claimed|Rewards claimed|High-level Gambles)\\s*:\\s*([\\d,]+)$", Pattern.CASE_INSENSITIVE);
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

	/** A kill without loot is counted when no loot event arrived this many ticks after the death. */
	private static final int NO_LOOT_DELAY = 8;
	/** NPCs the player fought within this many ticks count as their kills when they die. */
	/** Long enough for venom, poison and thralls to finish a monster the player stopped hitting. */
	private static final int ENGAGED_WINDOW = 30;
	/** Loot that arrived this many ticks before an NPC's death event belongs to that death. */
	private static final int LOOT_BEFORE_DEATH_WINDOW = 5;
	/**
	 * A pet message waits this many ticks for the roll it belongs to (the kill's loot can come after it): longer than
	 * the wait for a kill counted from the game's loot report alone.
	 */
	private static final int PET_MESSAGE_WINDOW = 20;
	/**
	 * A pet's roll comes at most a tick before its message (a skilling action's XP drop is the same tick): an earlier
	 * pet roll is another kill's (e.g. Supreme's, at the Dagannoth Kings).
	 */
	private static final int PET_ROLL_BEFORE_MESSAGE = 1;
	private static final Type OWNED_TYPE = new TypeToken<HashSet<String>>()
	{
	}.getType();
	private static final Type PROGRESS_TYPE = new TypeToken<LinkedHashMap<String, ItemProgress>>()
	{
	}.getType();

	private static final Pattern COLLECTION_LOG = Pattern.compile("New item added to your collection log: (.+)");
	private static final Pattern PET_MESSAGE = Pattern.compile(
		"You have a funny feeling like you(?:'re being followed| would have been followed)"
			+ "|You feel something weird sneaking into your backpack");

	/** A drop must show up within this many ticks of a roll to be attributed to it. */
	private static final int ROLL_WINDOW = 5;
	private static final int DEDUPE_WINDOW = 10;
	/** Not "!dry": the dry-rate-tracker plugin registers that, and only one plugin can have a command. */
	static final int[] TFA_PARTY_SLOTS = {VarbitID.TFA_CLIENT_P0, VarbitID.TFA_CLIENT_P1, VarbitID.TFA_CLIENT_P2,
		VarbitID.TFA_CLIENT_P3, VarbitID.TFA_CLIENT_P4, VarbitID.TFA_CLIENT_P5, VarbitID.TFA_CLIENT_P6,
		VarbitID.TFA_CLIENT_P7};
	private static final String DRY_COMMAND = "!dryness";
	/** Amulets of glory with 0-5 charges, trimmed or not (6 charges is full and doesn't roll). */
	private static final Set<Integer> CHARGEABLE_GLORIES = new HashSet<>(Arrays.asList(ItemID.AMULET_OF_GLORY,
		ItemID.AMULET_OF_GLORY_1, ItemID.AMULET_OF_GLORY_2, ItemID.AMULET_OF_GLORY_3, ItemID.AMULET_OF_GLORY_4,
		ItemID.AMULET_OF_GLORY_5, ItemID.TRAIL_AMULET_OF_GLORY, ItemID.TRAIL_AMULET_OF_GLORY_1,
		ItemID.TRAIL_AMULET_OF_GLORY_2, ItemID.TRAIL_AMULET_OF_GLORY_3, ItemID.TRAIL_AMULET_OF_GLORY_4,
		ItemID.TRAIL_AMULET_OF_GLORY_5));
	/** "Vardorvis (awakened)": the kill count RuneLite's chat commands save for the awakened fights. */
	private static final Pattern AWAKENED_BOSS = Pattern.compile("(.+?) \\(awakened\\)", Pattern.CASE_INSENSITIVE);
	private static final int AWAKENED_WINDOW = 10;
	private String awakenedBoss;
	private int awakenedTick = -100;

	/** Ticks to wait for ground loot or a death before a game loot report alone counts as a kill. */
	private static final int SERVER_LOOT_WAIT = 15;
	/** How far apart the reports of one kill can be (The Nightmare's ground loot comes 10 ticks after it dies). */
	private static final int KILL_MATCH_WINDOW = 15;
	/** "You pick the man's pocket." (LootTrackerPlugin): the game reports pickpockets as NPC loot too. */
	private static final Pattern PICKPOCKET = Pattern.compile("^You pick (?:the )?(.+)'s? pocket");
	private static final Set<String> ROYAL_TITANS = new HashSet<>(Arrays.asList("Branda the Fire Queen",
		"Eldric the Ice King"));
	/** The Loot Tracker-style event the Araxxor "Destroy" trigger listens to (Nid at 1/1,500, wiki Araxxor). */
	static final String ARAXXOR_DESTROY = "Araxxor (Destroy)";

	/** A kill already counted from one report, waiting for its other report. */
	private static final class KillNote
	{
		final String name;
		final int tick;
		/** The loot of the report it was counted from; null for a death without loot. */
		final java.util.Collection<net.runelite.client.game.ItemStack> items;
		/** For a casket rolled from its message: its reward window was read. */
		boolean windowRead;

		KillNote(String name, int tick, java.util.Collection<net.runelite.client.game.ItemStack> items)
		{
			this.name = name;
			this.tick = tick;
			this.items = items;
		}
	}

	private static final class ServerLoot
	{
		final String name;
		final java.util.Collection<net.runelite.client.game.ItemStack> items;
		final int tick;
		final int region;

		ServerLoot(String name, java.util.Collection<net.runelite.client.game.ItemStack> items, int tick, int region)
		{
			this.name = name;
			this.items = items;
			this.tick = tick;
			this.region = region;
		}
	}

	private final List<KillNote> recentKills = new ArrayList<>();
	/** NPC index -> {own damage, others' damage, others hit at all}, for whose kill a death without loot is. */
	private final Map<Integer, long[]> damageOn = new HashMap<>();
	/** Kills counted from the game's loot report alone: a ground loot report that comes later is the same kill. */
	private final List<KillNote> serverOnlyKills = new ArrayList<>();
	private int pickpocketTick = -100;
	private final List<ServerLoot> pendingServerLoot = new ArrayList<>();
	/** The unseen-items count the login hint last showed (-1: not shown yet this run). */
	private long unseenHinted = -1;
	/** A casket whose Loot Tracker event may not come (counts of 1,000 and more). */
	private final List<KillNote> pendingClueEvents = new ArrayList<>();
	private static final int CLUE_EVENT_WAIT = 10;
	private int araxxorDestroyTick = -1;
	private int araxxorGoneTick = -1;
	private int araxxorLootTick = -1;
	/** A clue-only kill after Destroy was counted as an Araxxor kill already. */
	private int araxxorKillCountedTick = -1;

	private static final int[] TOB_PARTY_SLOTS = {VarbitID.TOB_CLIENT_P0, VarbitID.TOB_CLIENT_P1,
		VarbitID.TOB_CLIENT_P2, VarbitID.TOB_CLIENT_P3, VarbitID.TOB_CLIENT_P4};

	/** Loot Tracker raid records -> RuneLite's saved Entry Mode count, which they include. */
	private static final Map<String, String> ENTRY_MODE_COUNTS = new HashMap<>();

	static
	{
		ENTRY_MODE_COUNTS.put("Theatre of Blood", "theatre of blood entry mode");
		ENTRY_MODE_COUNTS.put("Tombs of Amascut", "tombs of amascut entry mode");
	}

	/** Entrana (RuneLite's Discord plugin regions): caskets opened there give no tier uniques or equipment. */
	private static final Set<Integer> ENTRANA_REGIONS = new HashSet<>(Arrays.asList(11060, 11316));
	private static final Pattern GOD_PAGE = Pattern.compile("(?i)(Saradomin|Zamorak|Guthix|Bandos|Armadyl|Ancient) page \\d");

	/**
	 * wiki Reward casket (Mod Ash, 25 Jun 2020): on Entrana caskets exclude tier-specific uniques and most equippable
	 * items. The log items left are the shared, non-equippable ones: god pages, teleport scrolls, firelighters, the
	 * master scroll book, the dragonstone charge scroll and purple sweets.
	 */
	static boolean entranaCasketItem(String item)
	{
		String i = item.toLowerCase(Locale.ROOT);
		return GOD_PAGE.matcher(item).matches() || i.endsWith(" teleport") || i.contains("firelighter")
			|| i.startsWith("master scroll book") || i.equals("charge dragonstone jewellery scroll")
			|| i.equals("purple sweets");
	}

	/** The message of every reward from the Wintertodt cart, the Tempoross pool and the Rewards Guardian. */
	private static final String REWARD_LOOT_MESSAGE = "You found some loot: ";
	/** The Loot Tracker events of those searches. */
	private static final Set<String> REWARD_SEARCH_EVENTS = new HashSet<>(Arrays.asList(
		"Reward cart (Wintertodt)", "Reward pool (Tempoross)", "Guardians of the Rift"));
	/** Wiki Reward cart: "collect their rewards in batches of 5 per click with the Big-search option". */
	private static final int BIG_SEARCH_REWARDS = 5;
	/** The Loot Tracker reports the search at the next inventory change, normally the same or the next tick. */
	private static final int REWARD_MESSAGE_WINDOW = 2;
	private int rewardMessages;
	private int rewardMessageTick = -100;

	/** Loot Tracker events whose chances come from the run: the run is over once they are rolled. */
	private static final Map<String, String> RUN_EVENTS = new HashMap<>();

	static
	{
		RUN_EVENTS.put("Barrows", RunTracker.BARROWS);
		RUN_EVENTS.put("Chambers of Xeric", RunTracker.COX);
		RUN_EVENTS.put("Theatre of Blood", RunTracker.TOB);
		RUN_EVENTS.put("Tombs of Amascut", RunTracker.TOA);
		RUN_EVENTS.put("Doom of Mokhaiotl", RunTracker.DOOM);
		RUN_EVENTS.put("Fortis Colosseum", RunTracker.FORTIS);
		RUN_EVENTS.put("Fractured Archive", RunTracker.TFA);
	}
	/** "You have received 3 x Dragon bones." after Check on a collection log item (collection-log-luck plugin). */
	private static final Pattern CLOG_CHECK = Pattern.compile("^You have received ([\\d,]+) x (.+)\\.$");
	private static final Set<WorldType> UNTRACKED_WORLDS = EnumSet.of(WorldType.SEASONAL, WorldType.DEADMAN,
		WorldType.TOURNAMENT_WORLD, WorldType.BETA_WORLD, WorldType.NOSAVE_MODE, WorldType.QUEST_SPEEDRUNNING,
		WorldType.PVP_ARENA, WorldType.LAST_MAN_STANDING);
	/** "New item:<br>Dragon pickaxe" in the collection log pop-up (RuneLite ScreenshotPlugin). */
	private static final String CLOG_POPUP_PREFIX = "New item:";
	/** A pop-up this many ticks after the drop was recorded another way is that same drop. */
	private static final int CLOG_POPUP_WINDOW = 500;
	private static final int SAVE_EVERY_TICKS = 50;

	/** Items that count as one essence each when crafting runes. */
	private static final Set<String> ESSENCE = new HashSet<>(Arrays.asList(
		"rune essence", "pure essence", "daeyalt essence", "dark essence fragments"));

	@Inject
	private Client client;

	@Inject
	private SkillingDrynessConfig config;

	@Inject
	private ConfigManager configManager;

	@Inject
	private Gson gson;

	@Inject
	private ItemManager itemManager;

	@Inject
	private InfoBoxManager infoBoxManager;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private ChatMessageManager chatMessageManager;

	@Inject
	private ChatCommandManager chatCommandManager;

	@Inject
	private net.runelite.client.ui.overlay.OverlayManager overlayManager;

	private CollectionLogOverlay logOverlay;

	@Inject
	private ClientThread clientThread;

	private DrynessTracker tracker;
	/** Expanded source/item ids. Only touched on the Swing thread. */
	private Set<String> expanded = new HashSet<>();
	/** Ids the player collapsed by hand. Only touched on the Swing thread. */
	private Set<String> userCollapsed = new HashSet<>();
	private volatile List<PanelModel.GroupNode> lastModel = new ArrayList<>();
	/** The RuneScape profile whose progress is loaded, so it can be saved there when the profile changes. */
	private String loadedProfile;
	/** Set when the panel needs rebuilding; rebuilt at most once per tick. */
	private boolean panelDirty;
	/** Tick of a pet chat message, resolved at the end of the tick once that tick's rolls are known. */
	private int petMessageTick = -1;
	/** The pet message was the one for a pet already owned */
	private boolean duplicatePet;
	/** Pet messages on the tick of the last one */
	private int petMessages;
	/** Tracked item names that appeared in the inventory this tick, resolved at the end of the tick. */
	private final List<String> inventoryGains = new ArrayList<>();
	/** Lifetime counts seen in the game (kill-count messages, collection log headers), per NPC/event name. */
	private Map<String, Long> gameCounts = new HashMap<>();
	/** NPC index -> tick the player last fought it. */
	private final Map<Integer, Integer> engaged = new HashMap<>();
	/** NPC index -> a death that hasn't produced a loot event yet. */
	private final Map<Integer, PendingDeath> pendingDeaths = new HashMap<>();
	/** NPC index -> tick a kill was already counted without loot, so late loot doesn't count it twice. */
	private final Map<Integer, Integer> countedWithoutLoot = new HashMap<>();
	/** NPC index → tick its loot arrived. */
	private final Map<Integer, Integer> lootedRecently = new HashMap<>();
	private boolean notificationStarted;
	/** Touched on the Swing thread only. */
	private boolean importOpen;
	private boolean runesGainedThisTick;
	private final List<String> pendingClogItems = new ArrayList<>();
	/** When each waiting collection log item's message came. */
	private final Map<String, Integer> clogSeenTick = new HashMap<>();
	/** Glories that turned into 6-charge glories this tick (the fountain's message can come after the change). */
	private int gloriesChargedThisTick;
	/** Some saved data couldn't be read this session. */
	private boolean loadFailed;
	/** Saved keys that couldn't be read this session: left as they are. */
	private final Set<String> failedKeys = new HashSet<>();
	private final Set<String> staleItemKeys = new HashSet<>();
	/** Saved item name -> its key, from the last load. */
	private final Map<String, String> savedItemKeys = new HashMap<>();
	/** The tracker the saved progress was loaded into: a newer one that hasn't loaded yet must not save. */
	private DrynessTracker loadedTracker;
	/** Catch up from saved counts on the next logged-in tick. */
	private boolean catchUpPending;
	/** The panel changed while it was closed. */
	private volatile boolean panelStale = true;
	private final RunTracker runTracker = new RunTracker();
	private int lastStomachTick = -100;
	/** In a Fractured Archive raid (any party slot varbit set). */
	private boolean inFractured;
	private int lastGloryTick = -1;

	private static final class PendingDeath
	{
		final String name;
		final int tick;
		final int region;

		PendingDeath(String name, int tick, int region)
		{
			this.name = name;
			this.tick = tick;
			this.region = region;
		}
	}
	private DrynessPanel panel;
	private NavigationButton navButton;
	/** Item name -> its info box. Only items the current kill or action rolls for have one. */
	private final Map<String, DrynessInfoBox> infoBoxes = new HashMap<>();
	private Instant lastRollAt;
	private Map<Integer, Integer> lastInventory;
	private final Map<Skill, Integer> lastXp = new EnumMap<>(Skill.class);
	private final Set<Skill> xpGainedThisTick = EnumSet.noneOf(Skill.class);
	private int essenceUsedThisTick;
	private boolean dirty;
	/** A drop came this tick: save at the end of it. */
	private boolean saveSoon;
	/** Write every item on the next save (after moving from the old single "progress" key). */
	private boolean saveAllItems;
	private int ticksSinceSave;
	private int ticksSincePanel;

	private final DrynessTracker.Levels levels = new DrynessTracker.Levels()
	{
		@Override
		public int level(String skill)
		{
			Skill s = skill(skill);
			return s == null ? 1 : client.getRealSkillLevel(s);
		}

		@Override
		public boolean hasMaxExperience(String skill)
		{
			Skill s = skill(skill);
			return s != null && client.getSkillExperience(s) >= Experience.MAX_SKILL_XP;
		}

		@Override
		public int varbit(int id)
		{
			return client.getVarbitValue(id);
		}

		@Override
		public boolean awakened(String npc)
		{
			return awakenedBoss != null && withoutThe(npc).equalsIgnoreCase(withoutThe(awakenedBoss))
				&& client.getTickCount() - awakenedTick <= AWAKENED_WINDOW;
		}

		@Override
		public boolean skulled()
		{
			Player me = client.getLocalPlayer();
			int icon = me == null ? SkullIcon.NONE : me.getSkullIcon();
			// wiki Revenants: the high-risk world skull doesn't count; loot keys are carried while skulled
			// The Forinthry surge needs the amulet of avarice, which skulls you (wiki Forinthry surge)
			return icon == SkullIcon.SKULL || icon == SkullIcon.FORINTHRY_SURGE
				|| (icon >= SkullIcon.LOOT_KEYS_ONE && icon <= SkullIcon.LOOT_KEYS_FIVE)
				|| (icon >= SkullIcon.FORINTHRY_SURGE_KEYS_ONE && icon <= SkullIcon.FORINTHRY_SURGE_KEYS_FIVE);
		}

		@Override
		public boolean ringOfWealth()
		{
			// wiki Ring of wealth: any ring of wealth, charged or not, removes the mega-rare table's empty slots
			net.runelite.api.ItemContainer worn = client.getItemContainer(InventoryID.WORN);
			net.runelite.api.Item ring = worn == null ? null : worn.getItem(EquipmentInventorySlot.RING.getSlotIdx());
			return ring != null && ring.getId() > 0 && itemName(ring.getId()).startsWith("Ring of wealth");
		}

		@Override
		public boolean onSlayerTask(String task)
		{
			// Several tasks can count ("Araxytes|Spiders")
			String current = currentSlayerTask();
			return current != null && java.util.Arrays.stream(task.split("\\|")).anyMatch(current::equalsIgnoreCase);
		}

		@Override
		public long killCount(String npc)
		{
			long best = -1;
			for (Map.Entry<String, Long> e : gameCounts.entrySet())
			{
				if (e.getKey().equalsIgnoreCase(npc) || ("the " + e.getKey()).equalsIgnoreCase(npc))
				{
					best = Math.max(best, e.getValue());
				}
			}
			// RuneLite's chat commands plugin saves the last count it saw, lower-case and without "The"
			String name = npc.toLowerCase(Locale.ROOT);
			for (String key : new String[]{name, name.startsWith("the ") ? name.substring(4) : "the " + name})
			{
				String saved = configManager.getRSProfileConfiguration(CORE_KILLCOUNT_GROUP, key);
				if (saved != null && saved.trim().matches("\\d+"))
				{
					best = Math.max(best, Long.parseLong(saved.trim()));
				}
			}
			return best;
		}

		@Override
		public double contribution(String npc)
		{
			return runTracker.contribution(npc);
		}

		@Override
		public int teamSize(String npc)
		{
			return runTracker.teamSize(npc);
		}

		@Override
		public Map<String, Double> computedChances(String model)
		{
			return runTracker.chances(model, client::getVarbitValue, client::getVarpValue, tracker.getOwnedItems());
		}
	};

	@Provides
	SkillingDrynessConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(SkillingDrynessConfig.class);
	}

	@Override
	protected void startUp()
	{
		// Raid state is read again from the saved copy: what happened while disabled wasn't seen
		runStateProfile = null;
		tracker = new DrynessTracker(loadDefinitions());
		tracker.addPets(loadPets());
		// On the client thread, queued after a quick shutDown's final save of the previous instance
		clientThread.invoke(() ->
		{
			if (tracker != null)
			{
				loadProgress();
				// Enabled on a world already: no LOGGED_IN will tell which kind
				tracker.setMembersWorld(client.getGameState() != GameState.LOGGED_IN
					|| client.getWorldType().contains(WorldType.MEMBERS));
				refreshPanel();
			}
		});
		clientThread.invoke(this::baselineXp);
		// Enabled while logged in: no profile change will follow
		clientThread.invoke(() ->
		{
			if (client.getGameState() == GameState.LOGGED_IN && tracker != null)
			{
				catchUpPending = true;
				// The inventory as it is now, so the first change after enabling counts
				ItemContainer inv = client.getItemContainer(InventoryID.INV);
				if (inv != null)
				{
					lastInventory = counts(inv);
				}
			}
		});

		expanded = loadIdSet(EXPANDED_KEY);
		userCollapsed = loadIdSet(COLLAPSED_KEY);
		itemIds = loadItemIds();
		panel = new DrynessPanel(panelActions, this::applyIcon);
		panel.setOnShown(() -> clientThread.invoke(() ->
		{
			if (panelStale)
			{
				refreshPanel();
			}
		}));
		navButton = NavigationButton.builder()
			.tooltip("Collection Log Dryness")
			.icon(navIcon())
			.priority(8)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
		chatCommandManager.registerCommand(DRY_COMMAND, this::onDryCommand);
		logOverlay = new CollectionLogOverlay(this::overlayItem, item -> tracker == null ? null
			: tracker.getProgress().get(item), config::logOverlay, config::logOverlayRate);
		overlayManager.add(logOverlay);
		refreshPanel();
	}

	@Override
	protected void shutDown()
	{
		clientToolbar.removeNavigation(navButton);
		chatCommandManager.unregisterCommand(DRY_COMMAND);
		overlayManager.remove(logOverlay);
		iconCache.clear();
		panel = null;
		// Tracker state belongs to the client thread: save and tear down there
		DrynessTracker stopping = tracker;
		clientThread.invoke(() ->
		{
			// Always save what this instance had, even if the plugin was started again meanwhile: the new instance's
			// load is queued after this task
			if (tracker == stopping && stopping != null)
			{
				// Kills still waiting for loot, then drops waiting for their roll
				flushPendingDeaths();
			}
			saveProgress(stopping);
			if (loadedTracker == stopping)
			{
				loadedTracker = null;
			}
			if (tracker != stopping)
			{
				// Started again before this ran: the new instance's state is not ours to clear
				return;
			}
			infoBoxes.values().forEach(infoBoxManager::removeInfoBox);
			infoBoxes.clear();
			clearSessionState();
			tracker = null;
		});
	}

	/** State that belongs to one login session and one account. */
	private void clearSessionState()
	{
		lastRollAt = null;
		lastInventory = null;
		lastXp.clear();
		xpGainedThisTick.clear();
		essenceUsedThisTick = 0;
		engaged.clear();
		pendingDeaths.clear();
		countedWithoutLoot.clear();
		lootedRecently.clear();
		runTracker.reset();
		notificationStarted = false;
		inventoryGains.clear();
		pendingClogItems.clear();
		clogSeenTick.clear();
		petMessageTick = -1;
		recentKills.clear();
		serverOnlyKills.clear();
		pendingServerLoot.clear();
		lootCopies.clear();
		damageOn.clear();
		lastSlayerTask = null;
		lastSlayerTarget = -1;
		araxxorDestroyTick = -1;
		araxxorGoneTick = -1;
		rewardMessages = 0;
		awakenedBoss = null;
		pendingClueEvents.clear();
	}

	/** Item name -> item id, for icons (generated by tools/fetch_item_ids.py). */
	private Map<String, Integer> itemIds = new HashMap<>();
	/** Scaled icons, so redraws don't rescale. */
	private final Map<String, javax.swing.ImageIcon> iconCache = new HashMap<>();

	private Map<String, Integer> loadItemIds()
	{
		try (InputStream in = SkillingDrynessPlugin.class.getResourceAsStream("item_ids.json");
			Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8))
		{
			Map<String, Integer> ids = gson.fromJson(reader, new TypeToken<HashMap<String, Integer>>()
			{
			}.getType());
			Map<String, Integer> byKey = new HashMap<>();
			if (ids != null)
			{
				ids.forEach((name, id) ->
				{
					byKey.put(name.toLowerCase(Locale.ROOT), id);
					namesById.put(id, name);
				});
			}
			// Other charge states of a tracked item: the casket gives the (t4) glory, the log shows it as (t)
			ID_ALIASES.forEach((alias, id) ->
			{
				String name = namesById.get(id);
				if (name != null)
				{
					namesById.putIfAbsent(alias, name);
				}
			});
			return byKey;
		}
		catch (Exception e)
		{
			log.warn("Unable to load item ids", e);
			return new HashMap<>();
		}
	}

	private String lastSlayerTask;
	private int lastSlayerTarget = -1;
	private int lastSlayerTaskTick = -100;
	private static final int SLAYER_TASK_GRACE = 20;

	/** "The Leviathan" -> "Leviathan": kill count messages and NPC names don't agree on the article. */
	private static String withoutThe(String name)
	{
		return name.regionMatches(true, 0, "the ", 0, 4) ? name.substring(4) : name;
	}

	/** The current Slayer task's name ("Drakes"), the way RuneLite's Slayer plugin reads it; null without one. */
	private String currentSlayerTask()
	{
		int tick = client.getTickCount();
		if (client.getVarpValue(VarPlayerID.SLAYER_COUNT) <= 0)
		{
			// The task's last kill: the count is already 0 when its loot arrives
			return tick - lastSlayerTaskTick <= SLAYER_TASK_GRACE ? lastSlayerTask : null;
		}
		int target = client.getVarpValue(VarPlayerID.SLAYER_TARGET);
		if (target == lastSlayerTarget && lastSlayerTask != null)
		{
			lastSlayerTaskTick = tick;
			return lastSlayerTask;
		}
		try
		{
			List<Integer> rows = client.getDBRowsByValue(DBTableID.SlayerTask.ID, DBTableID.SlayerTask.COL_ID, 0,
				target);
			String task = rows.isEmpty() ? null
				: (String) client.getDBTableField(rows.get(0), DBTableID.SlayerTask.COL_NAME_UPPERCASE, 0)[0];
			lastSlayerTask = task;
			lastSlayerTarget = target;
			lastSlayerTaskTick = tick;
			return task;
		}
		catch (RuntimeException e)
		{
			log.debug("Unable to read the Slayer task", e);
			return null;
		}
	}

	/** Item id -> the id in item_ids.json it is the same collection log item as. */
	private static final Map<Integer, Integer> ID_ALIASES = new HashMap<>();

	static
	{
		for (int glory : new int[]{ItemID.TRAIL_AMULET_OF_GLORY, ItemID.TRAIL_AMULET_OF_GLORY_1,
			ItemID.TRAIL_AMULET_OF_GLORY_2, ItemID.TRAIL_AMULET_OF_GLORY_3, ItemID.TRAIL_AMULET_OF_GLORY_4,
			ItemID.TRAIL_AMULET_OF_GLORY_5})
		{
			ID_ALIASES.put(glory, ItemID.TRAIL_AMULET_OF_GLORY_6);
		}
		// item_ids.json used these ids for the pets before the log's own ids: still the same item
		ID_ALIASES.put(ItemID.BLOATPET, ItemID.VERZIKPET);
		ID_ALIASES.put(ItemID.VASAPET, ItemID.OLMPET);
		ID_ALIASES.put(ItemID.WARDENPET_ELIDINIS_DESTROYED, ItemID.WARDENPET_TUMEKEN);
	}

	/** Item id -> tracked item name, from item_ids.json (the reverse of itemIds). */
	private Map<Integer, String> namesById = new HashMap<>();

	/**
	 * Leagues, Deadman, tournament, beta, no-save and speedrunning worlds have their own drop rates or don't keep what
	 * you get, so nothing is counted there.
	 */
	private boolean tracksThisWorld()
	{
		return java.util.Collections.disjoint(client.getWorldType(), UNTRACKED_WORLDS);
	}

	/**
	 * The name the plugin uses for an item id: the tracked collection log name when the id is known (so "Trident of
	 * the seas (full)" is recognised as "Trident of the Seas"), otherwise the game's own name.
	 */
	private String itemName(int id)
	{
		String known = namesById.get(id);
		// The members name: on free-to-play worlds getName() is "Members object" for members items
		return known != null ? known : itemManager.getItemComposition(id).getMembersName();
	}

	private Integer itemId(String item)
	{
		return item == null ? null : itemIds.get(item.toLowerCase(Locale.ROOT));
	}

	/** Sets an item's icon on a panel label. Runs on the Swing thread; images load asynchronously. */
	private void applyIcon(String item, int width, int height, javax.swing.JLabel target)
	{
		Integer id = itemId(item);
		if (id == null)
		{
			return;
		}
		String key = id + "@" + width + "x" + height;
		javax.swing.ImageIcon cached = iconCache.get(key);
		if (cached != null)
		{
			target.setIcon(cached);
			return;
		}
		net.runelite.client.util.AsyncBufferedImage image = itemManager.getImage(id);
		// Only cache once the image has really loaded; until then it is blank
		image.onLoaded(() -> SwingUtilities.invokeLater(() ->
		{
			javax.swing.ImageIcon icon = new javax.swing.ImageIcon(
				net.runelite.client.util.ImageUtil.resizeImage(image, width, height, true));
			iconCache.put(key, icon);
			target.setIcon(icon);
		}));
	}

	/** Every pet in the collection log, so pet messages are attributed to boss pets too. */
	private List<String> loadPets()
	{
		try (InputStream in = SkillingDrynessPlugin.class.getResourceAsStream("pets.json");
			Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8))
		{
			List<String> pets = gson.fromJson(reader, new TypeToken<List<String>>()
			{
			}.getType());
			return pets == null ? new ArrayList<>() : pets;
		}
		catch (Exception e)
		{
			log.warn("Unable to load pet list", e);
			return new ArrayList<>();
		}
	}

	/** Records current experience so the first change after enabling the plugin mid-session counts as a drop. */
	private void baselineXp()
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		for (Skill skill : Skill.values())
		{
			if (!"OVERALL".equals(skill.name()))
			{
				lastXp.put(skill, client.getSkillExperience(skill));
			}
		}
	}

	private SourceDefinitions loadDefinitions()
	{
		try (InputStream in = SkillingDrynessPlugin.class.getResourceAsStream("sources.json");
			Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
			InputStream runIn = SkillingDrynessPlugin.class.getResourceAsStream("run_sources.json");
			Reader runReader = new InputStreamReader(runIn, StandardCharsets.UTF_8))
		{
			SourceDefinitions definitions = gson.fromJson(reader, SourceDefinitions.class);
			// Raids, Barrows and other rewards whose chances come from the run (see RunRewards)
			definitions.sources.addAll(gson.fromJson(runReader, SourceDefinitions.class).sources);
			return definitions;
		}
		catch (Exception e)
		{
			log.error("Unable to load skilling dryness source definitions", e);
			return new SourceDefinitions();
		}
	}

	private void loadProgress()
	{
		loadFailed = false;
		failedKeys.clear();
		loadedProfile = configManager.getRSProfileKey();
		saveAllItems = false;
		// Changes noted for the previous account's items aren't this account's; renames made while loading are
		tracker.takeTouched();
		staleItemKeys.clear();
		savedItemKeys.clear();
		for (String moved : tracker.setProgress(loadItemProgress()))
		{
			// Renamed in the data: saved again under the new name, the old key goes (only once its data moved)
			String key = savedItemKeys.get(moved);
			if (key != null)
			{
				staleItemKeys.add(key);
			}
		}
		loadedTracker = tracker;
		tracker.setOwned(readJson(OWNED_KEY, OWNED_TYPE));
		tracker.setLogSeen(readJson(LOG_SEEN_KEY, OWNED_TYPE));
		tracker.setActivityCounts(readJson(ACTIVITY_COUNTS_KEY, COUNTS_TYPE));
		tracker.setImportedCounts(readJson(IMPORTED_COUNTS_KEY, COUNTS_TYPE));
		Map<String, Long> counts = readJson(GAME_COUNTS_KEY, COUNTS_TYPE);
		gameCounts = counts == null ? new HashMap<>() : counts;
		if (loadedProfile != null && !loadedProfile.equals(runStateProfile))
		{
			// This account's raid state, whatever account the plugin had before (a switch, a restart, a disable).
			// Not on a relog to the same account: a raid can be rejoined, and its state is newer than the saved one.
			runTracker.clearAccount();
			runTracker.restore(readJson(RUN_STATE_KEY, RunTracker.SavedState.class));
			runStateProfile = loadedProfile;
			savedRunState = gson.toJson(runTracker.savedState());
		}
		Map<String, Long> toaCounts = new HashMap<>();
		for (String key : new String[]{"tombs of amascut", "tombs of amascut entry mode", "tombs of amascut expert mode"})
		{
			String v = configManager.getRSProfileConfiguration(CORE_KILLCOUNT_GROUP, key);
			try
			{
				if (v != null)
				{
					toaCounts.put(key, Long.parseLong(v.trim()));
				}
			}
			catch (NumberFormatException e)
			{
				log.debug("Unreadable kill count {}={}", key, v);
			}
		}
		runTracker.seedToaCounts(toaCounts);
		dirty = false;
	}

	private void saveProgress()
	{
		saveProgress(tracker);
	}

	private void saveProgress(DrynessTracker tracker)
	{
		if (tracker != null && tracker == loadedTracker && loadedProfile != null && loadedProfile.equals(runStateProfile))
		{
			// Raid state changes without other changes (a raid starting): saved whenever it differs
			String runState = gson.toJson(runTracker.savedState());
			if (!runState.equals(savedRunState))
			{
				saveJson(RUN_STATE_KEY, () -> runState);
				savedRunState = runState;
			}
		}
		boolean countsChanged = tracker != null && tracker.takeCountsChanged();
		if ((!dirty && !countsChanged) || tracker == null || loadedProfile == null || tracker != loadedTracker)
		{
			return;
		}
		// Save to the profile the progress was loaded from, even if the client has switched profiles already.
		// One key per item (like the Loot Tracker's records): small values, only changed ones are written, and two
		// clients on one account only overwrite the items both of them changed.
		// Only the items that changed: serialising every item is slow with long histories
		Set<String> touched = tracker.takeTouched();
		for (Map.Entry<String, ItemProgress> e : tracker.getProgress().entrySet())
		{
			if (saveAllItems || touched.contains(e.getKey()))
			{
				saveJson(itemKey(e.getKey()), () -> gson.toJson(e.getValue()));
			}
		}
		saveAllItems = false;
		for (String stale : staleItemKeys)
		{
			configManager.unsetConfiguration(SkillingDrynessConfig.GROUP, loadedProfile, stale);
		}
		staleItemKeys.clear();
		if (configManager.getConfiguration(SkillingDrynessConfig.GROUP, loadedProfile, PROGRESS_KEY) != null
			&& !failedKeys.contains(PROGRESS_KEY))
		{
			// Moved to per-item keys
			configManager.unsetConfiguration(SkillingDrynessConfig.GROUP, loadedProfile, PROGRESS_KEY);
		}
		saveJson(OWNED_KEY, () -> gson.toJson(tracker.getOwned(), OWNED_TYPE));
		saveJson(LOG_SEEN_KEY, () -> gson.toJson(tracker.getLogSeen(), OWNED_TYPE));
		saveJson(ACTIVITY_COUNTS_KEY, () -> gson.toJson(tracker.getActivityCounts(), COUNTS_TYPE));
		saveJson(IMPORTED_COUNTS_KEY, () -> gson.toJson(tracker.getImportedCounts(), COUNTS_TYPE));
		saveJson(GAME_COUNTS_KEY, () -> gson.toJson(gameCounts, COUNTS_TYPE));
		dirty = false;
	}

	/** Saves one key; a key that couldn't be read is left alone (it is kept for a fix), and one failure doesn't stop the rest. */
	private void saveJson(String key, java.util.function.Supplier<String> json)
	{
		if (failedKeys.contains(key))
		{
			return;
		}
		try
		{
			save(key, json.get());
		}
		catch (RuntimeException e)
		{
			log.warn("Unable to save {}", key, e);
		}
	}

	private static String itemKey(String item)
	{
		// Dots separate the parts of a config key
		return ITEM_KEY_PREFIX + item.replace(".", "%2E");
	}

	/** Progress per item; saves from before per-item keys have one "progress" map. */
	private Map<String, ItemProgress> loadItemProgress()
	{
		Map<String, ItemProgress> progress = new LinkedHashMap<>();
		Map<String, ItemProgress> legacy = readJson(PROGRESS_KEY, PROGRESS_TYPE);
		if (legacy != null)
		{
			progress.putAll(legacy);
			saveAllItems = true;
		}
		if (loadedProfile != null)
		{
			for (String key : configManager.getRSProfileConfigurationKeys(SkillingDrynessConfig.GROUP, loadedProfile,
				ITEM_KEY_PREFIX))
			{
				// The keys come back with the prefix, as the Loot Tracker reads its "drops_" records
				if (!key.startsWith(ITEM_KEY_PREFIX) || key.endsWith("_backup"))
				{
					continue;
				}
				ItemProgress p = readJson(key, ItemProgress.class);
				if (p != null)
				{
					// Per-item keys are newer than the old map
					String name = key.substring(ITEM_KEY_PREFIX.length()).replace("%2E", ".");
					progress.put(name, p);
					savedItemKeys.put(name, key);
				}
			}
		}
		return progress;
	}

	private void save(String key, String json)
	{
		configManager.setConfiguration(SkillingDrynessConfig.GROUP, loadedProfile, key, json);
	}


	private <T> T readJson(String key, Type type)
	{
		String json = configManager.getRSProfileConfiguration(SkillingDrynessConfig.GROUP, key);
		if (json == null)
		{
			return null;
		}
		try
		{
			return gson.fromJson(json, type);
		}
		catch (RuntimeException e)
		{
			// The next save would overwrite it: keep the unreadable data under a backup key so it isn't lost (the
			// first unreadable copy; later ones would only be the empty data saved since)
			String backup = key + "_backup";
			log.warn("Unable to read saved {}, kept as {}", key, backup, e);
			if (configManager.getRSProfileConfiguration(SkillingDrynessConfig.GROUP, backup) == null)
			{
				configManager.setRSProfileConfiguration(SkillingDrynessConfig.GROUP, backup, json);
			}
			if (key.startsWith(ITEM_KEY_PREFIX))
			{
				// One item: it starts again from the backup's point; the shared counts still stop catch-up from
				// adding its history twice, so it can be saved again
				return null;
			}
			// Not overwritten by later saves, so the next session doesn't load it as empty and count everything again
			failedKeys.add(key);
			loadFailed = true;
			return null;
		}
	}

	private Set<String> loadIdSet(String key)
	{
		String json = configManager.getConfiguration(SkillingDrynessConfig.GROUP, key);
		try
		{
			Set<String> set = json == null ? null : gson.fromJson(json, STRING_SET_TYPE);
			return set == null ? new HashSet<>() : set;
		}
		catch (RuntimeException e)
		{
			return new HashSet<>();
		}
	}

	private void saveExpanded()
	{
		configManager.setConfiguration(SkillingDrynessConfig.GROUP, EXPANDED_KEY,
			gson.toJson(expanded, STRING_SET_TYPE));
		configManager.setConfiguration(SkillingDrynessConfig.GROUP, COLLAPSED_KEY,
			gson.toJson(userCollapsed, STRING_SET_TYPE));
	}

	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		clientThread.invoke(() ->
		{
			if (tracker == null)
			{
				return;
			}
			flushPendingDeaths();
			saveProgress();
			infoBoxes.values().forEach(infoBoxManager::removeInfoBox);
			infoBoxes.clear();
			clearSessionState();
			tracker.clearSession();

			loadProgress();
			unseenHinted = -1;
			// Logged out (no profile), or levels and varbits not loaded yet: catch up on the first logged-in tick
			catchUpPending = configManager.getRSProfileKey() != null;
			refreshPanel();
		});
	}

	/**
	 * After logging in: the kill and lap counts RuneLite's chat commands plugin saved for this account (it keeps the
	 * last count it saw of every boss and course), plus the counts this plugin saw, fill in missed rolls.
	 */
	private void catchUpFromSavedCounts()
	{
		if (loadFailed)
		{
			// Without the saved counts, catching up would count everything again
			chatMessageManager.queue(QueuedMessage.builder()
				.type(ChatMessageType.CONSOLE)
				.runeLiteFormattedMessage("Collection Log Dryness: some saved progress couldn't be read and was kept as a "
					+ "backup; missed rolls are not filled in this session.")
				.build());
			return;
		}
		if (!tracksThisWorld())
		{
			return;
		}
		if ("false".equals(configManager.getConfiguration("runelite", "loottrackerplugin")))
		{
			// Chests, caskets, crates, reward pools and pickpockets are counted from its events
			chatMessageManager.queue(QueuedMessage.builder()
				.type(ChatMessageType.CONSOLE)
				.runeLiteFormattedMessage("Collection Log Dryness: turn on RuneLite's Loot Tracker plugin, or clue "
					+ "caskets, chests, raids and reward pools won't be counted.")
				.build());
		}
		if (!config.catchUpFromCounts())
		{
			return;
		}
		long unseen = tracker.getProgress().entrySet().stream()
			.filter(e -> e.getValue().rolls > 0 && !tracker.getLogSeen().contains(e.getKey()))
			.count();
		// Once per client run, and again only when more items wait to be seen
		if ((tracker.getLogSeen().isEmpty() || unseen > 0) && unseen > unseenHinted)
		{
			unseenHinted = unseen;
			chatMessageManager.queue(QueuedMessage.builder()
				.type(ChatMessageType.CONSOLE)
				.runeLiteFormattedMessage("Collection Log Dryness: open each collection log page you're working on once "
					+ "(bosses, Slayer, clues...)" + (unseen > 0 ? ": " + unseen + " items with rolls haven't been seen yet" : "")
					+ ". Then items you already have are hidden, and earlier kills can be added for the others.")
				.build());
		}
		Map<String, Long> counts = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		readCoreKillCounts(counts);
		gameCounts.forEach((name, n) -> counts.merge(name, n, Math::max));
		long total = 0;
		for (Map.Entry<String, Long> e : counts.entrySet())
		{
			total += tracker.catchUp(e.getKey(), e.getValue(), 0, levels).stream()
				.mapToLong(DrynessTracker.ImportCandidate::getCount).max().orElse(0);
		}
		if (total > 0)
		{
			changed();
			chatMessageManager.queue(QueuedMessage.builder()
				.type(ChatMessageType.CONSOLE)
				.runeLiteFormattedMessage(new ChatMessageBuilder().append(ChatColorType.NORMAL)
					.append("Collection Log Dryness: added " + Format.count(total, "earlier roll")
						+ " from your saved kill and lap counts (right-click an item to remove them).").build())
				.build());
		}
	}

	/** Kill and lap counts saved by RuneLite's chat commands plugin ("killcount" group, lower-case names). */
	private void readCoreKillCounts(Map<String, Long> counts)
	{
		String profile = configManager.getRSProfileKey();
		if (profile == null)
		{
			return;
		}
		Map<String, Long> saved = new HashMap<>();
		for (String key : configManager.getRSProfileConfigurationKeys(CORE_KILLCOUNT_GROUP, profile, ""))
		{
			String value = configManager.getRSProfileConfiguration(CORE_KILLCOUNT_GROUP, key);
			try
			{
				if (value != null)
				{
					saved.put(key, Long.parseLong(value.trim()));
				}
			}
			catch (NumberFormatException e)
			{
				log.debug("Unreadable kill count {}={}", key, value);
			}
		}
		// Raid modes are saved separately ("tombs of amascut expert mode"): one chest activity for all of them
		// RuneLite saves "guardians of the rift" from "Amount of Rifts you have closed": not the reward searches
		saved.remove("guardians of the rift");
		// "doom of mokhaiotl" is the deepest delve level reached (DOM_LEVEL_HIGHSCORES): not a number of claims
		saved.remove("doom of mokhaiotl");
		// The thread and jewel protection counts every ToA mode together
		runTracker.seedToaCounts(saved);
		DrynessTracker.combineRaidModes(saved).forEach((key, n) ->
		{
			if (tracker.hasActivity(key))
			{
				counts.merge(key, n, Math::max);
			}
		});
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOADING || event.getGameState() == GameState.HOPPING)
		{
			adventureLogOwner = null;
		}
		if (event.getGameState() == GameState.LOGGED_IN && tracker != null)
		{
			tracker.setMembersWorld(client.getWorldType().contains(WorldType.MEMBERS));
		}
		if (event.getGameState() == GameState.LOGIN_SCREEN || event.getGameState() == GameState.HOPPING)
		{
			// Kills still waiting to see if loot follows won't get any now
			flushPendingDeaths();
			saveProgress();
			clearSessionState();
			// Tick-based windows (pending clicks, recent drops) mustn't carry over a logout or hop
			if (tracker != null)
			{
				tracker.clearSession(false);
			}
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (SkillingDrynessConfig.GROUP.equals(event.getGroup()) && !PROGRESS_KEY.equals(event.getKey())
			&& (event.getKey() == null || (!event.getKey().endsWith("_backup") && !event.getKey().startsWith(ITEM_KEY_PREFIX)))
			&& !OWNED_KEY.equals(event.getKey()) && !LOG_SEEN_KEY.equals(event.getKey())
			&& !EXPANDED_KEY.equals(event.getKey())
			&& !COLLAPSED_KEY.equals(event.getKey())
			&& !ACTIVITY_COUNTS_KEY.equals(event.getKey()) && !GAME_COUNTS_KEY.equals(event.getKey())
			&& !IMPORTED_COUNTS_KEY.equals(event.getKey()) && !RUN_STATE_KEY.equals(event.getKey()))
		{
			clientThread.invoke(() ->
			{
				refreshPanel();
				if (!config.showInfoBox())
				{
					infoBoxes.values().forEach(infoBoxManager::removeInfoBox);
					infoBoxes.clear();
				}
			});
		}
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		if (catchUpPending && client.getGameState() == GameState.LOGGED_IN && tracker != null)
		{
			catchUpPending = false;
			catchUpFromSavedCounts();
		}
		if (tracksThisWorld())
		{
			runTracker.onRegion(currentRegion());
			boolean inRaid = false;
			for (int id : TFA_PARTY_SLOTS)
			{
				inRaid |= client.getVarbitValue(id) > 0;
			}
			int tobParty = 0;
			for (int id : TOB_PARTY_SLOTS)
			{
				tobParty += client.getVarbitValue(id) > 0 ? 1 : 0;
			}
			runTracker.onTobParty(tobParty);
			int tfaParty = 0;
			for (int id : TFA_PARTY_SLOTS)
			{
				tfaParty += client.getVarbitValue(id) > 0 ? 1 : 0;
			}
			runTracker.onTfaParty(tfaParty);
			if (inRaid && !inFractured)
			{
				runTracker.onFracturedStart();
			}
			inFractured = inRaid;
		}
		readAdventureLogOwner();
		processXpDrops();
		if (tracksThisWorld())
		{
			// Remembered while on task, so the task's last kill (count already 0 at its loot) keeps it
			currentSlayerTask();
		}
		processDeathsWithoutLoot();
		resolveDrops();
		// At most every 3 ticks: rebuilding the tree on every roll makes the sidebar lag while skilling
		if (panelDirty && ++ticksSincePanel >= 3)
		{
			panelDirty = false;
			ticksSincePanel = 0;
			refreshPanel();
		}

		if (saveSoon || ++ticksSinceSave >= SAVE_EVERY_TICKS)
		{
			ticksSinceSave = 0;
			saveSoon = false;
			saveProgress();
		}

		Instant cutoff = Instant.now().minus(Duration.ofMinutes(config.infoBoxTimeout()));
		if (!infoBoxes.isEmpty() && (lastRollAt == null || lastRollAt.isBefore(cutoff)))
		{
			infoBoxes.values().forEach(infoBoxManager::removeInfoBox);
			infoBoxes.clear();
		}
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		if (!tracksThisWorld())
		{
			return;
		}
		Integer before = lastXp.put(event.getSkill(), event.getXp());
		// The first update after logging in is the baseline, not a gain
		if (before != null && event.getXp() > before)
		{
			xpGainedThisTick.add(event.getSkill());
		}
	}

	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		if (!tracksThisWorld())
		{
			return;
		}
		MenuAction action = event.getMenuAction();
		boolean gameObject = action == MenuAction.GAME_OBJECT_FIRST_OPTION
			|| action == MenuAction.GAME_OBJECT_SECOND_OPTION || action == MenuAction.GAME_OBJECT_THIRD_OPTION
			|| action == MenuAction.GAME_OBJECT_FOURTH_OPTION || action == MenuAction.GAME_OBJECT_FIFTH_OPTION
			// Using an inventory item on an object, e.g. a bird's egg on the Woodcutting Guild shrine
			|| action == MenuAction.WIDGET_TARGET_ON_GAME_OBJECT;
		// Inventory item options (e.g. Open on a Mystery box) are widget ops
		boolean item = action == MenuAction.CC_OP || action == MenuAction.CC_OP_LOW_PRIORITY;
		// NPC options, e.g. Talk-to on the Sandwich lady
		boolean npc = action == MenuAction.NPC_FIRST_OPTION || action == MenuAction.NPC_SECOND_OPTION
			|| action == MenuAction.NPC_THIRD_OPTION || action == MenuAction.NPC_FOURTH_OPTION
			|| action == MenuAction.NPC_FIFTH_OPTION;
		boolean walk = action == MenuAction.WALK;
		if (gameObject || npc || walk)
		{
			// A new action in the game world replaces the one an earlier click was waiting on
			tracker.cancelPendingXpClicks();
		}
		if (!gameObject && !item && !npc)
		{
			return;
		}
		int tick = client.getTickCount();
		if (item && "Pop".equals(event.getMenuOption()) && runTracker.onEggPopped(event.getItemId()))
		{
			onRolled(tracker.handleComputed(RunTracker.MAGGOT_EGG, tick, levels));
		}
		else if (npc && "Open-stomach".equals(event.getMenuOption())
			&& "Maggot King".equals(Text.removeTags(event.getMenuTarget())) && tick - lastStomachTick > 10)
		{
			// One roll per corpse: repeated clicks while walking to it don't count again
			lastStomachTick = tick;
			onRolled(tracker.handleComputed(RunTracker.MAGGOT_STOMACH, tick, levels));
		}
		if (npc && "Destroy".equals(event.getMenuOption()) && "Araxxor".equals(Text.removeTags(event.getMenuTarget())))
		{
			// Counted once the corpse is gone without loot (the confirmation can still be declined)
			araxxorDestroyTick = client.getTickCount();
			araxxorGoneTick = -1;
		}
		// For NPC options getId() is the NPC's index and for item options the op number: not an object id
		onRolled(tracker.handleMenuClick(event.getMenuOption(), Text.removeTags(event.getMenuTarget()),
			gameObject ? event.getId() : -1, client.getTickCount(), levels));
	}

	/**
	 * XP drops and inventory changes of one tick arrive in no fixed order, so they are combined here, once per tick.
	 */
	private void processXpDrops()
	{
		int tick = client.getTickCount();
		// At 200m experience there is no XP drop; crafting still uses essence
		// (only when runes came in too: banking, dropping or filling pouches also takes essence out)
		if (essenceUsedThisTick > 0 && runesGainedThisTick && !xpGainedThisTick.contains(Skill.RUNECRAFT)
			&& client.getSkillExperience(Skill.RUNECRAFT) >= Experience.MAX_SKILL_XP)
		{
			xpGainedThisTick.add(Skill.RUNECRAFT);
		}
		runesGainedThisTick = false;
		gloriesChargedThisTick = 0;
		if (!xpGainedThisTick.isEmpty())
		{
			int region = currentRegion();
			for (Skill skill : xpGainedThisTick)
			{
				onRolled(tracker.handleXpDrop(skill.name(), tick, essenceUsedThisTick, region, levels));
			}
		}
		xpGainedThisTick.clear();
		essenceUsedThisTick = 0;

		for (DrynessTracker.PendingAction harvest : tracker.harvestsAwaitingEmpty())
		{
			if (!objectShows(harvest.getObjectId(), harvest.getTarget()))
			{
				onRolled(tracker.harvestEmptied(harvest, tick, levels));
			}
		}
		tracker.expirePending(tick);
	}

	/** Whether a (patch) object currently shows the given name; patches change their look through impostors. */
	private boolean objectShows(int objectId, String name)
	{
		ObjectComposition def = client.getObjectDefinition(objectId);
		if (def == null)
		{
			return false;
		}
		if (def.getImpostorIds() != null)
		{
			def = def.getImpostor();
		}
		return def != null && name.equalsIgnoreCase(def.getName());
	}

	private int currentRegion()
	{
		Player player = client.getLocalPlayer();
		if (player == null)
		{
			return -1;
		}
		return WorldPoint.fromLocalInstance(client, player.getLocalLocation()).getRegionID();
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		if (!tracksThisWorld())
		{
			return;
		}
		ChatMessageType type = event.getType();
		if (type == ChatMessageType.FRIENDSCHATNOTIFICATION)
		{
			// The CoX completion line with its duration comes as this type (RuneLite RaidsPlugin)
			runTracker.onChat(Text.removeTags(event.getMessage()));
			return;
		}
		if (type != ChatMessageType.GAMEMESSAGE && type != ChatMessageType.SPAM && type != ChatMessageType.MESBOX)
		{
			return;
		}

		String message = Text.removeTags(event.getMessage());
		int tick = client.getTickCount();

		runTracker.onChat(message);
		Set<String> rolledFromMessage = new HashSet<>();
		if (PICKPOCKET.matcher(message).find())
		{
			pickpocketTick = tick;
		}
		if (message.startsWith(REWARD_LOOT_MESSAGE))
		{
			// One message per reward: a Big-search takes 5, which the Loot Tracker reports as one event
			if (tick - rewardMessageTick > REWARD_MESSAGE_WINDOW)
			{
				rewardMessages = 0;
			}
			rewardMessages++;
			rewardMessageTick = tick;
		}
		Map<String, Long> countsSeen = new LinkedHashMap<>();
		Matcher kc = KILL_COUNT.matcher(message);
		if (kc.find())
		{
			Matcher awakened = AWAKENED_BOSS.matcher(kc.group(1));
			if (awakened.matches())
			{
				// The kill count message comes as the boss dies, before its loot appears
				awakenedBoss = awakened.group(1);
				awakenedTick = tick;
			}
			countsSeen.put(kc.group(1), parseCount(kc.group(2)));
		}
		Matcher chest = CHEST_COUNT.matcher(message);
		if (chest.find())
		{
			// Matched case-insensitively against Loot Tracker event names such as "Brimstone Chest"
			countsSeen.put(chest.group(1), parseCount(chest.group(2)));
		}
		Matcher clue = CLUE_COUNT.matcher(message);
		if (clue.find())
		{
			long clues = parseCount(clue.group(1));
			countsSeen.put(clueEvent(clue.group(2)), clues);
			if (clues < 1000)
			{
				// The Loot Tracker reads this casket's reward window: an earlier 1,000+ casket's wait is over
				pendingClueEvents.clear();
			}
			if (clues >= 1000)
			{
				// The Loot Tracker reads this message with "[0-9]+", so "1,234" gets no casket event from it
				// No Loot Tracker event can come: roll now, before this tick's collection log message is resolved
				String casket = clueEvent(clue.group(2));
				onRolled(tracker.handleLoot(casket, 1, tick, levels, ENTRANA_REGIONS.contains(currentRegion())
					? SkillingDrynessPlugin::entranaCasketItem : null));
				rolledFromMessage.add(casket);
				pendingClueEvents.add(new KillNote(casket, tick, null));
			}
		}
		if (!countsSeen.isEmpty())
		{
			gameCounts.putAll(countsSeen);
			dirty = true;
		}

		Matcher check = CLOG_CHECK.matcher(message);
		if (type == ChatMessageType.GAMEMESSAGE && check.matches() && config.checkInCollectionLog()
			&& tracker.isTracked(check.group(2)))
		{
			chatMessageManager.queue(QueuedMessage.builder()
				.type(ChatMessageType.CONSOLE)
				.runeLiteFormattedMessage(drynessLine(check.group(2)))
				.build());
			return;
		}

		if ((message.startsWith("You hold your jewellery against the fountain")
			|| message.startsWith("The power of the fountain is transferred into an amulet of eternal glory"))
			&& lastGloryTick != tick)
		{
			// Both messages can come for one charge
			lastGloryTick = tick;
			onRolled(tracker.handleComputed(RunTracker.FOUNTAIN_OF_RUNE,
				Math.max(chargeableGlories(), gloriesChargedThisTick), tick, levels));
		}

		Matcher clog = COLLECTION_LOG.matcher(message);
		if (clog.find())
		{
			// Handled at the end of the tick, after the loot of the same tick (whose roll belongs to this drop)
			pendingClogItems.add(clog.group(1).trim());
			return;
		}

		if (PET_MESSAGE.matcher(message).find())
		{
			petMessages = petMessageTick == tick ? petMessages + 1 : 1;
			petMessageTick = tick;
			// A pet you already have: the log gets no new item
			duplicatePet = message.contains("would have been followed");
			return;
		}

		onRolled(tracker.handleMessage(message, tick, levels));
		// After this message's own roll (lap counts roll on the count message itself)
		// One roll of slack for the event that follows the message, unless it was rolled from the message itself
		countsSeen.forEach((name, count) -> catchUp(name, count, !rolledFromMessage.contains(name)));
	}

	/**
	 * Adds rolls a game count has that the tracker doesn't: done before installing the plugin, or on mobile.
	 *
	 * @param fromChat a kill count can arrive before the kill's loot, so one roll is left for it to fill
	 */
	private void catchUp(String name, long count, boolean fromChat)
	{
		if (!config.catchUpFromCounts())
		{
			return;
		}
		long slack = fromChat && !tracker.countedByItsMessage(name) ? 1 : 0;
		List<DrynessTracker.ImportCandidate> added = tracker.catchUp(name, count, slack, levels);
		if (added.isEmpty())
		{
			explainSkippedCount(name, count);
			return;
		}
		changed();
		long rolls = added.stream().mapToLong(DrynessTracker.ImportCandidate::getCount).max().orElse(0);
		if (rolls < 10)
		{
			// A kill or two whose loot wasn't seen (e.g. a team kill): filled in quietly
			return;
		}
		chatMessageManager.queue(QueuedMessage.builder()
			.type(ChatMessageType.CONSOLE)
			.runeLiteFormattedMessage(new ChatMessageBuilder().append(ChatColorType.NORMAL)
				.append("Collection Log Dryness: added " + Format.count(rolls, "earlier roll") + " for ")
				.append(ChatColorType.HIGHLIGHT).append(name).append(ChatColorType.NORMAL)
				.append(" from your count (right-click an item to remove them).").build())
			.build());
	}

	/** Counts that can't fill in earlier rolls, explained once per session so they don't look ignored. */
	private void explainSkippedCount(String name, long count)
	{
		String text = null;
		if ("rumours".equalsIgnoreCase(name))
		{
			text = "Hunter Guild: rolls count per loot sack opened (adept and up for the outfit, expert and master "
				+ "for Quetzin). Rumours from before you installed aren't filled in: their sack tiers aren't known.";
		}
		else if (RUN_EVENTS.containsKey(name))
		{
			Long tracked = tracker.getActivityCounts().get(name);
			long earlier = count - (tracked == null ? 0 : tracked);
			if (earlier >= 10)
			{
				text = name + ": " + Format.count(earlier, "earlier completion") + " weren't added, because their "
					+ "chance depends on the run (points, team). Import... adds them at a typical rate.";
			}
		}
		if (text != null && explainedCounts.add(name.toLowerCase(Locale.ROOT)))
		{
			chatMessageManager.queue(QueuedMessage.builder()
				.type(ChatMessageType.CONSOLE)
				.runeLiteFormattedMessage("Collection Log Dryness: " + text)
				.build());
		}
	}

	private final Set<String> explainedCounts = new HashSet<>();

	@Subscribe
	public void onNpcLootReceived(NpcLootReceived event)
	{
		if (!tracksThisWorld())
		{
			return;
		}
		NPC npc = event.getNpc();
		int tick = client.getTickCount();
		if ("Araxxor".equals(npc.getName()) && !onlyTertiaries(event.getItems()))
		{
			araxxorLootTick = tick;
		}
		pendingDeaths.remove(npc.getIndex());
		lootedRecently.put(npc.getIndex(), tick);
		Integer counted = countedWithoutLoot.remove(npc.getIndex());
		if (counted != null && tick - counted < 100)
		{
			// Late loot for a kill that was already counted: the kill isn't counted again, but its drops are
			obtainedFromLoot(event.getItems(), tick, GROUND_LOOT);
			return;
		}
		KillNote serverOnly = takeNote(serverOnlyKills, npc.getName(), tick);
		if (serverOnly != null)
		{
			// Counted from the game's report already (e.g. The Nightmare's ground loot comes late)
			obtainedFromLoot(event.getItems(), tick, GROUND_LOOT);
			return;
		}
		onRolled(tracker.handleNpcKill(npc.getName(), tick, currentRegion(), levels, lootOnly(npc.getName(),
			event.getItems())));
		noteKillCounted(npc.getName(), tick, event.getItems());
		runTracker.onBossLoot(npc.getName(), tick);
		obtainedFromLoot(event.getItems(), tick, GROUND_LOOT);
	}

	private static KillNote takeNote(List<KillNote> notes, String name, int tick)
	{
		for (java.util.Iterator<KillNote> it = notes.iterator(); it.hasNext(); )
		{
			KillNote k = it.next();
			if (name != null && k.name.equalsIgnoreCase(name) && tick - k.tick <= KILL_MATCH_WINDOW)
			{
				it.remove();
				return k;
			}
		}
		return null;
	}

	/**
	 * The game's own loot report for a kill (RuneLite's Loot Tracker reads only this one). It includes loot that goes
	 * straight to the inventory, which NpcLootReceived (ground items) misses, e.g. an Araxxor harvest. Kills already
	 * counted are matched by name; the rest are counted once no other report followed.
	 */
	@Subscribe
	public void onServerNpcLoot(ServerNpcLoot event)
	{
		if (!tracksThisWorld() || event.getComposition() == null)
		{
			return;
		}
		String name = Text.removeTags(event.getComposition().getName());
		int tick = client.getTickCount();
		if (tick - pickpocketTick <= 1)
		{
			// Pickpocket loot (LootTrackerPlugin ignores it the same way): counted from its Loot Tracker event
			return;
		}
		if ("Araxxor".equals(name) && !onlyTertiaries(event.getItems()))
		{
			araxxorLootTick = tick;
		}
		KillNote counted = takeNote(recentKills, name, tick);
		if (counted != null)
		{
			// The same kill: copies of drops already read from its ground loot are skipped per item
			obtainedFromLoot(event.getItems(), tick, SERVER_LOOT);
			return;
		}
		if ("Araxxor".equals(name) && araxxorDestroyTick >= 0 && onlyTertiaries(event.getItems()))
		{
			// Destroyed with a clue: a kill without its table (Nid is rolled by the Destroy)
			onRolled(tracker.handleNpcKill(name, tick, currentRegion(), levels, Collections.emptySet()));
			araxxorKillCountedTick = tick;
			obtainedFromLoot(event.getItems(), tick, SERVER_LOOT);
			serverOnlyKills.add(new KillNote(name, tick, event.getItems()));
			return;
		}
		pendingServerLoot.add(new ServerLoot(name, event.getItems(), tick, currentRegion()));
	}

	/** A kill counted from its ground loot or its death: a game loot report for it is then not counted again. */
	private void noteKillCounted(String name, int tick, java.util.Collection<net.runelite.client.game.ItemStack> items)
	{
		for (java.util.Iterator<ServerLoot> it = pendingServerLoot.iterator(); it.hasNext(); )
		{
			ServerLoot loot = it.next();
			if (loot.name.equalsIgnoreCase(name))
			{
				it.remove();
				obtainedFromLoot(loot.items, tick, SERVER_LOOT);
				return;
			}
		}
		recentKills.add(new KillNote(name, tick, items));
	}

	/**
	 * Royal Titans "Take pages": only desiccated pages (and tertiaries) instead of the drop table; only the pet rolls.
	 * Null when the whole table rolls.
	 */
	private Set<String> lootOnly(String npc, java.util.Collection<net.runelite.client.game.ItemStack> items)
	{
		if (npc == null || items == null || items.isEmpty())
		{
			return null;
		}
		if ("Araxxor".equals(npc) && araxxorDestroyTick >= 0 && onlyTertiaries(items))
		{
			// Destroyed: the elite clue is still rolled; Nid is rolled by the Destroy itself
			araxxorKillCountedTick = client.getTickCount();
			return Collections.emptySet();
		}
		if ("Revenant maledictus".equals(npc))
		{
			// wiki: the top damager always gets an ancient emblem or totem with its two table rolls; everyone else
			// who hit it only gets blighted supplies
			for (net.runelite.client.game.ItemStack stack : items)
			{
				String name = itemName(stack.getId());
				if ("Ancient emblem".equals(name) || "Ancient totem".equals(name))
				{
					return null;
				}
			}
			return Collections.emptySet();
		}
		if (!ROYAL_TITANS.contains(npc))
		{
			return null;
		}
		boolean pages = false;
		for (net.runelite.client.game.ItemStack stack : items)
		{
			String name = itemName(stack.getId());
			if ("Desiccated page".equalsIgnoreCase(name))
			{
				pages = true;
			}
			else if (!name.startsWith("Clue scroll") && !"Bran".equals(name))
			{
				return null;
			}
		}
		// Take pages: only the pet rolls. Sacrifice (only a clue): nothing, the sacrifice message rolls the pet
		return pages ? Collections.singleton("Bran") : Collections.emptySet();
	}

	/** Only clue scrolls (and pets): what a kill gives when its loot was given up. */
	private boolean onlyTertiaries(java.util.Collection<net.runelite.client.game.ItemStack> items)
	{
		for (net.runelite.client.game.ItemStack stack : items)
		{
			String name = itemName(stack.getId());
			if (!name.startsWith("Clue scroll") && !"Nid".equals(name) && !"Bran".equals(name))
			{
				return false;
			}
		}
		return true;
	}

	@Subscribe
	public void onNpcSpawned(NpcSpawned event)
	{
		// The index belongs to a new NPC now
		damageOn.remove(event.getNpc().getIndex());
		countedWithoutLoot.remove(event.getNpc().getIndex());
	}

	/** Hits the player lands count as fighting the NPC, which covers monsters hit by burst and barrage spells. */
	@Subscribe
	public void onHitsplatApplied(HitsplatApplied event)
	{
		if (!tracksThisWorld())
		{
			return;
		}
		if (event.getActor() instanceof NPC)
		{
			// Everyone's hits count towards the damage share at group bosses and in the Fractured Archive
			runTracker.onHit(((NPC) event.getActor()).getName(), event.getHitsplat().getAmount(),
				event.getHitsplat().isMine(), event.getHitsplat().isOthers(), inFractured, client.getTickCount(),
				this::playersAround);
		}
		if (event.getActor() instanceof NPC && (event.getHitsplat().isMine() || event.getHitsplat().isOthers()))
		{
			// Who hit it decides whose kill it is: ironmen get no credit once anyone else hit it, others only
			// get the drop if they did the most damage
			long[] d = damageOn.computeIfAbsent(((NPC) event.getActor()).getIndex(), k -> new long[4]);
			d[3] = client.getTickCount();
			if (event.getHitsplat().isMine())
			{
				d[0] += event.getHitsplat().getAmount();
			}
			else
			{
				d[1] += event.getHitsplat().getAmount();
				d[2] = 1;
			}
		}
		if (event.getActor() instanceof NPC && event.getHitsplat().isMine())
		{
			NPC npc = (NPC) event.getActor();
			engaged.put(npc.getIndex(), client.getTickCount());
			runTracker.onOwnHit(npc.getId(), npc.getName(), event.getHitsplat().getAmount());
		}
	}

	/** Players in the scene (the boss's instance), the player included */
	private int playersAround()
	{
		int n = 0;
		for (Player ignored : client.getTopLevelWorldView().players())
		{
			n++;
		}
		return n;
	}

	/** Barracuda Trials: a completed trial raises its completion count varp. */
	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		if (tracker == null || !tracksThisWorld() || client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		int varp = event.getVarpId();
		if (event.getVarbitId() != VarbitID.SAILING_BT_IN_TRIAL
			&& varp != VarPlayerID.SAILING_BT_TRIAL_TEMPOR_TANTRUM_COMPLETED
			&& varp != VarPlayerID.SAILING_BT_TRIAL_JUBBLY_JIVE_COMPLETED
			&& varp != VarPlayerID.SAILING_BT_TRIAL_GWENITH_GLIDE_COMPLETED)
		{
			return;
		}
		if (runTracker.onVarsChanged(client::getVarbitValue, client::getVarpValue))
		{
			onRolled(tracker.handleComputed(RunTracker.BARRACUDA_TRIAL, client.getTickCount(), levels));
		}
	}

	/** An NPC that left the scene is no longer being fought; its index can be reused by a new NPC. */
	@Subscribe
	public void onNpcDespawned(NpcDespawned event)
	{
		NPC npc = event.getNpc();
		if (npc.getId() == NpcID.ARAXXOR_DEAD && araxxorDestroyTick >= 0)
		{
			araxxorGoneTick = client.getTickCount();
		}
		if (npc.isDead() && !runTracker.isFightPart(npc.getName()))
		{
			// A group boss that died without loot for you: its damage isn't part of the next fight. Not a mage dying
			// during the Nex fight, which goes on.
			runTracker.onBossLoot(npc.getName(), client.getTickCount());
		}
		// A dead NPC despawns after its death animation: keep it until its death has been handled
		if (!npc.isDead())
		{
			engaged.remove(npc.getIndex());
			// A group boss that left without dying (the player left, or the boss reset)
			runTracker.onBossGone(npc.getName());
		}
	}

	/**
	 * RuneLite only reports a kill when it drops something, so monsters that can drop nothing (e.g. jellies) would be
	 * undercounted. Deaths of NPCs the player was fighting are remembered and counted if no loot follows.
	 */
	@Subscribe
	public void onActorDeath(ActorDeath event)
	{
		if (!tracksThisWorld())
		{
			return;
		}
		if (event.getActor() == client.getLocalPlayer())
		{
			runTracker.onLocalPlayerDeath();
			return;
		}
		if (!(event.getActor() instanceof NPC))
		{
			return;
		}
		NPC npc = (NPC) event.getActor();
		int tick = client.getTickCount();
		Integer fought = engaged.get(npc.getIndex());
		// Only NPCs the player attacked or hit recently: an NPC attacking the player that someone else kills is not theirs
		boolean mine = fought != null && tick - fought <= ENGAGED_WINDOW;
		// The index may belong to a respawned NPC: an earlier no-loot kill must not swallow this one's loot
		countedWithoutLoot.remove(npc.getIndex());
		Integer looted = lootedRecently.get(npc.getIndex());
		// RuneLite can deliver the loot before the death event: that kill is already counted
		boolean alreadyLooted = looted != null && tick - looted <= LOOT_BEFORE_DEATH_WINDOW;
		long[] damage = damageOn.remove(npc.getIndex());
		// The Revenant maledictus's top damager always gets loot (an emblem or totem): without loot it wasn't theirs
		if (mine && !alreadyLooted && tracker.countsDeathWithoutLoot(npc.getName()) && !someoneElsesKill(damage)
			&& !"Revenant maledictus".equals(npc.getName()))
		{
			pendingDeaths.put(npc.getIndex(), new PendingDeath(npc.getName(), tick, currentRegion()));
		}
	}

	/**
	 * A death without loot that isn't the player's roll: an ironman gets no credit once anyone else hit it (wiki
	 * Ironman Mode), and otherwise the drop goes to whoever did the most damage.
	 */
	private boolean someoneElsesKill(long[] damage)
	{
		if (damage == null || damage[2] == 0)
		{
			return false;
		}
		int iron = client.getVarbitValue(VarbitID.IRONMAN);
		if (iron >= 1 && iron <= 3)
		{
			return true;
		}
		return damage[1] >= damage[0];
	}

	/**
	 * Pet messages and inventory gains are matched to rolls at the end of the tick, because rolls confirmed by XP drops
	 * (Rift guardian, Tangleroot) are only applied then.
	 */
	private void resolveDrops()
	{
		int tick = client.getTickCount();
		// Before the log's items are recorded below: a pet named by the log is recorded from that message
		boolean petInLog = !duplicatePet && pendingClogItems.stream().anyMatch(tracker::isPet);
		for (java.util.Iterator<String> it = pendingClogItems.iterator(); it.hasNext(); )
		{
			String item = it.next();
			int seen = clogSeenTick.computeIfAbsent(item, k -> tick);
			String name = tracker.canonicalName(item);
			// A pet's or a boss drop's message comes as the boss dies; its roll when the loot appears a few ticks later
			if (name != null && tracker.obtainedWithin(item, tick, tick - seen + DEDUPE_WINDOW))
			{
				// Recorded meanwhile from the loot: the same drop
				it.remove();
				clogSeenTick.remove(item);
			}
			else if (name == null || tracker.rolledRecently(name, tick, tick - seen + ROLL_WINDOW)
				|| tick - seen >= PET_MESSAGE_WINDOW)
			{
				obtained(item, tick);
				it.remove();
				clogSeenTick.remove(item);
			}
		}
		if (petMessageTick >= 0)
		{
			if (petInLog)
			{
				// The collection log names the new pet: recorded from that message
				petMessageTick = -1;
			}
			else
			{
				// The roll can come shortly before the message, or after it when the kill's loot arrives later
				List<String> pets = petCandidates(tick);
				if (pets.size() == 1 || (pets.size() > 1 && pets.size() == petMessages))
				{
					// Two messages for the two pets one action rolled (Heron and Soup): both
					pets.forEach(p -> obtained(p, tick));
					petMessageTick = -1;
				}
				else if (tick - petMessageTick >= PET_MESSAGE_WINDOW)
				{
					// Not known which of several pets (or none rolled): nothing is recorded rather than a guess
					petMessageTick = -1;
				}
			}
		}
		for (String name : inventoryGains)
		{
			if (tracker.rolledRecentlyBySkilling(name, tick, ROLL_WINDOW))
			{
				obtained(name, tick);
			}
		}
		inventoryGains.clear();
	}

	/**
	 * The pets the waiting pet message can be for. A new-pet message isn't for a pet you have, the duplicate message is:
	 * that only chooses between several (owned isn't always known, e.g. the pets page not opened yet).
	 */
	private List<String> petCandidates(int tick)
	{
		List<String> pets = tracker.recentPets(tick, tick - petMessageTick + PET_ROLL_BEFORE_MESSAGE);
		if (pets.size() > 1)
		{
			List<String> fitting = new ArrayList<>(pets);
			fitting.removeIf(p -> tracker.isOwned(p) != duplicatePet);
			if (!fitting.isEmpty())
			{
				return fitting;
			}
		}
		return pets;
	}

	/** Whether a collection log message for this item is waiting for its roll (names compared as the log has them). */
	private boolean awaitingRoll(String item)
	{
		String name = tracker.canonicalName(item);
		return pendingClogItems.stream().anyMatch(i -> i.equalsIgnoreCase(item)
			|| (name != null && name.equals(tracker.canonicalName(i))));
	}

	/** Drops whose roll was still awaited: recorded now (logout, shutdown), before saving. */
	private void resolveWaitingDrops()
	{
		int tick = client.getTickCount();
		boolean petInLog = !duplicatePet && pendingClogItems.stream().anyMatch(tracker::isPet);
		pendingClogItems.forEach(item -> obtained(item, tick));
		pendingClogItems.clear();
		clogSeenTick.clear();
		if (petMessageTick >= 0 && !petInLog)
		{
			// A pet message whose roll has come (the kills above were just counted)
			List<String> pets = petCandidates(tick);
			if (pets.size() == 1)
			{
				obtained(pets.get(0), tick);
			}
		}
		petMessageTick = -1;
	}

	private void flushPendingDeaths()
	{
		if (tracker == null)
		{
			return;
		}
		int tick = client.getTickCount();
		for (PendingDeath death : pendingDeaths.values())
		{
			onRolled(tracker.handleNpcKill(death.name, tick, death.region, levels));
			// A waiting game report of the same kill isn't another kill
			noteKillCounted(death.name, tick, null);
		}
		pendingDeaths.clear();
		for (ServerLoot loot : pendingServerLoot)
		{
			onRolled(tracker.handleNpcKill(loot.name, tick, loot.region, levels, lootOnly(loot.name, loot.items)));
			obtainedFromLoot(loot.items, tick, SERVER_LOOT);
		}
		pendingServerLoot.clear();
		// After every waiting kill is counted: their drops' and pets' rolls are in now
		resolveWaitingDrops();
		recentKills.clear();
		serverOnlyKills.clear();
	}

	/** Closing RuneLite doesn't stop plugins: save what changed since the last save. */
	@Subscribe
	public void onClientShutdown(net.runelite.client.events.ClientShutdown event)
	{
		// Posted on the Swing thread: save on the client thread, which owns the tracker, and let shutdown wait
		java.util.concurrent.CompletableFuture<Void> saved = new java.util.concurrent.CompletableFuture<>();
		clientThread.invoke(() ->
		{
			try
			{
				if (tracker != null)
				{
					flushPendingDeaths();
					saveProgress();
				}
			}
			finally
			{
				saved.complete(null);
			}
		});
		// ConfigManager writes the config on shutdown before this queued save runs: write it again after it
		event.waitFor(saved.thenRunAsync(configManager::sendConfig));
	}

	private void processDeathsWithoutLoot()
	{
		int tick = client.getTickCount();
		for (java.util.Iterator<Map.Entry<Integer, PendingDeath>> it = pendingDeaths.entrySet().iterator(); it.hasNext(); )
		{
			Map.Entry<Integer, PendingDeath> e = it.next();
			PendingDeath death = e.getValue();
			if (tick - death.tick >= NO_LOOT_DELAY)
			{
				it.remove();
				countedWithoutLoot.put(e.getKey(), tick);
				onRolled(tracker.handleNpcKill(death.name, tick, death.region, levels));
				noteKillCounted(death.name, tick, null);
			}
		}
		for (java.util.Iterator<ServerLoot> it = pendingServerLoot.iterator(); it.hasNext(); )
		{
			ServerLoot loot = it.next();
			if (tick - loot.tick >= SERVER_LOOT_WAIT)
			{
				// No ground loot and no death followed: the loot went straight to the inventory
				it.remove();
				onRolled(tracker.handleNpcKill(loot.name, tick, loot.region, levels, lootOnly(loot.name, loot.items)));
				runTracker.onBossLoot(loot.name, tick);
				obtainedFromLoot(loot.items, tick, SERVER_LOOT);
				serverOnlyKills.add(new KillNote(loot.name, tick, loot.items));
			}
		}
		recentKills.removeIf(k -> tick - k.tick > KILL_MATCH_WINDOW);
		serverOnlyKills.removeIf(k -> tick - k.tick > KILL_MATCH_WINDOW);
		pendingClueEvents.removeIf(clue -> tick - clue.tick >= CLUE_EVENT_WAIT);
		if (araxxorDestroyTick >= 0 && araxxorGoneTick >= 0 && tick - araxxorGoneTick >= 2)
		{
			// The corpse went without loot after Destroy: the loot was given up for a better Nid roll
			if (araxxorLootTick < araxxorDestroyTick)
			{
				onRolled(tracker.handleLoot(ARAXXOR_DESTROY, 1, tick, levels));
				if (araxxorKillCountedTick < araxxorDestroyTick)
				{
					// Still a kill (its kill count goes up): catching up from the count mustn't add it again
					tracker.countActivity("Araxxor");
				}
			}
			araxxorDestroyTick = -1;
			araxxorGoneTick = -1;
		}
		engaged.values().removeIf(t -> tick - t > ENGAGED_WINDOW);
		// By anyone's last hit, so damage others did before the player's first hit still counts
		damageOn.values().removeIf(d -> tick - d[3] > ENGAGED_WINDOW);
		countedWithoutLoot.values().removeIf(t -> tick - t > 100);
		lootedRecently.values().removeIf(t -> tick - t > LOOT_BEFORE_DEATH_WINDOW);
	}

	@Subscribe
	public void onLootReceived(LootReceived event)
	{
		if (!tracksThisWorld())
		{
			return;
		}
		// NPC kills are handled by onNpcLootReceived; this is for chests, crates, reward pools, pickpockets etc.
		// Player kills (PvP) are not drops.
		if (event.getType() != LootRecordType.EVENT && event.getType() != LootRecordType.PICKPOCKET)
		{
			return;
		}
		int tick = client.getTickCount();
		runTracker.onLootMetadata(event.getName(), event.getMetadata());
		for (java.util.Iterator<KillNote> it = pendingClueEvents.iterator(); it.hasNext(); )
		{
			if (it.next().name.equals(event.getName()))
			{
				// Rolled from its message already (counts of 1,000+), and its drops read from the reward window
				it.remove();
				return;
			}
		}
		int amount = event.getAmount();
		if (REWARD_SEARCH_EVENTS.contains(event.getName()))
		{
			// Each reward rolls separately: count the rewards of this search (Big-search gives up to 5)
			if (tick - rewardMessageTick <= REWARD_MESSAGE_WINDOW)
			{
				amount = Math.max(amount, Math.min(rewardMessages, BIG_SEARCH_REWARDS));
			}
			rewardMessages = 0;
		}
		String model = RUN_EVENTS.get(event.getName());
		if (model != null && (runTracker.alreadyRolled(model) || runTracker.isEntryRun(model)))
		{
			// The same raid's reward claimed again (the chest outside the bank): its drops count, not a new roll
			obtainedFromLoot(event.getItems(), tick);
			return;
		}
		boolean entrana = event.getName().startsWith("Clue Scroll (") && ENTRANA_REGIONS.contains(currentRegion());
		onRolled(tracker.handleLoot(event.getName(), amount, tick, levels,
			entrana ? SkillingDrynessPlugin::entranaCasketItem : null));
		if (model != null)
		{
			runTracker.onRewardRolled(model);
		}
		Set<String> notLogged = LOOT_NOT_IN_LOG.getOrDefault(event.getName(), Collections.emptySet());
		List<net.runelite.client.game.ItemStack> logged = new ArrayList<>();
		for (net.runelite.client.game.ItemStack stack : event.getItems())
		{
			if (!notLogged.contains(itemName(stack.getId())))
			{
				logged.add(stack);
			}
		}
		obtainedFromLoot(logged, tick);
	}

	/**
	 * Items from these events that don't fill their collection log slot (wiki Chest (moon key): "Sunfire splinters or
	 * huasca seeds obtained from the moon chest will not contribute towards the collection log").
	 */
	private static final Map<String, Set<String>> LOOT_NOT_IN_LOG = Collections.singletonMap("Chest (Moon key)",
		new HashSet<>(Arrays.asList("Huasca seed", "Sunfire splinters")));

	/** Drops from kills and Loot Tracker events are read from their actual loot. */
	private void obtainedFromLoot(java.util.Collection<net.runelite.client.game.ItemStack> items, int tick)
	{
		obtainedFromLoot(items, tick, EVENT_LOOT);
	}

	/**
	 * One kill can be reported twice (its ground loot and the game's loot report), in any order and paired with the
	 * wrong same-name kill: a copy of an item from the other report within a short time is the same drop.
	 */
	private void obtainedFromLoot(java.util.Collection<net.runelite.client.game.ItemStack> items, int tick, int source)
	{
		if (items == null)
		{
			return;
		}
		lootCopies.values().forEach(copies -> copies.removeIf(c -> tick - c[0] > LOOT_COPY_WINDOW));
		lootCopies.values().removeIf(List::isEmpty);
		for (net.runelite.client.game.ItemStack stack : items)
		{
			String name = itemName(stack.getId());
			if (!tracker.isTracked(name))
			{
				continue;
			}
			if (source != EVENT_LOOT)
			{
				List<int[]> copies = lootCopies.computeIfAbsent(name, k -> new ArrayList<>());
				int[] other = copies.stream().filter(c -> c[1] != source).findFirst().orElse(null);
				if (other != null)
				{
					copies.remove(other);
					continue;
				}
				copies.add(new int[]{tick, source});
			}
			obtained(name, tick, true);
		}
	}

	private static final int EVENT_LOOT = 0;
	private static final int GROUND_LOOT = 1;
	private static final int SERVER_LOOT = 2;

	/** Longer than the wait for a game report alone plus The Nightmare's late ground loot. */
	private static final int LOOT_COPY_WINDOW = 30;
	/** Item -> {tick, source} of copies read from one kill report, waiting for the other report. */
	private final Map<String, List<int[]>> lootCopies = new HashMap<>();

	private void onRolled(List<SourceDefinition> rolled)
	{
		if (rolled.isEmpty())
		{
			return;
		}
		dirty = true;
		lastRollAt = Instant.now();
		showInfoBoxes(tracker.getEventItems());
		for (SourceDefinition source : rolled)
		{
			if (config.autoExpand())
			{
				String id = source.id;
				String groupId = "group:" + PanelModel.groupName(source.category);
				SwingUtilities.invokeLater(() ->
				{
					// Never reopen what the player collapsed by hand
					boolean opened = !userCollapsed.contains(groupId) && expanded.add(groupId);
					opened |= !userCollapsed.contains(id) && expanded.add(id);
					if (opened)
					{
						saveExpanded();
						rerender();
					}
				});
			}
		}
		panelDirty = true;
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if (!tracksThisWorld())
		{
			return;
		}
		KillNote casket = pendingClueEvents.stream().filter(c -> !c.windowRead).findFirst().orElse(null);
		if (event.getContainerId() == InventoryID.TRAIL_REWARDINV && casket != null && event.getItemContainer() != null)
		{
			// The Loot Tracker reads this container only for counts it matched: at 1,000+ the drops come from here
			List<net.runelite.client.game.ItemStack> stacks = new ArrayList<>();
			for (net.runelite.api.Item i : event.getItemContainer().getItems())
			{
				if (i.getId() > 0)
				{
					stacks.add(new net.runelite.client.game.ItemStack(i.getId(), i.getQuantity()));
				}
			}
			// One reward window per casket rolled from its message
			casket.windowRead = true;
			obtainedFromLoot(stacks, client.getTickCount());
			return;
		}
		if (event.getContainerId() != InventoryID.INV)
		{
			return;
		}

		Map<Integer, Integer> now = counts(event.getItemContainer());
		Map<Integer, Integer> before = lastInventory;
		lastInventory = now;
		if (before == null)
		{
			return;
		}

		List<String> removedNames = new ArrayList<>();
		for (Map.Entry<Integer, Integer> entry : before.entrySet())
		{
			int removed = entry.getValue() - now.getOrDefault(entry.getKey(), 0);
			if (removed <= 0)
			{
				continue;
			}
			String removedName = itemName(entry.getKey());
			removedNames.add(removedName);
			if (ESSENCE.contains(removedName.toLowerCase(Locale.ROOT)))
			{
				essenceUsedThisTick += removed;
			}
		}
		if (!removedNames.isEmpty())
		{
			// e.g. the Giant key used to open Obor's chest
			onRolled(tracker.handleItemsRemoved(removedNames, client.getTickCount(), levels));
		}

		int tick = client.getTickCount();
		List<String> gainedNames = new ArrayList<>();
		for (Map.Entry<Integer, Integer> entry : now.entrySet())
		{
			if (entry.getValue() <= before.getOrDefault(entry.getKey(), 0))
			{
				continue;
			}
			String name = itemName(entry.getKey());
			gainedNames.add(name);
			if (entry.getKey() == ItemID.AMULET_OF_GLORY_6 || entry.getKey() == ItemID.TRAIL_AMULET_OF_GLORY_6)
			{
				gloriesChargedThisTick += entry.getValue() - before.getOrDefault(entry.getKey(), 0);
			}
			if (name != null && name.endsWith(" rune"))
			{
				runesGainedThisTick = true;
			}
			// Only attribute inventory gains that line up with a roll, so withdrawing from the bank doesn't count.
			// Not pets: one that reaches the inventory comes with the pet message; otherwise it was picked up.
			if (tracker.isTracked(name) && !tracker.isPet(name))
			{
				inventoryGains.add(name);
			}
		}
		tracker.noteItemsGained(gainedNames, tick);

		if (!gainedNames.isEmpty())
		{
			// e.g. the Sandwich lady's food after Talk-to
			onRolled(tracker.handleItemsGained(gainedNames, tick, levels));
		}
	}

	/**
	 * The collection log pop-up, for players who turned the chat notification off. It can be shown well after the drop
	 * when other pop-ups are queued, so an item the chat message already reported is skipped.
	 */
	@Subscribe
	public void onScriptPreFired(ScriptPreFired event)
	{
		if ((event.getScriptId() != ScriptID.NOTIFICATION_START && event.getScriptId() != ScriptID.NOTIFICATION_DELAY)
			|| !tracksThisWorld())
		{
			return;
		}
		if (event.getScriptId() == ScriptID.NOTIFICATION_START)
		{
			notificationStarted = true;
			return;
		}
		if (event.getScriptId() != ScriptID.NOTIFICATION_DELAY || !notificationStarted)
		{
			return;
		}
		notificationStarted = false;
		String title = client.getVarcStrValue(VarClientID.NOTIFICATION_TITLE);
		String main = client.getVarcStrValue(VarClientID.NOTIFICATION_MAIN);
		if (title == null || main == null || !title.equalsIgnoreCase("Collection log"))
		{
			return;
		}
		String text = Text.removeTags(main).trim();
		if (!text.startsWith(CLOG_POPUP_PREFIX))
		{
			return;
		}
		String item = text.substring(CLOG_POPUP_PREFIX.length()).trim();
		int tick = client.getTickCount();
		// Already recorded from the chat message, the loot or the inventory
		if (tracker.obtainedWithin(item, tick, CLOG_POPUP_WINDOW) || awaitingRoll(item))
		{
			return;
		}
		// Like the chat message: it can come as the boss dies, before the kill's roll
		pendingClogItems.add(item);
	}

	/**
	 * After the game draws a collection log page, records which tracked items on it the player has. Items the player
	 * doesn't have are drawn faded; an opacity of 0 means the item is in the log. This is how RuneLite's own chat
	 * commands plugin reads the log (ChatCommandsPlugin, "All Pets").
	 */
	@Subscribe
	public void onScriptPostFired(ScriptPostFired event)
	{
		// The id first: scripts fire constantly
		if (event.getScriptId() != ScriptID.COLLECTION_DRAW_LIST || tracker == null || !tracksThisWorld())
		{
			return;
		}
		Player me = client.getLocalPlayer();
		if (me == null || (adventureLogOwner != null && !adventureLogOwner.equals(Text.sanitize(me.getName()))))
		{
			// Another player's collection log, opened through their Adventure Log
			return;
		}
		Widget items = client.getWidget(InterfaceID.Collection.ITEMS_CONTENTS);
		Widget[] children = items == null ? null : items.getChildren();
		if (children == null)
		{
			return;
		}
		int seenBefore = tracker.getLogSeen().size();
		boolean changed = false;
		// Some items have several slots under one name (Mysterious page: one per floor): owned once all are
		Map<String, Boolean> slots = new LinkedHashMap<>();
		for (Widget child : children)
		{
			if (child == null || child.getItemId() <= 0)
			{
				continue;
			}
			String name = itemName(child.getItemId());
			if (tracker.isTracked(name))
			{
				slots.merge(name, child.getOpacity() == 0, Boolean::logicalAnd);
			}
		}
		for (Map.Entry<String, Boolean> slot : slots.entrySet())
		{
			// A drop still waiting for its roll is recorded by that path, not as one seen only in the log
			changed |= tracker.updateOwned(slot.getKey(), slot.getValue(), !awaitingRoll(slot.getKey()));
		}
		if (changed)
		{
			dirty = true;
			panelDirty = true;
		}
		// After the items: the page's kill count can then fill in missed rolls for the items it shows as not owned
		readCollectionLogCounts(tracker.getLogSeen().size() > seenBefore);
	}

	private static final Pattern ADVENTURE_LOG_TITLE = Pattern.compile("The Exploits of (.+)");
	/** Whose Adventure Log is open (null when none), as in RuneLite's ChatCommandsPlugin. */
	private String adventureLogOwner;
	private boolean adventureLogLoaded;

	@Subscribe
	public void onWidgetLoaded(WidgetLoaded event)
	{
		if (event.getGroupId() == InterfaceID.MENU || event.getGroupId() == InterfaceID.MENU_NEW)
		{
			adventureLogLoaded = true;
		}
	}

	private void readAdventureLogOwner()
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

	/** Reads the count lines in the header of the open collection log page, e.g. "Zulrah kills: 123". */
	private void readCollectionLogCounts(boolean newlySeen)
	{
		Widget header = client.getWidget(InterfaceID.Collection.HEADER_TEXT);
		if (header == null)
		{
			return;
		}
		List<Widget> lines = new ArrayList<>();
		Widget[] children = header.getChildren();
		if (children != null)
		{
			lines.addAll(Arrays.asList(children));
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
			// Header names that differ from the activity (collection-log-luck plugin's list of headers)
			name = CLOG_HEADER_NAMES.getOrDefault(name.toLowerCase(Locale.ROOT), name);
			Matcher clue = CLOG_CLUE.matcher(name);
			if (clue.matches())
			{
				name = clueEvent(clue.group(1));
			}
			Long count = parseCount(m.group(2));
			// Also when the page's items were just seen: the count may have come in chat while they weren't
			if (!count.equals(gameCounts.get(name)) || newlySeen)
			{
				gameCounts.put(name, count);
				dirty = true;
				// A kill still waiting for its loot is in the game's count but not counted yet
				catchUp(name, count, !pendingDeaths.isEmpty() || !pendingServerLoot.isEmpty());
			}
		}
	}

	private static String clueEvent(String tier)
	{
		String t = tier.toLowerCase(Locale.ROOT);
		return "Clue Scroll (" + Character.toUpperCase(t.charAt(0)) + t.substring(1) + ")";
	}

	private static Long parseCount(String s)
	{
		return Long.parseLong(s.replace(",", ""));
	}

	private static Map<Integer, Integer> counts(ItemContainer container)
	{
		Map<Integer, Integer> counts = new HashMap<>();
		for (Item item : container.getItems())
		{
			if (item.getId() > 0)
			{
				counts.merge(item.getId(), item.getQuantity(), Integer::sum);
			}
		}
		return counts;
	}

	private void obtained(String item, int tick)
	{
		obtained(item, tick, false);
	}

	private void obtained(String item, int tick, boolean fromLoot)
	{
		String canonical = tracker.canonicalName(item);
		ItemProgress was = canonical == null ? null : tracker.getProgress().get(canonical);
		// Owned before the plugin saw a drop: the streak only started when tracking did
		boolean sinceTracking = canonical != null && tracker.isOwned(canonical) && (was == null || was.obtained == 0);
		ItemProgress before = tracker.recordObtained(item, tick, DEDUPE_WINDOW, fromLoot);
		if (before == null)
		{
			return;
		}
		// Drops are rare and matter most: saved at the end of this tick (once, for a chest with several items)
		dirty = true;
		saveSoon = true;

		// Common items (e.g. clue casket rewards) would post a line almost every time
		if (config.chatOnObtain() && before.rolls > 0 && before.averageOneIn() >= config.chatMinOneIn())
		{
			String text = new ChatMessageBuilder()
				.append(ChatColorType.HIGHLIGHT)
				.append(tracker.canonicalName(item))
				.append(ChatColorType.NORMAL)
				.append(sinceTracking
					// Owned before tracking: the streak's start isn't known, so a % would mean nothing
					? ": your first since tracking started, after " + Format.count(before.rolls, tracker.rollNoun(before)) + "."
					: " after " + Format.count(before.rolls, tracker.rollNoun(before)) + " ("
					+ (before.expected > 0 ? "about " + Format.oneInRounded(before.averageOneIn()) + " each, " : "")
					+ Format.percent(before.chanceToHaveByNow())
					+ " of players would have had it).")
				.build();
			chatMessageManager.queue(QueuedMessage.builder()
				.type(ChatMessageType.CONSOLE)
				.runeLiteFormattedMessage(text)
				.build());
		}
		// The item's info box now shows the reset streak, or goes away once the item is in the collection log
		String name = tracker.canonicalName(item);
		DrynessInfoBox box = name == null ? null : infoBoxes.get(name);
		if (box != null)
		{
			if (config.hideOwned() && tracker.isOwned(name))
			{
				infoBoxManager.removeInfoBox(box);
				infoBoxes.remove(name);
			}
			else
			{
				updateInfoBox(box);
			}
		}
		panelDirty = true;
	}

	private final DrynessPanel.Actions panelActions = new DrynessPanel.Actions()
	{
		@Override
		public void setExpanded(String id, boolean open)
		{
			boolean changed = open ? expanded.add(id) : expanded.remove(id);
			changed |= open ? userCollapsed.remove(id) : userCollapsed.add(id);
			if (changed)
			{
				saveExpanded();
			}
			rerender();
		}

		@Override
		public void expandAll()
		{
			for (PanelModel.SourceNode source : lastModel.stream().flatMap(g -> g.getSources().stream())
				.collect(java.util.stream.Collectors.toList()))
			{
				expanded.add(source.getId());
				for (PanelModel.ItemNode item : source.getItems())
				{
					if (!item.getActivities().isEmpty())
					{
						expanded.add(item.getId());
					}
				}
			}
			lastModel.forEach(g -> expanded.add(g.getId()));
			userCollapsed.clear();
			saveExpanded();
			rerender();
		}

		@Override
		public void collapseAll()
		{
			// Collapsing everything by hand: keep it that way until the player opens something again
			for (PanelModel.GroupNode group : lastModel)
			{
				userCollapsed.add(group.getId());
				group.getSources().forEach(source -> userCollapsed.add(source.getId()));
			}
			expanded.clear();
			saveExpanded();
			rerender();
		}

		@Override
		public void reset(String item)
		{
			clientThread.invoke(() ->
			{
				if (tracker == null || loadedProfile == null)
				{
					return;
				}
				tracker.progressFor(item).resetStreak();
				changed();
			});
		}

		@Override
		public void addEarlierRolls(String item, String activity)
		{
			clientThread.invoke(() ->
			{
				if (tracker == null || loadedProfile == null)
				{
					return;
				}
				List<DrynessTracker.ActivityOption> options = tracker.activitiesFor(item);
				Map<String, Integer> skillLevels = new HashMap<>();
				for (DrynessTracker.ActivityOption o : options)
				{
					if (o.levelDependent())
					{
						skillLevels.put(o.getSkill(), levels.level(o.getSkill()));
					}
				}
				Map<String, Long> counted = new HashMap<>();
				ItemProgress itemProgress = tracker.getProgress().get(item);
				if (itemProgress != null)
				{
					itemProgress.breakdown.forEach((label, a) -> counted.put(label, a.rolls));
				}
				String profile = loadedProfile;
				SwingUtilities.invokeLater(() -> Dialogs.askEarlierRolls(panel, item, options, activity, skillLevels, counted,
					entered -> clientThread.invoke(() ->
					{
						if (tracker == null || loadedProfile == null || !java.util.Objects.equals(profile, loadedProfile))
						{
							// The account changed while the dialog was open
							return;
						}
						double p = DrynessTracker.probabilityAtLevel(entered.activity, entered.level, entered.maxExperience);
						tracker.addEarlierRolls(item, entered.activity.getLabel(), entered.count, p);
						changed();
					})));
			});
		}

		@Override
		public void removeEarlierRolls(String item, String activity)
		{
			clientThread.invoke(() ->
			{
				if (tracker != null && loadedProfile != null && tracker.removeEarlierRolls(item, activity))
				{
					changed();
				}
			});
		}

		@Override
		public void setOwned(String item, boolean owned)
		{
			clientThread.invoke(() ->
			{
				// Marked by hand in the panel: not a collection log read
				if (tracker != null && loadedProfile != null && tracker.updateOwned(item, owned, false))
				{
					changed();
				}
			});
		}

		@Override
		public void importCounts()
		{
			if (importOpen)
			{
				// A second click while the first import is being prepared or shown
				return;
			}
			if (loadedProfile == null)
			{
				// Counts are imported into an account's progress
				JOptionPane.showMessageDialog(panel, "Log in first: progress is saved per account.");
				return;
			}
			importOpen = true;
			clientThread.invoke(() ->
			{
				try
				{
					prepareImport();
				}
				catch (RuntimeException e)
				{
					log.warn("Import failed", e);
					SwingUtilities.invokeLater(() -> importOpen = false);
				}
			});
		}

		private void prepareImport()
		{
			{
				// Names differ in case between sources ("Brimstone Chest" / "Brimstone chest"): merge them, highest count wins
				Map<String, Long> counts = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
				Map<String, Set<String>> received = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
				List<String> skipped = new ArrayList<>();
				readLootTracker(counts, received, skipped);
				readCoreKillCounts(counts);
				// Counts seen in the game are lifetime counts too; keep the highest per name (raid modes added up)
				DrynessTracker.combineRaidModes(gameCounts).forEach((name, n) -> counts.merge(name, n, Math::max));
				List<DrynessTracker.ImportCandidate> candidates =
					tracker.importCandidates(counts, received, "Loot Tracker / game counts", levels);
				String profile = loadedProfile;
				SwingUtilities.invokeLater(() ->
				{
					try
					{
						Dialogs.confirmImport(panel, candidates, skipped, chosen -> clientThread.invoke(() ->
						{
							if (tracker == null || loadedProfile == null || !java.util.Objects.equals(profile, loadedProfile))
							{
								// The account changed while the dialog was open
								return;
							}
							// Worked out again: rolls counted meanwhile (a kill, a catch-up) aren't added twice
							Set<String> ticked = new HashSet<>();
							chosen.forEach(c -> ticked.add(c.getItem() + "|" + c.getLabel()));
							List<DrynessTracker.ImportCandidate> now = new ArrayList<>();
							for (DrynessTracker.ImportCandidate c : tracker.importCandidates(counts, received,
								"Loot Tracker / game counts", levels))
							{
								if (ticked.contains(c.getItem() + "|" + c.getLabel()))
								{
									now.add(c);
								}
							}
							tracker.applyImports(now);
							changed();
							long rolls = now.stream().filter(c -> !c.isAlreadyHave())
								.mapToLong(DrynessTracker.ImportCandidate::getCount).sum();
							chatMessageManager.queue(QueuedMessage.builder()
								.type(ChatMessageType.CONSOLE)
								.runeLiteFormattedMessage("Collection Log Dryness: imported " + Format.count(now.size(), "line")
									+ " (" + Format.count(rolls, "earlier roll") + ").")
								.build());
						}));
					}
					finally
					{
						importOpen = false;
					}
				});
			}
		}
	};

	/** Reads every Loot Tracker record of the current account: kills/openings and which items they gave. */
	private void readLootTracker(Map<String, Long> counts, Map<String, Set<String>> received, List<String> skipped)
	{
		String profile = configManager.getRSProfileKey();
		if (profile == null)
		{
			return;
		}
		for (String key : configManager.getRSProfileConfigurationKeys(LOOT_TRACKER_GROUP, profile, "drops_"))
		{
			String json = configManager.getConfiguration(LOOT_TRACKER_GROUP, profile, key);
			LootTrackerRecord record;
			try
			{
				record = json == null ? null : gson.fromJson(json, LootTrackerRecord.class);
			}
			catch (RuntimeException e)
			{
				log.debug("Unreadable loot tracker record {}", key, e);
				continue;
			}
			if (record == null || record.name == null || record.kills <= 0)
			{
				continue;
			}
			if (!tracker.hasActivity(record.name))
			{
				skipped.add(record.name);
				continue;
			}
			long kills = record.kills;
			String entry = ENTRY_MODE_COUNTS.get(record.name);
			if (entry != null)
			{
				// The Loot Tracker's one count includes Entry Mode, which has no uniques (RuneLite saves its own count)
				String saved = configManager.getRSProfileConfiguration(CORE_KILLCOUNT_GROUP, entry);
				try
				{
					kills -= saved == null ? 0 : Long.parseLong(saved.trim());
				}
				catch (NumberFormatException e)
				{
					log.debug("Unreadable kill count {}={}", entry, saved);
				}
			}
			if (!REWARD_SEARCH_EVENTS.contains(record.name) && kills > 0)
			{
				// A Big-search is one Loot Tracker event for 5 rewards: those counts come from the collection log
				// headers ("Rewards claimed", "Reward permits claimed", "Rifts searches") instead
				counts.merge(record.name, kills, Math::max);
			}
			Set<String> items = received.computeIfAbsent(record.name, k -> new HashSet<>());
			if (record.drops != null)
			{
				for (int i = 0; i + 1 < record.drops.length; i += 2)
				{
					items.add(itemName(record.drops[i]));
				}
			}
		}
	}

	/** Glories carried and worn with fewer than 6 charges: each one charged at the Fountain of Rune rolls. */
	private int chargeableGlories()
	{
		int count = 0;
		for (ItemContainer container : new ItemContainer[]{client.getItemContainer(InventoryID.INV),
			client.getItemContainer(InventoryID.WORN)})
		{
			if (container == null)
			{
				continue;
			}
			for (Item item : container.getItems())
			{
				if (CHARGEABLE_GLORIES.contains(item.getId()))
				{
					// Unnoted only (noted ones are other ids), each counts once
					count += item.getQuantity();
				}
			}
		}
		return count;
	}

	/** The tracked item on a collection log slot, for the overlay; null for owned items or another player's log. */
	private String overlayItem(int itemId)
	{
		Player me = client.getLocalPlayer();
		if (tracker == null || me == null || (adventureLogOwner != null && !adventureLogOwner.equals(Text.sanitize(me.getName()))))
		{
			return null;
		}
		String name = tracker.canonicalName(itemName(itemId));
		return name == null || tracker.isOwned(name) ? null : name;
	}

	/** "!dryness Dragon pickaxe": answers with the item's dryness. Only the player's own messages are answered. */
	private void onDryCommand(ChatMessage chatMessage, String message)
	{
		Player local = client.getLocalPlayer();
		boolean own = chatMessage.getType() == ChatMessageType.PRIVATECHATOUT
			|| (local != null && local.getName() != null
			&& Text.sanitize(chatMessage.getName()).equals(Text.sanitize(local.getName())));
		if (!config.dryCommand() || !own || !tracksThisWorld())
		{
			return;
		}
		String query = message.length() > DRY_COMMAND.length() ? message.substring(DRY_COMMAND.length()).trim() : "";
		String item = query.isEmpty() ? tracker.driestItem() : tracker.findItem(query);
		String response = item == null
			? new ChatMessageBuilder().append(ChatColorType.NORMAL)
			.append(query.isEmpty() ? "Nothing you're missing has rolls yet."
				: tracker.countMatches(query) > 1 ? "Several items match \"" + query + "\": type more of the name."
				: "Not tracked: " + query).build()
			: drynessLine(item);
		chatMessage.getMessageNode().setRuneLiteFormatMessage(response);
		client.refreshChat();
	}

	/** "Dragon pickaxe: 1,234 rolls since your last one, about 1 in 3,000 each, 90% of players would have it by now." */
	private String drynessLine(String itemName)
	{
		String item = tracker.canonicalName(itemName);
		ItemProgress p = item == null ? null : tracker.getProgress().get(item);
		ChatMessageBuilder b = new ChatMessageBuilder().append(ChatColorType.HIGHLIGHT).append(item == null ? itemName : item)
			.append(ChatColorType.NORMAL);
		if (p == null || p.rolls == 0)
		{
			return b.append(p != null && p.obtained > 0 ? ": nothing since your last one." : ": nothing tracked yet.")
				.build();
		}
		String since = p.obtained > 0 ? " since your last one" : tracker.isOwned(item) ? " since tracking started" : "";
		return b.append(": " + Format.count(p.rolls, tracker.rollNoun(p)) + since + ", "
			+ (p.expected > 0 ? "about " + Format.oneInRounded(p.averageOneIn()) + " each, " : "")
			+ Format.percent(p.chanceToHaveByNow()) + " of players would have "
			+ (p.obtained > 0 || tracker.isOwned(item) ? "another" : "it") + " by now.").build();
	}

	/** Progress changed outside of normal rolls: save and redraw. */
	private void changed()
	{
		dirty = true;
		saveProgress();
		refreshPanel();
	}

	/**
	 * Shows one info box per item the current kill or action rolled for (driest first, owned items left out), and
	 * removes the boxes of items from the previous activity.
	 */
	private void showInfoBoxes(List<String> items)
	{
		if (!config.showInfoBox() || items.isEmpty())
		{
			return;
		}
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
		infoBoxes.entrySet().removeIf(e ->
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
			DrynessInfoBox box = infoBoxes.get(item);
			if (box == null)
			{
				Integer id = itemId(item);
				box = new DrynessInfoBox(id != null ? itemManager.getImage(id) : navIcon(), this, item);
				infoBoxes.put(item, box);
				infoBoxManager.addInfoBox(box);
			}
			updateInfoBox(box);
		}
	}

	private void updateInfoBox(DrynessInfoBox box)
	{
		ItemProgress p = tracker.progressFor(box.getItem());
		box.setText(Format.infoBox(p.chanceToHaveByNow()));
		box.setChance(p.chanceToHaveByNow());
		box.setTitle(box.getItem());
		box.setLines(infoBoxLines(p, tracker.rollNoun(p), tracker.isOwned(box.getItem())));
	}

	/** Tooltip: the item's totals, then where the rolls came from (up to 5 activities). */
	private static List<String> infoBoxLines(ItemProgress p, String noun, boolean owned)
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

	/** Rebuilds the panel model from the tracker (on the client thread) and renders it on the Swing thread. */
	private void refreshPanel()
	{
		DrynessPanel shown = panel;
		if (shown == null || tracker == null)
		{
			return;
		}
		if (!shown.isActive())
		{
			// Rebuilt when the panel is opened (DrynessPanel.onActivate)
			panelStale = true;
			return;
		}
		panelStale = false;
		clientThread.invoke(() ->
		{
			DrynessTracker t = tracker;
			if (t == null)
			{
				return;
			}
			// Copy the progress so the Swing thread never reads state the client thread is changing
			Map<String, ItemProgress> snapshot = new HashMap<>();
			t.getProgress().forEach((item, progress) -> snapshot.put(item, progress.copy()));
			Set<String> owned = new HashSet<>(t.getOwned());
			lastModel = PanelModel.group(t, PanelModel.build(t, snapshot, owned,
				config.showUnrolled(), config.hideOwned()), t.getCurrentSources());
			boolean hides = config.hideOwned();
			// For the empty panel's message: items with rolls that are hidden because they're owned
			boolean anyHidden = hides && snapshot.entrySet().stream()
				.anyMatch(e -> e.getValue().rolls > 0 && owned.contains(e.getKey()));
			boolean loggedOut = loadedProfile == null;
			SwingUtilities.invokeLater(() ->
			{
				shown.setHidesOwned(hides, anyHidden);
				shown.setLoggedOut(loggedOut);
			});
			rerender();
		});
	}

	/** Renders the last model again, e.g. after expanding or collapsing. */
	private void rerender()
	{
		DrynessPanel p = panel;
		if (p != null)
		{
			// expanded is only touched on the Swing thread, so read it there
			boolean compact = config.compactMode();
			SwingUtilities.invokeLater(() ->
			{
				p.setCompact(compact);
				p.render(lastModel, new HashSet<>(expanded));
			});
		}
	}


	private static Skill skill(String name)
	{
		if (name == null)
		{
			return null;
		}
		try
		{
			return Skill.valueOf(name);
		}
		catch (IllegalArgumentException e)
		{
			return null;
		}
	}

	private static BufferedImage navIcon()
	{
		// Simple hourglass so the plugin doesn't need to ship an image file
		BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setColor(new Color(0xE0, 0xB0, 0x40));
		g.fillPolygon(new int[]{3, 13, 8}, new int[]{2, 2, 8}, 3);
		g.fillPolygon(new int[]{3, 13, 8}, new int[]{14, 14, 8}, 3);
		g.setColor(new Color(0x90, 0x70, 0x30));
		g.fillRect(2, 1, 12, 1);
		g.fillRect(2, 14, 12, 1);
		g.dispose();
		return img;
	}
}
