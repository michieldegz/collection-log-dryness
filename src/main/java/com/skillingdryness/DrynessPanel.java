package com.skillingdryness;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import net.runelite.client.util.LinkBrowser;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

/**
 * Collapsible tree: group (Bosses, Clues, ...) → source → item → activity, with item icons. Everything is laid out
 * for the sidebar's fixed width; text that doesn't fit wraps onto the next line instead of being cut off.
 */
class DrynessPanel extends PluginPanel
{
	private static final String ISSUES_URL = "https://github.com/michieldegz/collection-log-dryness/issues/new";
	/** Called when the panel is opened in the sidebar, to redraw what changed while it was closed. */
	private Runnable onShown;

	void setOnShown(Runnable onShown)
	{
		this.onShown = onShown;
	}

	/** Shown in the sidebar; read from the client thread, so kept in a volatile field rather than asked of Swing. */
	private volatile boolean active;

	boolean isActive()
	{
		return active;
	}

	@Override
	public void onDeactivate()
	{
		active = false;
	}

	@Override
	public void onActivate()
	{
		active = true;
		if (onShown != null)
		{
			onShown.run();
		}
	}

	interface Actions
	{
		void setExpanded(String id, boolean expanded);

		void expandAll();

		void collapseAll();

		void reset(String item);

		/** Opens the "add earlier rolls" dialog; activity may be null. */
		void addEarlierRolls(String item, String activity);

		void removeEarlierRolls(String item, String activity);

		void importCounts();

		/** The player closed the "Getting started" steps. */
		void hideGettingStarted();

		/** Marks an item as in (or not in) the collection log by hand. */
		void setOwned(String item, boolean owned);
	}

	/** Puts the icon of an item on a label, scaled to the given size (loads asynchronously). */
	interface IconSource
	{
		void apply(String item, int width, int height, JLabel target);
	}

	private static final String ARROW_COLLAPSED = "▸ ";
	private static final String ARROW_EXPANDED = "▾ ";

	private static final int OUTER_BORDER = 6;
	/** Width available to rows: the sidebar's fixed width minus the panel's own border. */
	private static final int CONTENT_WIDTH = PluginPanel.PANEL_WIDTH - 2 * OUTER_BORDER;
	/** Right-hand column of headers that holds the driest %, so it never ends up under the title. */
	private static final int PERCENT_COLUMN = 62;

	private static final int HEADER_ICON = 20;
	private static final int ITEM_ICON_W = 30;
	private static final int ITEM_ICON_H = 27;

	private static final int SOURCE_INDENT = 4;
	private static final int ITEM_INDENT = 8;
	private static final int ACTIVITY_INDENT = ITEM_INDENT + ITEM_ICON_W + 4;

	private final JPanel list = new JPanel();
	/** Compact mode: one line per item (the % on the right), no explanation or item counts. */
	private boolean compact;
	private boolean hidesOwned = true;
	private boolean anyHidden;

	/** @param anyHidden items with rolls are hidden because they're owned */
	void setHidesOwned(boolean hidesOwned, boolean anyHidden)
	{
		this.hidesOwned = hidesOwned;
		this.anyHidden = anyHidden;
	}

	/** No account loaded (login screen): progress is per account, so none is shown */
	private boolean loggedOut;
	/** Collection log items seen and tracked, for the "Getting started" steps; null once they're done or hidden. */
	private int[] gettingStarted;

	void setGettingStarted(int[] seenOfTotal)
	{
		this.gettingStarted = seenOfTotal;
	}

	void setLoggedOut(boolean loggedOut)
	{
		this.loggedOut = loggedOut;
	}
	private JLabel intro;
	private static final int COMPACT_ICON_W = 20;
	private static final int COMPACT_ICON_H = 18;
	private final Actions actions;
	private final IconSource icons;
	private final WhatIfPanel whatIf = new WhatIfPanel(CONTENT_WIDTH);

