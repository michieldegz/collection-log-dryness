package com.skillingdryness;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class WhatIfTest
{
	@Test
	public void ratesAsPlayersWriteThem()
	{
		assertEquals(1.0 / 512, WhatIf.parseRate("1/512"), 1e-15);
		assertEquals(1.0 / 512, WhatIf.parseRate("1 in 512"), 1e-15);
		assertEquals(1.0 / 512, WhatIf.parseRate("512"), 1e-15);
		assertEquals(3.0 / 128, WhatIf.parseRate("3/128"), 1e-15);
		assertEquals(0.002, WhatIf.parseRate("0.002"), 1e-15);
		assertEquals(0.002, WhatIf.parseRate("0.2%"), 1e-15);
		assertEquals(1.0 / 5000, WhatIf.parseRate("1/5,000"), 1e-15);
		assertNull(WhatIf.parseRate("abc"));
		assertNull(WhatIf.parseRate("1/0"));
		assertNull(WhatIf.parseRate("0"));
		assertNull(WhatIf.parseRate("2/1"));
		assertEquals(Long.valueOf(1250), WhatIf.parseCount("1,250"));
		assertNull(WhatIf.parseCount("-3"));
	}

	@Test
	public void noDropsYet()
	{
		WhatIf.Result r = WhatIf.calculate(1.0 / 100, 68, 0);
		// At 68 kills, 0.99^68 = 0.505 still have none: the median is 69 kills
		assertEquals(1 - Math.pow(0.99, 68), r.getAtLeastOne(), 1e-12);
		assertEquals(69, r.getHalf());
		assertEquals(230, r.getNinety());
		assertEquals(0.68, r.getExpected(), 1e-12);
		assertEquals(1, r.getAtLeast(), 1e-12);
		assertEquals(Math.pow(0.99, 68), r.getAtMost(), 1e-12);
	}

	@Test
	public void severalDropsAtALargeKillCount()
	{
		// 2,000 kills at 1/512, 3 drops: binomial, checked against the sum of exact terms
		double p = 1.0 / 512;
		WhatIf.Result r = WhatIf.calculate(p, 2000, 3);
		double atMost = 0;
		for (int j = 0; j <= 3; j++)
		{
			atMost += choose(2000, j) * Math.pow(p, j) * Math.pow(1 - p, 2000 - j);
		}
		assertEquals(atMost, r.getAtMost(), 1e-12);
		double three = choose(2000, 3) * Math.pow(p, 3) * Math.pow(1 - p, 1997);
		assertEquals(1 - atMost + three, r.getAtLeast(), 1e-12);
	}

	@Test
	public void hugeCountsDontUnderflow()
	{
		// A common item over many kills: (1 - p)^n is far below the smallest double, yet the tail is fine
		WhatIf.Result r = WhatIf.calculate(0.5, 100_000, 50_100);
		assertTrue(r.getAtMost() > 0.7 && r.getAtMost() < 0.8);
		assertEquals(1, r.getAtLeastOne(), 0);
	}

	@Test
	public void impossibleCombinations()
	{
		assertNull(WhatIf.calculate(0.01, 5, 6));
		assertNull(WhatIf.calculate(0.01, WhatIf.MAX_KILLS + 1, 0));
	}

	@Test
	public void theCalculatorExplainsItInWords()
	{
		String none = WhatIfPanel.describe(WhatIf.calculate(1.0 / 3000, 2350, 0));
		assertTrue(none, none.contains("54.3%</b> of players would have had a drop by now"));
		assertTrue(none, none.contains("Half of players get one within 2,080 kills, 90% within 6,907"));
		String lucky = WhatIfPanel.describe(WhatIf.calculate(1.0 / 512, 300, 2));
		assertTrue(lucky, lucky.contains("you're luckier than most"));
		assertEquals("363", WhatIfPanel.rateText(362.67));
		assertEquals("3,000", WhatIfPanel.rateText(3000));
		assertEquals("10.25", WhatIfPanel.rateText(10.25));
	}

	private static double choose(int n, int k)
	{
		double c = 1;
		for (int i = 0; i < k; i++)
		{
			c = c * (n - i) / (i + 1);
		}
		return c;
	}

	@Test
	public void decimalCommas()
	{
		assertEquals(0.002, WhatIf.parseRate("0,2%"), 1e-15);
		assertEquals(1 / 10.25, WhatIf.parseRate("1/10,25"), 1e-15);
		assertEquals(0.125, WhatIf.parseRate("0,125"), 1e-15);
		assertEquals(1.0 / 1625000, WhatIf.parseRate("1/1,625,000"), 1e-15);
		assertEquals(1 / 1234.5, WhatIf.parseRate("1/1,234.5"), 1e-15);
		assertNull(WhatIf.parseRate("1/1,2,3"));
	}

	@Test
	public void nothingDroppedBeforeTheFirstKill()
	{
		assertEquals(0, WhatIf.calculate(1, 0, 0).getAtLeastOne(), 0);
	}
}
