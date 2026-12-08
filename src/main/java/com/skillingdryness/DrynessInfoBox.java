package com.skillingdryness;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.ui.overlay.infobox.InfoBox;

class DrynessInfoBox extends InfoBox
{
	/** The item this box shows. */
	@Getter
	private final String item;
	@Setter
	private String text = "";
	@Setter
	private double chance;
	@Setter
	private List<String> lines;
	@Setter
	private String title;

	DrynessInfoBox(BufferedImage image, Plugin plugin, String item)
	{
		super(image, plugin);
		this.item = item;
	}

	@Override
	public String getText()
	{
		return text;
	}

	@Override
	public Color getTextColor()
	{
		// The same colours as the panel and the collection log overlay
		return DrynessPanel.colorFor(chance);
	}

	@Override
	public String getTooltip()
	{
		StringBuilder sb = new StringBuilder(title);
		if (lines != null)
		{
			for (String line : lines)
			{
				sb.append("</br>").append(line);
			}
		}
		return sb.toString();
	}
}
