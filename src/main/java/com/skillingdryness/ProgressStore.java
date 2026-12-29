package com.skillingdryness;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.config.ConfigManager;

/**
 * Saves and loads an account's progress in its RuneScape profile: one key per item, plus the owned items, the items
 * seen in the log, the activity, imported and game counts, and the raid state. Runs on the client thread.
 * One per plugin: the panel reads which account is loaded from the same instance the plugin loads it into.
 */
@Slf4j
@Singleton
class ProgressStore
{
	private static final String PROGRESS_KEY = "progress";
	private static final String OWNED_KEY = "owned";
	private static final String ITEM_KEY_PREFIX = "item_";
	private static final String LOG_SEEN_KEY = "logSeen";
	private static final String ACTIVITY_COUNTS_KEY = "activityCounts";
	private static final String GAME_COUNTS_KEY = "gameCounts";
	private static final String RUN_STATE_KEY = "runState";
	private static final String IMPORTED_COUNTS_KEY = "importedCounts";
	/** The groups, pages and items open in the panel. */
	private static final String EXPANDED_KEY = "openPages";
	/** The same for the panel before "Now" and "Driest": it opened every page the player worked on. */
	private static final String OLD_EXPANDED_KEY = "expanded";
	private static final String OLD_COLLAPSED_KEY = "collapsed";
	/** Per account: the "Getting started" steps were done (an import) or hidden. */
	private static final String GETTING_STARTED_DONE_KEY = "gettingStartedDone";
	/** RuneLite's chat commands plugin: the last kill count it saw per boss, lower-case. */
	static final String CORE_KILLCOUNT_GROUP = "killcount";

	private static final Type COUNTS_TYPE = new TypeToken<HashMap<String, Long>>()
	{
	}.getType();
	private static final Type STRING_SET_TYPE = new TypeToken<HashSet<String>>()
	{
	}.getType();
	private static final Type PROGRESS_TYPE = new TypeToken<LinkedHashMap<String, ItemProgress>>()
	{
	}.getType();

	private final ConfigManager configManager;
	private final Gson gson;

	/** The profile the progress was loaded from: saves go there, even after the client switched profiles. */
	@Getter
	private String loadedProfile;
	/** The tracker the progress was loaded into: another tracker's state isn't saved over it. */
	private DrynessTracker loadedTracker;
	/** Some saved data couldn't be read (kept as a backup). */
	@Getter
	private boolean loadFailed;
	/** Keys that couldn't be read: not overwritten, so they can still be fixed. */
	private final Set<String> failedKeys = new HashSet<>();
	/** Old keys of items renamed in the data: removed once their data is saved under the new name. */
	private final Set<String> staleItemKeys = new HashSet<>();
	/** Item -> the key it was loaded from. */
	private final Map<String, String> savedItemKeys = new HashMap<>();
	/** Write every item on the next save (after moving from the old single "progress" key). */
	private boolean saveAllItems;
	/** The account whose raid state the run tracker holds. */
	private String runStateProfile;
	private String savedRunState;

	@Inject
	ProgressStore(ConfigManager configManager, Gson gson)
	{
		this.configManager = configManager;
		this.gson = gson;
	}

	/** Whether a config key is one of the saved progress keys (their changes aren't settings changes). */
	static boolean isProgressKey(String key)
	{
		return key != null && (PROGRESS_KEY.equals(key) || key.endsWith("_backup") || key.startsWith(ITEM_KEY_PREFIX)
			|| OWNED_KEY.equals(key) || LOG_SEEN_KEY.equals(key) || EXPANDED_KEY.equals(key)
			|| OLD_EXPANDED_KEY.equals(key) || OLD_COLLAPSED_KEY.equals(key) || ACTIVITY_COUNTS_KEY.equals(key) || GAME_COUNTS_KEY.equals(key)
			|| IMPORTED_COUNTS_KEY.equals(key) || RUN_STATE_KEY.equals(key) || GETTING_STARTED_DONE_KEY.equals(key));
	}

