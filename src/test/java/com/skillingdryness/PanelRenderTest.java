package com.skillingdryness;

import com.google.gson.Gson;
import com.skillingdryness.data.SourceDefinitions;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.PluginPanel;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * Lays the panel out at the sidebar's width with long names and checks nothing sticks out. Also writes a
 * screenshot to build/panel-render.png for a visual check.
 */
public class PanelRenderTest
{
	private static final String JSON = "{\"sources\":["
		+ "{\"id\":\"cerberus\",\"name\":\"Cerberus\",\"category\":\"Boss\",\"items\":[\"Primordial crystal\",\"Hellpuppy\"],\"triggers\":["
		+ "{\"npc\":\"Cerberus\",\"rolls\":{\"Primordial crystal\":{\"oneIn\":520},\"Hellpuppy\":{\"oneIn\":3000}}}]},"
		+ "{\"id\":\"slayer\",\"name\":\"Slayer\",\"category\":\"Slayer\",\"items\":[\"Imbued heart\",\"Mist battlestaff\"],\"triggers\":["
		+ "{\"npc\":\"Greater abyssal demon\",\"rolls\":{\"Imbued heart\":{\"oneIn\":352}}},"
		+ "{\"npc\":\"Insatiable mutated Bloodveld\",\"rolls\":{\"Imbued heart\":{\"oneIn\":896}}}]},"
		+ "{\"id\":\"treasure\",\"name\":\"Hard Treasure Trail Rewards (Rare)\",\"category\":\"Clue\",\"items\":[\"3rd age platebody\"],\"triggers\":["
		+ "{\"loot\":\"Clue Scroll (Hard)\",\"rolls\":{\"3rd age platebody\":{\"oneIn\":1625000}}}]}"
		+ "]}";

	private static final DrynessTracker.Levels LEVELS = new DrynessTracker.Levels()
	{
		@Override
		public int level(String skill)
		{
			return 99;
		}

		@Override
		public boolean hasMaxExperience(String skill)
		{
			return false;
		}
	};

	@Test
	public void everythingFitsTheSidebarWidth() throws Exception
	{
		System.setProperty("java.awt.headless", "true");
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(JSON, SourceDefinitions.class));
		for (int i = 0; i < 812; i++)
		{
			t.handleNpcKill("Cerberus", i, 0, LEVELS);
		}
		for (int i = 0; i < 201; i++)
		{
			t.handleNpcKill("Greater abyssal demon", i, 0, LEVELS);
		}
		for (int i = 0; i < 40; i++)
		{
			t.handleNpcKill("Insatiable mutated Bloodveld", i, 0, LEVELS);
		}
		t.handleLoot("Clue Scroll (Hard)", 312, 1, LEVELS);
		t.handleNpcKill("Greater abyssal demon", 999, 0, LEVELS);

		// Cerberus' page seen in the collection log, with two items on it: its header shows "2/N in log"
		Set<String> seen = new HashSet<>();
		t.getSources().stream().filter(s -> s.name.equals("Cerberus")).forEach(s -> seen.addAll(t.itemsOf(s)));
		t.setLogSeen(seen);
		t.setOwned(new HashSet<>(java.util.Arrays.asList("Primordial crystal", "Smouldering stone")));

		Map<String, ItemProgress> snapshot = new HashMap<>();
		t.getProgress().forEach((k, v) -> snapshot.put(k, v.copy()));
		List<PanelModel.GroupNode> groups = PanelModel.group(t,
			PanelModel.build(t, snapshot, t.getOwned(), false, true), t.getCurrentSources());
		CurrentActivity current = new CurrentActivity();
		current.rolled(java.util.Collections.singleton("activity:Greater abyssal demon"), t.getEventItems(), t.getEventActivities());
		PanelOverview view = PanelOverview.of(t, groups, current, false);
		Set<String> expanded = new HashSet<>();
		for (PanelModel.GroupNode g : groups)
		{
			expanded.add(g.getId());
			for (PanelModel.SourceNode s : g.getSources())
			{
				expanded.add(s.getId());
				s.getItems().forEach(i -> expanded.add(i.getId()));
			}
		}

		for (boolean compact : new boolean[]{false, true})
		{
			renderAndCheck(view, expanded, compact, true);
			renderAndCheck(view, expanded, compact, false);
		}
	}

	private static void renderAndCheck(PanelOverview view, Set<String> expanded, boolean compact,
		boolean steps)
		throws Exception
	{
		BufferedImage[] shot = new BufferedImage[1];
		int[] widest = new int[1];
		SwingUtilities.invokeAndWait(() ->
		{
			DrynessPanel panel = new DrynessPanel(new NoActions(), PanelRenderTest::previewIcon);
			panel.setCompact(compact);
			// The widest counter text: it must still fit
			panel.setGettingStarted(steps ? new int[]{1285, 1285} : null);
			panel.render(view, expanded);
			Dimension pref = panel.getPreferredSize();
			panel.setSize(PluginPanel.PANEL_WIDTH, pref.height);
			layoutAll(panel);
			widest[0] = widest(panel, 0);
			shot[0] = new BufferedImage(PluginPanel.PANEL_WIDTH, pref.height, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = shot[0].createGraphics();
			panel.paint(g);
			g.dispose();
		});
		new File("build").mkdirs();
		ImageIO.write(shot[0], "png", new File(compact ? "build/panel-render-compact.png" : "build/panel-render.png"));
		assertTrue("content is " + widest[0] + "px wide; the sidebar is " + PluginPanel.PANEL_WIDTH,
			widest[0] <= PluginPanel.PANEL_WIDTH);
	}

	/**
	 * In the game, icons come from the client. For a preview, set ICON_DIR to a folder of wiki item images named
	 * like "Imbued_heart.png".
	 */
	private static void previewIcon(String item, int w, int h, JLabel label)
	{
		String dir = System.getenv("ICON_DIR");
		if (dir == null)
		{
			return;
		}
		File f = new File(dir, item.replace(' ', '_') + ".png");
		try
		{
			if (f.exists())
			{
				label.setIcon(new javax.swing.ImageIcon(
					net.runelite.client.util.ImageUtil.resizeImage(ImageIO.read(f), w, h, true)));
			}
		}
		catch (java.io.IOException e)
		{
			// no preview icon
		}
	}

	private static void layoutAll(Container c)
	{
		c.doLayout();
		for (Component child : c.getComponents())
		{
			if (child instanceof Container)
			{
				layoutAll((Container) child);
			}
		}
	}

	/** Right-most edge of any label, in panel coordinates. */
	private static int widest(Container c, int offset)
	{
		int max = 0;
		for (Component child : c.getComponents())
		{
			int x = offset + child.getX();
			if (child instanceof JLabel)
			{
				max = Math.max(max, x + child.getPreferredSize().width);
			}
			if (child instanceof Container)
			{
				max = Math.max(max, widest((Container) child, x));
			}
		}
		return max;
	}

	private static final class NoActions implements DrynessPanel.Actions
	{
		@Override
		public void setExpanded(String id, boolean expanded)
		{
		}

		@Override
		public void collapseAll()
		{
		}

		@Override
		public void reset(String item)
		{
		}

		@Override
		public void addEarlierRolls(String item, String activity)
		{
		}

		@Override
		public void removeEarlierRolls(String item, String activity)
		{
		}

		@Override
		public void importCounts()
		{
		}

		@Override
		public void hideGettingStarted()
		{
		}

		@Override
		public void setOwned(String item, boolean owned)
		{
		}
	}
}
