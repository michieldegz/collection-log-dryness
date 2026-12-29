package com.skillingdryness;

import lombok.Value;

/**
 * How many more rolls of one activity it takes to get every missing item of a page: the expected number and the
 * number by which half of players would have them all. Each item drops independently; an item that needs several
 * successes of a hidden roll (Desert Treasure II vestiges) needs all of them.
 */
@Value
class PageFinish
{
	/** The activity whose rolls are counted, e.g. "Vorkath". */
	String activity;
	/** The activity is a kill ("kills to finish"), otherwise "rolls". */
	boolean kills;
	double expected;
	double median;

	/**
	 * @param perRoll chance per roll of each missing item (a drop, or one success of its hidden roll)
	 * @param hits    successes needed for a drop of each item (1 for an ordinary item)
	 * @return {expected, median} rolls, or null when an item can't drop
	 */
	static double[] estimate(double[] perRoll, int[] hits)
	{
		return estimate(perRoll, hits, new double[perRoll.length]);
	}

	/** @param had successes expected from the rolls so far that didn't give the item yet (0 when there were none) */
	static double[] estimate(double[] perRoll, int[] hits, double[] had)
	{
		// The panel asks again on every refresh, mostly for the same chances
		String key = java.util.Arrays.toString(perRoll) + java.util.Arrays.toString(hits)
			+ java.util.Arrays.toString(had);
		synchronized (CACHE)
		{
			if (CACHE.containsKey(key))
			{
				return CACHE.get(key);
			}
		}
		double[] result = compute(perRoll, hits, had);
		synchronized (CACHE)
		{
			CACHE.put(key, result);
		}
		return result;
	}

	private static final java.util.Map<String, double[]> CACHE = new java.util.LinkedHashMap<String, double[]>(64, 0.75f, true)
	{
		@Override
		protected boolean removeEldestEntry(java.util.Map.Entry<String, double[]> eldest)
		{
			return size() > 256;
		}
	};

	private static double[] compute(double[] perRoll, int[] hits, double[] had)
	{
		int n = perRoll.length;
		if (n == 0)
		{
			return new double[]{0, 0};
		}
		double[] rate = new double[n];
		double slowest = 0;
		for (int i = 0; i < n; i++)
		{
			double p = perRoll[i];
			if (!(p > 0))
			{
				return null;
			}
			// Rolls are discrete: with this rate the continuous chance of none after t rolls is exactly (1 - p)^t
			// (several successes: at most one per roll, so p itself, which keeps the average of hits / p)
			rate[i] = hits[i] > 1 ? p : p >= 1 ? 50 : -Math.log1p(-p);
			slowest = Math.max(slowest, Math.max(1, hits[i]) / rate[i]);
		}
		// Far enough out that everything has dropped for all but a negligible share of players
		double end = slowest * 60;
		int steps = 2000;
		double dt = end / steps;
		double sum = 0;
		double previous = notDone(rate, hits, had, 0);
		for (int s = 1; s <= steps; s++)
		{
			double now = notDone(rate, hits, had, s * dt);
			sum += (previous + now) / 2 * dt;
			previous = now;
		}
		double low = 0;
		double high = end;
		for (int i = 0; i < 100; i++)
		{
			double mid = (low + high) / 2;
			if (notDone(rate, hits, had, mid) > 0.5)
			{
				low = mid;
			}
			else
			{
				high = mid;
			}
		}
		return new double[]{sum, high};
	}

	/** The chance that at least one item still hasn't dropped after t rolls. */
	private static double notDone(double[] rate, int[] hits, double[] had, double t)
	{
		double allDone = 1;
		for (int i = 0; i < rate.length; i++)
		{
			int k = Math.max(1, hits[i]);
			double before = missing(had[i], k);
			// Given that it hasn't dropped yet; so far out that this is 0, one more success does it
			allDone *= before > 0 ? 1 - missing(had[i] + rate[i] * t, k) / before : -Math.expm1(-rate[i] * t);
		}
		return 1 - allDone;
	}

	/** P(fewer than k successes), successes being Poisson with mean lambda. */
	private static double missing(double lambda, int k)
	{
		double term = 1;
		double fewer = 1;
		for (int j = 1; j < k; j++)
		{
			term *= lambda / j;
			fewer += term;
		}
		return Math.exp(-lambda) * fewer;
	}
}
