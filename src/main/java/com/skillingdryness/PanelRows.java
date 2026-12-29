package com.skillingdryness;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/** Building blocks for the side panel: plain labels wrapped by hand, because Swing's HTML labels are slow to build. */
final class PanelRows
{
	/** Secondary text: 6.8:1 on the rows, where Color.GRAY is 4.2:1. */
	static final Color MUTED = ColorScheme.LIGHT_GRAY_COLOR;
	/** The same on the lighter headers. */
	static final Color MUTED_ON_HEADER = ColorScheme.TEXT_COLOR;
	static final Color ROW = ColorScheme.DARKER_GRAY_COLOR;
	static final Color HEADER = ColorScheme.DARKER_GRAY_HOVER_COLOR;
	private static final double VERY_DRY = 0.9;

	private PanelRows()
	{
	}

	static Font small()
	{
		return FontManager.getRunescapeSmallFont();
	}

	static Font plain()
	{
		return FontManager.getRunescapeFont();
	}

	static Font bold()
	{
		return FontManager.getRunescapeBoldFont();
	}

	/** So the colour is never the only sign. */
	static String word(double chance)
	{
		return chance >= VERY_DRY ? "very dry" : chance >= Format.DROP_RATE_CHANCE ? "dry" : "";
	}

	static JLabel label(String text, Color color, Font font)
	{
		JLabel l = new JLabel(text);
		// An item or activity name is never markup
		l.putClientProperty("html.disable", Boolean.TRUE);
		l.setFont(font);
		l.setForeground(color);
		l.setAlignmentX(Component.LEFT_ALIGNMENT);
		return l;
	}

	static JPanel column()
	{
		JPanel p = new JPanel();
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
		p.setOpaque(false);
		p.setAlignmentX(Component.LEFT_ALIGNMENT);
		return p;
	}

	/** Text on as many labels as it needs at this width in pixels. */
	static JPanel text(String text, Color color, Font font, int width)
	{
		JPanel p = column();
		FontMetrics fm = p.getFontMetrics(font);
		String line = "";
		for (String word : text.split(" "))
		{
			String longer = line.isEmpty() ? word : line + " " + word;
			if (!line.isEmpty() && fm.stringWidth(longer) > width)
			{
				p.add(label(line, color, font));
				line = word;
			}
			else
			{
				line = longer;
			}
		}
		p.add(label(line, color, font));
		return p;
	}

	static JLabel icon(DrynessPanel.IconSource icons, String item, int w, int h)
	{
		JLabel l = new JLabel();
		l.setHorizontalAlignment(SwingConstants.CENTER);
		l.setVerticalAlignment(SwingConstants.TOP);
		l.setPreferredSize(new Dimension(w, h));
		icons.apply(item, w, h, l);
		return l;
	}

	/** Right-aligned %, with "dry" or "very dry" under it. */
	static JPanel percent(ItemProgress p, boolean word)
	{
		boolean rolled = p != null && p.rolls > 0;
		return percent(rolled ? p.chanceToHaveByNow() : -1, word);
	}

	/** @param chance negative without rolls */
	static JPanel percent(double chance, boolean word)
	{
		JPanel column = column();
		Color color = chance < 0 ? MUTED : DrynessPanel.colorFor(chance);
		column.add(right(label(chance < 0 ? "–" : Format.infoBox(chance), color, small())));
		if (word && !word(chance).isEmpty())
		{
			column.add(right(label(word(chance), color, small())));
		}
		return column;
	}

	private static JLabel right(JLabel l)
	{
		l.setAlignmentX(Component.RIGHT_ALIGNMENT);
		return l;
	}

	/** [west] centre [east], everything at the top; west and east may be null. */
	static JPanel row(Component west, Component centre, Component east)
	{
		JPanel r = new JPanel(new BorderLayout(5, 0));
		r.setOpaque(false);
		r.setAlignmentX(Component.LEFT_ALIGNMENT);
		if (west != null)
		{
			r.add(top(west), BorderLayout.WEST);
		}
		r.add(centre, BorderLayout.CENTER);
		if (east != null)
		{
			r.add(top(east), BorderLayout.EAST);
		}
		return r;
	}

	/** A one-line title with smaller text in the middle of its right-hand side (may be null). */
	static JPanel title(Component west, Component title, Component east)
	{
		JPanel r = row(west, title, null);
		if (east != null)
		{
			r.add(east, BorderLayout.EAST);
		}
		return r;
	}

	private static JPanel top(Component c)
	{
		JPanel p = new JPanel(new BorderLayout());
		p.setOpaque(false);
		p.add(c, BorderLayout.NORTH);
		return p;
	}