	DrynessPanel(Actions actions, IconSource icons)
	{
		this.actions = actions;
		this.icons = icons;
		setLayout(new BorderLayout());
		setBorder(new EmptyBorder(OUTER_BORDER, OUTER_BORDER, OUTER_BORDER, OUTER_BORDER));

		JPanel top = new JPanel(new BorderLayout(0, 6));
		intro = wrapped("Rolls since your last drop, and the <b>%</b> of players with those rolls who'd have it by "
			+ "now. Hover for details, right-click an item for more.",
			Color.LIGHT_GRAY, null, CONTENT_WIDTH);
		top.add(intro, BorderLayout.NORTH);

		JPanel buttons = new JPanel(new GridLayout(1, 3, 4, 0));
		buttons.add(button("Expand", "Expand everything", actions::expandAll));
		buttons.add(button("Collapse", "Collapse everything. \"Open what you're working on\" won't reopen them until you open them again",
			actions::collapseAll));
		buttons.add(button("Import…", "Import earlier kill counts from the Loot Tracker and your collection log",
			actions::importCounts));
		top.add(buttons, BorderLayout.CENTER);
		// Outside the list, which is rebuilt on every refresh: typing isn't interrupted
		top.add(whatIf, BorderLayout.SOUTH);
		top.setBorder(new EmptyBorder(0, 0, 8, 0));
		add(top, BorderLayout.NORTH);

		list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
		add(list, BorderLayout.CENTER);
	}

	private static JButton button(String text, String tooltip, Runnable action)
	{
		JButton b = new JButton(text);
		b.setFont(FontManager.getRunescapeSmallFont());
		b.setFocusable(false);
		b.setToolTipText(tooltip);
		b.setMargin(new Insets(2, 2, 2, 2));
		b.addActionListener(e -> action.run());
		return b;
	}

	void setCompact(boolean compact)
	{
		this.compact = compact;
		intro.setVisible(!compact);
	}

	void render(List<PanelModel.GroupNode> groups, Set<String> expanded)
	{
		nextRowCache = new HashMap<>();
		List<Component> wanted = new ArrayList<>();
		if (loggedOut)
		{
			list.removeAll();
			list.add(wrapped("Log in to see your progress: it is saved per account.", Color.LIGHT_GRAY, null,
				CONTENT_WIDTH));
			rowCache = nextRowCache;
			list.revalidate();
			list.repaint();
			return;
		}
		if (gettingStarted != null)
		{
			wanted.add(gettingStartedBox(gettingStarted[0], gettingStarted[1]));
		}
		for (PanelModel.GroupNode group : groups)
		{
			wanted.add(groupBox(group, expanded));
		}
		if (groups.isEmpty())
		{
			wanted.add(wrapped(anyHidden ? "Everything with rolls is already in your collection log. Turn off \"Hide items you "
				+ "have\" in the settings to see it." : "Nothing tracked yet. Go skill, kill, open some caskets, or use "
				+ "Import… to bring in counts you already have.", Color.LIGHT_GRAY, null, CONTENT_WIDTH));
		}
		sync(list, wanted);
		// Rows not shown this time are dropped
		rowCache = nextRowCache;
		list.revalidate();
		list.repaint();
	}

	/** The first steps for a new player: open the collection log pages, then import. Shown until the first import. */
	private JPanel gettingStartedBox(int seen, int total)
	{
		JPanel box = column();
		box.setOpaque(true);
		box.setBackground(ColorScheme.DARKER_GRAY_HOVER_COLOR);
		box.setBorder(new EmptyBorder(6, 6, 6, 6));
		box.add(wrapped("<b>Getting started</b><br><br>"
			+ "<b>1. Open your collection log</b> and click through every page, on all five tabs (Bosses, Raids, "
			+ "Clues, Minigames, Other). That's how the plugin learns which items you already have. "
			+ "<b>" + seen + " of " + total + "</b> tracked items seen so far.<br><br>"
			+ "<b>2. Press Import…</b> above. It adds your earlier kills, laps, chests and clues from RuneLite's "
			+ "Loot Tracker and your kill counts. Ticked lines are ready to add.<br><br>"
			+ "<b>3. Raids and group bosses (optional):</b> their chance depends on how each run went. Set your usual "
			+ "runs in this plugin's settings under <b>Earlier runs (Import…)</b> before importing them.",
			Color.WHITE, null, CONTENT_WIDTH - 12));
		JPanel buttons = new JPanel(new GridLayout(1, 2, 4, 0));
		buttons.setOpaque(false);
		buttons.add(button("Import…", "Import earlier kill counts from the Loot Tracker and your collection log",
			actions::importCounts));
		buttons.add(button("Hide", "Hide these steps", actions::hideGettingStarted));
		buttons.setBorder(new EmptyBorder(6, 0, 0, 0));
		// BoxLayout lines children up by their alignment: a centred panel next to the left-aligned text pushed
		// the text right, past the panel's edge
		buttons.setAlignmentX(Component.LEFT_ALIGNMENT);
		box.add(buttons);
		JPanel outer = column();
		outer.setBorder(new EmptyBorder(0, 0, 8, 0));
		outer.add(box);
		return outer;
	}

