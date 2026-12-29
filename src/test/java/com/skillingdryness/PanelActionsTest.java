package com.skillingdryness;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;

/** Clicks, hover texts and redraws of the side panel. */
public class PanelActionsTest extends TestSupport
{
	private final List<String> done = new ArrayList<>();
	private final CurrentActivity current = new CurrentActivity();
	private DrynessTracker t;
	private DrynessPanel panel;
	private int tick;

	private final DrynessPanel.Actions actions = new DrynessPanel.Actions()
	{
		@Override
		public void setExpanded(String id, boolean expanded)
		{
			done.add((expanded ? "open " : "close ") + id);
		}

		@Override
		public void collapseAll()
		{
			done.add("close all");
		}

		@Override
		public void reset(String item)
		{
			done.add("reset " + item);
		}

		@Override
		public void addEarlierRolls(String item, String activity)
		{
			done.add("add " + item);
		}

		@Override
		public void removeEarlierRolls(String item, String activity)
		{
			done.add("remove " + item);
		}

		@Override
		public void importCounts()
		{
			done.add("import");
		}

		@Override
		public void hideGettingStarted()
		{
			done.add("hide steps");
		}

		@Override
		public void setOwned(String item, boolean owned)
		{
			done.add("owned " + item);
		}
	};

	@Before
	public void setUp() throws Exception
	{
		System.setProperty("java.awt.headless", "true");
		t = real();
		swing(() -> panel = new DrynessPanel(actions, (item, w, h, label) -> { }));
	}

	private static <T> T swing(Callable<T> c) throws Exception
	{
		FutureTask<T> task = new FutureTask<>(c);
		SwingUtilities.invokeAndWait(task);
		return task.get();
	}

	private void kill(String npc, int n)
	{
		for (int i = 0; i < n; i++)
		{
			t.handleNpcKill(npc, tick += 5, 0, new TestLevels());
			current.rolled(Collections.singleton("activity:" + npc), t.getEventItems(), t.getEventActivities());
		}
	}

	private void render(String... open) throws Exception
	{
		Map<String, ItemProgress> snapshot = new HashMap<>();
		t.getProgress().forEach((k, v) -> snapshot.put(k, v.copy()));
		Set<String> owned = new HashSet<>(t.getOwned());
		PanelOverview view = PanelOverview.of(t, PanelModel.group(t, PanelModel.build(t, snapshot, owned, false, true),
			t.getCurrentSources(), owned), current, false);
		swing(() ->
		{
			panel.render(view, new HashSet<>(Arrays.asList(open)));
			return null;
		});
	}

