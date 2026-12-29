package com.skillingdryness;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Number formatting for the panel and info box. Small values keep significant digits so they never show as 0.00.
 */
final class Format
{
	static final double DROP_RATE_CHANCE = 1 - Math.exp(-1); // 63.2%: the chance after exactly 1x the rate

	private Format()
	{
	}

	static String rolls(long rolls)
	{
		return NumberFormat.getIntegerInstance(Locale.ENGLISH).format(rolls);
	}

	/** "1 roll", "2 rolls", "1,234 kills" */
	static String count(long n, String singular)
	{
		return rolls(n) + " " + (n == 1 ? singular : singular + "s");
	}

	/** 999, 1.2k, 45k, 1.2m */
	static String compact(long n)
	{
		if (n < 1000)
		{
			return Long.toString(n);
		}
		if (n < 1_000_000)
		{
			return n < 10_000 ? oneDecimal(n / 1000.0) + "k" : (n / 1000) + "k";
		}
		return n < 10_000_000 ? oneDecimal(n / 1_000_000.0) + "m" : (n / 1_000_000) + "m";
	}

	private static String oneDecimal(double v)
	{
		String s = String.format(Locale.ENGLISH, "%.1f", Math.floor(v * 10) / 10);
		return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
	}

	/** Expected drops as "x times the rate": 12.3x, 1.40x, 0.032x, 0.00011x, 0x. */
	static String rate(double expected)
	{
		if (!Double.isFinite(expected))
		{
			return "?";
		}
		if (expected <= 0)
		{
			return "0x";
		}
		if (expected >= 99.95)
		{
			// "24,691x", not "24691.0x"
			return NumberFormat.getIntegerInstance(Locale.ENGLISH).format(Math.round(expected)) + "x";
		}
		// Compared after rounding: 9.997 is "10.0x", not "10.00x"
		if (expected >= 9.995)
		{
			return String.format(Locale.ENGLISH, "%.1fx", expected);
		}
		if (expected >= 0.01)
		{
			return String.format(Locale.ENGLISH, "%.2fx", expected);
		}
		return significant(expected) + "x";
	}

	/** Share of players who'd have it: >99.99%, 63.2%, 0.011%, 0%. */
	static String percent(double chance)
	{
		if (!Double.isFinite(chance))
		{
			return "?";
		}
		double pct = chance * 100;
		if (pct <= 0)
		{
			return "0%";
		}
		if (pct >= 99.99)
		{
			return ">99.99%";
		}
		if (pct >= 99.95)
		{
			// One decimal would round 99.96% up to 100.0%
			return String.format(Locale.ENGLISH, "%.2f%%", pct);
		}
		if (pct >= 1)
		{
			return String.format(Locale.ENGLISH, "%.1f%%", pct);
		}
		return significant(pct) + "%";
	}

	/** Exact chance per roll, e.g. "1 in 244,950"; two decimals below 10, where whole numbers are far off (1/1.59). */
	static String oneIn(double n)
	{
		if (n > 0 && n < 9.995)
		{
			return "1 in " + new BigDecimal(n).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
		}
		return "1 in " + rolls(Math.round(n));
	}

	/** Rounded chance per roll for averages, 3 significant digits: "1 in 245,000". */
	static String oneInRounded(double n)
	{
		if (n < 1000)
		{
			return oneIn(n);
		}
		BigDecimal rounded = new BigDecimal(n).round(new MathContext(3));
		return "1 in " + rolls(rounded.longValue());
	}

	/** A count estimated from rates, as "8,600" or "45": two significant digits from 100 up, so it doesn't look exact. */
	static String approxCount(double n)
	{
		if (!Double.isFinite(n) || n < 0)
		{
			return "?";
		}
		if (n < 100)
		{
			return rolls(Math.max(1, Math.round(n)));
		}
		return rolls(new BigDecimal(n).round(new MathContext(2)).longValue());
	}

	private static String significant(double v)
	{
		return new BigDecimal(v).round(new MathContext(2)).stripTrailingZeros().toPlainString();
	}

	/** Info box text: roll count while below 1%, then %, then x rate once past the drop rate. */
	/** The info box: always the share of players who'd have it, short enough for the box. */
	static String infoBox(double chance)
	{
		if (!Double.isFinite(chance) || chance <= 0)
		{
			return "0%";
		}
		if (chance < 0.001)
		{
			return "<0.1%";
		}
		// Rounded like the panel (29.6% is "30%" here, "29.6%" there), not down: the two mustn't disagree
		double tenths = Math.round(chance * 1000);
		if (tenths < 100)
		{
			return String.format(Locale.ENGLISH, "%.1f%%", tenths / 10);
		}
		if (chance >= 0.995)
		{
			// Rounding would say 100%, which no streak reaches
			return "99%+";
		}
		return String.format(Locale.ENGLISH, "%d%%", Math.round(chance * 100));
	}

	/** The average chance per roll, as players know drop rates: "~1/390", "~1/24,500". */
	static String approxOneIn(double n)
	{
		return "~" + oneInRounded(n).replace("1 in ", "1/");
	}
}