	// ---- levels -------------------------------------------------------------------------------------------------

	/**
	 * Makes these the container's children, leaving components that stay attached: taking a label out and putting it
	 * back makes Swing parse its HTML again (BasicLabelUI, on the graphicsConfiguration change).
	 */
	private static void sync(Container parent, List<Component> wanted)
	{
		if (java.util.Arrays.asList(parent.getComponents()).equals(wanted))
		{
			return;
		}
		Set<Component> keep = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
		keep.addAll(wanted);
		for (Component c : parent.getComponents())
		{
			if (!keep.contains(c))
			{
				parent.remove(c);
			}
		}
		for (int i = 0; i < wanted.size(); i++)
		{
			Component c = wanted.get(i);
			if (c.getParent() != parent)
			{
				parent.add(c, i);
			}
			else if (parent.getComponent(i) != c)
			{
				parent.setComponentZOrder(c, i);
			}
		}
		parent.revalidate();
	}

	private JPanel kept(String key, java.util.function.Supplier<JPanel> build)
	{
		JPanel p = rowCache.get(key);
		if (p == null)
		{
			p = build.get();
		}
		nextRowCache.put(key, p);
		return p;
	}

	private JPanel groupBox(PanelModel.GroupNode group, Set<String> expanded)
	{
		boolean open = expanded.contains(group.getId());
		JPanel box = kept("box:" + group.getId(), () ->
		{
			JPanel b = column();
			b.setBorder(new EmptyBorder(0, 0, 6, 0));
			return b;
		});
		String sub = subtitle(group.getCompletion(), group.itemCount());
		List<Component> wanted = new ArrayList<>();
		wanted.add(kept("head:" + group.getId() + "|" + open + compact + sub + Format.percent(group.getHighestChance()), () ->
		{
			JPanel header = header(0, PanelModel.groupIcon(group.getName()),
				(open ? ARROW_EXPANDED : ARROW_COLLAPSED) + group.getName(), Color.WHITE, sub, group.getHighestChance());
			header.setOpaque(true);
			header.setBackground(ColorScheme.DARKER_GRAY_HOVER_COLOR);
			header.setBorder(new EmptyBorder(4, 4, 4, 4));
			clickable(header, () -> actions.setExpanded(group.getId(), !open));
			return header;
		}));
		if (open)
		{
			for (PanelModel.SourceNode source : group.getSources())
			{
				wanted.add(sourceBox(source, expanded));
			}
		}
		sync(box, wanted);
		return box;
	}

	private JPanel sourceBox(PanelModel.SourceNode source, Set<String> expanded)
	{
		boolean open = expanded.contains(source.getId());
		JPanel box = kept("box:" + source.getId(), () ->
		{
			JPanel b = column();
			b.setOpaque(true);
			b.setBackground(ColorScheme.DARKER_GRAY_COLOR);
			b.setBorder(BorderFactory.createCompoundBorder(
				BorderFactory.createMatteBorder(2, 0, 0, 0, ColorScheme.DARK_GRAY_COLOR),
				new EmptyBorder(3, 0, 3, 4)));
			return b;
		});
		String icon = source.getItems().isEmpty() ? null : source.getItems().get(0).getName();
		String sub = subtitle(source.getCompletion(), source.getItems().size()) + finishText(source.getFinish());
		String tip = source.getFinish() == null ? "" : finishTooltip(source.getFinish());
		List<Component> wanted = new ArrayList<>();
		wanted.add(kept("head:" + source.getId() + "|" + open + compact + icon + sub + tip
			+ Format.percent(source.getHighestChance()), () ->
		{
			JPanel header = header(SOURCE_INDENT, icon, (open ? ARROW_EXPANDED : ARROW_COLLAPSED) + source.getName(),
				Color.WHITE, sub, source.getHighestChance());
			if (source.getFinish() != null)
			{
				// On the name and the line under it; the % keeps its own tooltip
				Component percent = ((BorderLayout) header.getLayout()).getLayoutComponent(BorderLayout.EAST);
				for (Component child : header.getComponents())
				{
					if (child != percent && child instanceof JComponent)
					{
						((JComponent) child).setToolTipText(tip);
						inherit((JComponent) child);
					}
				}
			}
			clickable(header, () -> actions.setExpanded(source.getId(), !open));
			return header;
		}));
		if (open)
		{
			for (PanelModel.ItemNode item : source.getItems())
			{
				wanted.add(itemBox(item, expanded));
			}
		}
		sync(box, wanted);
		return box;
	}