	/** The nth label or button with exactly this text that is shown. */
	private static JComponent find(Container c, String text, int[] skip)
	{
		for (Component child : c.getComponents())
		{
			if (!child.isVisible())
			{
				continue;
			}
			String own = child instanceof JLabel ? ((JLabel) child).getText()
				: child instanceof AbstractButton ? ((AbstractButton) child).getText() : null;
			if (text.equals(own) && skip[0]-- == 0)
			{
				return (JComponent) child;
			}
			JComponent found = child instanceof Container ? find((Container) child, text, skip) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}

	private JComponent find(String text, int nth) throws Exception
	{
		return swing(() -> find(panel, text, new int[]{nth}));
	}

	private void click(String text, int nth) throws Exception
	{
		JComponent c = find(text, nth);
		assertNotNull(text, c);
		swing(() ->
		{
			if (c instanceof AbstractButton)
			{
				((AbstractButton) c).doClick();
			}
			else
			{
				c.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_CLICKED, 0, 0, 1, 1, 1, false, MouseEvent.BUTTON1));
			}
			return null;
		});
	}

	@Test
	public void headersOpenAndClose() throws Exception
	{
		kill("Vorkath", 640);
		render();
		assertNull("nothing to close", find("Close all", 0));
		click("Bosses", 0);
		render("group:Bosses");
		// The first "Vorkath" is Now's title, the last one the page in the list
		int last = 0;
		while (find("Vorkath", last + 1) != null)
		{
			last++;
		}
		click("Vorkath", last);
		render("group:Bosses", "vorkath");
		click("Bosses", 0);
		click("Close all", 0);
		assertEquals(Arrays.asList("open group:Bosses", "open vorkath", "close group:Bosses", "close all"), done);
	}

	@Test
	public void aLongPageShowsTheRestOnAClick() throws Exception
	{
		for (int i = 0; i < 63; i++)
		{
			t.handleLoot("Clue Scroll (Hard)", 1, tick += 5, new TestLevels());
		}
		render("group:Clues", "hard_treasure_trails");
		JLabel more = swing(() -> labels(panel).stream().filter(l -> l.getText().startsWith("Show ")).findFirst().orElse(null));
		assertNotNull(more);
		click(more.getText(), 0);
		assertEquals(Collections.singletonList("open all:hard_treasure_trails"), done);
		int before = labels(panel).size();
		render("group:Clues", "hard_treasure_trails", "all:hard_treasure_trails");
		assertTrue(labels(panel).size() > before + 100);
	}

	private static List<JLabel> labels(Container c)
	{
		List<JLabel> all = new ArrayList<>();
		for (Component child : c.getComponents())
		{
			if (child instanceof JLabel && ((JLabel) child).getText() != null)
			{
				all.add((JLabel) child);
			}
			if (child instanceof Container)
			{
				all.addAll(labels((Container) child));
			}
		}
		return all;
	}

	@Test
	public void everyItemRowHasItsHoverTextAndMenu() throws Exception
	{
		kill("Abyssal demon", 900);
		kill("Vorkath", 640);
		render("group:Bosses", "vorkath");
		// Now, Driest and the page
		for (String item : new String[]{"Vorki", "Abyssal whip"})
		{
			for (int i = 0; find(item, i) != null; i++)
			{
				JComponent label = find(item, i);
				assertNotNull(item + i, label.getToolTipText());
				assertTrue(label.getToolTipText(), label.getToolTipText().contains("of players would have it by now, after"));
				assertNotNull(item + i, swing(() -> label.getComponentPopupMenu()));
			}
		}
	}

	@Test
	public void theCalculatorOpensAndClosesAndKeepsWhatWasTyped() throws Exception
	{
		render();
		assertNull(find("Close", 0));
		click("What if… calculator", 0);
		assertNotNull(find("Close", 0));
		JComponent open = find("Close", 0);
		kill("Vorkath", 1);
		render();
		assertSame("a redraw leaves it alone", open, find("Close", 0));
		click("Close", 0);
		assertNull(find("Close", 0));
	}

	@Test
	public void rowsThatDidntChangeAreKept() throws Exception
	{
		kill("Zulrah", 50);
		kill("Vorkath", 640);
		render("group:Bosses", "zulrah");
		JComponent before = find("Jar of Swamp", 0);
		assertNotNull(before);
		kill("Vorkath", 1);
		render("group:Bosses", "zulrah");
		assertSame(before, find("Jar of Swamp", 0));
	}

	@Test
	public void importIsInTheStepsUntilTheyreDone() throws Exception
	{
		swing(() ->
		{
			panel.setGettingStarted(new int[]{3, 1286});
			return null;
		});
		render();
		assertNotNull(find("3 of 1,286 items seen", 0));
		assertNotNull(find("Import…", 0));
		assertNull("only one", find("Import…", 1));
		click("Hide", 0);
		assertEquals(Collections.singletonList("hide steps"), done);
		assertFalse(done.contains("import"));
	}

	@Test
	public void aDropThatWasntSeenSaysWithin() throws Exception
	{
		t.updateOwned("Vorki", false);
		kill("Vorkath", 205);
		// Got on mobile: only the log page shows it
		t.updateOwned("Vorki", true);
		t.updateOwned("Vorki", false);
		kill("Vorkath", 10);
		t.recordObtained("Vorki", tick, 0);
		kill("Vorkath", 5);
		t.updateOwned("Vorki", false);
		render("group:Bosses", "vorkath");
		String tip = find("Vorki", 0).getToolTipText();
		assertTrue(tip, tip.contains("<br>within 205 kills"));
		assertTrue("a drop it saw", tip.contains("<br>10 kills") || tip.contains("<br>11 kills"));
	}

	@Test
	public void importIsRefusedWhenItWouldCountTwice()
	{
		assertNull(Dialogs.importRefusal(true, false));
		assertTrue(Dialogs.importRefusal(false, false).contains("Log in first"));
		assertTrue(Dialogs.importRefusal(true, true).contains("count kills twice"));
	}
}
