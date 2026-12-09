package com.skillingdryness;

/**
 * Rolls for one item from one activity (an ore, a monster, a chest...) since the last drop. Serialised with Gson.
 * The imported* fields are the part added as earlier rolls; they are included in the totals.
 */
public class ActivityProgress
{
	long rolls;
	double expected;
	double logNone;

	/** See {@link ItemProgress#hitsPerDrop}. Not saved. */
	transient int hitsPerDrop;

	long importedRolls;
	double importedExpected;
	double importedLogNone;

	void add(long count, double p)
	{
		rolls += count;
		expected += count * p;
		logNone += count * Math.log1p(-p);
	}

	double chanceToHaveByNow()
	{
		return ItemProgress.chanceOfDrop(expected, logNone, hitsPerDrop);
	}

	/** Average chance per roll, as N in "1 in N"; 0 when there are no rolls. */
	double averageOneIn()
	{
		return expected > 0 ? rolls / expected : 0;
	}

	ActivityProgress copy()
	{
		ActivityProgress c = new ActivityProgress();
		c.rolls = rolls;
		c.expected = expected;
		c.logNone = logNone;
		c.importedRolls = importedRolls;
		c.importedExpected = importedExpected;
		c.importedLogNone = importedLogNone;
		c.hitsPerDrop = hitsPerDrop;
		return c;
	}

	/** Non-finite numbers (which can't be saved) become 0. */
	void sanitize()
	{
		if (!Double.isFinite(expected) || expected < 0)
		{
			expected = 0;
		}
		if (!Double.isFinite(logNone) || logNone > 0)
		{
			logNone = 0;
		}
		if (!Double.isFinite(importedExpected) || importedExpected < 0)
		{
			importedExpected = 0;
		}
		if (!Double.isFinite(importedLogNone) || importedLogNone > 0)
		{
			importedLogNone = 0;
		}
	}

	/** Two saved entries for one activity (a renamed label next to the new one): added together. */
	ActivityProgress merged(ActivityProgress other)
	{
		ActivityProgress m = copy();
		m.rolls += other.rolls;
		m.expected += other.expected;
		m.logNone += other.logNone;
		m.importedRolls += other.importedRolls;
		m.importedExpected += other.importedExpected;
		m.importedLogNone += other.importedLogNone;
		return m;
	}
}
