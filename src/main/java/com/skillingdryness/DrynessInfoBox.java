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
	@Getter
	private final String sourceId;
	@Setter
	private String text = "";
	@Setter
	private double chance;
	@Setter
	private List<String> lines;
	@Setter
	private String title;

	DrynessInfoBox(BufferedImage image, Plugin plugin, String sourceId)
	{
		super(image, plugin);
		this.sourceId = sourceId;
	}

	@Override
	public String getText()
	{
		return text;
	}

	@Override
	public Color getTextColor()
	{
		if (chance >= 0.9)
		{
			return Color.RED;
		}
		if (chance >= Format.DROP_RATE_CHANCE)
		{
			return Color.ORANGE;
		}
		return Color.WHITE;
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
