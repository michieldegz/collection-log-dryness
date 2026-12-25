package com.skillingdryness;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The player's Sailing port tasks, read from the task slots each tick, for two things:
 * <ul>
 * <li>Bounty tasks: kills of the task's monster get boosted rates "up until the task's required item count is met for
 * the first time" (wiki Bounty tasks).</li>
 * <li>The level of a task just finished, for Soup (wiki Soup: the chance scales with the task level). The finish
 * message doesn't give it, so it's the level of the task that left its slot around the message.</li>
 * </ul>
 */
final class PortTasks
{
	/** The game's port task slots (PORT_TASK_SLOT_0_ID to _4_ID). */
	static final int SLOTS = 5;
	/** The finish message, as the port-tasks hub plugin matches it. */
	static final Pattern FINISHED = Pattern.compile("You have finished the .+ port task");
	/** Ticks a finished task's slot may clear before or after its message. */
	static final int FINISH_WINDOW = 2;

	/** One task from the game's port task table. */
	static final class Task
	{
		final int id;
		final int level;
		/** The bounty's monster ("Orca"), or null for a courier task. */
		final String target;
		/** Bounty items to collect. */
		final int required;

		Task(int id, int level, String target, int required)
		{
			this.id = id;
			this.level = level;
			this.target = target;
			this.required = required;
		}
	}

	/** A finish message whose task level is now known (0: still not known). */
	static final class Finished
	{
		final String message;
		final int level;

		Finished(String message, int level)
		{
			this.message = message;
			this.level = level;
		}
	}

	private static final class Cleared
	{
		final Task task;
		final int tick;

		Cleared(Task task, int tick)
		{
			this.task = task;
			this.tick = tick;
		}
	}

	private final Task[] slots = new Task[SLOTS];
	/** The slot's task has collected all its items once: no more boost for it. */
	private final boolean[] met = new boolean[SLOTS];
	/** The slot's task has been seen with items still to collect. */
	private final boolean[] seenRemaining = new boolean[SLOTS];
	private Set<String> boostedNow = new HashSet<>();
	private Set<String> boostedBefore = new HashSet<>();
	private final List<Cleared> cleared = new ArrayList<>();
	private String pendingMessage;
	private int pendingTick;

	/**
	 * Each tick: the task in each slot (null if empty or unknown) and each slot's bounty items still to collect (the
	 * game's counter counts down, as the port-tasks hub plugin reads it: collected = required - counter).
	 * <p>
	 * The boost ends for good once a task's count first reaches 0: items lost or destroyed afterwards don't bring it
	 * back (wiki Bounty tasks, from the developers).
	 */
	void update(int tick, Task[] tasks, int[] remaining)
	{
		Set<String> boosted = new HashSet<>();
		for (int i = 0; i < SLOTS; i++)
		{
			Task now = tasks[i];
			if (slots[i] != null && (now == null || now.id != slots[i].id))
			{
				cleared.add(new Cleared(slots[i], tick));
				met[i] = false;
				seenRemaining[i] = false;
			}
			slots[i] = now;
			if (now == null || now.target == null)
			{
				continue;
			}
			if (remaining[i] > 0)
			{
				seenRemaining[i] = true;
			}
			else if (seenRemaining[i])
			{
				// Counted down to 0 while watched: the task's items are in
				met[i] = true;
			}
			if (remaining[i] > 0 && !met[i])
			{
				boosted.add(now.target.toLowerCase(Locale.ROOT));
			}
		}
		boostedBefore = boostedNow;
		boostedNow = boosted;
		cleared.removeIf(c -> tick - c.tick > 2 * FINISH_WINDOW + 1);
	}

	/**
	 * Whether a kill of this monster gets its bounty task's boosted rates. Last tick's state counts too: the kill that
	 * collects the last item rolled while the task still needed it, but its loot may come after the count went up.
	 */
	boolean boosted(String npc)
	{
		String name = npc.toLowerCase(Locale.ROOT);
		return boostedNow.contains(name) || boostedBefore.contains(name);
	}

	/**
	 * A finish message: its rolls wait until the task that finished has left its slot. Returns an earlier message
	 * still waiting, which can't wait any longer (null if none).
	 */
	Finished onFinished(String message, int tick)
	{
		Finished earlier = pendingMessage == null ? null : take(true);
		pendingMessage = message;
		pendingTick = tick;
		return earlier;
	}

	/**
	 * After {@link #update}: the waiting finish message with its task's level, once a task left its slot around the
	 * message or the wait is over (level 0 then). Null while still waiting or with no message.
	 */
	Finished resolve(int tick)
	{
		if (pendingMessage == null)
		{
			return null;
		}
		return take(tick - pendingTick >= FINISH_WINDOW);
	}

	private Finished take(boolean force)
	{
		Integer level = null;
		boolean known = true;
		for (Cleared c : cleared)
		{
			if (aroundMessage(c))
			{
				known &= level == null || level == c.task.level;
				level = c.task.level;
			}
		}
		if (level == null && !force)
		{
			return null;
		}
		// A task that left counts for one message; several leaving together at different levels: not known
		cleared.removeIf(this::aroundMessage);
		Finished f = new Finished(pendingMessage, level != null && known ? level : 0);
		pendingMessage = null;
		return f;
	}

	/** At logout: the waiting finish message, if any, with what's known of its level. */
	Finished flush()
	{
		return pendingMessage == null ? null : take(true);
	}

	private boolean aroundMessage(Cleared c)
	{
		return Math.abs(c.tick - pendingTick) <= FINISH_WINDOW;
	}

	void clear()
	{
		java.util.Arrays.fill(slots, null);
		java.util.Arrays.fill(met, false);
		java.util.Arrays.fill(seenRemaining, false);
		boostedNow = new HashSet<>();
		boostedBefore = new HashSet<>();
		cleared.clear();
		pendingMessage = null;
	}
}