	/**
	 * Item rows from the last render, by what they show: building a row (HTML labels, menus) is the slow part, and
	 * most rows are unchanged from one refresh to the next.
	 */
	private Map<String, JPanel> rowCache = new HashMap<>();
	private Map<String, JPanel> nextRowCache = new HashMap<>();

	private JPanel itemBox(PanelModel.ItemNode item, Set<String> expanded)
	{
		boolean expandableNow = !item.getActivities().isEmpty();
		String key = rowKey(item, expandableNow && expanded.contains(item.getId()));
		JPanel cached = rowCache.get(key);
		if (cached == null)
		{
			cached = buildItemBox(item, expanded);
		}
		nextRowCache.put(key, cached);
		return cached;
	}

	/** Everything an item row shows: a row is rebuilt only when this changes. */
	private String rowKey(PanelModel.ItemNode item, boolean open)
	{
		StringBuilder k = new StringBuilder(item.getId()).append('|').append(item.getName()).append('|')
			.append(item.isOwned()).append(item.isKills()).append(open).append(compact).append(hidesOwned);
		ItemProgress p = item.getProgress();
		if (p != null)
		{
			k.append('|').append(p.rolls).append(',').append(p.expected).append(',').append(p.logNone).append(',')
				.append(p.obtained).append(',').append(p.lifetimeRolls).append(',').append(p.history).append(p.dropChance);
		}
		if (open)
		{
			for (PanelModel.ActivityNode a : item.getActivities())
			{
				ActivityProgress ap = a.getProgress();
				k.append('|').append(a.getLabel()).append(',').append(ap.rolls).append(',').append(ap.expected)
					.append(',').append(ap.importedRolls);
			}
		}
		return k.toString();
	}

	private JPanel buildItemBox(PanelModel.ItemNode item, Set<String> expanded)
	{
		ItemProgress p = item.getProgress();
		boolean expandable = !item.getActivities().isEmpty();
		boolean open = expandable && expanded.contains(item.getId());
		JPanel box = column();
		box.setBorder(new EmptyBorder(4, 0, 0, 0));

		boolean got = p != null && p.obtained > 0;
		if (compact)
		{
			box.setBorder(new EmptyBorder(2, 0, 0, 0));
		}
		List<Line> lines = new ArrayList<>();
		lines.add(new Line((expandable ? (open ? ARROW_EXPANDED : ARROW_COLLAPSED) : "") + item.getName()
			+ (got ? " · got " + p.obtained : "") + (item.isOwned() ? " ✓" : ""),
			got || item.isOwned() ? ColorScheme.PROGRESS_COMPLETE_COLOR : Color.LIGHT_GRAY, null));
		if (compact)
		{
			// Rolls and the rate are in the tooltip; the % sits on the right like the headers
		}
		else if (p == null || p.rolls == 0)
		{
			lines.add(new Line(p == null ? "No rolls yet" : "No rolls since your last drop", Color.GRAY, null));
		}
		else
		{
			// "would have it" on its own line; the average rate is in the tooltip
			lines.add(new Line(Format.count(p.rolls, item.isKills() ? "kill" : "roll")
				+ (p.expected > 0 ? " · " + Format.approxOneIn(p.averageOneIn()) : ""), Color.WHITE, null));
			lines.add(new Line(Format.percent(p.chanceToHaveByNow()) + (got || item.isOwned() ? " would have another"
				: " would have it"), colorFor(p.chanceToHaveByNow()), null));
		}
		JPanel row = compact
			? row(ITEM_INDENT, item.getName(), COMPACT_ICON_W, COMPACT_ICON_H, PERCENT_COLUMN, lines)
			: row(ITEM_INDENT, item.getName(), ITEM_ICON_W, ITEM_ICON_H, 0, lines);
		if (compact)
		{
			double chance = p == null || p.rolls == 0 ? 0 : p.chanceToHaveByNow();
			JLabel percent = new JLabel(p == null || p.rolls == 0 ? "–" : Format.percent(chance));
			percent.setFont(FontManager.getRunescapeSmallFont());
			percent.setForeground(p == null || p.rolls == 0 ? Color.GRAY : colorFor(chance));
			percent.setHorizontalAlignment(SwingConstants.RIGHT);
			percent.setVerticalAlignment(SwingConstants.TOP);
			percent.setPreferredSize(new Dimension(PERCENT_COLUMN, percent.getPreferredSize().height));
			row.add(percent, BorderLayout.EAST);
		}
		box.add(row);

		row.setToolTipText(tooltip(p, expandable, compact, item.isKills(), item.isOwned(), item.getRolledBy()));
		boolean hides = hidesOwned;
		row.setComponentPopupMenu(lazyMenu(() ->
		{
			JPopupMenu menu = itemMenu(item.getName(), null, p, item.isKills());
			menu.addSeparator();
			JMenuItem own = new JMenuItem(item.isOwned() ? "Mark as not in my collection log"
				: "Mark as in my collection log" + (hides ? " (hide)" : ""));
			own.addActionListener(e -> actions.setOwned(item.getName(), !item.isOwned()));
			menu.add(own);
			return menu;
		}));
		inherit(row);
		if (expandable)
		{
			clickable(row, () -> actions.setExpanded(item.getId(), !open));
		}

		if (open)
		{
			for (PanelModel.ActivityNode activity : item.getActivities())
			{
				box.add(activityRow(item.getName(), activity, p));
			}
		}
		return box;
	}

