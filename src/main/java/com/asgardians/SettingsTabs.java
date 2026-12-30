package com.asgardians;

import static com.asgardians.PanelParts.Card;
import static com.asgardians.PanelParts.QUIET;
import static com.asgardians.PanelParts.TEXT;
import static com.asgardians.PanelParts.addCard;
import static com.asgardians.PanelParts.small;
import java.awt.BorderLayout;
import java.util.List;
import javax.swing.Box;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import lombok.Value;

/**
 * The settings page behind the header's cog: the plugin's on/off settings as switches, grouped as in RuneLite's plugin
 * settings, which they change. The API address stays in RuneLite's settings only. Swing thread.
 */
final class SettingsTabs
{
	@Value
	static class Setting
	{
		String key;
		String name;
		boolean byDefault;
		/** Above -1: a 0-100% slider with this default, rather than a switch. */
		int slider;
		/** What the slider shows at 0%. */
		String zero;

		Setting(String key, String name, boolean byDefault)
		{
			this(key, name, byDefault, -1, null);
		}

		Setting(String key, String name, boolean byDefault, int slider, String zero)
		{
			this.key = key;
			this.name = name;
			this.byDefault = byDefault;
			this.slider = slider;
			this.zero = zero;
		}

		/** A volume slider, 0-100%. 0 is silent. */
		static Setting volume(String key, String name, int byDefault)
		{
			return new Setting(key, name, false, byDefault, "Off");
		}

		/** The screenshot size slider, 0-100% of the screen. 0 is automatic (fit 1920x1080). */
		static Setting scale(String key, String name)
		{
			return new Setting(key, name, false, 0, "Auto");
		}

		boolean isSlider()
		{
			return slider >= 0;
		}
	}

	@Value
	static class Group
	{
		String title;
		List<Setting> settings;
		/** A line under the heading, or null. */
		String note;
	}

	/** Same keys, names and defaults as {@link AsgardiansConfig}. */
	static final List<Group> GROUPS = List.of(
		new Group("Sharing", List.of(
			new Setting("shareData", "Share my data with Asgardians", false),
			new Setting("shareActivity", "Share my activity", true),
			new Setting("shareLocation", "Share my location on the map", true),
			new Setting("shareDeaths", "Share my deaths", true),
			new Setting("uploadScreenshots", "Upload screenshots", true),
			new Setting("saveScreenshots", "Save screenshots locally", true),
			Setting.scale("screenshotScale", "Screenshot size")), null),
		new Group("Events and news", List.of(
			new Setting("eventMessages", "Event messages in chat", true),
			new Setting(BoardWindow.ON_TOP_KEY, "Pop-out board stays on top", false),
			new Setting("tileSound", "Ding when my team completes a tile", true),
			new Setting("tileSoundOnlyMine", "Only ding for my own tiles", false),
			Setting.volume("tileVolume", "Tile ding volume", 75),
			new Setting("tileFireworks", "Fireworks for my team's tiles", true),
			new Setting("motdAtLogin", "Message of the day at login", true),
			new Setting("pbRankMessages", "Clan rank for new PBs", true),
			new Setting("newsMessages", "Announcements in chat", true),
			new Setting("teamBadges", "Event badges in clan chat", true),
			new Setting("showCodeword", "Show event codeword", true),
			new Setting("codewordDetailed", "Detailed codeword box", false)), null),
		new Group("LFG and party", List.of(
			new Setting("groupAlerts", "New groups in chat", true),
			new Setting("groupOverlay", "New groups on screen", false),
			new Setting("groupParty", "Join a group's RuneLite party", true),
			new Setting("readyChecks", "Party ready checks", true),
			Setting.volume("readyCheckVolume", "Ready check bell volume", 75)),
			"Want new groups on screen too? Turn on \"New groups on screen\". It's off to start with."),
		new Group("World map", List.of(
			new Setting("showClanMap", "Show clanmates on the map", true),
			new Setting("mapOnlyMyWorld", "Only clanmates on my world", true)),
			"Clanmates who share their location show on your world map."),
		new Group("Handeggs", List.of(
			new Setting("eggMessages", "Egg messages in chat", true),
			new Setting("eggSound", "Sound when egged", true),
			Setting.volume("eggVolume", "Egg sound volume", 75)), null));

