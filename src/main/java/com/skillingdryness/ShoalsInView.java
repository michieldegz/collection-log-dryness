package com.skillingdryness;

import java.util.HashMap;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * The deep sea trawling shoals in view, to tell which one a catch is from. A shoal is an object in a world view of its
 * own, which can go without the object's own despawn event: a mixed shoal that stayed here would give the next
 * regular one its rates.
 *
 * @param <T> the shoal's object in the game
 */
final class ShoalsInView<T>
{
	private static final class Shoal
	{
		final String name;
		final Object worldView;
		final boolean mainMap;

		Shoal(String name, Object worldView, boolean mainMap)
		{
			this.name = name;
			this.worldView = worldView;
			this.mainMap = mainMap;
		}
	}

	private final Map<T, Shoal> shoals = new HashMap<>();

	/** @param mainMap in the main scene, not in a world view of its own */
	void spawned(T object, String name, Object worldView, boolean mainMap)
	{
		shoals.put(object, new Shoal(name, worldView, mainMap));
	}

	void despawned(T object)
	{
		shoals.remove(object);
	}

	void worldViewUnloaded(Object worldView)
	{
		shoals.values().removeIf(s -> s.worldView == worldView);
	}

	/** The main scene is rebuilt: its objects spawn again. */
	void mainMapLoading()
	{
		shoals.values().removeIf(s -> s.mainMap || s.worldView == null);
	}

	void clear()
	{
		shoals.clear();
	}

	/**
	 * Each kind of shoal and how far its nearest one is.
	 *
	 * @param distance to a shoal's object, negative when it isn't known
	 */
	Map<String, Integer> distances(ToIntFunction<T> distance)
	{
		Map<String, Integer> nearest = new HashMap<>();
		shoals.forEach((object, shoal) ->
		{
			int d = distance.applyAsInt(object);
			if (d >= 0)
			{
				nearest.merge(shoal.name, d, Math::min);
			}
		});
		return nearest;
	}
}