	private JPanel activityRow(String item, PanelModel.ActivityNode activity, ItemProgress itemProgress)
	{
		ActivityProgress a = activity.getProgress();
		String count = Format.count(a.rolls, activity.isKills() ? "kill" : "roll")
			+ (a.importedRolls > 0 ? " (" + Format.rolls(a.importedRolls) + " earlier)" : "");
		String chance = a.expected > 0 ? " · " + Format.approxOneIn(a.averageOneIn()) : "";
		List<Line> lines = new ArrayList<>();
		if (compact)
		{
			lines.add(new Line(activity.getLabel() + " · " + Format.rolls(a.rolls) + " · "
				+ Format.percent(a.chanceToHaveByNow()), colorFor(a.chanceToHaveByNow()), null));
		}
		else
		{
			lines.add(new Line(activity.getLabel(), Color.LIGHT_GRAY, null));
			lines.add(new Line(count + chance + " · " + Format.percent(a.chanceToHaveByNow()),
				colorFor(a.chanceToHaveByNow()), null));
		}
		JPanel row = row(compact ? ITEM_INDENT + COMPACT_ICON_W + 4 : ACTIVITY_INDENT, null, 0, 0, 0, lines);
		row.setBorder(BorderFactory.createCompoundBorder(row.getBorder(), new EmptyBorder(1, 0, 1, 0)));
		if (!ItemProgress.NO_BREAKDOWN.equals(activity.getLabel()))
		{
			row.setComponentPopupMenu(lazyMenu(() -> itemMenu(item, activity.getLabel(), itemProgress)));
			inherit(row);
		}
		return row;
	}

	// ---- building blocks ----------------------------------------------------------------------------------------

	/** One line of text for a row; rows wrap it to their width. */
	private static final class Line
	{
		final String text;
		final Color color;
		final Font font;

		Line(String text, Color color, Font font)
		{
			this.text = text;
			this.color = color;
			this.font = font;
		}
	}

	private static String count(int items)
	{
		return items + (items == 1 ? " item" : " items");
	}

	/**
	 * Under a group or source: how much of it is in the collection log ("3/10 in log"), once every slot has been
	 * seen there; until then the number of items listed.
	 */
	static String subtitle(PanelModel.Completion completion, int shown)
	{
		if (completion == null || !completion.isKnown() || completion.getTotal() == 0)
		{
			return count(shown);
		}
		return Format.rolls(completion.getObtained()) + "/" + Format.rolls(completion.getTotal()) + " in log";
	}

	/** " · ~8,600 kills to finish", or nothing when it isn't known. */
	static String finishText(PageFinish finish)
	{
		if (finish == null || !(finish.getExpected() >= 1))
		{
			return "";
		}
		return " · ~" + Format.approxCount(finish.getExpected()) + " "
			+ (finish.isKills() ? "kills" : "rolls") + " to finish";
	}

	private static String finishTooltip(PageFinish finish)
	{
		String unit = finish.isKills() ? "kills" : "rolls";
		return "<html>" + escape("About " + Format.approxCount(finish.getExpected()) + " more "
			+ finish.getActivity() + " " + unit + " to get everything you're missing here, on average.") + "<br>"
			+ escape("Half of players would have it all within " + Format.approxCount(finish.getMedian()) + ".") + "<br>"
			+ escape("From each item's rate at " + finish.getActivity() + " (your own average where you have rolls).")
			+ "</html>";
	}

