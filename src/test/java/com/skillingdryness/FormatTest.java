package com.skillingdryness;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import org.junit.Test;

public class FormatTest
{
	@Test
	public void rate()
	{
		assertEquals("0x", Format.rate(0));
		assertEquals("12.3x", Format.rate(12.34));
		assertEquals("10.0x", Format.rate(10));
		assertEquals("1.40x", Format.rate(1.4));
		assertEquals("0.01x", Format.rate(0.01));
		assertEquals("0.0032x", Format.rate(0.0032));
		assertEquals("0.00011x", Format.rate(0.000110224));
	}

	@Test
	public void percent()
	{
		assertEquals("0%", Format.percent(0));
		assertEquals(">99.99%", Format.percent(0.99995));
		assertEquals("63.2%", Format.percent(0.632));
		assertEquals("1.0%", Format.percent(0.01));
		assertEquals("0.011%", Format.percent(0.000110224));
		assertEquals("0.00082%", Format.percent(0.0000082));
	}

	@Test
	public void oneIn()
	{
		assertEquals("1 in 244,950", Format.oneIn(244950.2));
		assertEquals("1 in 245,000", Format.oneInRounded(244950.2));
		assertEquals("1 in 128", Format.oneInRounded(128));
		assertEquals("1 in 5,000", Format.oneInRounded(5000));
	}

	@Test
	public void compact()
	{
		assertEquals("999", Format.compact(999));
		assertEquals("1.2k", Format.compact(1250));
		assertEquals("45k", Format.compact(45_600));
		assertEquals("1.2m", Format.compact(1_250_000));
	}

	@Test
	public void infoBoxSwitchesFromCountToPercentToRate()
	{
		assertEquals("<0.1%", Format.infoBox(0.0001));
		assertEquals("0.5%", Format.infoBox(0.005));
		assertEquals("12%", Format.infoBox(0.1219));
		assertEquals("75%", Format.infoBox(0.753));
		// Floating point: 0.29 * 100 is just under 29
		assertEquals("29%", Format.infoBox(0.29));
		assertEquals("5.7%", Format.infoBox(0.057));
		// Rounded like the panel, not down
		assertEquals("30%", Format.infoBox(0.296));
		assertEquals("8.7%", Format.infoBox(0.0866));
		assertEquals("10%", Format.infoBox(0.0996));
		assertEquals("99%", Format.infoBox(0.994));
		assertEquals("99%+", Format.infoBox(0.9995));
		assertEquals("~1/390", Format.approxOneIn(390.4));
		assertEquals("~1/24,500", Format.approxOneIn(24_512));
	}

	@Test
	public void countIsSingularForOne()
	{
		assertEquals("1 roll", Format.count(1, "roll"));
		assertEquals("0 rolls", Format.count(0, "roll"));
		assertEquals("11,120 kills", Format.count(11120, "kill"));
	}

	@Test
	public void p08_percentJustBelowCapNotShownAs100()
	{
		assertNotEquals("100.0%", Format.percent(0.99955));
	}

	@Test
	public void p09_rateJustBelowTenKeepsFormat()
	{
		assertNotEquals("10.00x", Format.rate(9.996));
	}

	@Test
	public void p20_formatEdges()
	{
		assertEquals("?", Format.percent(Double.NaN));
		assertEquals("0x", Format.rate(-1));
		assertEquals("9.9k", Format.compact(9999));
		assertEquals("1 in 0", Format.oneIn(Double.NaN));
	}

	@Test
	public void commonRatesKeepTheirDecimals()
	{
		assertEquals("1 in 1.59", Format.oneInRounded(1.587));
		assertEquals("1 in 4.45", Format.oneInRounded(4.45));
		assertEquals("1 in 5", Format.oneInRounded(5));
		assertEquals("1 in 10", Format.oneInRounded(9.999));
	}
}
