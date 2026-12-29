package com.skillingdryness;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Value;

/**
 * The panel's what-if calculator: for any drop rate, kill count and number of drops, how players with the same kills
 * would have done. Binomial, worked out in log space so large kill counts and common items neither overflow nor
 * underflow.
 */
final class WhatIf
{
	/** Kill counts above this aren't worth a sum over every possible drop count. */
	static final long MAX_KILLS = 100_000_000L;
	static final int MAX_DROPS = 100_000;

	private WhatIf()
	{
	}

	@Value
	static class Result
	{
		double p;
		long kills;
		int drops;
		/** Drops a player with these kills gets on average. */
		double expected;
		/** The share of players with at least one drop by now. */
		double atLeastOne;
		/** The share with at least {@link #drops} drops (as lucky as you or luckier). */
		double atLeast;
		/** The share with at most {@link #drops} drops (as dry as you or drier). */
		double atMost;
		/** Kills by which half of players have had a drop, and by which 90% have. */
		long half;
		long ninety;
	}

	/**
	 * Reads a drop rate as players write it: "1/512", "1 in 512", "512", "0.002", "0.2%", "3/128". Null when it isn't
	 * one, or not between 0 and 1.
	 */
	static Double parseRate(String text)
	{
		if (text == null)
		{
			return null;
		}
		String s = decimalPoints(text.trim().toLowerCase(Locale.ROOT).replace(" ", ""));
		if (s.isEmpty())
		{
			return null;
		}
		try
		{
			double p;
			if (s.endsWith("%"))
			{
				p = Double.parseDouble(s.substring(0, s.length() - 1)) / 100;
			}
			else if (s.contains("/") || s.contains("in"))
			{
				String[] parts = s.split("/|in", 2);
				double over = parts[0].isEmpty() ? 1 : Double.parseDouble(parts[0]);
				p = over / Double.parseDouble(parts[1]);
			}
			else
			{
				double v = Double.parseDouble(s);
				// "512" is a 1-in; "0.002" is already a chance
				p = v >= 1 ? 1 / v : v;
			}
			return p > 0 && p <= 1 && Double.isFinite(p) ? p : null;
		}
		catch (NumberFormatException e)
		{
			return null;
		}
	}

	private static final Pattern NUMBER = Pattern.compile("[\\d.,]+");

	/** Commas as in "1,024" are dropped; any other is a decimal comma ("0,2%", "1/10,25"). */
	private static String decimalPoints(String s)
	{
		Matcher m = NUMBER.matcher(s);
		StringBuffer result = new StringBuffer();
		while (m.find())
		{
			String n = m.group();
			m.appendReplacement(result, n.matches("[1-9]\\d{0,2}(,\\d{3})+(\\.\\d*)?") ? n.replace(",", "") : n.replace(',', '.'));
		}
		return m.appendTail(result).toString();
	}

	/** A whole number as players type it ("1,250"); null when it isn't one. */
	static Long parseCount(String text)
	{
		if (text == null)
		{
			return null;
		}
		String s = text.trim().replace(",", "").replace(" ", "");
		if (s.isEmpty())
		{
			return null;
		}
		try
		{
			long n = Long.parseLong(s);
			return n >= 0 ? n : null;
		}
		catch (NumberFormatException e)
		{
			return null;
		}
	}

	/** Null when the numbers can't go together (more drops than kills, or too large to sum). */
	static Result calculate(double p, long kills, int drops)
	{
		if (!(p > 0 && p <= 1) || kills < 0 || kills > MAX_KILLS || drops < 0 || drops > MAX_DROPS || drops > kills)
		{
			return null;
		}
		double logNone = kills == 0 ? 0 : p >= 1 ? Double.NEGATIVE_INFINITY : kills * Math.log1p(-p);
		double atLeastOne = -Math.expm1(logNone);
		// P(X <= k) by summing the pmf from 0 up, each term from the last in log space
		double atMost = 0;
		double logPmf = logNone;
		double logOdds = p >= 1 ? Double.POSITIVE_INFINITY : Math.log(p) - Math.log1p(-p);
		double pmfK = 0;
		for (int j = 0; j <= drops; j++)
		{
			if (j > 0)
			{
				logPmf += Math.log((double) (kills - j + 1) / j) + logOdds;
			}
			double pmf = p >= 1 ? (j == kills ? 1 : 0) : Math.exp(logPmf);
			atMost += pmf;
			pmfK = pmf;
		}
		atMost = Math.min(1, atMost);
		// At least k = 1 - P(X <= k - 1)
		double atLeast = Math.max(0, Math.min(1, 1 - (atMost - pmfK)));
		return new Result(p, kills, drops, kills * p, atLeastOne, atLeast, atMost,
			killsFor(p, 0.5), killsFor(p, 0.9));
	}

	/** The fewest kills by which this share of players has had a drop. */
	static long killsFor(double p, double share)
	{
		if (p >= 1)
		{
			return 1;
		}
		return (long) Math.ceil(Math.log1p(-share) / Math.log1p(-p));
	}
}
