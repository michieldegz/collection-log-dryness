package com.skillingdryness;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.function.Supplier;
import lombok.Value;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * One line in the open collection log page's header, under the game's own lines: "~8,600 kills to finish · driest 43%". Worked
 * out when the page is drawn ({@link #setLine}); drawn every frame, so this only places it, and only where it fits.
 */
class CollectionLogHeaderOverlay extends Overlay
{
	private final Client client;
	private final Supplier<Boolean> enabled;
	private volatile Line line;

	/** The kills to finish, then the page's driest item in its colour (null when nothing rare was rolled for). */
	@Value
	static class Line
	{
		String finish;
		String driest;
		Color color;

		/** What fits in this width: the driest item goes first, then everything (null). */
		static Line fitting(Line line, FontMetrics fm, int width)
		{
			if (line.driest != null && fm.stringWidth(line.finish + line.driest) <= width)
			{
				return line;
			}
			return fm.stringWidth(line.finish) <= width ? new Line(line.finish, null, line.color) : null;
		}
	}

	CollectionLogHeaderOverlay(Client client, Supplier<Boolean> enabled)
	{
		this.client = client;
		this.enabled = enabled;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		drawAfterInterface(InterfaceID.COLLECTION);
	}

	/** The text for the page now open, or null for none (another player's log, or nothing to say). */
	void setLine(Line line)
	{
		this.line = line;
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		Line shown = line;
		if (shown == null || !enabled.get())
		{
			return null;
		}
		Widget header = client.getWidget(InterfaceID.Collection.HEADER_TEXT);
		Widget[] lines = header == null || header.isHidden() ? null : header.getChildren();
		if (lines == null)
		{
			return null;
		}
		Rectangle box = header.getBounds();
		// Below the lowest line of text the game drew in the header
		int left = Integer.MAX_VALUE;
		int bottom = Integer.MIN_VALUE;
		for (Widget w : lines)
		{
			if (w == null || w.isHidden() || w.getText() == null || w.getText().isEmpty())
			{
				continue;
			}
			Rectangle r = w.getBounds();
			left = Math.min(left, r.x);
			bottom = Math.max(bottom, r.y + r.height);
		}
		if (bottom == Integer.MIN_VALUE)
		{
			return null;
		}
		graphics.setFont(FontManager.getRunescapeSmallFont());
		FontMetrics fm = graphics.getFontMetrics();
		int baseline = bottom + fm.getAscent();
		// Only where it fits inside the header, so it never covers the game's text or the items
		Line fits = Line.fitting(shown, fm, box.x + box.width - left);
		if (fits == null || baseline + fm.getDescent() > box.y + box.height)
		{
			return null;
		}
		draw(graphics, fits.finish, left, baseline, Color.WHITE);
		if (fits.driest != null)
		{
			draw(graphics, fits.driest, left + fm.stringWidth(fits.finish), baseline, fits.color);
		}
		return null;
	}

	private static void draw(Graphics2D graphics, String text, int x, int y, Color color)
	{
		graphics.setColor(Color.BLACK);
		graphics.drawString(text, x + 1, y + 1);
		graphics.setColor(color);
		graphics.drawString(text, x, y);
	}
}