	/** Puts padding around a component, on a background unless that's null. */
	static JPanel pad(JComponent c, int top, int left, int bottom, int right, Color background)
	{
		JPanel p = new JPanel(new BorderLayout());
		p.setAlignmentX(Component.LEFT_ALIGNMENT);
		p.setBorder(new EmptyBorder(top, left, bottom, right));
		p.setOpaque(background != null);
		if (background != null)
		{
			p.setBackground(background);
		}
		p.add(c, BorderLayout.CENTER);
		return p;
	}

	static Component space(int height)
	{
		return Box.createRigidArea(new Dimension(0, height));
	}

	static JButton button(String text, String tooltip, Runnable action)
	{
		JButton b = new JButton(text);
		b.setFont(small());
		b.setFocusable(false);
		b.setToolTipText(tooltip);
		b.setMargin(new Insets(2, 2, 2, 2));
		b.addActionListener(e -> action.run());
		return b;
	}

	/** Left-click anywhere on the component (including its labels) runs the action. */
	static void clickable(Component c, Runnable onClick)
	{
		addRecursively(c, new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (e.getButton() == MouseEvent.BUTTON1)
				{
					onClick.run();
				}
			}
		});
	}

	private static void addRecursively(Component c, MouseAdapter listener)
	{
		c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		c.addMouseListener(listener);
		if (c instanceof Container)
		{
			for (Component child : ((Container) c).getComponents())
			{
				addRecursively(child, listener);
			}
		}
	}

	/** Children use the row's tooltip and right-click menu. */
	static void inherit(JComponent c)
	{
		for (Component child : c.getComponents())
		{
			if (child instanceof JComponent)
			{
				JComponent jc = (JComponent) child;
				jc.setInheritsPopupMenu(true);
				if (c.getToolTipText() != null)
				{
					jc.setToolTipText(c.getToolTipText());
				}
				inherit(jc);
			}
		}
	}

	/** A drawn arrow: the RuneScape fonts have none. */
	static final class Arrow extends JComponent
	{
		static final int WIDTH = 9;
		private final boolean open;
		private final Color color;

		Arrow(boolean open, Color color, int height)
		{
			this.open = open;
			this.color = color;
			setPreferredSize(new Dimension(WIDTH, height));
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			g.setColor(color);
			int y = getHeight() / 2;
			for (int i = 0; i < 4; i++)
			{
				if (open)
				{
					g.fillRect(1 + i, y - 2 + i, 7 - 2 * i, 1);
				}
				else
				{
					g.fillRect(2 + i, y - 3 + i, 1, 7 - 2 * i);
				}
			}
		}
	}

	/** The share of players who'd have it, from 0 to 100%, with a mark where "dry" starts and one at "very dry". */
	static final class Bar extends JComponent
	{
		private static final int THICK = 3;
		private final double chance;

		Bar(double chance)
		{
			this.chance = chance;
			setPreferredSize(new Dimension(10, THICK + 2));
			setMaximumSize(new Dimension(Integer.MAX_VALUE, THICK + 2));
			setAlignmentX(Component.LEFT_ALIGNMENT);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			int w = getWidth();
			g.setColor(ColorScheme.MEDIUM_GRAY_COLOR);
			g.fillRect(0, 1, w, THICK);
			Color c = DrynessPanel.colorFor(chance);
			g.setColor(c.equals(Color.WHITE) ? ColorScheme.LIGHT_GRAY_COLOR : c);
			g.fillRect(0, 1, (int) Math.round(w * chance), THICK);
			for (double at : new double[]{Format.DROP_RATE_CHANCE, VERY_DRY})
			{
				g.setColor(chance > at ? ColorScheme.DARKER_GRAY_COLOR : Color.WHITE);
				g.fillRect((int) Math.round(w * at), 0, 1, THICK + 2);
			}
		}
	}

	/** A plain progress bar (collection log items seen). */
	static final class Progress extends JComponent
	{
		private static final int THICK = 5;
		private final double share;

		Progress(double share)
		{
			this.share = share;
			setPreferredSize(new Dimension(10, THICK));
			setMaximumSize(new Dimension(Integer.MAX_VALUE, THICK));
			setAlignmentX(Component.LEFT_ALIGNMENT);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			g.setColor(ColorScheme.DARKER_GRAY_COLOR);
			g.fillRect(0, 0, getWidth(), THICK);
			g.setColor(ColorScheme.BRAND_ORANGE);
			g.fillRect(0, 0, Math.max(share > 0 ? 2 : 0, (int) (getWidth() * share)), THICK);
		}
	}
}