	/**
	 * A group or source header: icon, title (wraps if long) with the item count below it, and the driest % in a
	 * fixed column on the right of the first line.
	 */
	private JPanel header(int indent, String iconItem, String title, Color titleColor, String subtitle, double driest)
	{
		List<Line> lines = new ArrayList<>();
		lines.add(new Line(title, titleColor, FontManager.getRunescapeBoldFont()));
		if (!compact)
		{
			lines.add(new Line(subtitle, Color.GRAY, null));
		}
		JPanel row = row(indent, iconItem, HEADER_ICON, HEADER_ICON, PERCENT_COLUMN, lines);

		JLabel percent = new JLabel(Format.percent(driest));
		percent.setFont(FontManager.getRunescapeBoldFont());
		percent.setForeground(colorFor(driest));
		percent.setHorizontalAlignment(SwingConstants.RIGHT);
		percent.setVerticalAlignment(SwingConstants.TOP);
		percent.setPreferredSize(new Dimension(PERCENT_COLUMN, percent.getPreferredSize().height));
		// Said once on hover rather than under every header
		percent.setToolTipText("<html>Your driest item in here: " + escape(Format.percent(driest))
			+ " of players would have it by now.<br>With many items in here, one of them is often this dry.</html>");
		row.add(percent, BorderLayout.EAST);
		return row;
	}

	/**
	 * A row: indent, optional icon on the left, then text lines that wrap within the width that is left (after an
	 * optional right-hand column of {@code rightColumn} pixels).
	 */
	private JPanel row(int indent, String iconItem, int iconW, int iconH, int rightColumn, List<Line> lines)
	{
		JPanel row = new JPanel(new BorderLayout(4, 0));
		row.setOpaque(false);
		row.setBorder(new EmptyBorder(0, indent, 0, 0));
		row.setAlignmentX(Component.LEFT_ALIGNMENT);

		int textWidth = CONTENT_WIDTH - indent - 8 - (iconW > 0 ? iconW + 4 : 0) - (rightColumn > 0 ? rightColumn + 4 : 0);
		if (iconW > 0)
		{
			JLabel icon = new JLabel();
			icon.setHorizontalAlignment(SwingConstants.CENTER);
			icon.setVerticalAlignment(SwingConstants.TOP);
			icon.setPreferredSize(new Dimension(iconW, iconH));
			if (iconItem != null)
			{
				icons.apply(iconItem, iconW, iconH, icon);
			}
			row.add(icon, BorderLayout.WEST);
		}

		JPanel text = column();
		for (Line line : lines)
		{
			text.add(wrapped(escape(line.text), line.color, line.font, textWidth));
		}
		row.add(text, BorderLayout.CENTER);
		return row;
	}

	/**
	 * Swing's HTML renderer treats CSS widths as points (1/72 inch) on a 96 dpi screen, so "100px" comes out about
	 * 133 pixels wide. Convert so text wraps at the real width.
	 */
	private static final double CSS_PER_PIXEL = 72.0 / 96.0;

	/** A CSS width for Swing's HTML renderer that wraps at this many real pixels ("100px" there is 133 pixels). */
	static String htmlWidth(int pixels)
	{
		return (int) Math.floor(pixels * CSS_PER_PIXEL) + "px";
	}

	/** A label whose text wraps onto further lines at the given width in pixels. */
	private static JLabel wrapped(String html, Color color, Font font, int width)
	{
		int css = (int) Math.floor(width * CSS_PER_PIXEL);
		JLabel l = new JLabel("<html><div style='width:" + css + "px'>" + html + "</div></html>");
		l.setFont(font != null ? font : FontManager.getRunescapeSmallFont());
		l.setForeground(color);
		l.setAlignmentX(Component.LEFT_ALIGNMENT);
		return l;
	}

	private static String escape(String s)
	{
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	private static JPanel column()
	{
		JPanel p = new JPanel();
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
		p.setOpaque(false);
		p.setAlignmentX(Component.LEFT_ALIGNMENT);
		return p;
	}

	/** A right-click menu built when it is first opened: building one per row on every redraw is slow. */
	private static JPopupMenu lazyMenu(java.util.function.Supplier<JPopupMenu> build)
	{
		JPopupMenu menu = new JPopupMenu();
		menu.addPopupMenuListener(new javax.swing.event.PopupMenuListener()
		{
			@Override
			public void popupMenuWillBecomeVisible(javax.swing.event.PopupMenuEvent e)
			{
				if (menu.getComponentCount() == 0)
				{
					for (Component c : build.get().getComponents())
					{
						menu.add(c);
					}
				}
			}

			@Override
			public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent e)
			{
			}

			@Override
			public void popupMenuCanceled(javax.swing.event.PopupMenuEvent e)
			{
			}
		});
		return menu;
	}

