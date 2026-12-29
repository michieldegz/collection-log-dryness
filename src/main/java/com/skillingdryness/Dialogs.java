package com.skillingdryness;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.BoxLayout;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;

/**
 * The two dialogs for starting points. Both run on the Swing thread and report the result through a callback.
 */
final class Dialogs
{
	private Dialogs()
	{
	}

	/** What the player entered in the "add earlier rolls" dialog. */
	static final class EarlierRolls
	{
		final DrynessTracker.ActivityOption activity;
		final long count;
		final int level;
		/** Done with 200m experience in the skill (15x the pet chance). */
		final boolean maxExperience;

		EarlierRolls(DrynessTracker.ActivityOption activity, long count, int level, boolean maxExperience)
		{
			this.activity = activity;
			this.count = count;
			this.level = level;
			this.maxExperience = maxExperience;
		}
	}

	/**
	 * @param levels skill name -> the player's current level, used as the default for level-dependent activities
	 */
	/**
	 * @param counted activity label -> rolls already counted for it since the last drop (e.g. from a kill count)
	 */
	static void askEarlierRolls(Component parent, String item, List<DrynessTracker.ActivityOption> options,
		String preselect, Map<String, Integer> levels, Map<String, Long> counted, Consumer<EarlierRolls> onOk)
	{
		if (options.isEmpty())
		{
			JOptionPane.showMessageDialog(parent, "Nothing can roll " + item + ".");
			return;
		}

		JComboBox<DrynessTracker.ActivityOption> activity =
			new JComboBox<>(options.toArray(new DrynessTracker.ActivityOption[0]));
		for (DrynessTracker.ActivityOption o : options)
		{
			if (o.getLabel().equals(preselect))
			{
				activity.setSelectedItem(o);
			}
		}
		JSpinner count = new JSpinner(new SpinnerNumberModel(0L, 0L, 100_000_000L, 100L));
		JSpinner level = new JSpinner(new SpinnerNumberModel(99, 1, 99, 1));
		JLabel levelLabel = new JLabel("Level at the time");
		JCheckBox maxXp = new JCheckBox("Done at 200m experience (15x the pet chance)");
		JLabel already = new JLabel(" ");
		Runnable updateLevel = () ->
		{
			DrynessTracker.ActivityOption o = (DrynessTracker.ActivityOption) activity.getSelectedItem();
			boolean dependent = o != null && o.levelDependent();
			level.setEnabled(dependent);
			levelLabel.setEnabled(dependent);
			// Pets with a fixed rate in a skill (Phoenix, Quetzin) are 15x at 200m too
			boolean skill = o != null && o.getSkill() != null;
			maxXp.setEnabled(skill);
			if (!skill)
			{
				maxXp.setSelected(false);
			}
			if (dependent)
			{
				level.setValue(Math.max(1, Math.min(99, levels.getOrDefault(o.getSkill(), 99))));
			}
			long n = o == null ? 0 : counted.getOrDefault(o.getLabel(), 0L);
			// Rolls filled in from a kill count already: entering them again would count them twice
			already.setText(n > 0 ? "Already counted for this activity: " + Format.count(n, "roll")
				+ ". Only add rolls on top of these." : " ");
		};
		activity.addActionListener(e -> updateLevel.run());
		updateLevel.run();

		JPanel form = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(2, 2, 2, 6);
		c.anchor = GridBagConstraints.WEST;
		c.fill = GridBagConstraints.HORIZONTAL;
		addRow(form, c, 0, new JLabel("Activity"), activity);
		addRow(form, c, 1, new JLabel("Rolls (kills, laps, actions...)"), count);
		addRow(form, c, 2, levelLabel, level);
		c.gridx = 1;
		c.gridy = 3;
		form.add(maxXp, c);
		c.gridx = 0;
		c.gridy = 4;
		c.gridwidth = 2;
		form.add(already, c);
		c.gridy = 5;
		form.add(new JLabel("<html><body style='width:260px'>Only enter rolls since your last " + item
			+ " (all of them if you never had it). If your level changed during the grind, use an average. Not sure "
			+ "how many? For skilling, divide the experience you gained by the experience per action.</body></html>"), c);

		int result = JOptionPane.showConfirmDialog(parent, form, "Add earlier rolls: " + item,
			JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
		if (result == JOptionPane.OK_OPTION && ((Number) count.getValue()).longValue() > 0)
		{
			onOk.accept(new EarlierRolls((DrynessTracker.ActivityOption) activity.getSelectedItem(),
				((Number) count.getValue()).longValue(), (Integer) level.getValue(), maxXp.isSelected()));
		}
	}

	private static void addRow(JPanel form, GridBagConstraints c, int row, Component label, Component field)
	{
		c.gridwidth = 1;
		c.gridx = 0;
		c.gridy = row;
		c.weightx = 0;
		form.add(label, c);
		c.gridx = 1;
		c.weightx = 1;
		form.add(field, c);
	}

	/** The import dialog's sections, in the order shown. */
	private enum ImportGroup
	{
		READY("Ready to add", "Rolls from before you installed the plugin. Nothing to set up: these are ticked."),
		ESTIMATED("Estimated: set your usual run first", "The chance on these depends on how each run went (team "
			+ "size, points, your share). They use your usual run from the plugin's settings, section Earlier runs. "
			+ "Check those, then tick them."),
		OPEN_LOG_PAGE("Open these collection log pages first", "It isn't known yet whether you have these items. "
			+ "Open their pages in the collection log, then press Import… again."),
		REMOVED("You removed these before", "Tick them only to add them back."),
		OWNED("Already in your collection log", "Ticking these only adds to their lifetime total: the rolls since "
			+ "your last drop aren't known.");

		final String title;
		final String help;

		ImportGroup(String title, String help)
		{
			this.title = title;
			this.help = help;
		}

		static ImportGroup of(DrynessTracker.ImportCandidate c)
		{
			if (c.isAlreadyHave())
			{
				return OWNED;
			}
			if (c.isNotSeenInLog())
			{
				return OPEN_LOG_PAGE;
			}
			if (c.isRemovedBefore())
			{
				return REMOVED;
			}
			return c.isTypicalRate() ? ESTIMATED : READY;
		}
	}

	/** Why Import... can't be used now, or null when it can. */
	static String importRefusal(boolean loggedIn, boolean countsUnreadable)
	{
		if (!loggedIn)
		{
			return "Log in first: progress is saved per account.";
		}
		if (countsUnreadable)
		{
			// What was already counted isn't known: an import would offer all of it again
			return "<html><body style='width:300px'>Some of your saved kill counts couldn't be read, so an import would count "
				+ "kills twice. Right-click an item and use Add earlier rolls… instead.</body></html>";
		}
		return null;
	}

	/**
	 * Shows what an import would add, grouped by what the player needs to do about it. Only the "Ready to add"
	 * lines are ticked; items the player already has are hidden unless asked for.
	 */
	static void confirmImport(Component parent, List<DrynessTracker.ImportCandidate> candidates,
		List<String> skipped, Consumer<List<DrynessTracker.ImportCandidate>> onOk)
	{
		if (candidates.isEmpty())
		{
			JOptionPane.showMessageDialog(parent, "<html><body style='width:300px'>Nothing new to import. Counts may "
				+ "already have been added automatically. They come from the Loot Tracker, RuneLite's saved kill counts, "
				+ "collection log pages and kill-count messages: open a collection log page to pick up its count."
				+ "</body></html>", "Import", JOptionPane.INFORMATION_MESSAGE);
			return;
		}

		JPanel rows = new JPanel();
		rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
		List<JCheckBox> boxes = new ArrayList<>();
		List<Component> ownedParts = new ArrayList<>();
		for (ImportGroup group : ImportGroup.values())
		{
			List<Integer> members = new ArrayList<>();
			for (int i = 0; i < candidates.size(); i++)
			{
				if (ImportGroup.of(candidates.get(i)) == group)
				{
					members.add(i);
				}
			}
			if (members.isEmpty())
			{
				continue;
			}
			List<Component> parts = new ArrayList<>();
			parts.add(new JLabel(" "));
			parts.add(new JLabel("<html><b>" + group.title + " (" + members.size() + ")</b></html>"));
			parts.add(new JLabel("<html><body style='width:440px'><font color='gray'>" + group.help
				+ "</font></body></html>"));
			for (int i : members)
			{
				DrynessTracker.ImportCandidate c = candidates.get(i);
				JCheckBox box = new JCheckBox(c.getItem() + " · " + c.getLabel() + " · " + Format.rolls(c.getCount()),
					c.suggested());
				while (boxes.size() <= i)
				{
					boxes.add(null);
				}
				boxes.set(i, box);
				parts.add(box);
			}
			for (Component part : parts)
			{
				rows.add(part);
				if (group == ImportGroup.OWNED)
				{
					// Out of the way unless asked for
					part.setVisible(false);
					ownedParts.add(part);
				}
			}
		}
		if (!skipped.isEmpty())
		{
			rows.add(new JLabel(" "));
			rows.add(new JLabel("<html><body style='width:440px'><font color='gray'>Not tracked by this plugin, "
				+ "skipped: " + String.join(", ", skipped.subList(0, Math.min(skipped.size(), 15)))
				+ (skipped.size() > 15 ? " and " + (skipped.size() - 15) + " more" : "") + "</font></body></html>"));
		}

		JPanel content = new JPanel(new BorderLayout(0, 6));
		content.add(new JLabel("<html><body style='width:440px'>These are the kill counts and rolls found in the "
			+ "Loot Tracker, your collection log and kill-count messages. <b>Most players only need the first "
			+ "section: press Add ticked.</b> The Loot Tracker doesn't save kills that dropped nothing, so for "
			+ "monsters that can drop nothing its counts are a minimum.</body></html>"), BorderLayout.NORTH);
		JScrollPane scroll = new JScrollPane(rows);
		scroll.getVerticalScrollBar().setUnitIncrement(16);
		scroll.setPreferredSize(new Dimension(520, 380));
		content.add(scroll, BorderLayout.CENTER);
		JPanel all = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 4, 0));
		javax.swing.JButton tickNone = new javax.swing.JButton("Untick all");
		tickNone.addActionListener(e -> boxes.forEach(b -> b.setSelected(false)));
		all.add(tickNone);
		long owned = candidates.stream().filter(DrynessTracker.ImportCandidate::isAlreadyHave).count();
		if (owned > 0)
		{
			JCheckBox showOwned = new JCheckBox("Show " + Format.count(owned, "item") + " already in your log");
			showOwned.addActionListener(e ->
			{
				ownedParts.forEach(part -> part.setVisible(showOwned.isSelected()));
				rows.revalidate();
				rows.repaint();
			});
			all.add(showOwned);
		}
		content.add(all, BorderLayout.SOUTH);

		Object[] options = {"Add ticked", "Cancel"};
		int result = JOptionPane.showOptionDialog(parent, content, "Import earlier rolls",
			JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE, null, options, options[0]);
		if (result == 0)
		{
			List<DrynessTracker.ImportCandidate> chosen = new ArrayList<>();
			for (int i = 0; i < boxes.size(); i++)
			{
				if (boxes.get(i).isSelected())
				{
					chosen.add(candidates.get(i));
				}
			}
			onOk.accept(chosen);
		}
	}
}
