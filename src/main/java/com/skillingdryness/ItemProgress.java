package com.skillingdryness;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dryness state for one collection log item. Serialised to the RuneScape profile config with Gson.
 * <p>
 * Rates can differ per roll (skilling pets depend on level and activity), so instead of only counting rolls we
 * keep the sum of per-roll probabilities (expected number of drops) and the sum of log(1 - p) (log of the chance
 * of having had no drop at all), in total and per activity.
 */
public class ItemProgress
{
	/** Shown for rolls saved by version 1, which had no per-activity breakdown. */
	static final double MAX_P = 1 - 1e-9;
	static final int MAX_HISTORY = 100;
	static final String NO_BREAKDOWN = "Earlier rolls (no breakdown)";

	/** Rolls since the last time the item was obtained (or since tracking started). */
	long rolls;
	/** Sum of p over those rolls: the expected number of drops, i.e. "how many times the rate". */
	double expected;
	/** Sum of ln(1 - p) over those rolls. */
	double logNone;

	long lifetimeRolls;
	int obtained;
	/** Rolls it took for each previous drop, oldest first. */
	List<Long> history = new ArrayList<>();
	/**
	 * For the latest drops (the end of {@link #history}; drops from before this was saved have none): the share of
	 * players who would have had it by then, -1 when unknown (a drop the plugin didn't see).
	 */
	List<Double> dropChance = new ArrayList<>();
	/** When each of those drops came, in epoch milliseconds; 0 when unknown. Aligned with {@link #dropChance}. */
	List<Long> dropTime = new ArrayList<>();
	/** Activity label -> rolls since the last drop. Null in progress saved by version 1. */
	Map<String, ActivityProgress> breakdown = new LinkedHashMap<>();
	/**
	 * Successes of a hidden roll needed for one drop (Desert Treasure II vestiges: 3), from the data; 0 or 1 for an
	 * ordinary item. Not saved.
	 */
	transient int hitsPerDrop;

	void setHitsPerDrop(int hits)
	{
		hitsPerDrop = hits;
		breakdown().values().forEach(a -> a.hitsPerDrop = hits);
	}

	/**
	 * Chance of at least one drop: with one success per drop, 1 minus the chance of none; with n, the chance of n
	 * successes of the hidden roll, whose expected count is n times the drops expected (Poisson: the hidden roll's
	 * chance is small).
	 */
	static double chanceOfDrop(double expected, double logNone, int hits)
	{
		if (hits <= 1)
		{
			return -Math.expm1(logNone);
		}
		double lambda = expected * hits;
		double term = 1;
		double fewer = 1;
		for (int k = 1; k < hits; k++)
		{
			term *= lambda / k;
			fewer += term;
		}
		return Math.max(0, Math.min(1, 1 - Math.exp(-lambda) * fewer));
	}

	void addRolls(String activity, long count, double p)
	{
		// p = 1 would make logNone -Infinity, which can't be saved
		// NaN too: a non-finite number can't be saved
		p = p > 0 ? Math.min(p, MAX_P) : 0;
		rolls += count;
		lifetimeRolls += count;
		expected += count * p;
		logNone += count * Math.log1p(-p);
		if (activity != null)
		{
			ActivityProgress a = breakdown().computeIfAbsent(activity, k -> new ActivityProgress());
			a.hitsPerDrop = hitsPerDrop;
			a.add(count, p);
		}
	}

	/** Adds earlier rolls entered by the player or imported; they count fully but can be removed again. */
	void addImported(String activity, long count, double p)
	{
		// NaN too: a non-finite number can't be saved
		p = p > 0 ? Math.min(p, MAX_P) : 0;
		addRolls(activity, count, p);
		ActivityProgress a = breakdown().get(activity);
		a.importedRolls += count;
		a.importedExpected += count * p;
		a.importedLogNone += count * Math.log1p(-p);
	}

	/** Removes exactly what was imported for an activity since the last drop; returns how many rolls that was. */
	long removeImported(String activity)
	{
		ActivityProgress a = breakdown().get(activity);
		if (a == null || a.importedRolls == 0)
		{
			return 0;
		}
		long removed = a.importedRolls;
		rolls = Math.max(0, rolls - a.importedRolls);
		lifetimeRolls = Math.max(0, lifetimeRolls - a.importedRolls);
		expected = Math.max(0, expected - a.importedExpected);
		logNone = Math.min(0, logNone - a.importedLogNone);
		a.rolls -= a.importedRolls;
		a.expected = Math.max(0, a.expected - a.importedExpected);
		a.logNone = Math.min(0, a.logNone - a.importedLogNone);
		a.importedRolls = 0;
		a.importedExpected = 0;
		a.importedLogNone = 0;
		if (a.rolls <= 0)
		{
			breakdown.remove(activity);
		}
		return removed;
	}

	/**
	 * A roll that belongs to the drop just recorded but was reported after it (e.g. the Loot Tracker's casket event
	 * arriving after the collection log message): it counts towards that drop, not the new streak.
	 */
	void addLateRoll(long count, double p)
	{
		lifetimeRolls += count;
		if (!history.isEmpty())
		{
			history.set(history.size() - 1, history.get(history.size() - 1) + count);
		}
		int last = dropChance.size() - 1;
		if (last >= 0 && dropChance.get(last) >= 0 && p > 0)
		{
			// That roll was part of the streak the drop ended
			double none = (1 - dropChance.get(last)) * Math.exp(count * Math.log1p(-Math.min(p, MAX_P)));
			dropChance.set(last, 1 - none);
		}
	}

