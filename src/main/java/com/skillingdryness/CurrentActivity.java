package com.skillingdryness;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * What the player is doing now, for the panel's "Now": the items and activities of the last rolls that belong together
 * ({@link InfoBoxes#activityKeys}), so a trawling catch and the attempt between two catches are one activity, and two
 * Slayer monsters aren't. Client thread only.
 */
final class CurrentActivity
{
	private final Set<String> keys = new HashSet<>();
	private final Set<String> items = new LinkedHashSet<>();
	private final Set<String> labels = new LinkedHashSet<>();
	private final Set<String> lastLabels = new LinkedHashSet<>();

	/** A kill or action rolled these items. */
	void rolled(Set<String> activityKeys, Collection<String> rolledItems, Set<String> activities)
	{
		if (Collections.disjoint(keys, activityKeys))
		{
			clear();
		}
		keys.addAll(activityKeys);
		items.addAll(rolledItems);
		labels.addAll(activities);
		lastLabels.clear();
		lastLabels.addAll(activities);
	}

	void clear()
	{
		keys.clear();
		items.clear();
		labels.clear();
		lastLabels.clear();
	}

	Set<String> getItems()
	{
		return Collections.unmodifiableSet(items);
	}

	/** Every activity since the player started on this. */
	Set<String> getLabels()
	{
		return Collections.unmodifiableSet(labels);
	}

	/** The activities the last kill or action counted. */
	Set<String> getLastLabels()
	{
		return Collections.unmodifiableSet(lastLabels);
	}
}
