package com.skillingdryness;

import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import net.runelite.api.widgets.WidgetItem;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** The info box tooltip and what is drawn on the collection log. */
public class OverlayTextTest
{
	private static ItemProgress rolls(long n, double oneIn, String activity)
	{
		ItemProgress p = new ItemProgress();
		p.addRolls(activity, n, 1 / oneIn);
		return p;
	}

	@Test
	public void tooltipSaysHowDryFirst()
	{
		ItemProgress maul = rolls(640, 256, "Gargoyle");
		maul.addRolls("Marble gargoyle", 6, 1 / 85.6);
		List<String> lines = InfoBoxes.lines(maul, "kill", false);
		assertEquals("<col=ff6e6e>92% would have it by now (very dry)</col>", lines.get(0));
		assertEquals("646 kills at ~1/251", lines.get(1));
		assertEquals("Next 100 kills: 33%", lines.get(2));
		assertTrue(lines.get(3), lines.get(3).contains("Gargoyle: 640 at 1/256"));
		assertTrue(lines.get(4), lines.get(4).contains("Marble gargoyle: 6 at 1/86"));
		assertEquals(5, lines.size());
	}

	@Test
	public void tooltipWithOneActivityOrManyOrNone()
	{
		assertEquals(3, InfoBoxes.lines(rolls(10, 100, "Zulrah"), "kill", false).size());
		assertTrue(InfoBoxes.lines(rolls(10, 100, "Zulrah"), "kill", true).get(0).contains("would have another"));
		ItemProgress many = rolls(50, 100, "A");
		for (String a : new String[]{"B", "C", "D", "E"})
		{
			many.addRolls(a, 5, 0.01);
		}
		List<String> lines = InfoBoxes.lines(many, "roll", false);
		assertEquals(7, lines.size());
		assertTrue(lines.get(6), lines.get(6).contains("and 2 more"));
		many.markObtained(0);
		assertEquals(java.util.Collections.singletonList("No rolls since your last drop"), InfoBoxes.lines(many, "roll", false));
	}

	@Test
	public void theNextRollsDontDependOnTheOnesBefore()
	{
		assertEquals(1 - Math.pow(0.99, 100), rolls(1, 100, "A").chanceInNext(100, 0.01), 1e-9);
		assertEquals(1 - Math.pow(0.99, 100), rolls(5000, 100, "A").chanceInNext(100, 0.01), 1e-9);
	}

	@Test
	public void hiddenSuccessesOfAVestigeBringItCloser()
	{
		ItemProgress fresh = new ItemProgress();
		fresh.setHitsPerDrop(3);
		ItemProgress long_ = new ItemProgress();
		long_.setHitsPerDrop(3);
		long_.addRolls("Vardorvis", 1088, 1 / 1088.0);
		// Three successes at 3/1088 each: exact Poisson sums, none so far against a mean of 3 so far
		double more = 300.0 / 1088;
		double freshNone = Math.exp(-more) * (1 + more + more * more / 2);
		double l = 3 + more;
		double before = Math.exp(-3) * (1 + 3 + 4.5);
		assertEquals(1 - freshNone, fresh.chanceInNext(100, 1 / 1088.0), 1e-9);
		assertEquals(1 - Math.exp(-l) * (1 + l + l * l / 2) / before, long_.chanceInNext(100, 1 / 1088.0), 1e-9);
		assertTrue(long_.chanceInNext(100, 1 / 1088.0) > 10 * fresh.chanceInNext(100, 1 / 1088.0));
	}

	@Test
	public void theHeaderLineLeavesOutWhatDoesntFit()
	{
		Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
		FontMetrics fm = g.getFontMetrics();
		CollectionLogHeaderOverlay.Line line = new CollectionLogHeaderOverlay.Line("~3,900 kills to finish", " · driest 43%",
			Color.WHITE);
		int all = fm.stringWidth("~3,900 kills to finish · driest 43%");
		assertEquals(line, CollectionLogHeaderOverlay.Line.fitting(line, fm, all));
		assertNull(CollectionLogHeaderOverlay.Line.fitting(line, fm, all - 1).getDriest());
		assertEquals("~3,900 kills to finish", CollectionLogHeaderOverlay.Line.fitting(line, fm, all - 1).getFinish());
		assertNull(CollectionLogHeaderOverlay.Line.fitting(line, fm, 20));
		g.dispose();
	}

	@Test
	public void slotsGetTheirTextOnlyWithRolls()
	{
		assertTrue(drawn(rolls(300, 100, "A"), true));
		assertTrue("off in the settings", !drawn(rolls(300, 100, "A"), false));
		assertTrue("no rolls yet", !drawn(new ItemProgress(), true));
	}

	private static boolean drawn(ItemProgress p, boolean enabled)
	{
		BufferedImage image = new BufferedImage(60, 60, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		new CollectionLogOverlay(id -> "Item", item -> p, () -> enabled, () -> false)
			.renderItemOverlay(g, 1, new WidgetItem(1, 1, new Rectangle(10, 10, 36, 32), null, null));
		g.dispose();
		int pixels = 0;
		for (int x = 0; x < 60; x++)
		{
			for (int y = 0; y < 60; y++)
			{
				pixels += image.getRGB(x, y) != 0 ? 1 : 0;
			}
		}
		return pixels > 0;
	}
}
