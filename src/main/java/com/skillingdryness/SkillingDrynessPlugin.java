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
import java.nio.charset.StandardCharsets;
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
import net.runelite.api.HitsplatID;
import net.runelite.api.NPC;
import net.runelite.api.MenuAction;
import net.runelite.api.ObjectComposition;
import net.runelite.api.Player;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.ItemContainer;
import net.runelite.api.Skill;
import net.runelite.api.SkullIcon;
import net.runelite.api.WorldType;
import net.runelite.api.GameObject;
import net.runelite.api.WorldEntity;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.GameObjectDespawned;
import net.runelite.api.events.GameObjectSpawned;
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
import net.runelite.api.events.WorldViewUnloaded;
import net.runelite.api.ScriptID;
import net.runelite.api.events.StatChanged;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.gameval.DBTableID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.gameval.VarPlayerID;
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
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.http.api.loottracker.LootRecordType;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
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
	private static final String CORE_KILLCOUNT_GROUP = ProgressStore.CORE_KILLCOUNT_GROUP;

	/**
	 * "Your Zulrah kill count is: 124." and the other count messages. Some courses colour the number with a token
	 * that removeTags keeps: "Your Prifddinas Agility Course lap count is: @mes_hl_red@2".
	 */
	static final Pattern KILL_COUNT = Pattern.compile(
		"Your (?:completion count for |subdued |completed )?(.+?) (?:(?:kill|harvest|lap|completion|success|Total Ticket) )?"
			+ "count is: ?(?:@[a-z_]+@)?([\\d,]+)");
	/** "You have opened the Brimstone chest 506 times." (seen in-game) and other chests with an opening counter. */
	static final Pattern CHEST_COUNT = Pattern.compile(
		"You have opened (?:the )?(.+?) ([\\d,]+) times?", Pattern.CASE_INSENSITIVE);
	private static final Pattern CLUE_COUNT = Pattern.compile(
		"You have completed ([\\d,]+) (beginner|easy|medium|hard|elite|master) Treasure Trails?", Pattern.CASE_INSENSITIVE);

	private static final Pattern COLLECTION_LOG = Pattern.compile("New item added to your collection log: (.+)");
	private static final Pattern PET_MESSAGE = Pattern.compile(
		"You have a funny feeling like you(?:'re being followed| would have been followed)"
			+ "|You feel something weird sneaking into your backpack");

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

	/** "You pick the man's pocket." (LootTrackerPlugin): the game reports pickpockets as NPC loot too. */
	private static final Pattern PICKPOCKET = Pattern.compile("^You pick (?:the )?(.+)'s? pocket");
	static final String ARAXXOR_DESTROY = KillMatcher.ARAXXOR_DESTROY;

	/** A casket rolled from its count message (counts of 1,000 and more), whose Loot Tracker event may not come. */
	private static final class PendingCasket
	{
		final String name;
		final int tick;
		/** Its reward window was read. */
		boolean windowRead;

		PendingCasket(String name, int tick)
		{
			this.name = name;
			this.tick = tick;
		}
	}

	private final List<PendingCasket> pendingClueEvents = new ArrayList<>();
	private static final int CLUE_EVENT_WAIT = 10;

	private static final int[] TOB_PARTY_SLOTS = {VarbitID.TOB_CLIENT_P0, VarbitID.TOB_CLIENT_P1,
		VarbitID.TOB_CLIENT_P2, VarbitID.TOB_CLIENT_P3, VarbitID.TOB_CLIENT_P4};

	/** Entrana (RuneLite's Discord plugin regions): caskets opened there give no tier uniques or equipment. */
	private static final Set<Integer> ENTRANA_REGIONS = new HashSet<>(Arrays.asList(11060, 11316));
	/** RuneLite's Discord plugin regions. */
	private static final Set<Integer> LLETYA_REGIONS = new HashSet<>(Arrays.asList(9265, 11103));
	private static final Pattern GOD_PAGE = Pattern.compile("(?i)(Saradomin|Zamorak|Guthix|Bandos|Armadyl|Ancient) page \\d");

	/**
	 * wiki Reward casket (Mod Ash, 25 Jun 2020): on Entrana caskets exclude tier-specific uniques and most equippable
	 * items. The log items left are the shared ones on the casket pages' Entrana tables: god pages, blessings,
	 * teleport scrolls, firelighters, the master scroll book, the dragonstone charge scroll and purple sweets.
	 */
	static boolean entranaCasketItem(String item)
	{
		String i = item.toLowerCase(Locale.ROOT);
		return GOD_PAGE.matcher(item).matches() || i.endsWith(" blessing") || i.endsWith(" teleport")
			|| i.contains("firelighter") || i.startsWith("master scroll book")
			|| i.equals("charge dragonstone jewellery scroll") || i.equals("purple sweets");
	}

	/** The message of every reward from the Wintertodt cart, the Tempoross pool and the Rewards Guardian. */
	private static final String REWARD_LOOT_MESSAGE = "You found some loot: ";
	/** The Loot Tracker events of those searches. */
	static final Set<String> REWARD_SEARCH_EVENTS = new HashSet<>(Arrays.asList(
		"Reward cart (Wintertodt)", "Reward pool (Tempoross)", "Guardians of the Rift"));
	/** Wiki Reward cart: "collect their rewards in batches of 5 per click with the Big-search option". */
	private static final int BIG_SEARCH_REWARDS = 5;
	/** The Loot Tracker reports the search at the next inventory change, normally the same or the next tick. */
	private static final int REWARD_MESSAGE_WINDOW = 2;
	private int rewardMessages;
	private int rewardMessageTick = -100;

	/** Loot Tracker events whose chances come from the run: the run is over once they are rolled. */
	static final Map<String, String> RUN_EVENTS = new HashMap<>();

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
	private ClientToolbar clientToolbar;

	@Inject
	private ChatMessageManager chatMessageManager;

	@Inject
	private ChatCommandManager chatCommandManager;

	@Inject
	private net.runelite.client.ui.overlay.OverlayManager overlayManager;

	private CollectionLogOverlay logOverlay;
	private CollectionLogHeaderOverlay logHeader;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ProgressStore store;

	@Inject
	private CountCatchUp countCatchUp;

	@Inject
	private CollectionLogReader logReader;

	@Inject
	private InfoBoxes infoBoxes;

	@Inject
	private PanelView panelView;

	private volatile DrynessTracker tracker;
	/** Counts starts and stops, so a load queued by startUp doesn't run after a quick shutDown. */
	private volatile int runs;
	/** The Maggot King egg last clicked Pop on (-1: none), rolled once it leaves the inventory within POP_WINDOW ticks. */
	private int poppingEgg = -1;
	private int poppingEggTick;
	private static final int POP_WINDOW = 5;
	/** Set when the panel needs rebuilding; rebuilt at most once per tick. */
	private boolean panelDirty;
	/** Lifetime counts seen in the game (kill-count messages, collection log headers), per NPC/event name. */
	private Map<String, Long> gameCounts = new HashMap<>();
	private boolean notificationStarted;
	/** Touched on the Swing thread only. */
	private boolean importOpen;
	private boolean runesGainedThisTick;
	/** Glories that turned into 6-charge glories this tick (the fountain's message can come after the change). */
	private int gloriesChargedThisTick;
	/** Catch up from saved counts on the next logged-in tick. */
	private boolean catchUpPending;
	private final RunTracker runTracker = new RunTracker();
	private final TrawlAttempts trawl = new TrawlAttempts();
	/** The port task slots and each slot's bounty items still to collect (game order: slot 0 to 4). */
	private static final int[] PORT_TASK_SLOT_IDS = {VarbitID.PORT_TASK_SLOT_0_ID, VarbitID.PORT_TASK_SLOT_1_ID,
		VarbitID.PORT_TASK_SLOT_2_ID, VarbitID.PORT_TASK_SLOT_3_ID, VarbitID.PORT_TASK_SLOT_4_ID};
	private static final int[] BOUNTY_ITEM_COUNTERS = {VarbitID.BOUNTY_TASK_ITEM_COUNTER_1,
		VarbitID.BOUNTY_TASK_ITEM_COUNTER_2, VarbitID.BOUNTY_TASK_ITEM_COUNTER_3, VarbitID.BOUNTY_TASK_ITEM_COUNTER_4,
		VarbitID.BOUNTY_TASK_ITEM_COUNTER_5};
	private final PortTasks portTasks = new PortTasks();
	private final SeedPacks seedPacks = new SeedPacks();
	/** Port task id -> the task from the game's table (null: not a task the table has). */
	private final Map<Integer, PortTasks.Task> portTaskTable = new HashMap<>();
	/** While a finished port task's message is rolled: the task's level (0 when not known). */
	private int finishedPortTaskLevel;
	/** While a kill is rolled: the monster's combat level (-1 otherwise). */
	private int killLevel = -1;
	/** Deep sea trawling shoals in view (their clickable objects) and their names, to tell mixed shoals apart. */
	private final Map<GameObject, String> shoals = new HashMap<>();
	/** The mixed shoal of the catch being handled, or null (a regular shoal). */
	private String trawlShoal;
	private final DropAttribution drops = new DropAttribution(() -> tracker, new DropAttribution.Listener()
	{
		@Override
		public void obtained(String item, int tick, boolean fromLoot)
		{
			SkillingDrynessPlugin.this.obtained(item, tick, fromLoot);
		}

		@Override
		public String itemName(int itemId)
		{
			return SkillingDrynessPlugin.this.itemName(itemId);
		}
	});
	private final KillMatcher kills = new KillMatcher(new KillMatcher.Listener()
	{
		@Override
		public void kill(String npc, int combatLevel, int tick, int region, Set<String> lootOnly)
		{
			killLevel = combatLevel;
			onRolled(tracker.handleNpcKill(npc, combatLevel, tick, region, levels, lootOnly));
			killLevel = -1;
		}

		@Override
		public void loot(java.util.Collection<net.runelite.client.game.ItemStack> items, int tick, int source)
		{
			drops.onLoot(items, tick, source);
		}

		@Override
		public void fightOver(String npc, int tick)
		{
			runTracker.onBossLoot(npc, tick);
		}

		@Override
		public void araxxorDestroyed(int tick, boolean countKill)
		{
			onRolled(tracker.handleLoot(ARAXXOR_DESTROY, 1, tick, levels));
			if (countKill)
			{
				// Still a kill (its kill count goes up): catching up from the count mustn't add it again
				tracker.countActivity("Araxxor");
			}
		}

		@Override
		public boolean countsDeathWithoutLoot(String npc)
		{
			return tracker.countsDeathWithoutLoot(npc);
		}

		@Override
		public String itemName(int itemId)
		{
			return SkillingDrynessPlugin.this.itemName(itemId);
		}
	});
	private int lastStomachTick = -100;
	/** The last Sacrifice click on a defeated Royal Titan whose result isn't known yet. */
	private int titanSacrificeTick = -100;
	/** The pet comes with the sacrifice: allow for walking up to the Titan. */
	private static final int SACRIFICE_WINDOW = 10;
	/** wiki Royal Titans: this message comes when the sacrifice doesn't give Bran; its trigger is the sacrifice's roll. */
	private static final String SACRIFICE_MISSED = "You don't feel lucky during your sacrifice";
	/** In a Fractured Archive raid (any party slot varbit set). */
	private boolean inFractured;
	private int lastGloryTick = -1;

	private NavigationButton navButton;
	/** Item name -> its info box. Only items the current kill or action rolls for have one. */
	private Map<Integer, Integer> lastInventory;
	private final Map<Skill, Integer> lastXp = new EnumMap<>(Skill.class);
	private final Set<Skill> xpGainedThisTick = EnumSet.noneOf(Skill.class);
	private int essenceUsedThisTick;
	private boolean dirty;
	/** A drop came this tick: save at the end of it. */
	private boolean saveSoon;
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
		public boolean onBountyTask(String npc)
		{
			return portTasks.boosted(npc);
		}

		@Override
		public String bossContract(String npc)
		{
			return runTracker.bossContract(npc);
		}

		@Override
		public int portTaskLevel()
		{
			return finishedPortTaskLevel;
		}

		@Override
		public boolean onEntrana()
		{
			return ENTRANA_REGIONS.contains(currentRegion());
		}

		@Override
		public int questPoints()
		{
			return client.getVarpValue(VarPlayerID.QP);
		}

		@Override
		public int combatLevel()
		{
			return killLevel;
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
		public String trawlShoal()
		{
			return trawlShoal;
		}

		@Override
		public Map<String, Double> computedChances(String model)
		{
			return runTracker.chances(model, client::getVarbitValue, client::getVarpValue, tracker.getOwnedItems());
		}

		@Override
		public Map<String, Double> usualRunChances(String model)
		{
			// The player's usual run (settings "Earlier runs"), for raids done before the plugin saw them
			switch (model)
			{
				case RunTracker.COX:
					return RunRewards.cox(config.importCoxTeamPoints(), config.importCoxPoints(),
						config.importCoxChallenge(), 1, -1);
				case RunTracker.TOB:
					return RunRewards.tob(config.importTobHard(), config.importTobTeam(), 0);
				case RunTracker.TOA:
					return RunRewards.toa(config.importToaLevel(), config.importToaTeam(), config.importToaPoints(), 0,
						tracker.getOwnedItems());
				case RunTracker.TFA:
					return RunRewards.tfa(config.importTfaTeam(), config.importTfaShare() / 100.0,
						tracker.getOwnedItems());
				default:
					return null;
			}
		}

		@Override
		public double usualContribution(String npc)
		{
			return usualShare(npc) / 100.0;
		}

		@Override
		public int usualTeamSize(String npc)
		{
			return "The Nightmare".equalsIgnoreCase(npc) ? config.importNightmareTeam() : 1;
		}
	};

	/** The player's usual share of the damage at a group boss, in percent (settings "Earlier runs"). */
	private int usualShare(String npc)
	{
		switch (npc == null ? "" : npc.toLowerCase(Locale.ROOT))
		{
			case "the nightmare":
				return config.importShareNightmare();
			case "nex":
				return config.importShareNex();
			case "the hueycoatl":
				return config.importShareHueycoatl();
			case "branda the fire queen":
			case "eldric the ice king":
				return config.importShareRoyalTitans();
			case "callisto":
				return config.importShareCallisto();
			case "venenatis":
				return config.importShareVenenatis();
			case "vet'ion":
				return config.importShareVetion();
			case "yama":
				return config.importShareYama();
			case "scurrius":
				return config.importShareScurrius();
			default:
				return 100;
		}
	}

	@Provides
	SkillingDrynessConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(SkillingDrynessConfig.class);
	}

	@Override
	protected void startUp()
	{
		// Raid state is read again from the saved copy: what happened while disabled wasn't seen
		int run = ++runs;
		DrynessTracker starting = new DrynessTracker(loadDefinitions());
		starting.addPets(loadPets());
		// On the client thread, queued after a quick shutDown's final save of the previous instance: that save still
		// finds its own tracker and raid state, and events seen before the load don't roll into an empty tracker
		clientThread.invoke(() ->
		{
			if (run != runs)
			{
				// Stopped again before this ran
				return;
			}
			store.forgetRunState();
			tracker = starting;
			loadProgress();
			// Enabled on a world already: no LOGGED_IN will tell which kind
			tracker.setMembersWorld(client.getGameState() != GameState.LOGGED_IN
				|| client.getWorldType().contains(WorldType.MEMBERS));
			refreshPanel();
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

		itemIds = loadItemIds();
		DrynessPanel panel = panelView.create(panelActions, () -> tracker, this::itemId);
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
		logHeader = new CollectionLogHeaderOverlay(client, config::logHeader);
		overlayManager.add(logHeader);
		refreshPanel();
	}

	@Override
	protected void shutDown()
	{
		runs++;
		clientToolbar.removeNavigation(navButton);
		chatCommandManager.unregisterCommand(DRY_COMMAND);
		overlayManager.remove(logOverlay);
		overlayManager.remove(logHeader);
		panelView.destroy();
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
			store.forget(stopping);
			if (tracker != stopping)
			{
				// Started again before this ran: the new instance's state is not ours to clear
				return;
			}
			infoBoxes.removeAll();
			clearSessionState();
			shoals.clear();
			tracker = null;
		});
	}

	/** State that belongs to one login session and one account. */
	private void clearSessionState()
	{
		lastInventory = null;
		lastXp.clear();
		xpGainedThisTick.clear();
		essenceUsedThisTick = 0;
		kills.clearSession();
		runTracker.reset();
		notificationStarted = false;
		drops.clearSession();
		lastSlayerTask = null;
		lastSlayerTarget = -1;
		rewardMessages = 0;
		awakenedBoss = null;
		pendingClueEvents.clear();
		poppingEgg = -1;
		portTasks.clear();
		seedPacks.clear();
		titanSacrificeTick = -100;
		panelView.clearCurrent();
	}

	/** Each tick: the port tasks in the slots, for bounty boosts and the level of a task just finished. */
	private void readPortTasks()
	{
		int tick = client.getTickCount();
		PortTasks.Task[] tasks = new PortTasks.Task[PortTasks.SLOTS];
		int[] remaining = new int[PortTasks.SLOTS];
		for (int i = 0; i < PortTasks.SLOTS; i++)
		{
			int id = client.getVarbitValue(PORT_TASK_SLOT_IDS[i]);
			tasks[i] = id > 0 ? portTask(id) : null;
			remaining[i] = client.getVarbitValue(BOUNTY_ITEM_COUNTERS[i]);
		}
		portTasks.update(tick, tasks, remaining);
		PortTasks.Finished finished = portTasks.resolve(tick);
		if (finished != null)
		{
			onPortTaskFinished(finished);
		}
	}

	private void onPortTaskFinished(PortTasks.Finished finished)
	{
		finishedPortTaskLevel = finished.level;
		try
		{
			onRolled(tracker.handleMessage(finished.message, client.getTickCount(), levels));
		}
		finally
		{
			finishedPortTaskLevel = 0;
		}
	}

	private PortTasks.Task portTask(int id)
	{
		if (!portTaskTable.containsKey(id))
		{
			portTaskTable.put(id, readPortTask(id));
		}
		return portTaskTable.get(id);
	}

	/** A port task from the game's table: level, and for a bounty the monster and the items to collect. */
	private PortTasks.Task readPortTask(int id)
	{
		try
		{
			List<Integer> rows = client.getDBRowsByValue(DBTableID.PortTask.ID, DBTableID.PortTask.COL_TASK_ID, 0, id);
			if (rows.isEmpty())
			{
				return null;
			}
			int row = rows.get(0);
			Integer level = dbInt(row, DBTableID.PortTask.COL_LEVEL_REQUIRED);
			Integer npcId = dbInt(row, DBTableID.PortTask.COL_BOUNTY_TARGET_ALIVE);
			Integer required = dbInt(row, DBTableID.PortTask.COL_BOUNTY_OBJECT_AMOUNT);
			String target = npcId == null || npcId < 0 ? null : client.getNpcDefinition(npcId).getName();
			return new PortTasks.Task(id, level == null ? 0 : level, target, required == null ? 0 : required);
		}
		catch (RuntimeException e)
		{
			log.debug("Unable to read port task {}", id, e);
			return null;
		}
	}

	private Integer dbInt(int row, int column)
	{
		Object[] field = client.getDBTableField(row, column, 0);
		return field == null || field.length == 0 || !(field[0] instanceof Integer) ? null : (Integer) field[0];
	}

	/** Item name -> item id, for icons (generated from the wiki). */
	private Map<String, Integer> itemIds = new HashMap<>();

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
		// Null while the plugin is stopped, and until startUp's load has run
		return tracker != null && java.util.Collections.disjoint(client.getWorldType(), UNTRACKED_WORLDS);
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
		gameCounts = store.load(tracker, runTracker);
		dirty = false;
	}

	private void saveProgress()
	{
		saveProgress(tracker);
	}

	private void saveProgress(DrynessTracker tracker)
	{
		if (store.save(tracker, runTracker, gameCounts, dirty))
		{
			dirty = false;
		}
	}

	@Subscribe
	public void onProfileChanged(ProfileChanged event)
	{
		panelView.reloadExpanded();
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
			infoBoxes.removeAll();
			clearSessionState();
			tracker.clearSession();

			loadProgress();
			countCatchUp.newAccount();
			// Logged out (no profile), or levels and varbits not loaded yet: catch up on the first logged-in tick
			catchUpPending = configManager.getRSProfileKey() != null;
			refreshPanel();
		});
	}

	/** After logging in: saved kill and lap counts fill in missed rolls. */
	private void catchUpFromSavedCounts()
	{
		if (countCatchUp.catchUpFromSavedCounts(tracker, levels, runTracker, gameCounts, store.isLoadFailed(),
			tracksThisWorld()))
		{
			changed();
		}
	}

	/** Kill and lap counts saved by RuneLite's chat commands plugin. */
	private void readCoreKillCounts(Map<String, Long> counts)
	{
		countCatchUp.readCoreKillCounts(counts, tracker, runTracker);
	}

	/** Every Loot Tracker record of the current account: kills/openings and which items they gave. */
	private void readLootTracker(Map<String, Long> counts, Map<String, Set<String>> received, List<String> skipped)
	{
		countCatchUp.readLootTracker(counts, received, skipped, tracker, this::itemName);
	}

	/** Rolls a game count has that the tracker doesn't (see {@link CountCatchUp#catchUp}). */
	private void catchUp(String name, long count, boolean fromChat)
	{
		if (countCatchUp.catchUp(name, count, fromChat, store.isLoadFailed(), tracker, levels))
		{
			changed();
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		logReader.onGameStateChanged(event.getGameState());
		if (event.getGameState() == GameState.LOGGED_IN && tracker != null)
		{
			tracker.setMembersWorld(client.getWorldType().contains(WorldType.MEMBERS));
		}
		if (event.getGameState() == GameState.LOADING)
		{
			// The main scene is rebuilt and its objects spawn again
			shoals.keySet().removeIf(o -> o.getWorldView() == null || o.getWorldView().isTopLevel());
		}
		if (event.getGameState() == GameState.LOGIN_SCREEN || event.getGameState() == GameState.HOPPING)
		{
			shoals.clear();
			PortTasks.Finished finished = portTasks.flush();
			if (finished != null && tracker != null)
			{
				onPortTaskFinished(finished);
			}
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
	public void onGameObjectSpawned(GameObjectSpawned event)
	{
		String shoal = TrawlAttempts.SHOAL_OBJECTS.get(event.getGameObject().getId());
		if (shoal != null)
		{
			shoals.put(event.getGameObject(), shoal);
		}
	}

	@Subscribe
	public void onGameObjectDespawned(GameObjectDespawned event)
	{
		shoals.remove(event.getGameObject());
	}

	@Subscribe
	public void onWorldViewUnloaded(WorldViewUnloaded event)
	{
		// A shoal is an object in a world view of its own
		shoals.keySet().removeIf(o -> o.getWorldView() == event.getWorldView());
	}

	/** Each kind of shoal in view and its distance from the player's boat, on the main map. */
	private Map<String, Integer> shoalDistances()
	{
		Map<String, Integer> distances = new HashMap<>();
		Player player = client.getLocalPlayer();
		LocalPoint boat = player == null ? null : toMainWorld(player.getLocalLocation());
		if (boat == null)
		{
			return distances;
		}
		shoals.forEach((object, shoal) ->
		{
			LocalPoint at = toMainWorld(object.getLocalLocation());
			if (at != null)
			{
				distances.merge(shoal, boat.distanceTo(at), Math::min);
			}
		});
		return distances;
	}

	/** A point inside a boat's own world view, moved onto the main map so it can be compared with others. */
	private LocalPoint toMainWorld(LocalPoint point)
	{
		if (point == null)
		{
			return null;
		}
		WorldView top = client.getTopLevelWorldView();
		if (top == null || point.getWorldView() == top.getId())
		{
			return point;
		}
		if (top.worldEntities() == null)
		{
			return null;
		}
		WorldEntity entity = top.worldEntities().byIndex(point.getWorldView());
		return entity == null ? null : entity.transformToMainWorld(point);
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (SkillingDrynessConfig.GROUP.equals(event.getGroup()) && !ProgressStore.isProgressKey(event.getKey()))
		{
			clientThread.invoke(() ->
			{
				refreshPanel();
				if (!config.showInfoBox())
				{
					infoBoxes.removeAll();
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
		if (tracker == null)
		{
			return;
		}
		if (tracksThisWorld() && client.getGameState() == GameState.LOGGED_IN)
		{
			// Also each tick: the trial timer's start is only noticed as a change once its value has been read
			checkBarracudaTrial();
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
		if (tracksThisWorld() && client.getGameState() == GameState.LOGGED_IN)
		{
			readPortTasks();
		}
		logReader.onTick();
		processXpDrops();
		if (tracksThisWorld())
		{
			// Remembered while on task, so the task's last kill (count already 0 at its loot) keeps it
			currentSlayerTask();
		}
		processDeathsWithoutLoot();
		// Pet messages and inventory gains are matched to rolls at the end of the tick, because rolls confirmed by XP
		// drops (Rift guardian, Tangleroot) are only applied then
		drops.resolve(client.getTickCount());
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

		// Each item's box goes the timeout after its own last roll
		infoBoxes.expire(tracker, this, this::itemId, navIcon());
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
			if (event.getSkill() == Skill.SAILING)
			{
				trawl.onSailingXp(event.getXp() - before);
			}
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
		if (item && "Pop".equals(event.getMenuOption()) && RunTracker.isMaggotEgg(event.getItemId()))
		{
			// Rolled when the egg leaves the inventory: a double click or a click that does nothing isn't an egg
			poppingEgg = event.getItemId();
			poppingEggTick = tick;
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
			kills.onAraxxorDestroy(client.getTickCount());
		}
		if (npc && "Sacrifice".equals(event.getMenuOption())
			&& KillMatcher.ROYAL_TITANS.contains(Text.removeTags(event.getMenuTarget())))
		{
			titanSacrificeTick = tick;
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
		if (trawl.endTick(tick, config.trawlingNet(), config.trawlingKeg()))
		{
			// Soup rolls per trawling attempt, not per catch
			onRolled(tracker.handleComputed(RunTracker.TRAWL_ATTEMPT, tick, levels));
		}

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
		if (type == ChatMessageType.DIALOG)
		{
			// What an NPC says, as "Name|text": only the pet gambles' outcomes roll from it
			onRolled(tracker.handleMessage(Text.removeTags(event.getMessage()), true, client.getTickCount(), levels));
			return;
		}
		if (type != ChatMessageType.GAMEMESSAGE && type != ChatMessageType.SPAM && type != ChatMessageType.MESBOX)
		{
			return;
		}

		String message = Text.removeTags(event.getMessage());
		int tick = client.getTickCount();
		Matcher trawlCatch = TrawlAttempts.CATCH.matcher(message);
		trawlShoal = null;
		if (trawlCatch.find())
		{
			trawl.onCatch(tick);
			// A catch at a mixed shoal rolls that shoal's table (the catch triggers read it through the levels)
			trawlShoal = TrawlAttempts.mixedShoal(trawlCatch.group(1), shoalDistances());
		}
		else if (message.startsWith("You trim the sails") || message.startsWith(TrawlAttempts.CREW_XP_MESSAGE))
		{
			// That tick's Sailing XP isn't (only) the player's own trawling attempt
			trawl.onOtherSailingXp();
		}

		runTracker.onChat(message);
		Set<String> rolledFromMessage = new HashSet<>();
		if (PICKPOCKET.matcher(message).find())
		{
			kills.onPickpocket(tick);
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
			countsSeen.put(kc.group(1), CollectionLogReader.parseCount(kc.group(2)));
		}
		Matcher chest = CHEST_COUNT.matcher(message);
		if (chest.find())
		{
			// Matched case-insensitively against Loot Tracker event names such as "Brimstone Chest"
			countsSeen.put(chest.group(1), CollectionLogReader.parseCount(chest.group(2)));
		}
		Matcher clue = CLUE_COUNT.matcher(message);
		if (clue.find())
		{
			long clues = CollectionLogReader.parseCount(clue.group(1));
			countsSeen.put(CollectionLogReader.clueEvent(clue.group(2)), clues);
			if (clues < 1000)
			{
				// The Loot Tracker reads this casket's reward window: an earlier 1,000+ casket's wait is over
				pendingClueEvents.clear();
			}
			if (clues >= 1000)
			{
				// The Loot Tracker reads this message with "[0-9]+", so "1,234" gets no casket event from it
				// No Loot Tracker event can come: roll now, before this tick's collection log message is resolved
				String casket = CollectionLogReader.clueEvent(clue.group(2));
				onRolled(tracker.handleLoot(casket, 1, tick, levels, levels.onEntrana()
					? SkillingDrynessPlugin::entranaCasketItem : null));
				rolledFromMessage.add(casket);
				pendingClueEvents.add(new PendingCasket(casket, tick));
			}
		}
		// Other running totals from the data ("You have made 22 offerings.")
		countsSeen.putAll(tracker.countsIn(message));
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
				.runeLiteFormattedMessage(ChatLines.dryness(tracker, check.group(2)))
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
			drops.onCollectionLogMessage(clog.group(1).trim());
			return;
		}

		if (PET_MESSAGE.matcher(message).find())
		{
			if (tick - titanSacrificeTick <= SACRIFICE_WINDOW)
			{
				// Bran came from the sacrifice, which then has no message of its own: roll it here
				titanSacrificeTick = -100;
				onRolled(tracker.handleMessage(SACRIFICE_MISSED, tick, levels));
			}
			// A pet you already have: the log gets no new item
			drops.onPetMessage(tick, message.contains("would have been followed"));
			return;
		}

		if (PortTasks.FINISHED.matcher(message).find())
		{
			// Rolled once the finished task has left its slot, which gives the task's level
			PortTasks.Finished earlier = portTasks.onFinished(message, tick);
			if (earlier != null)
			{
				onPortTaskFinished(earlier);
			}
			return;
		}

		if (message.startsWith(SACRIFICE_MISSED))
		{
			titanSacrificeTick = -100;
		}
		onRolled(tracker.handleMessage(message, tick, levels));
		if (countsSeen.containsKey("Zalcano"))
		{
			// Rolled from her kill count message: hits from now on are the next fight's
			runTracker.onBossLoot("Zalcano", tick);
		}
		// After this message's own roll (lap counts roll on the count message itself)
		// One roll of slack for the event that follows the message, unless it was rolled from the message itself
		countsSeen.forEach((name, count) -> catchUp(name, count, !rolledFromMessage.contains(name)));
	}

	@Subscribe
	public void onNpcLootReceived(NpcLootReceived event)
	{
		if (!tracksThisWorld())
		{
			return;
		}
		NPC npc = event.getNpc();
		kills.onGroundLoot(npc.getIndex(), npc.getName(), npc.getCombatLevel(), event.getItems(), client.getTickCount(),
			currentRegion());
	}

	/**
	 * The game's own loot report for a kill. It includes loot that goes straight to the inventory, which
	 * NpcLootReceived (ground items) misses, e.g. an Araxxor harvest.
	 */
	@Subscribe
	public void onServerNpcLoot(ServerNpcLoot event)
	{
		if (!tracksThisWorld() || event.getComposition() == null)
		{
			return;
		}
		kills.onServerLoot(Text.removeTags(event.getComposition().getName()), event.getComposition().getCombatLevel(),
			event.getItems(), client.getTickCount(), currentRegion());
	}

	@Subscribe
	public void onNpcSpawned(NpcSpawned event)
	{
		// The index belongs to a new NPC now
		kills.onNpcSpawned(event.getNpc().getIndex());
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
			NPC npc = (NPC) event.getActor();
			int type = event.getHitsplat().getHitsplatType();
			if ("Zalcano".equals(npc.getName()))
			{
				// Orange hits are on her shield (RuneLite's Zalcano plugin)
				runTracker.onZalcanoHit(event.getHitsplat().getAmount(), type == HitsplatID.DAMAGE_ME_ORANGE
					|| type == HitsplatID.DAMAGE_MAX_ME_ORANGE || type == HitsplatID.DAMAGE_OTHER_ORANGE,
					event.getHitsplat().isMine(), event.getHitsplat().isOthers(), client.getTickCount());
				return;
			}
			// Everyone's hits count towards the damage share at group bosses and in the Fractured Archive
			runTracker.onHit(npc.getName(), event.getHitsplat().getAmount(), event.getHitsplat().isMine(),
				event.getHitsplat().isOthers(), inFractured, client.getTickCount(), this::playersAround);
			kills.onHit(npc.getIndex(), event.getHitsplat().getAmount(), event.getHitsplat().isMine(),
				event.getHitsplat().isOthers(), client.getTickCount());
			if (event.getHitsplat().isMine())
			{
				runTracker.onOwnHit(npc.getId(), npc.getName(), event.getHitsplat().getAmount());
			}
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
			&& varp != VarPlayerID.SAILING_BT_TRIAL_GWENITH_GLIDE_COMPLETED
			&& varp != VarPlayerID.SAILING_BT_TIME_START)
		{
			return;
		}
		checkBarracudaTrial();
	}

	private void checkBarracudaTrial()
	{
		if (runTracker.onVarsChanged(client::getVarbitValue, client::getVarpValue, client.getTickCount()))
		{
			onRolled(tracker.handleComputed(RunTracker.BARRACUDA_TRIAL, client.getTickCount(), levels));
		}
	}

	/** An NPC that left the scene is no longer being fought; its index can be reused by a new NPC. */
	@Subscribe
	public void onNpcDespawned(NpcDespawned event)
	{
		NPC npc = event.getNpc();
		kills.onNpcDespawned(npc.getIndex(), npc.isDead(), npc.getId() == NpcID.ARAXXOR_DEAD, client.getTickCount());
		if (npc.isDead() && !runTracker.isFightPart(npc.getName()))
		{
			// A group boss that died without loot for you: its damage isn't part of the next fight. Not a mage dying
			// during the Nex fight, which goes on.
			runTracker.onBossLoot(npc.getName(), client.getTickCount());
		}
		if (!npc.isDead())
		{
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
		int iron = client.getVarbitValue(VarbitID.IRONMAN);
		kills.onNpcDeath(npc.getIndex(), npc.getName(), npc.getCombatLevel(), client.getTickCount(), currentRegion(),
			iron >= 1 && iron <= 3);
	}

	/** Kills still waiting for loot are counted now (logout, shutdown), then drops waiting for their roll. */
	private void flushPendingDeaths()
	{
		if (tracker == null)
		{
			return;
		}
		kills.flush(client.getTickCount());
		// After every waiting kill is counted: their drops' and pets' rolls are in now
		drops.resolveWaiting(client.getTickCount());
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
		kills.onTick(tick);
		pendingClueEvents.removeIf(clue -> tick - clue.tick >= CLUE_EVENT_WAIT);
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
		for (java.util.Iterator<PendingCasket> it = pendingClueEvents.iterator(); it.hasNext(); )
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
		if (SeedPacks.EVENT.equals(event.getName()) && !seedPacks.onTake(tick))
		{
			// Another reward of a pack that rolled already: only its drops count
			obtainedFromLoot(event.getItems(), tick);
			return;
		}
		if ("Elf".equals(event.getName()) && LLETYA_REGIONS.contains(currentRegion()))
		{
			// wiki Elf (Thieving): only the elves of Prifddinas have the enhanced crystal teleport seed
			return;
		}
		String model = RUN_EVENTS.get(event.getName());
		if (model != null && (runTracker.alreadyRolled(model) || runTracker.isEntryRun(model)))
		{
			// The same raid's reward claimed again (the chest outside the bank): its drops count, not a new roll
			obtainedFromLoot(event.getItems(), tick);
			return;
		}
		if (RunTracker.TFA.equals(model) && RunRewards.onlyCabbage(event.getItems().stream()
			.map(stack -> itemName(stack.getId())).collect(java.util.stream.Collectors.toList())))
		{
			// A cabbage-only reward is no roll at all; the run is over all the same
			runTracker.onRewardRolled(model);
			obtainedFromLoot(event.getItems(), tick);
			return;
		}
		boolean entrana = event.getName().startsWith("Clue Scroll (") && levels.onEntrana();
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

	/** Drops from Loot Tracker events are read from their actual loot. */
	private void obtainedFromLoot(java.util.Collection<net.runelite.client.game.ItemStack> items, int tick)
	{
		drops.onLoot(items, tick, KillMatcher.EVENT_LOOT);
	}

	private void onRolled(List<SourceDefinition> rolled)
	{
		if (rolled.isEmpty())
		{
			return;
		}
		dirty = true;
		Set<String> sources = new HashSet<>();
		rolled.forEach(source -> sources.add(source.id));
		Set<String> activity = InfoBoxes.activityKeys(sources, tracker.getEventActivities());
		panelView.rolled(activity, tracker.getEventItems(), tracker.getEventActivities());
		infoBoxes.show(tracker.getEventItems(), activity, InfoBoxes.priorities(tracker.getEventItems(), rolled, tracker), tracker, this, this::itemId, navIcon());
		panelDirty = true;
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if (!tracksThisWorld())
		{
			return;
		}
		PendingCasket casket = pendingClueEvents.stream().filter(c -> !c.windowRead).findFirst().orElse(null);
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
			if (entry.getKey() == ItemID.SEEDBOX)
			{
				seedPacks.onPackGone(client.getTickCount());
			}
			String removedName = itemName(entry.getKey());
			removedNames.add(removedName);
			if (ESSENCE.contains(removedName.toLowerCase(Locale.ROOT)))
			{
				essenceUsedThisTick += removed;
			}
		}
		int poppedEggs = before.getOrDefault(poppingEgg, 0) - now.getOrDefault(poppingEgg, 0);
		if (poppingEgg > 0 && poppedEggs > 0 && client.getTickCount() - poppingEggTick <= POP_WINDOW)
		{
			runTracker.onEggPopped(poppingEgg);
			poppingEgg = -1;
			for (int i = 0; i < poppedEggs; i++)
			{
				onRolled(tracker.handleComputed(RunTracker.MAGGOT_EGG, client.getTickCount(), levels));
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
				drops.onInventoryGain(name);
			}
		}
		String squid = RunTracker.squidCut(removedNames, gainedNames);
		if (squid != null)
		{
			onRolled(tracker.handleComputed(squid, tick, levels));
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
		// Unless already recorded from the chat message, the loot or the inventory
		drops.onCollectionLogPopup(item, tick, CLOG_POPUP_WINDOW);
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
		if (event.getScriptId() != ScriptID.COLLECTION_DRAW_LIST)
		{
			return;
		}
		// The previous page's line, also where the new page gets none (an untracked world)
		logHeader.setLine(null);
		if (tracker == null || !tracksThisWorld())
		{
			return;
		}
		if (!logReader.showsOwnLog())
		{
			// Another player's collection log, opened through their Adventure Log
			return;
		}
		Map<String, Boolean> slots = logReader.readItems(this::itemName, tracker::isTracked);
		if (slots == null)
		{
			return;
		}
		int seenBefore = tracker.getLogSeen().size();
		boolean changed = false;
		for (Map.Entry<String, Boolean> slot : slots.entrySet())
		{
			// A drop still waiting for its roll is recorded by that path, not as one seen only in the log
			changed |= tracker.updateOwned(slot.getKey(), slot.getValue(), !drops.awaitingRoll(slot.getKey()));
		}
		if (changed)
		{
			dirty = true;
			panelDirty = true;
		}
		// After the items: the page's kill count can then fill in missed rolls for the items it shows as not owned
		readCollectionLogCounts(tracker.getLogSeen().size() > seenBefore);
		showPageFinish(logReader.readPageTitle());
	}

	/** The header line for the page just drawn: the kills to get everything still missing there. */
	private void showPageFinish(String page)
	{
		SourceDefinition source = page == null ? null : tracker.getSources().stream()
			.filter(s -> s.name.equalsIgnoreCase(page)).findFirst().orElse(null);
		PageFinish finish = source == null ? null
			: tracker.finishEstimate(source, tracker.getOwned(), tracker.getProgress());
		String text = DrynessPanel.finishText(finish);
		if (text.isEmpty())
		{
			return;
		}
		// Rare items only, as in the panel
		double driest = 0;
		for (String item : tracker.itemsOf(source))
		{
			ItemProgress p = tracker.getProgress().get(item);
			if (PanelModel.isRare(p) && !tracker.getOwned().contains(item) && Double.isFinite(p.chanceToHaveByNow()))
			{
				driest = Math.max(driest, p.chanceToHaveByNow());
			}
		}
		logHeader.setLine(new CollectionLogHeaderOverlay.Line(text.substring(" · ".length()),
			driest > 0 ? " · driest " + Format.infoBox(driest) : null, DrynessPanel.colorFor(driest)));
	}

	@Subscribe
	public void onWidgetLoaded(WidgetLoaded event)
	{
		logReader.onWidgetLoaded(event.getGroupId());
	}

	/** The counts in the open collection log page's header, e.g. "Zulrah kills: 123". */
	private void readCollectionLogCounts(boolean newlySeen)
	{
		for (Map.Entry<String, Long> e : logReader.readHeaderCounts())
		{
			String name = e.getKey();
			Long count = e.getValue();
			// Also when the page's items were just seen: the count may have come in chat while they weren't
			if (!count.equals(gameCounts.get(name)) || newlySeen)
			{
				gameCounts.put(name, count);
				dirty = true;
				// A kill still waiting for its loot is in the game's count but not counted yet
				catchUp(name, count, kills.hasKillsWaiting());
			}
		}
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

	private void obtained(String item, int tick, boolean fromLoot)
	{
		String canonical = tracker.canonicalName(item);
		ItemProgress was = canonical == null ? null : tracker.getProgress().get(canonical);
		// Owned before the plugin saw a drop: the streak only started when tracking did
		boolean sinceTracking = canonical != null && tracker.isOwned(canonical) && (was == null || was.obtained == 0);
		ItemProgress before = tracker.recordObtained(item, tick, DropAttribution.DEDUPE_WINDOW, fromLoot);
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
			chatMessageManager.queue(QueuedMessage.builder()
				.type(ChatMessageType.CONSOLE)
				.runeLiteFormattedMessage(ChatLines.obtained(tracker, item, before, sinceTracking))
				.build());
		}
		// The item's info box now shows the reset streak, or goes away once the item is in the collection log
		infoBoxes.onObtained(tracker.canonicalName(item), tracker);
		panelDirty = true;
	}

	private final DrynessPanel.Actions panelActions = new DrynessPanel.Actions()
	{
		@Override
		public void setExpanded(String id, boolean open)
		{
			panelView.setExpanded(id, open);
		}

		@Override
		public void collapseAll()
		{
			panelView.collapseAll();
		}

		@Override
		public void reset(String item)
		{
			clientThread.invoke(() ->
			{
				if (tracker == null || store.getLoadedProfile() == null)
				{
					return;
				}
				tracker.reset(item);
				changed();
			});
		}

		@Override
		public void addEarlierRolls(String item, String activity)
		{
			clientThread.invoke(() ->
			{
				if (tracker == null || store.getLoadedProfile() == null)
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
				String profile = store.getLoadedProfile();
				SwingUtilities.invokeLater(() -> Dialogs.askEarlierRolls(panelView.panel(), item, options, activity, skillLevels, counted,
					entered -> clientThread.invoke(() ->
					{
						if (tracker == null || store.getLoadedProfile() == null || !java.util.Objects.equals(profile, store.getLoadedProfile()))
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
				if (tracker != null && store.getLoadedProfile() != null && tracker.removeEarlierRolls(item, activity))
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
				if (tracker != null && store.getLoadedProfile() != null && tracker.updateOwned(item, owned, false))
				{
					changed();
				}
			});
		}

		@Override
		public void hideGettingStarted()
		{
			clientThread.invoke(() ->
			{
				store.setGettingStartedDone();
				refreshPanel();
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
			if (store.getLoadedProfile() == null)
			{
				// Counts are imported into an account's progress
				JOptionPane.showMessageDialog(panelView.panel(), "Log in first: progress is saved per account.");
				return;
			}
			if (store.isLoadFailed())
			{
				// What was already counted isn't known: an import would offer all of it again
				JOptionPane.showMessageDialog(panelView.panel(), "<html><body style='width:300px'>Some of your saved kill "
					+ "counts couldn't be read, so an import would count kills twice. Right-click an item and use Add "
					+ "earlier rolls… instead.</body></html>");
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
				String profile = store.getLoadedProfile();
				SwingUtilities.invokeLater(() ->
				{
					try
					{
						Dialogs.confirmImport(panelView.panel(), candidates, skipped, chosen -> clientThread.invoke(() ->
						{
							if (tracker == null || store.getLoadedProfile() == null || !java.util.Objects.equals(profile, store.getLoadedProfile()))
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
							// The first import is the last "Getting started" step
							store.setGettingStartedDone();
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
		if (tracker == null || !logReader.showsOwnLog())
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
			: ChatLines.dryness(tracker, item);
		chatMessage.getMessageNode().setRuneLiteFormatMessage(response);
		client.refreshChat();
	}

	/** Progress changed outside of normal rolls: save and redraw. */
	private void changed()
	{
		dirty = true;
		saveProgress();
		refreshPanel();
	}

	/** Rebuilds the panel from the tracker. */
	private void refreshPanel()
	{
		panelView.refresh();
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
