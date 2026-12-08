package com.skillingdryness;

import java.awt.Color;
import java.awt.Font;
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
		String text = showRate.get() ? Format.rate(p.expected) : Format.percent(chance);
		Rectangle r = widgetItem.getCanvasBounds();
		graphics.setFont(FontManager.getRunescapeSmallFont());
		Font font = graphics.getFont();
		int width = graphics.getFontMetrics(font).stringWidth(text);
		int x = r.x + (r.width - width) / 2;
		int y = r.y + r.height;
		graphics.setColor(Color.BLACK);
		graphics.drawString(text, x + 1, y + 1);
		// Green while luckier than most, then yellow, red when drier than 90% of players
		graphics.setColor(chance < 0.5 ? new Color(120, 220, 120) : chance < 0.9 ? new Color(240, 210, 90)
			: new Color(240, 100, 90));
		graphics.drawString(text, x, y);
	}
}
