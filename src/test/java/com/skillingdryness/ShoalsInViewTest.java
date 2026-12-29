package com.skillingdryness;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class ShoalsInViewTest
{
	private final ShoalsInView<String> shoals = new ShoalsInView<>();
	private final Object oldView = new Object();
	private final Object newView = new Object();

	private String catchAt(String fish)
	{
		return TrawlAttempts.mixedShoal(fish, shoals.distances(o -> 100));
	}

	@Test
	public void aShoalGoesWithItsWorldView()
	{
		shoals.spawned("old", "shimmering", oldView, false);
		assertEquals("shimmering", catchAt("yellowfin"));
		// Its view unloads without a despawn event for the object; a regular shoal comes in its place
		shoals.worldViewUnloaded(oldView);
		shoals.spawned("new", "yellowfin", newView, false);
		assertNull("a regular shoal's catch", catchAt("yellowfin"));
	}

	@Test
	public void onlyTheUnloadedViewsShoalGoes()
	{
		shoals.spawned("old", "yellowfin", oldView, false);
		shoals.spawned("new", "shimmering", newView, false);
		shoals.worldViewUnloaded(oldView);
		assertEquals("shimmering", catchAt("yellowfin"));
		shoals.despawned("new");
		assertTrue(shoals.distances(o -> 1).isEmpty());
	}

	@Test
	public void aNewMainSceneKeepsShoalsInTheirOwnView()
	{
		shoals.spawned("main", "haddock", oldView, true);
		shoals.spawned("own", "shimmering", newView, false);
		shoals.mainMapLoading();
		assertEquals(java.util.Collections.singletonMap("shimmering", 7), shoals.distances(o -> 7));
		shoals.clear();
		assertTrue("the plugin was turned off", shoals.distances(o -> 7).isEmpty());
	}

	@Test
	public void theNearestOfEachKindAndOnlyKnownDistances()
	{
		shoals.spawned("9", "haddock", oldView, false);
		shoals.spawned("4", "haddock", newView, false);
		shoals.spawned("-1", "shimmering", newView, false);
		assertEquals(java.util.Collections.singletonMap("haddock", 4), shoals.distances(Integer::parseInt));
	}
}