	private SettingsTabs()
	{
	}

	/** A setting's value: what's saved, else its default. */
	static boolean value(AsgardiansPanel.Settings settings, Setting s)
	{
		String saved = settings.get(s.getKey());
		return saved == null ? s.isByDefault() : Boolean.parseBoolean(saved.trim());
	}

	/** A slider setting's value, 0-100: what's saved, else its default. */
	static int percent(AsgardiansPanel.Settings settings, Setting s)
	{
		String saved = settings.get(s.getKey());
		try
		{
			return saved == null ? s.getSlider() : Math.max(0, Math.min(100, Integer.parseInt(saved.trim())));
		}
		catch (NumberFormatException e)
		{
			return s.getSlider();
		}
	}

	/** The name and its % on top, a slider underneath. Saved when the member lets go. */
	private static Card slider(AsgardiansPanel.Settings settings, Setting s)
	{
		int value = percent(settings, s);
		Card card = new Card(null);
		card.setBorder(new EmptyBorder(6, 8, 6, 8));
		javax.swing.JLabel shown = PanelParts.plain(value == 0 ? s.getZero() : value + "%", QUIET);
		JPanel top = new JPanel(new BorderLayout(6, 0));
		top.setOpaque(false);
		top.add(PanelParts.cut(s.getName(), TEXT), BorderLayout.CENTER);
		top.add(shown, BorderLayout.EAST);
		card.addWide(top);
		javax.swing.JSlider bar = new javax.swing.JSlider(0, 100, value);
		bar.setOpaque(false);
		bar.setFocusable(false);
		bar.addChangeListener(e ->
		{
			int v = bar.getValue();
			shown.setText(v == 0 ? s.getZero() : v + "%");
			if (!bar.getValueIsAdjusting())
			{
				settings.set(s.getKey(), String.valueOf(v));
			}
		});
		card.addWide(bar);
		return card;
	}

	static void draw(JPanel column, AsgardiansPanel.Settings settings, Runnable redraw)
	{
		column.removeAll();
		boolean first = true;
		for (Group group : GROUPS)
		{
			if (!first)
			{
				column.add(Box.createVerticalStrut(PanelParts.GAP + 2));
			}
			first = false;
			javax.swing.JLabel heading = PanelParts.section(group.getTitle());
			heading.setAlignmentX(JPanel.LEFT_ALIGNMENT);
			column.add(heading);
			if (group.getNote() != null)
			{
				javax.swing.JLabel note = small(group.getNote(), QUIET);
				note.setAlignmentX(JPanel.LEFT_ALIGNMENT);
				column.add(note);
			}
			for (Setting s : group.getSettings())
			{
				if (s.isSlider())
				{
					column.add(Box.createVerticalStrut(4));
					Card card = slider(settings, s);
					card.setAlignmentX(JPanel.LEFT_ALIGNMENT);
					column.add(card);
					continue;
				}
				boolean on = value(settings, s);
				Card card = new Card(null);
				card.setBorder(new EmptyBorder(6, 8, 6, 8));
				JPanel row = new JPanel(new BorderLayout(6, 0));
				row.setOpaque(false);
				row.add(PanelParts.cut(s.getName(), TEXT), BorderLayout.CENTER);
				row.add(PanelParts.toggle(on, () ->
				{
					settings.set(s.getKey(), String.valueOf(!on));
					redraw.run();
				}), BorderLayout.EAST);
				card.addWide(row);
				column.add(Box.createVerticalStrut(4));
				card.setAlignmentX(JPanel.LEFT_ALIGNMENT);
				column.add(card);
			}
		}
		Card note = new Card(null);
		note.add(small("These are the plugin's settings in RuneLite too, where each one says more about what it does.", QUIET));
		addCard(column, note);
	}
}
