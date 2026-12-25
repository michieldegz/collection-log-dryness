package com.skillingdryness;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** Sailing port tasks: bounty-task boosted rates, and Soup by the finished task's level. */
public class PortTasksTest extends TestSupport
{
	private static final PortTasks.Task VEILED = new PortTasks.Task(9220, 82, "Veiled kraken", 5);
	private static final PortTasks.Task COURIER = new PortTasks.Task(12, 34, null, 0);

	private static PortTasks.Task[] slots(PortTasks.Task... tasks)
	{
		PortTasks.Task[] s = new PortTasks.Task[PortTasks.SLOTS];
		System.arraycopy(tasks, 0, s, 0, tasks.length);
		return s;
	}

	private static int[] counts(int... c)
	{
		int[] s = new int[PortTasks.SLOTS];
		System.arraycopy(c, 0, s, 0, c.length);
		return s;
	}

	@Test
	public void boostedUntilTheTasksItemsAreCollected()
	{
		// The game's counter is the items still to collect (5 for a fresh ink sac task)
		PortTasks p = new PortTasks();
		p.update(1, slots(COURIER, VEILED), counts(0, 5));
		assertTrue(p.boosted("Veiled kraken"));
		assertTrue("names as the loot event gives them", p.boosted("veiled kraken"));
		assertFalse(p.boosted("Orca"));
		p.update(2, slots(COURIER, VEILED), counts(0, 1));
		assertTrue(p.boosted("Veiled kraken"));
		p.update(3, slots(COURIER, VEILED), counts(0, 0));
		// wiki Bounty tasks: "up until the task's required item count is met for the first time"; the kill that got
		// the last item still had the boost when its loot comes a tick later
		assertTrue(p.boosted("Veiled kraken"));
		p.update(4, slots(COURIER, VEILED), counts(0, 0));
		assertFalse(p.boosted("Veiled kraken"));
		// Items destroyed: the counter may go up again, but the boost doesn't come back
		p.update(5, slots(COURIER, VEILED), counts(0, 2));
		p.update(6, slots(COURIER, VEILED), counts(0, 2));
		assertFalse(p.boosted("Veiled kraken"));
		// A new task for the same monster boosts again
		p.update(7, slots(COURIER), counts());
		p.update(8, slots(COURIER, new PortTasks.Task(605, 80, "Veiled kraken", 5)), counts(0, 5));
		assertTrue(p.boosted("Veiled kraken"));
	}

	@Test
	public void aCountNeverSeenAboveZeroIsntTakenAsDone()
	{
		// The counter may still read 0 on the tick the task arrives in its slot
		PortTasks p = new PortTasks();
		p.update(1, slots(VEILED), counts(0));
		p.update(2, slots(VEILED), counts(5));
		assertTrue(p.boosted("Veiled kraken"));
	}

	@Test
	public void aFinishedTaskRollsAtItsLevel()
	{
		PortTasks p = new PortTasks();
		p.update(1, slots(COURIER, VEILED), counts(0, 5));
		assertNull(p.onFinished("You have finished the Veiled kraken port task.", 1));
		assertNull("waits for the task to leave its slot", p.resolve(1));
		p.update(2, slots(COURIER), counts(0, 0));
		PortTasks.Finished f = p.resolve(2);
		assertEquals(82, f.level);
		assertEquals("You have finished the Veiled kraken port task.", f.message);
		assertNull(p.resolve(3));

		// The slot cleared before the message
		p.update(10, slots(), counts());
		p.onFinished("You have finished the courier port task.", 11);
		assertEquals(34, p.resolve(11).level);

		// No slot cleared: level 0 (not known) after the wait
		p.onFinished("You have finished the courier port task.", 20);
		p.update(20, slots(), counts());
		assertNull(p.resolve(20));
		p.update(22, slots(), counts());
		assertEquals(0, p.resolve(22).level);
	}

	@Test
	public void twoTasksLeavingTogetherAtDifferentLevelsAreNotKnown()
	{
		PortTasks p = new PortTasks();
		p.update(1, slots(COURIER, VEILED), counts());
		p.onFinished("You have finished the courier port task.", 2);
		p.update(2, slots(), counts());
		assertEquals(0, p.resolve(2).level);
	}

	@Test
	public void soupByTheTasksLevel() throws Exception
	{
		// wiki Soup: 1 in 6000 - 2850/98 x (level - 1)
		DrynessTracker t = tracker();
		TestLevels level82 = new TestLevels();
		level82.portTaskLevel = 82;
		t.handleMessage("You have finished the Veiled kraken port task.", 1, level82);
		assertEquals(6000 - 2850.0 / 98 * 81, oneIn(t, "Soup", "Port task"), 1e-6);
		assertEquals("Shark paint stays 1/36", 36, oneIn(t, "Shark paint", "Port task"), 1e-6);

		DrynessTracker unknown = tracker();
		unknown.handleMessage("You have finished the Veiled kraken port task.", 1, new TestLevels());
		assertEquals("a level 50 task when not known", 4575, oneIn(unknown, "Soup", "Port task"), 1e-6);

		DrynessTracker one = tracker();
		TestLevels level1 = new TestLevels();
		level1.portTaskLevel = 1;
		one.handleMessage("You have finished the Veiled kraken port task.", 1, level1);
		assertEquals(6000, oneIn(one, "Soup", "Port task"), 1e-6);
	}

	@Test
	public void bountyTaskKillsRollAtTheBoostedRates() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels onBounty = new TestLevels();
		onBounty.bounty = "Veiled kraken";
		// wiki Veiled kraken: Dragon cannon barrel 1/500, 1/250 on a bounty task; Dragon metal sheet 2/360, 2/180
		t.handleNpcKill("Veiled kraken", 1, -1, onBounty);
		assertEquals(250, oneIn(t, "Dragon cannon barrel", "Veiled kraken"), 1e-6);
		assertEquals(90, oneIn(t, "Dragon metal sheet", "Veiled kraken"), 1e-6);
		t.handleNpcKill("Veiled kraken", 2, -1, new TestLevels());
		// The average of 1/250 and 1/500 over the two kills
		assertEquals(2, t.progressFor("Dragon cannon barrel").breakdown.get("Veiled kraken").rolls);
		assertTrue(oneIn(t, "Dragon cannon barrel", "Veiled kraken") > 250);
		assertTrue(oneIn(t, "Dragon cannon barrel", "Veiled kraken") < 500);

		// An orca bounty doesn't boost a veiled kraken
		DrynessTracker o = tracker();
		TestLevels orca = new TestLevels();
		orca.bounty = "Orca";
		o.handleNpcKill("Veiled kraken", 1, -1, orca);
		assertEquals(500, oneIn(o, "Dragon cannon barrel", "Veiled kraken"), 1e-6);
		o.handleNpcKill("Orca", 2, -1, orca);
		assertEquals(35, oneIn(o, "Echo pearl", "Orca"), 1e-6);
		// Unboosted items stay as they are
		assertEquals(46, oneIn(o, "Dragon cannonball", "Orca"), 1e-6);
	}
}
