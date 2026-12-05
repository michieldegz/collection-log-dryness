package com.skillingdryness;

import static org.junit.Assert.assertEquals;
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
		assertEquals("27", Format.infoBox(27, 0.0001, 0.0001));
		assertEquals("1.2k", Format.infoBox(1234, 0.005, 0.005));
		assertEquals("12%", Format.infoBox(30000, 0.13, 0.1219));
		assertEquals("1.4x", Format.infoBox(340000, 1.4, 0.753));
	}

	@Test
	public void countIsSingularForOne()
	{
		assertEquals("1 roll", Format.count(1, "roll"));
		assertEquals("0 rolls", Format.count(0, "roll"));
		assertEquals("11,120 kills", Format.count(11120, "kill"));
	}
}
