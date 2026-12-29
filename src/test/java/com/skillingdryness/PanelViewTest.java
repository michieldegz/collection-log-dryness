package com.skillingdryness;

import com.google.gson.Gson;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import javax.swing.SwingUtilities;
import static org.junit.Assert.assertEquals;
import org.junit.Before;
import org.junit.Test;

/** Which pages are open, per RuneLite profile. */
public class PanelViewTest
{
	/** The current RuneLite profile's saved open pages. */
	private Set<String> saved = new HashSet<>(Collections.singletonList("group:Bosses"));

	private final PanelView view = new PanelView(null, new SkillingDrynessConfig()
	{
	}, null, new ProgressStore(null, new Gson())
	{
		@Override
		Set<String> loadExpanded()
		{
			return new HashSet<>(saved);
		}

		@Override
		void saveExpanded(Set<String> expanded)
		{
			saved = new HashSet<>(expanded);
		}
	});

	@Before
	public void setUp() throws Exception
	{
		System.setProperty("java.awt.headless", "true");
		SwingUtilities.invokeAndWait(() -> view.create(new PanelRenderTest.NoActions(), () -> null, item -> null));
	}

	private void open(String id, boolean open) throws Exception
	{
		SwingUtilities.invokeAndWait(() -> view.setExpanded(id, open));
	}

	@Test
	public void anotherRuneLiteProfileKeepsItsOwnOpenPages() throws Exception
	{
		open("vorkath", true);
		assertEquals(new HashSet<>(Arrays.asList("group:Bosses", "vorkath")), saved);
		saved = new HashSet<>(Collections.singletonList("group:Clues"));
		view.reloadExpanded();
		open("easy_treasure_trails", true);
		assertEquals("not the first profile's pages", new HashSet<>(Arrays.asList("group:Clues", "easy_treasure_trails")), saved);
	}

	@Test
	public void aClosedPageStartsShortAgain() throws Exception
	{
		open("hard_treasure_trails", true);
		open(DrynessPanel.ALL + "hard_treasure_trails", true);
		open("hard_treasure_trails", false);
		assertEquals(Collections.singleton("group:Bosses"), saved);
		SwingUtilities.invokeAndWait(view::collapseAll);
		assertEquals(Collections.emptySet(), saved);
	}
}