	private JPopupMenu itemMenu(String item, String activity, ItemProgress p)
	{
		return itemMenu(item, activity, p, false);
	}

	private JPopupMenu itemMenu(String item, String activity, ItemProgress p, boolean kills)
	{
		JPopupMenu menu = new JPopupMenu();
		JMenuItem add = new JMenuItem("Add earlier rolls…");
		add.addActionListener(e -> actions.addEarlierRolls(item, activity));
		menu.add(add);

		if (p != null)
		{
			for (Map.Entry<String, ActivityProgress> e : p.breakdown().entrySet())
			{
				if (e.getValue().importedRolls > 0 && (activity == null || activity.equals(e.getKey())))
				{
					String label = e.getKey();
					long earlier = e.getValue().importedRolls;
					JMenuItem remove = new JMenuItem("Remove " + Format.count(earlier, "earlier roll") + " (" + label + ")…");
					remove.addActionListener(ev ->
					{
						if (javax.swing.JOptionPane.showConfirmDialog(this, "Remove " + Format.count(earlier,
							"earlier roll") + " of " + item + " from " + label + "?", "Remove earlier rolls",
							javax.swing.JOptionPane.OK_CANCEL_OPTION) == javax.swing.JOptionPane.OK_OPTION)
						{
							actions.removeEarlierRolls(item, label);
						}
					});
					menu.add(remove);
				}
			}
		}

		if (activity == null && offersWhatIf(p))
		{
			// Its own numbers in the calculator, to try other counts
			JMenuItem whatIfItem = new JMenuItem("What if… (fill in the calculator)");
			whatIfItem.addActionListener(e -> whatIf.fill(p.averageOneIn(), p.rolls));
			menu.add(whatIfItem);
		}

		if (activity == null)
		{
			menu.addSeparator();
			JMenuItem reset = new JMenuItem("Reset " + item);
			// Nothing to reset without rolls
			reset.setEnabled(p != null && p.rolls > 0);
			reset.addActionListener(e ->
			{
				String what = p == null || p.rolls == 0 ? "" : " This clears " + Format.count(p.rolls, kills ? "kill" : "roll")
					+ " since your last drop and can't be undone.";
				if (javax.swing.JOptionPane.showConfirmDialog(this, "Reset " + item + "?" + what, "Reset " + item,
					javax.swing.JOptionPane.OK_CANCEL_OPTION) == javax.swing.JOptionPane.OK_OPTION)
				{
					actions.reset(item);
				}
			});
			menu.add(reset);
		}
		menu.addSeparator();
		JMenuItem report = new JMenuItem("Report a problem with this item (opens GitHub)…");
		report.addActionListener(e -> LinkBrowser.browse(issueUrl(item, activity, p)));
		menu.add(report);
		return menu;
	}

	/** A new GitHub issue with the item filled in; nothing about the player is included. */
	static String issueUrl(String item, String activity, ItemProgress p)
	{
		String body = "**Item:** " + item + "\n"
			+ (activity != null ? "**Activity:** " + activity + "\n" : "")
			+ "**Rolls shown:** " + (p == null ? 0 : p.rolls) + "\n\n"
			+ "**What did you do?** (e.g. killed 10 jellies, opened a casket)\n\n"
			+ "**What did you expect, and what happened instead?**\n\n"
			+ "**The exact chat message(s), if any:**\n";
		return ISSUES_URL + "?title=" + encode("Problem with " + item) + "&body=" + encode(body);
	}

	private static String encode(String s)
	{
		try
		{
			return java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20");
		}
		catch (java.io.UnsupportedEncodingException e)
		{
			return "";
		}
	}

