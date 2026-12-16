package com.skillingdryness;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.math.MathContext;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/**
 * "What if…": a drop rate, a kill count and the drops had, for any item (tracked or not). Kept apart from the list,
 * which is rebuilt on every refresh, so typing isn't interrupted. Swing thread only; it never touches the game.
 */
class WhatIfPanel extends JPanel
{
	private final JLabel header = new JLabel();
	private final JPanel body = new JPanel();
	private final JTextField rate = field("1/512");
	private final JTextField kills = field("1,000");
	private final JTextField drops = field("0");
	private final JLabel result = new JLabel();
	private final int width;
	private boolean open;

	WhatIfPanel(int width)
	{
		this.width = width;
		setLayout(new BorderLayout(0, 4));
		setOpaque(true);
		setBackground(ColorScheme.DARKER_GRAY_COLOR);
		setBorder(new EmptyBorder(4, 6, 6, 6));

		header.setFont(FontManager.getRunescapeBoldFont());
		header.setForeground(Color.WHITE);
		header.setToolTipText("For any drop rate: how players with the same kills would have done");
		header.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		header.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				setOpen(!open);
			}
		});
		add(header, BorderLayout.NORTH);

		body.setOpaque(false);
		body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
		JPanel fields = new JPanel(new GridBagLayout());
		fields.setOpaque(false);
		addRow(fields, 0, "Drop rate", rate, "e.g. 1/512, 512 or 0.2%");
		addRow(fields, 1, "Kills", kills, "Kills, rolls, laps or caskets");
		addRow(fields, 2, "Drops had", drops, "How many you got in those kills");
		fields.setAlignmentX(Component.LEFT_ALIGNMENT);
		body.add(fields);
		result.setFont(FontManager.getRunescapeSmallFont());
		result.setAlignmentX(Component.LEFT_ALIGNMENT);
		result.setVerticalAlignment(JLabel.TOP);
		result.setBorder(new EmptyBorder(6, 0, 0, 0));
		body.add(result);
		add(body, BorderLayout.CENTER);

		DocumentListener update = new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent e)
			{
				update();
			}

			@Override
			public void removeUpdate(DocumentEvent e)
			{
				update();
			}

			@Override
			public void changedUpdate(DocumentEvent e)
			{
				update();
			}
		};
		rate.getDocument().addDocumentListener(update);
		kills.getDocument().addDocumentListener(update);
		drops.getDocument().addDocumentListener(update);
		setOpen(false);
		update();
	}

	/** Fills in an item's numbers (from its right-click menu) and opens the calculator. */
	void fill(double oneIn, long killCount)
	{
		rate.setText("1/" + rateText(oneIn));
		kills.setText(Format.rolls(killCount));
		drops.setText("0");
		setOpen(true);
	}

	/** "363" or "10.25": whole numbers from 100 up, a few decimals below, as wiki rates are written. */
	static String rateText(double oneIn)
	{
		if (oneIn >= 100)
		{
			return Format.rolls(Math.round(oneIn));
		}
		return new BigDecimal(oneIn).round(new MathContext(4)).stripTrailingZeros().toPlainString();
	}

	private void setOpen(boolean open)
	{
		this.open = open;
		header.setText((open ? "▾ " : "▸ ") + "What if… calculator");
		body.setVisible(open);
		revalidate();
		repaint();
	}

	private void update()
	{
		Double p = WhatIf.parseRate(rate.getText());
		Long n = WhatIf.parseCount(kills.getText());
		Long k = WhatIf.parseCount(drops.getText());
		String html;
		Color color = Color.LIGHT_GRAY;
		if (p == null)
		{
			html = "Enter a drop rate, like 1/512.";
		}
		else if (n == null)
		{
			html = "Enter a number of kills.";
		}
		else if (k == null || k > WhatIf.MAX_DROPS)
		{
			html = "Enter the number of drops you had (0 if none).";
		}
		else
		{
			WhatIf.Result r = WhatIf.calculate(p, n, (int) (long) k);
			html = r == null ? (k > n ? "More drops than kills?" : "That's too many kills to work out.") : describe(r);
			if (r != null && r.getDrops() == 0)
			{
				color = DrynessPanel.colorFor(r.getAtLeastOne());
			}
		}
		result.setForeground(color);
		result.setText("<html><div style='width:" + DrynessPanel.htmlWidth(width - 12) + "'>" + html + "</div></html>");
		revalidate();
	}

	static String describe(WhatIf.Result r)
	{
		StringBuilder s = new StringBuilder();
		if (r.getDrops() == 0)
		{
			s.append("<b>").append(Format.percent(r.getAtLeastOne())).append("</b> of players would have had a drop by now.");
		}
		else
		{
			String k = Format.rolls(r.getDrops());
			s.append(Format.percent(r.getAtLeast())).append(" of players would have ").append(k)
				.append(r.getDrops() == 1 ? " drop" : " drops").append(" or more: ")
				.append(r.getAtLeast() < 0.5 ? "<b>you're luckier than most</b>." : "about usual or drier.")
				.append("<br>").append(Format.percent(r.getAtMost())).append(" would have ").append(k)
				.append(" or fewer.");
		}
		s.append("<br>Drops you'd expect: ").append(new BigDecimal(r.getExpected()).round(new MathContext(3))
			.stripTrailingZeros().toPlainString()).append(".");
		s.append("<br>Half of players get one within ").append(Format.rolls(r.getHalf())).append(" kills, 90% within ")
			.append(Format.rolls(r.getNinety())).append(".");
		return s.toString();
	}

	private static JTextField field(String text)
	{
		JTextField f = new JTextField(text);
		f.setPreferredSize(new Dimension(90, 22));
		return f;
	}

	private static void addRow(JPanel panel, int row, String label, JTextField field, String tip)
	{
		JLabel l = new JLabel(label);
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setForeground(Color.LIGHT_GRAY);
		l.setToolTipText(tip);
		field.setToolTipText(tip);
		GridBagConstraints c = new GridBagConstraints();
		c.gridy = row;
		c.gridx = 0;
		c.anchor = GridBagConstraints.WEST;
		c.insets = new Insets(2, 0, 2, 6);
		panel.add(l, c);
		c.gridx = 1;
		c.weightx = 1;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.insets = new Insets(2, 0, 2, 0);
		panel.add(field, c);
	}
}