	/** A drop the plugin saw: the streak's rolls and how dry they were. */
	void markObtained(long when)
	{
		markObtained(chanceToHaveByNow(), when);
	}

	/** A drop that happened somewhere since the last check (got on mobile, or the message was off). */
	void markObtained()
	{
		markObtained(-1, 0);
	}

	private void markObtained(double chance, long when)
	{
		obtained++;
		history.add(rolls);
		dropChance.add(Double.isFinite(chance) ? chance : -1);
		dropTime.add(when);
		trimHistory();
		resetStreak();
	}

	/** Common items can be obtained thousands of times: keep the latest drops only. */
	private void trimHistory()
	{
		while (history.size() > MAX_HISTORY)
		{
			history.remove(0);
		}
		while (dropChance.size() > history.size())
		{
			dropChance.remove(0);
		}
		while (dropTime.size() > dropChance.size())
		{
			dropTime.remove(0);
		}
		while (dropChance.size() > dropTime.size())
		{
			dropChance.remove(0);
		}
	}

	void resetStreak()
	{
		rolls = 0;
		expected = 0;
		logNone = 0;
		breakdown().clear();
	}

	/** Chance that a player with exactly these rolls would have received at least one drop by now. */
	double chanceToHaveByNow()
	{
		return chanceOfDrop(expected, logNone, hitsPerDrop);
	}

	/**
	 * Chance of a drop within the next n rolls, given that it hasn't come yet. For an item that needs several hidden
	 * successes, the ones the player probably had already count.
	 *
	 * @param each chance per roll of those rolls
	 */
	double chanceInNext(long n, double each)
	{
		double p = Math.min(each, MAX_P);
		if (!(p > 0) || n <= 0)
		{
			return 0;
		}
		double more = n * Math.log1p(-p);
		double without = 1 - chanceToHaveByNow();
		if (hitsPerDrop <= 1 || without < 1e-9)
		{
			// Every roll is the same: what came before doesn't matter
			return chanceOfDrop(n * p, more, 1);
		}
		return 1 - (1 - chanceOfDrop(expected + n * p, logNone + more, hitsPerDrop)) / without;
	}

	/** Average chance per roll, as N in "1 in N"; 0 when there are no rolls. */
	double averageOneIn()
	{
		return expected > 0 ? rolls / expected : 0;
	}

	/**
	 * Repairs saved data: missing lists (older or hand-edited saves) and numbers that aren't finite, which would
	 * stop every later save.
	 */
	ItemProgress sanitized()
	{
		if (history == null)
		{
			history = new ArrayList<>();
		}
		history.removeIf(java.util.Objects::isNull);
		if (dropChance == null)
		{
			dropChance = new ArrayList<>();
		}
		if (dropTime == null)
		{
			dropTime = new ArrayList<>();
		}
		dropChance.replaceAll(c -> c == null || !Double.isFinite(c) || c > 1 ? -1 : c);
		dropTime.replaceAll(t -> t == null || t < 0 ? 0 : t);
		trimHistory();
		if (!Double.isFinite(expected) || expected < 0)
		{
			expected = 0;
		}
		if (!Double.isFinite(logNone) || logNone > 0)
		{
			logNone = 0;
		}
		Map<String, ActivityProgress> fixed = new LinkedHashMap<>();
		breakdown().forEach((label, a) ->
		{
			if (label != null && a != null)
			{
				a.sanitize();
				fixed.merge(DrynessTracker.currentLabel(label), a, (x, y) -> x.merged(y));
			}
		});
		breakdown = fixed;
		return this;
	}

	Map<String, ActivityProgress> breakdown()
	{
		if (breakdown == null)
		{
			breakdown = new LinkedHashMap<>();
		}
		return breakdown;
	}

	/**
	 * The per-activity breakdown for display. Rolls not covered by it (saved before breakdowns existed) appear as
	 * {@link #NO_BREAKDOWN}.
	 */
	Map<String, ActivityProgress> breakdownForDisplay()
	{
		Map<String, ActivityProgress> result = new LinkedHashMap<>();
		long rollsSum = 0;
		double expectedSum = 0;
		double logNoneSum = 0;
		for (Map.Entry<String, ActivityProgress> e : breakdown().entrySet())
		{
			result.put(e.getKey(), e.getValue());
			rollsSum += e.getValue().rolls;
			expectedSum += e.getValue().expected;
			logNoneSum += e.getValue().logNone;
		}
		if (rolls > rollsSum)
		{
			ActivityProgress rest = new ActivityProgress();
			rest.rolls = rolls - rollsSum;
			rest.expected = Math.max(0, expected - expectedSum);
			rest.logNone = Math.min(0, logNone - logNoneSum);
			rest.hitsPerDrop = hitsPerDrop;
			result.put(NO_BREAKDOWN, rest);
		}
		return result;
	}

	ItemProgress copy()
	{
		ItemProgress c = new ItemProgress();
		c.rolls = rolls;
		c.expected = expected;
		c.logNone = logNone;
		c.lifetimeRolls = lifetimeRolls;
		c.obtained = obtained;
		c.history = new ArrayList<>(history);
		c.dropChance = new ArrayList<>(dropChance);
		c.dropTime = new ArrayList<>(dropTime);
		c.breakdown = new LinkedHashMap<>();
		breakdown().forEach((k, v) -> c.breakdown.put(k, v.copy()));
		c.setHitsPerDrop(hitsPerDrop);
		return c;
	}
}
