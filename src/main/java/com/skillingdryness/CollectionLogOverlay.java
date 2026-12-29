package com.skillingdryness;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.WidgetItem;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.WidgetItemOverlay;

/**
 * Opt-in: the chance a player would have had the item by now, on each collection log slot the player doesn't have
 * yet (only items with tracked rolls). Drawn every frame, so it only looks things up.
 */
class CollectionLogOverlay extends WidgetItemOverlay
{
	private static final Color STRIP = new Color(0, 0, 0, 150);

	private final IntFunction<String> itemName;
	private final Function<String, ItemProgress> progress;
	private final Supplier<Boolean> enabled;
	private final Supplier<Boolean> showRate;

	/**
	 * @param itemName  item id -> tracked item name, or null when the slot isn't tracked, owned, or another player's log
	 * @param progress  item name -> progress, or null
	 */
	CollectionLogOverlay(IntFunction<String> itemName, Function<String, ItemProgress> progress, Supplier<Boolean> enabled,
		Supplier<Boolean> showRate)
	{
		this.itemName = itemName;
		this.progress = progress;
		this.enabled = enabled;
		this.showRate = showRate;
		drawAfterInterface(InterfaceID.COLLECTION);
	}

	@Override
	public void renderItemOverlay(Graphics2D graphics, int itemId, WidgetItem widgetItem)
	{
		if (!enabled.get())
		{
			return;
		}
		String name = itemName.apply(itemId);
		ItemProgress p = name == null ? null : progress.apply(name);
		if (p == null || p.rolls <= 0)
		{
			return;
		}
		double chance = p.chanceToHaveByNow();
		// Whole percentages: a decimal more doesn't fit over the smaller items
		String text = showRate.get() ? Format.rate(p.expected) : Format.infoBox(chance);
		Rectangle r = widgetItem.getCanvasBounds();
		graphics.setFont(FontManager.getRunescapeSmallFont());
		int width = graphics.getFontMetrics().stringWidth(text);
		int x = r.x + (r.width - width) / 2;
		int bottom = r.y + r.height;
		// A dark strip: readable over any item
		graphics.setColor(STRIP);
		graphics.fillRect(x - 2, bottom - 9, width + 4, 11);
		// The same colours as the panel and info boxes
		graphics.setColor(DrynessPanel.colorFor(chance));
		graphics.drawString(text, x, bottom + 1);
	}
}