	/** The raid state is read again from the saved copy on the next load (what happened while disabled wasn't seen). */
	void forgetRunState()
	{
		runStateProfile = null;
	}

	/** The tracker is gone: nothing more is saved from it. */
	void forget(DrynessTracker tracker)
	{
		if (loadedTracker == tracker)
		{
			loadedTracker = null;
		}
	}

	/** Loads the current profile's progress into the tracker and the run tracker; returns the saved game counts. */
	Map<String, Long> load(DrynessTracker tracker, RunTracker runTracker)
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
		tracker.setOwned(readJson(OWNED_KEY, STRING_SET_TYPE));
		Set<String> logSeen = readJson(LOG_SEEN_KEY, STRING_SET_TYPE);
		if (failedKeys.remove(OWNED_KEY))
		{
			// Seen pages say nothing without what was owned on them: both start again as pages are opened, and are
			// saved again (catch-up only adds rolls to items on pages opened since, whose ownership is known)
			logSeen = null;
		}
		failedKeys.remove(LOG_SEEN_KEY);
		loadFailed = !failedKeys.isEmpty();
		tracker.setLogSeen(logSeen);
		tracker.setActivityCounts(readJson(ACTIVITY_COUNTS_KEY, COUNTS_TYPE));
		tracker.setImportedCounts(readJson(IMPORTED_COUNTS_KEY, COUNTS_TYPE));
		Map<String, Long> counts = readJson(GAME_COUNTS_KEY, COUNTS_TYPE);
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
		return counts == null ? new HashMap<>() : counts;
	}

	/**
	 * Saves what changed to the profile the progress was loaded from. The raid state is saved whenever it differs.
	 *
	 * @return whether the progress was written (so it is no longer dirty)
	 */
	boolean save(DrynessTracker tracker, RunTracker runTracker, Map<String, Long> gameCounts, boolean dirty)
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
			return false;
		}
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
		saveJson(OWNED_KEY, () -> gson.toJson(tracker.getOwned(), STRING_SET_TYPE));
		saveJson(LOG_SEEN_KEY, () -> gson.toJson(tracker.getLogSeen(), STRING_SET_TYPE));
		saveJson(ACTIVITY_COUNTS_KEY, () -> gson.toJson(tracker.getActivityCounts(), COUNTS_TYPE));
		saveJson(IMPORTED_COUNTS_KEY, () -> gson.toJson(tracker.getImportedCounts(), COUNTS_TYPE));
		saveJson(GAME_COUNTS_KEY, () -> gson.toJson(gameCounts, COUNTS_TYPE));
		return true;
	}

	/** Whether this account has done (or hidden) the "Getting started" steps. */
	boolean isGettingStartedDone()
	{
		return loadedProfile == null
			|| "true".equals(configManager.getConfiguration(SkillingDrynessConfig.GROUP, loadedProfile,
			GETTING_STARTED_DONE_KEY));
	}

	void setGettingStartedDone()
	{
		if (loadedProfile != null)
		{
			configManager.setConfiguration(SkillingDrynessConfig.GROUP, loadedProfile, GETTING_STARTED_DONE_KEY, "true");
		}
	}

	/** The panel's expanded nodes (not per account). */
	Set<String> loadExpanded()
	{
		for (String old : new String[]{OLD_EXPANDED_KEY, OLD_COLLAPSED_KEY})
		{
			if (configManager.getConfiguration(SkillingDrynessConfig.GROUP, old) != null)
			{
				configManager.unsetConfiguration(SkillingDrynessConfig.GROUP, old);
			}
		}
		return loadIdSet(EXPANDED_KEY);
	}

	void saveExpanded(Set<String> expanded)
	{
		configManager.setConfiguration(SkillingDrynessConfig.GROUP, EXPANDED_KEY, gson.toJson(expanded, STRING_SET_TYPE));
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
			configManager.setConfiguration(SkillingDrynessConfig.GROUP, loadedProfile, key, json.get());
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
}
