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

	/**
	 * Shows what an import would add, one checkbox per item and activity. Items the player already has are
	 * unticked, because the rolls since their last drop are unknown.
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
		for (DrynessTracker.ImportCandidate c : candidates)
		{
			String text = c.getItem() + " · " + c.getLabel() + " · " + Format.rolls(c.getCount())
				+ (c.isAlreadyHave() ? " (you already have it)" : "")
				+ (c.isNotSeenInLog() ? " (open its collection log page first: it isn't known if you have it)" : "")
				+ (c.isTypicalRate() ? " (estimated: the chance for past rolls isn't known)" : "")
				+ (c.isRemovedBefore() ? " (you removed these before)" : "");
			JCheckBox box = new JCheckBox(text, c.suggested());
			boxes.add(box);
			rows.add(box);
			// Items you already have only add to lifetime totals: out of the way unless asked for
			box.setVisible(!c.isAlreadyHave());
		}
		long owned = candidates.stream().filter(DrynessTracker.ImportCandidate::isAlreadyHave).count();
		if (!skipped.isEmpty())
		{
			rows.add(new JLabel(" "));
			rows.add(new JLabel("Not tracked, skipped: " + String.join(", ", skipped.subList(0,
				Math.min(skipped.size(), 15))) + (skipped.size() > 15 ? " and " + (skipped.size() - 15) + " more" : "")));
		}

		JPanel content = new JPanel(new BorderLayout(0, 6));
		content.add(new JLabel("<html><body style='width:420px'>Ticked lines are added as earlier rolls (counts from "
			+ "the Loot Tracker, the collection log and kill-count messages). Items you already have are unticked: "
			+ "ticking them adds the count to their lifetime total only, because the rolls since your last drop are "
			+ "unknown. Items whose collection log page you haven't opened are unticked too. RuneLite's Loot Tracker doesn't save kills that dropped nothing, so "
			+ "for monsters that can drop nothing (e.g. jellies) its counts are a minimum.</body></html>"),
			BorderLayout.NORTH);
		JScrollPane scroll = new JScrollPane(rows);
		scroll.setPreferredSize(new Dimension(520, 360));
		content.add(scroll, BorderLayout.CENTER);
		JPanel all = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 4, 0));
		javax.swing.JButton tickAll = new javax.swing.JButton("Tick all shown");
		tickAll.addActionListener(e -> boxes.forEach(b -> b.setSelected(b.isVisible() || b.isSelected())));
		javax.swing.JButton tickNone = new javax.swing.JButton("Tick none");
		tickNone.addActionListener(e -> boxes.forEach(b -> b.setSelected(false)));
		all.add(tickAll);
		all.add(tickNone);
		if (owned > 0)
		{
			JCheckBox showOwned = new JCheckBox("Show " + Format.count(owned, "line") + " for items you already have");
			showOwned.addActionListener(e ->
			{
				for (int i = 0; i < boxes.size(); i++)
				{
					if (candidates.get(i).isAlreadyHave())
					{
						boxes.get(i).setVisible(showOwned.isSelected());
					}
				}
				rows.revalidate();
				rows.repaint();
			});
			all.add(showOwned);
		}
		content.add(all, BorderLayout.SOUTH);

		int result = JOptionPane.showConfirmDialog(parent, content, "Import earlier rolls",
			JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
		if (result == JOptionPane.OK_OPTION)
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
