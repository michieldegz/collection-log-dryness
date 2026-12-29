package com.skillingdryness;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import net.runelite.client.util.LinkBrowser;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;

/**
 * What you're doing now, your driest items, then every page as a collapsible tree: group (Bosses, Clues, ...) → source →
 * item → activity ({@link PanelOverview}). Everything is laid out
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

		/** Closes every group, page and item. */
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

	private static final int OUTER_BORDER = 6;
	/** Width available to rows: the sidebar's fixed width minus the panel's own border. */
	private static final int CONTENT_WIDTH = PluginPanel.PANEL_WIDTH - 2 * OUTER_BORDER;
	/** Room for an item's name between its icon and the % on the right. */
	private static final int NAME_WIDTH = 118;
	/** Long lists (134 items on Hard Treasure Trails) show this many first; a few more aren't worth a click. */
	private static final int FIRST_ITEMS = 10;
	private static final int NOW_ITEMS = 6;
	private static final int NOT_WORTH_HIDING = 2;
	/** Expanded-id prefix for a list shown in full. */
	static final String ALL = "all:";
	private static final String NOW = "now";

	private final JPanel list = PanelRows.column();
	/** Compact mode: one line per item (the % on the right), no explanation. */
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

	private final JPanel legend;
	private final JButton importButton;
	private final Actions actions;
	private final IconSource icons;
	private final WhatIfPanel whatIf = new WhatIfPanel(CONTENT_WIDTH);

	DrynessPanel(Actions actions, IconSource icons)
	{
		this.actions = actions;
		this.icons = icons;
		setLayout(new BorderLayout());
		setBorder(new EmptyBorder(OUTER_BORDER, OUTER_BORDER, OUTER_BORDER, OUTER_BORDER));

		legend = PanelRows.pad(PanelRows.text("% = players who would have it by now. Right-click an item for more.", PanelRows.MUTED, PanelRows.small(), CONTENT_WIDTH), 0, 0, 6, 0, null);
		add(legend, BorderLayout.NORTH);
		add(list, BorderLayout.CENTER);

		JPanel bottom = new JPanel(new BorderLayout(0, 6));
		bottom.setBorder(new EmptyBorder(4, 0, 0, 0));
		JPanel buttons = new JPanel(new BorderLayout(4, 0));
		importButton = PanelRows.button("Import…", IMPORT_TIP, actions::importCounts);
		buttons.add(importButton, BorderLayout.WEST);
		buttons.add(PanelRows.button("What if… calculator", "For any drop rate: how players with the same kills would have done",
			whatIf::toggle), BorderLayout.CENTER);
		bottom.add(buttons, BorderLayout.NORTH);
		// Outside the list, which changes on every refresh: typing isn't interrupted
		bottom.add(whatIf, BorderLayout.CENTER);
		add(bottom, BorderLayout.SOUTH);
	}

	private static final String IMPORT_TIP = "Import earlier kill counts from the Loot Tracker and your collection log";

	void setCompact(boolean compact)
	{
		this.compact = compact;
	}

	void render(PanelOverview view, Set<String> expanded)
	{
		nextRowCache = new HashMap<>();
		List<Component> wanted = new ArrayList<>();
		legend.setVisible(!compact && !loggedOut && !view.getGroups().isEmpty());
		// The steps have their own Import button
		importButton.setVisible(!loggedOut && gettingStarted == null);
		if (loggedOut)
		{
			wanted.add(message("Log in to see your progress: it is saved per account."));
		}
		else
		{
			if (gettingStarted != null)
			{
				wanted.add(kept("steps:" + gettingStarted[0] + "/" + gettingStarted[1],
					() -> gettingStartedBox(gettingStarted[0], gettingStarted[1])));
			}
			if (view.getNow() != null)
			{
				wanted.add(nowBox(view.getNow(), expanded.contains(ALL + NOW)));
			}
			if (gettingStarted == null && !view.getDriest().isEmpty())
			{
				wanted.add(driestBox(view.getDriest()));
			}
			if (view.getGroups().isEmpty())
			{
				wanted.add(message(anyHidden ? "Everything with rolls is already in your collection log. Turn off \"Hide items "
					+ "you have\" in the settings to see it." : "Nothing tracked yet. Go skill, kill, open some caskets, or use "
					+ "Import… to bring in counts you already have."));
			}
			else
			{
				wanted.add(pagesHeading(view.getGroups(), expanded));
				view.getGroups().forEach(g -> wanted.add(groupBox(g, expanded)));
			}
		}
		sync(list, wanted);
		// Rows not shown this time are dropped
		rowCache = nextRowCache;
		list.revalidate();
		list.repaint();
	}

	private JPanel message(String text)
	{
		return kept("message:" + text, () -> PanelRows.pad(PanelRows.text(text, PanelRows.MUTED, PanelRows.small(),
			CONTENT_WIDTH), 0, 0, 6, 0, null));
	}

	/** The first steps for a new player: open the collection log pages, then import. Shown until the first import. */
	private JPanel gettingStartedBox(int seen, int total)
	{
		int width = CONTENT_WIDTH - 16;
		JPanel box = PanelRows.column();
		JLabel hide = PanelRows.label("Hide", PanelRows.MUTED_ON_HEADER, PanelRows.small());
		hide.setToolTipText("Hide these steps");
		PanelRows.clickable(hide, actions::hideGettingStarted);
		box.add(PanelRows.title(null, PanelRows.label("Getting started", Color.WHITE, PanelRows.bold()), hide));
		box.add(PanelRows.space(5));
		box.add(PanelRows.text("1. Open every collection log page", Color.WHITE, PanelRows.small(), width));
		box.add(PanelRows.text("On all five tabs, so items you already have are hidden.", PanelRows.MUTED_ON_HEADER,
			PanelRows.small(), width));
		box.add(PanelRows.space(3));
		box.add(new PanelRows.Progress(total == 0 ? 0 : seen / (double) total));
		box.add(PanelRows.label(Format.rolls(seen) + " of " + Format.rolls(total) + " items seen", PanelRows.MUTED_ON_HEADER,
			PanelRows.small()));
		box.add(PanelRows.space(6));
		box.add(PanelRows.text("2. Import your earlier kills", Color.WHITE, PanelRows.small(), width));
		box.add(PanelRows.text("Raids or group bosses? Set your usual runs in the settings first (Earlier runs).",
			PanelRows.MUTED_ON_HEADER, PanelRows.small(), width));
		box.add(PanelRows.space(4));
		box.add(PanelRows.row(null, PanelRows.button("Import…", IMPORT_TIP, actions::importCounts), null));
		return PanelRows.pad(PanelRows.pad(box, 6, 8, 8, 8, PanelRows.HEADER), 0, 0, 8, 0, null);
	}

	// ---- Now and Driest -----------------------------------------------------------------------------------------

	private JPanel section(String key, String title, JComponent content)
	{
		JPanel box = kept(key, () ->
		{
			JPanel b = PanelRows.column();
			b.setBorder(new EmptyBorder(0, 0, 8, 0));
			b.add(PanelRows.label(title, Color.WHITE, PanelRows.bold()));
			b.add(PanelRows.space(3));
			return b;
		});
		sync(box, java.util.Arrays.asList(box.getComponent(0), box.getComponent(1), content));
		return box;
	}

	private JPanel nowBox(PanelOverview.Now now, boolean all)
	{
		int shown = shown(now.getItems().size(), NOW_ITEMS, all);
		StringBuilder key = new StringBuilder("now:").append(now.getTitle()).append(now.getPage()).append(now.getCount())
			.append(shown).append(now.getNextAny()).append(now.getFinish()).append(compact);
		List<PanelModel.ItemNode> items = now.getItems().subList(0, shown);
		// Everything in it changes with every kill
		items.forEach(i -> key.append(rowKey(i, false)));
		return section("section:now", "Now", kept(key.toString(), () -> buildNow(now, items)));
	}

	private JPanel buildNow(PanelOverview.Now now, List<PanelModel.ItemNode> items)
	{
		JPanel box = PanelRows.column();
		JPanel name = PanelRows.text(now.getTitle(), Color.WHITE, PanelRows.plain(), NAME_WIDTH);
		if (now.getPage() != null)
		{
			name.add(PanelRows.label(now.getPage(), PanelRows.MUTED, PanelRows.small()));
		}
		box.add(PanelRows.row(null, name, now.getCount() == null ? null
			: PanelRows.label(now.getCount(), Color.WHITE, PanelRows.small())));
		for (PanelModel.ItemNode i : items)
		{
			ItemProgress p = i.getProgress();
			double chance = p != null && p.rolls > 0 ? p.chanceToHaveByNow() : -1;
			String word = PanelRows.word(chance);
			JPanel centre = PanelRows.column();
			centre.add(PanelRows.row(null, PanelRows.text(name(i), nameColor(i), PanelRows.small(), word.isEmpty() ? 135 : 95),
				PanelRows.label((word.isEmpty() ? "" : word + "  ") + (chance < 0 ? "–" : Format.infoBox(chance)),
					chance < 0 ? PanelRows.MUTED : colorFor(chance), PanelRows.small())));
			if (!compact)
			{
				centre.add(PanelRows.space(2));
				centre.add(new PanelRows.Bar(Math.max(0, chance)));
			}
			JPanel row = PanelRows.row(PanelRows.icon(icons, i.getName(), 20, 18), centre, null);
			describe(row, i, "The marks on the bar are at 63% (dry) and 90% (very dry).");
			box.add(PanelRows.space(compact ? 3 : 6));
			box.add(row);
		}
		int more = now.getItems().size() - items.size();
		if (more > 0)
		{
			box.add(more(more, now.getItems().get(items.size()), 0, NOW));
		}
		String unit = now.isKills() ? "kills" : "rolls";
		if (now.getNextAny() >= 0)
		{
			box.add(PanelRows.space(8));
			box.add(PanelRows.row(null, PanelRows.label("Next " + PanelOverview.NEXT + " " + unit + ", any of these",
				PanelRows.MUTED, PanelRows.small()), PanelRows.label(Format.infoBox(now.getNextAny()), Color.WHITE,
				PanelRows.small())));
		}
		if (!finishText(now.getFinish()).isEmpty())
		{
			JPanel finish = PanelRows.row(null, PanelRows.label("To finish the page", PanelRows.MUTED, PanelRows.small()),
				PanelRows.label("~" + Format.approxCount(now.getFinish().getExpected()) + " "
					+ (now.getFinish().isKills() ? "kills" : "rolls"), Color.WHITE, PanelRows.small()));
			finish.setToolTipText(finishTooltip(now.getFinish()));
			PanelRows.inherit(finish);
			box.add(PanelRows.space(now.getNextAny() >= 0 ? 2 : 8));
			box.add(finish);
		}
		return PanelRows.pad(box, 5, 6, 7, 6, PanelRows.ROW);
	}

	private JPanel driestBox(List<PanelOverview.DryItem> driest)
	{
		StringBuilder key = new StringBuilder("driest:").append(compact);
		driest.forEach(d -> key.append(rowKey(d.getItem(), false)).append(d.getPage()));
		return section("section:driest", "Driest", kept(key.toString(), () ->
		{
			JPanel box = PanelRows.column();
			for (PanelOverview.DryItem d : driest)
			{
				if (box.getComponentCount() > 0)
				{
					box.add(PanelRows.space(compact ? 2 : 5));
				}
				JPanel text = PanelRows.text(name(d.getItem()), nameColor(d.getItem()), PanelRows.small(), NAME_WIDTH);
				if (!compact)
				{
					for (Component line : PanelRows.text(d.getPage(), PanelRows.MUTED, PanelRows.small(), NAME_WIDTH).getComponents())
					{
						text.add(line);
					}
				}
				JPanel row = PanelRows.row(compact ? PanelRows.icon(icons, d.getItem().getName(), 20, 18)
					: PanelRows.icon(icons, d.getItem().getName(), 24, 22), text,
					PanelRows.percent(d.getItem().getProgress(), !compact));
				describe(row, d.getItem(), null);
				box.add(row);
			}
			return PanelRows.pad(box, 5, 5, 6, 6, PanelRows.ROW);
		}));
	}

	// ---- all pages ----------------------------------------------------------------------------------------------

	/** "All pages", with a way to close everything once something is open. */
	private JPanel pagesHeading(List<PanelModel.GroupNode> groups, Set<String> expanded)
	{
		boolean anyOpen = groups.stream().anyMatch(g -> expanded.contains(g.getId()));
		return kept("heading:" + anyOpen, () ->
		{
			JLabel close = null;
			if (anyOpen)
			{
				close = PanelRows.label("Close all", PanelRows.MUTED, PanelRows.small());
				PanelRows.clickable(close, actions::collapseAll);
			}
			return PanelRows.pad(PanelRows.title(null, PanelRows.label("All pages", Color.WHITE, PanelRows.bold()), close),
				0, 0, 3, 0, null);
		});
	}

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
			JPanel b = PanelRows.column();
			b.setBorder(new EmptyBorder(0, 0, 3, 0));
			return b;
		});
		String sub = subtitle(group.getCompletion(), group.itemCount());
		List<Component> wanted = new ArrayList<>();
		wanted.add(kept("head:" + group.getId() + "|" + open + sub, () ->
		{
			JPanel header = PanelRows.pad(PanelRows.title(new PanelRows.Arrow(open, Color.WHITE, 16),
				PanelRows.label(group.getName(), Color.WHITE, PanelRows.bold()),
				PanelRows.label(sub, PanelRows.MUTED_ON_HEADER, PanelRows.small())), 3, 4, 3, 6, PanelRows.HEADER);
			PanelRows.clickable(header, () -> actions.setExpanded(group.getId(), !open));
			return header;
		}));
		if (open)
		{
			group.getSources().forEach(s -> wanted.add(sourceBox(s, expanded)));
		}
		sync(box, wanted);
		return box;
	}

	private JPanel sourceBox(PanelModel.SourceNode source, Set<String> expanded)
	{
		boolean open = expanded.contains(source.getId());
		JPanel box = kept("box:" + source.getId(), () ->
		{
			JPanel b = PanelRows.column();
			b.setOpaque(true);
			b.setBackground(PanelRows.ROW);
			b.setBorder(BorderFactory.createCompoundBorder(
				BorderFactory.createMatteBorder(1, 0, 0, 0, ColorScheme.DARK_GRAY_COLOR), new EmptyBorder(3, 4, 3, 6)));
			return b;
		});
		String icon = source.getItems().get(0).getName();
		String sub = subtitle(source.getCompletion(), source.getItems().size());
		String finish = finishText(source.getFinish());
		List<Component> wanted = new ArrayList<>();
		wanted.add(kept("head:" + source.getId() + "|" + open + icon + sub + source.getDry()
			+ colorFor(source.getHighestChance()) + (source.getFinish() == null ? "" : finishTooltip(source.getFinish())), () ->
		{
			JPanel name = PanelRows.text(source.getName(), Color.WHITE, PanelRows.small(), 95);
			if (source.getDry() > 0)
			{
				name.add(PanelRows.label(source.getDry() + " dry", colorFor(source.getHighestChance()), PanelRows.small()));
			}
			JPanel header = PanelRows.row(new PanelRows.Arrow(open, PanelRows.MUTED, 14),
				PanelRows.row(PanelRows.icon(icons, icon, 20, 18), name, null),
				PanelRows.label(sub, PanelRows.MUTED, PanelRows.small()));
			if (!finish.isEmpty())
			{
				header.setToolTipText(finishTooltip(source.getFinish()));
				PanelRows.inherit(header);
			}
			PanelRows.clickable(header, () -> actions.setExpanded(source.getId(), !open));
			return header;
		}));
		if (open)
		{
			List<PanelModel.ItemNode> items = source.getItems();
			int shown = shown(items.size(), FIRST_ITEMS, expanded.contains(ALL + source.getId()));
			items.subList(0, shown).forEach(i -> wanted.add(itemBox(i, expanded)));
			if (shown < items.size())
			{
				int left = items.size() - shown;
				wanted.add(kept("more:" + source.getId() + left + rowKey(items.get(shown), false),
					() -> more(left, items.get(shown), 43, source.getId())));
			}
			if (!finish.isEmpty())
			{
				wanted.add(kept("finish:" + source.getId() + finish, () -> PanelRows.pad(PanelRows.label(
					finish.substring(" · ".length()), PanelRows.MUTED, PanelRows.small()), 5, 43, 0, 0, null)));
			}
		}
		sync(box, wanted);
		return box;
	}

	static int shown(int items, int first, boolean all)
	{
		return all || items <= first + NOT_WORTH_HIDING ? items : first;
	}

	/** "Show 98 more (18% or less)": the list is driest first, so the first one left out is the driest of the rest. */
	private JPanel more(int left, PanelModel.ItemNode next, int indent, String id)
	{
		ItemProgress p = next.getProgress();
		String rest = NOW.equals(id) ? "" : p == null || p.rolls == 0 ? " (no rolls)"
			: " (" + Format.infoBox(p.chanceToHaveByNow()) + " or less)";
		JPanel more = PanelRows.pad(PanelRows.label("Show " + left + " more" + rest, Color.WHITE, PanelRows.small()),
			6, indent, 0, 0, null);
		PanelRows.clickable(more, () -> actions.setExpanded(ALL + id, true));
		return more;
	}

	/**
	 * Rows from the last render, by what they show: most are unchanged from one refresh to the next, and a row that
	 * stays keeps its open menu, its tooltip and a click that is half done.
	 */
	private Map<String, JPanel> rowCache = new HashMap<>();
	private Map<String, JPanel> nextRowCache = new HashMap<>();

	private JPanel itemBox(PanelModel.ItemNode item, Set<String> expanded)
	{
		boolean open = !item.getActivities().isEmpty() && expanded.contains(item.getId());
		return kept(rowKey(item, open), () -> buildItemBox(item, open));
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

	/** Name and % on the first line, count and rate on the second; its activities when open. */
	private JPanel buildItemBox(PanelModel.ItemNode item, boolean open)
	{
		ItemProgress p = item.getProgress();
		boolean expandable = !item.getActivities().isEmpty();
		JPanel text = PanelRows.text(name(item), nameColor(item), PanelRows.small(), NAME_WIDTH - 9);
		if (!compact)
		{
			text.add(PanelRows.label(p == null || p.rolls == 0 ? (p == null ? "No rolls yet" : "No rolls since your drop")
				: Format.count(p.rolls, item.isKills() ? "kill" : "roll")
				+ (p.expected > 0 ? " · " + Format.approxOneIn(p.averageOneIn()) : ""), PanelRows.MUTED, PanelRows.small()));
			if (p != null && p.obtained > 0)
			{
				text.add(PanelRows.label("got " + Format.rolls(p.obtained) + " before", PanelRows.MUTED, PanelRows.small()));
			}
		}
		Component arrow = expandable ? new PanelRows.Arrow(open, PanelRows.MUTED, 14)
			: javax.swing.Box.createRigidArea(new Dimension(PanelRows.Arrow.WIDTH, 1));
		JPanel row = PanelRows.row(arrow, PanelRows.row(compact ? PanelRows.icon(icons, item.getName(), 20, 18)
			: PanelRows.icon(icons, item.getName(), 24, 22), text, null), PanelRows.percent(p, !compact));
		describe(row, item, expandable ? "Click to see where your rolls came from. Each line's % is for that activity alone, "
			+ "so they don't add up to the total." : null);
		if (expandable)
		{
			PanelRows.clickable(row, () -> actions.setExpanded(item.getId(), !open));
		}
		JPanel box = PanelRows.column();
		box.setBorder(new EmptyBorder(compact ? 2 : 4, 0, 0, 0));
		box.add(row);
		if (open)
		{
			item.getActivities().forEach(a -> box.add(activityRow(item.getName(), a, p)));
		}
		return box;
	}

	private JPanel activityRow(String item, PanelModel.ActivityNode activity, ItemProgress itemProgress)
	{
		ActivityProgress a = activity.getProgress();
		JPanel text = PanelRows.text(activity.getLabel(), PanelRows.MUTED, PanelRows.small(), NAME_WIDTH - 9);
		if (!compact)
		{
			text.add(PanelRows.label(Format.rolls(a.rolls) + (a.expected > 0 ? " · " + Format.approxOneIn(a.averageOneIn()) : "")
				+ (a.importedRolls > 0 ? " · " + Format.rolls(a.importedRolls) + " earlier" : ""), PanelRows.MUTED,
				PanelRows.small()));
		}
		JPanel row = PanelRows.pad(PanelRows.row(null, text, PanelRows.percent(a.chanceToHaveByNow(), false)), 2,
			compact ? 39 : 43, 0, 0, null);
		if (!ItemProgress.NO_BREAKDOWN.equals(activity.getLabel()))
		{
			row.setComponentPopupMenu(lazyMenu(() -> itemMenu(item, activity.getLabel(), itemProgress)));
			PanelRows.inherit(row);
		}
		return row;
	}

	private static String name(PanelModel.ItemNode item)
	{
		return item.getName() + (item.isOwned() ? " ✓" : "");
	}

	private static Color nameColor(PanelModel.ItemNode item)
	{
		return item.isOwned() || (item.getProgress() != null && item.getProgress().obtained > 0)
			? ColorScheme.PROGRESS_COMPLETE_COLOR : Color.WHITE;
	}

	/** An item row's hover text and right-click menu, the same wherever the item is shown. */
	private void describe(JPanel row, PanelModel.ItemNode item, String hint)
	{
		ItemProgress p = item.getProgress();
		row.setToolTipText(tooltip(p, hint, item.isKills(), item.isOwned(), item.getRolledBy()));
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
		PanelRows.inherit(row);
	}

	// ---- texts --------------------------------------------------------------------------------------------------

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
	 * Swing's HTML renderer treats CSS widths as points (1/72 inch) on a 96 dpi screen, so "100px" comes out about
	 * 133 pixels wide. Convert so text wraps at the real width.
	 */
	private static final double CSS_PER_PIXEL = 72.0 / 96.0;

	/** A CSS width for Swing's HTML renderer that wraps at this many real pixels ("100px" there is 133 pixels). */
	static String htmlWidth(int pixels)
	{
		return (int) Math.floor(pixels * CSS_PER_PIXEL) + "px";
	}

	private static String escape(String s)
	{
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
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

	private static String tooltip(ItemProgress p, String hint, boolean kills, boolean owned, List<String> rolledBy)
	{
		StringBuilder tip = new StringBuilder("<html>");
		if (p != null && p.rolls > 0)
		{
			tip.append(escape(Format.percent(p.chanceToHaveByNow()) + " of players would have "
				+ (p.obtained > 0 || owned ? "another" : "it") + " by now, after " + Format.count(p.rolls, kills ? "kill" : "roll")))
				.append("<br>");
		}
		if (p != null && p.rolls > 0 && p.expected > 0)
		{
			tip.append(escape("About " + Format.oneInRounded(p.averageOneIn()) + " per " + (kills ? "kill" : "roll")
				+ " on average")).append("<br>")
				.append(escape("Drops you'd expect by now: " + Format.rate(p.expected).replaceAll("x$", "")))
				.append("<br><br>");
		}
		if (hint != null)
		{
			tip.append("<div style='width:").append(htmlWidth(TOOLTIP_WIDTH)).append("'>").append(escape(hint)).append("</div><br>");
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

	private static final int TOOLTIP_WIDTH = 260;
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