	private static String tooltip(ItemProgress p, boolean expandable, boolean compact, boolean kills, boolean owned,
		List<String> rolledBy)
	{
		StringBuilder tip = new StringBuilder("<html>");
		if (compact && p != null && p.rolls > 0)
		{
			// What compact mode leaves out of the row
			tip.append(escape(Format.count(p.rolls, kills ? "kill" : "roll"))).append("<br>")
				.append(escape((p.expected > 0 ? Format.approxOneIn(p.averageOneIn()) + " · " : "")
					+ Format.percent(p.chanceToHaveByNow())
					+ (p.obtained > 0 || owned ? " would have another" : " would have it"))).append("<br><br>");
		}
		if (p != null && p.rolls > 0 && p.expected > 0)
		{
			tip.append(escape("About " + Format.oneInRounded(p.averageOneIn()) + " per " + (kills ? "kill" : "roll")
				+ " on average")).append("<br>")
				.append(escape("Drops you'd expect by now: " + Format.rate(p.expected).replaceAll("x$", "")))
				.append("<br><br>");
		}
		if (expandable)
		{
			tip.append("Click to see where your rolls came from.<br>Each line's % is for that activity alone, so they "
				+ "don't add up to the total.<br><br>");
		}
		if (p != null && p.lifetimeRolls > p.rolls + p.history.stream().mapToLong(Long::longValue).sum())
		{
			tip.append(escape("Lifetime: " + Format.count(p.lifetimeRolls, kills ? "kill" : "roll"))).append("<br><br>");
		}
		if (rolledBy != null && !rolledBy.isEmpty())
		{
			// Says what counts, e.g. only adept, expert and master loot sacks, not basic ones
			List<String> shown = rolledBy.subList(0, Math.min(6, rolledBy.size()));
			// One per line: a tooltip doesn't wrap, so a long list ran off the screen
			tip.append("Counted from:");
			for (String source : shown)
			{
				tip.append("<br>").append(escape(source));
			}
			if (rolledBy.size() > shown.size())
			{
				tip.append("<br>").append(escape("and " + (rolledBy.size() - shown.size()) + " more"));
			}
			tip.append("<br><br>");
		}
		if (p != null && !p.history.isEmpty())
		{
			tip.append("Previous drops after:");
			// The % and date are known for drops since they were saved: the latest ones
			int offset = p.history.size() - Math.min(p.dropChance.size(), p.dropTime.size());
			for (int i = 0; i < p.history.size(); i++)
			{
				String line = Format.count(p.history.get(i), kills ? "kill" : "roll");
				if (i >= offset && p.dropChance.get(i - offset) < 0 && p.dropTime.get(i - offset) == 0)
				{
					// Not seen when it dropped (e.g. on mobile): somewhere within these
					line = "within " + line;
				}
				if (i >= offset)
				{
					line += dropDetails(p.dropChance.get(i - offset), p.dropTime.get(i - offset));
				}
				tip.append("<br>").append(escape(line));
			}
		}
		String text = tip.toString();
		while (text.endsWith("<br>"))
		{
			text = text.substring(0, text.length() - "<br>".length());
		}
		return text.length() > "<html>".length() ? text + "</html>" : null;
	}

	/** " · at 61% · 11 Dec": how dry the drop came and when, where known. */
	static String dropDetails(double chance, long when)
	{
		String text = chance >= 0 ? " · at " + Format.percent(chance) : "";
		if (when > 0)
		{
			java.time.ZonedDateTime date = java.time.Instant.ofEpochMilli(when).atZone(java.time.ZoneId.systemDefault());
			boolean thisYear = date.getYear() == java.time.Year.now().getValue();
			text += " · " + date.format(java.time.format.DateTimeFormatter.ofPattern(thisYear ? "d MMM" : "d MMM yyyy",
				java.util.Locale.ENGLISH));
		}
		return text;
	}

	/** Children use the row's tooltip and right-click menu. */
	private static void inherit(JComponent c)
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

	/** Left-click anywhere on the component (including its labels) runs the action. */
	private static void clickable(JComponent c, Runnable onClick)
	{
		MouseAdapter listener = new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (e.getButton() == MouseEvent.BUTTON1)
				{
					onClick.run();
				}
			}
		};
		addRecursively(c, listener);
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

	private static final Color DRY_RED = new Color(255, 110, 110);

	/**
	 * Whether the calculator can take an item's numbers: it has rolls, and one success is one drop (a Desert Treasure
	 * II vestige needs three hidden ones, which the calculator would show as one roll and disagree with the row).
	 */
	static boolean offersWhatIf(ItemProgress p)
	{
		return p != null && p.rolls > 0 && p.expected > 0 && p.hitsPerDrop <= 1;
	}

	static Color colorFor(double chance)
	{
		if (chance >= 0.9)
		{
			// Lighter than the error colour: readable in the small font on the dark rows
			return DRY_RED;
		}
		if (chance >= Format.DROP_RATE_CHANCE)
		{
			return ColorScheme.PROGRESS_INPROGRESS_COLOR;
		}
		return Color.WHITE;
	}
}
