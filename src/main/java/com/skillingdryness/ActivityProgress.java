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
		return -Math.expm1(logNone);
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
		return c;
	}
}
