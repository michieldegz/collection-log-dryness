package com.skillingdryness;

import com.skillingdryness.data.SourceDefinition;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.inject.Inject;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.ItemManager;
import net.runelite.client.util.AsyncBufferedImage;
import net.runelite.client.util.ImageUtil;

/**
 * How the side panel looks: which groups, sources and items are expanded, the model it shows, and item icons. The
 * model is built on the client thread and rendered on the Swing thread.
 */
class PanelView
{
	private final ClientThread clientThread;
	private final SkillingDrynessConfig config;
	private final ItemManager itemManager;
	private final ProgressStore store;

	private DrynessPanel panel;
	private Supplier<DrynessTracker> tracker = () -> null;
	/** Expanded source/item ids. Only touched on the Swing thread. */
	private Set<String> expanded = new HashSet<>();
	/** Ids the player collapsed by hand; auto-expand leaves those closed. Only touched on the Swing thread. */
	private Set<String> userCollapsed = new HashSet<>();
	private volatile List<PanelModel.GroupNode> lastModel = new ArrayList<>();
	/** The panel changed while it was closed. */
	private volatile boolean stale = true;
	/** Scaled icons, so redraws don't rescale. */
	private final Map<String, ImageIcon> iconCache = new HashMap<>();

	@Inject
	PanelView(ClientThread clientThread, SkillingDrynessConfig config, ItemManager itemManager, ProgressStore store)
	{
		this.clientThread = clientThread;
		this.config = config;
		this.itemManager = itemManager;
		this.store = store;
	}

	/** Creates the panel; its expanded nodes are read from the config. */
	DrynessPanel create(DrynessPanel.Actions actions, Supplier<DrynessTracker> tracker,
		Function<String, Integer> itemId)
	{
		this.tracker = tracker;
		expanded = store.loadExpanded();
		userCollapsed = store.loadCollapsed();
		panel = new DrynessPanel(actions, (item, width, height, target) -> applyIcon(itemId.apply(item), width, height,
			target));
		panel.setOnShown(() -> clientThread.invoke(() ->
		{
			if (stale)
			{
				refresh();
			}
		}));
		return panel;
	}

	void destroy()
	{
		iconCache.clear();
		panel = null;
	}

	/** The panel, for dialogs; null when the plugin is off. */
	DrynessPanel panel()
	{
		return panel;
	}

	/** Rebuilds the panel model from the tracker (on the client thread) and renders it on the Swing thread. */
	void refresh()
	{
		DrynessPanel shown = panel;
		if (shown == null || tracker.get() == null)
		{
			return;
		}
		if (!shown.isActive())
		{
			// Rebuilt when the panel is opened (DrynessPanel.onActivate)
			stale = true;
			return;
		}
		stale = false;
		clientThread.invoke(() ->
		{
			DrynessTracker t = tracker.get();
			if (t == null)
			{
				return;
			}
			// Copy the progress so the Swing thread never reads state the client thread is changing
			Map<String, ItemProgress> snapshot = new HashMap<>();
			t.getProgress().forEach((item, progress) -> snapshot.put(item, progress.copy()));
			Set<String> owned = new HashSet<>(t.getOwned());
			lastModel = PanelModel.group(t, PanelModel.build(t, snapshot, owned,
				config.showUnrolled(), config.hideOwned()), t.getCurrentSources(), owned);
			boolean hides = config.hideOwned();
			// For the empty panel's message: items with rolls that are hidden because they're owned
			boolean anyHidden = hides && snapshot.entrySet().stream()
				.anyMatch(e -> e.getValue().rolls > 0 && owned.contains(e.getKey()));
			boolean loggedOut = store.getLoadedProfile() == null;
			int[] gettingStarted = store.isGettingStartedDone() ? null : t.logSeenProgress();
			SwingUtilities.invokeLater(() ->
			{
				shown.setHidesOwned(hides, anyHidden);
				shown.setLoggedOut(loggedOut);
				shown.setGettingStarted(gettingStarted);
			});
			rerender();
		});
	}

	/** These sources just rolled: they and their groups open, unless the player collapsed them by hand. */
	void autoExpand(List<SourceDefinition> sources)
	{
		Set<String> ids = new HashSet<>();
		for (SourceDefinition source : sources)
		{
			ids.add(source.id);
			ids.add("group:" + PanelModel.groupName(source.category));
		}
		SwingUtilities.invokeLater(() ->
		{
			ids.removeAll(userCollapsed);
			if (expanded.addAll(ids))
			{
				saveExpanded();
				DrynessPanel p = panel;
				if (p != null && p.isActive())
				{
					rerender();
				}
				else
				{
					// Drawn when the panel is opened
					stale = true;
				}
			}
		});
	}

	/** Another RuneLite profile: it has its own expanded and collapsed nodes. */
	void reloadExpanded()
	{
		Set<String> open = store.loadExpanded();
		Set<String> closed = store.loadCollapsed();
		SwingUtilities.invokeLater(() ->
		{
			expanded = open;
			userCollapsed = closed;
			rerender();
		});
	}

	/** Swing thread. */
	void setExpanded(String id, boolean open)
	{
		boolean changed = open ? expanded.add(id) : expanded.remove(id);
		changed |= open ? userCollapsed.remove(id) : userCollapsed.add(id);
		if (changed)
		{
			saveExpanded();
		}
		rerender();
	}

	/** Swing thread. */
	void expandAll()
	{
		for (PanelModel.SourceNode source : lastModel.stream().flatMap(g -> g.getSources().stream())
			.collect(java.util.stream.Collectors.toList()))
		{
			expanded.add(source.getId());
			for (PanelModel.ItemNode item : source.getItems())
			{
				if (!item.getActivities().isEmpty())
				{
					expanded.add(item.getId());
				}
			}
		}
		lastModel.forEach(g -> expanded.add(g.getId()));
		userCollapsed.clear();
		saveExpanded();
		rerender();
	}

	/** Swing thread. Collapsing everything by hand: kept that way until the player opens something again. */
	void collapseAll()
	{
		for (PanelModel.GroupNode group : lastModel)
		{
			userCollapsed.add(group.getId());
			group.getSources().forEach(source -> userCollapsed.add(source.getId()));
		}
		expanded.clear();
		saveExpanded();
		rerender();
	}

	private void saveExpanded()
	{
		store.saveExpanded(expanded, userCollapsed);
	}

	/** Renders the last model again, e.g. after expanding or collapsing. */
	private void rerender()
	{
		DrynessPanel p = panel;
		if (p != null)
		{
			// expanded is only touched on the Swing thread, so read it there
			boolean compact = config.compactMode();
			SwingUtilities.invokeLater(() ->
			{
				p.setCompact(compact);
				p.render(lastModel, new HashSet<>(expanded));
			});
		}
	}

	/** Sets an item's icon on a panel label. Runs on the Swing thread; images load asynchronously. */
	private void applyIcon(Integer id, int width, int height, JLabel target)
	{
		if (id == null)
		{
			return;
		}
		String key = id + "@" + width + "x" + height;
		ImageIcon cached = iconCache.get(key);
		if (cached != null)
		{
			target.setIcon(cached);
			return;
		}
		AsyncBufferedImage image = itemManager.getImage(id);
		// Only cache once the image has really loaded; until then it is blank
		image.onLoaded(() -> SwingUtilities.invokeLater(() ->
		{
			ImageIcon icon = new ImageIcon(ImageUtil.resizeImage(image, width, height, true));
			iconCache.put(key, icon);
			target.setIcon(icon);
		}));
	}
}
