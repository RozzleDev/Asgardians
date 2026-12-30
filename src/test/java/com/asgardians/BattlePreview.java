package com.asgardians;

import com.google.gson.Gson;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;

/**
 * Draws the Battleships popups and side panel to pictures without RuneLite, from what a (local) website answered:
 * {@code <folder> <name>} reads name-events.json, name-view.json and name-feed.json there and writes the pictures beside them.
 */
public class BattlePreview
{
	private static final Gson GSON = new Gson();

	public static void main(String[] args) throws Exception
	{
		File dir = new File(args[0]);
		File icons = new File(dir, "icons");
		icons.mkdirs();
		for (int i = 1; i < args.length; i++)
		{
			String name = args[i];
			BattleData.View view = read(dir, name + "-view.json", BattleData.View.class);
			popups(dir, name, view, read(dir, name + "-feed.json", BattleData.Feed.class));
			for (BattleData.Board b : view.getBoards())
			{
				for (BattleData.Tile t : ClanView.orEmpty(b.getTiles()))
				{
					icon(icons, t.getItemId());
				}
			}
			ClanData.EventList events = read(dir, name + "-events.json", ClanData.EventList.class);
			SwingUtilities.invokeAndWait(() ->
			{
				try
				{
					panel(dir, name, view, events, icons);
				}
				catch (RuntimeException e)
				{
					// The open window would otherwise keep the program running.
					e.printStackTrace();
					System.exit(1);
				}
			});
		}
		System.exit(0);
	}

	private static <T> T read(File dir, String file, Class<T> type) throws IOException
	{
		return GSON.fromJson(new String(Files.readAllBytes(new File(dir, file).toPath()), StandardCharsets.UTF_8), type);
	}

	/** Every shot's popup, at a few moments from the cannonball flying to the end. */
	private static void popups(File dir, String name, BattleData.View view, BattleData.Feed feed) throws IOException
	{
		if (view.getMe() == null || feed.getShots().isEmpty())
		{
			return;
		}
		int team = view.getMe().getTeamId();
		int[] times = {500, 1150, 2100, 3200, 4800, 6500};
		BufferedImage img = new BufferedImage(times.length * 260, feed.getShots().size() * 190, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setColor(new Color(0x4A, 0x5A, 0x30));
		g.fillRect(0, 0, img.getWidth(), img.getHeight());
		for (int row = 0; row < feed.getShots().size(); row++)
		{
			BattleData.FeedShot shot = feed.getShots().get(row);
			int left = BattleMessages.left(view, feed.getShots(), shot);
			System.out.println(BattleMessages.line(shot, team, view.getMe().getRsn(), left));
			BattleMessages.Popup popup = BattleMessages.popup(shot, team, view.getMe().getRsn(), left);
			for (int col = 0; col < times.length; col++)
			{
				if (times[col] < BattleOverlay.duration(popup.getKind()))
				{
					BattleOverlay.paint((Graphics2D) g.create(col * 260 + 6, row * 190 + 6, 250, 184), popup, times[col]);
				}
			}
		}
		g.dispose();
		ImageIO.write(img, "png", new File(dir, name + "-popups.png"));
	}

	private static void icon(File icons, Integer id) throws IOException
	{
		File file = new File(icons, id + ".png");
		if (id != null && !file.exists())
		{
			BufferedImage img = ImageIO.read(new URL("https://static.runelite.net/cache/item/icon/" + id + ".png"));
			ImageIO.write(img, "png", file);
		}
	}

	private static void panel(File dir, String name, BattleData.View view, ClanData.EventList events, File icons)
	{
		PanelParts.setItemIcons((id, done) ->
		{
			try
			{
				done.accept(ImageIO.read(new File(icons, id + ".png")));
			}
			catch (IOException e)
			{
				System.out.println("No icon for " + id);
			}
		});
		AsgardiansPanel panel = PanelPreview.panel();
		JFrame frame = new JFrame();
		frame.setUndecorated(true);
		frame.add(panel);
		frame.setSize(242, 760);
		frame.setVisible(true);
		List<ClanView.EventView> views = new java.util.ArrayList<>();
		for (ClanData.Event e : events.getEvents())
		{
			views.add(new ClanView.EventView(e, null, List.of(), null));
		}
		Instant now = Instant.now();
		panel.updateClan(new ClanTabs.Input(new ClanView(views, List.of(), now, null), Map.of(), 0, null, ZoneId.of("Europe/London"), now,
			"http://localhost:3041", Map.of(), Set.of(), Set.of(), Map.of()));
		panel.show(AsgardiansPanel.HOME);
		PanelPreview.save(frame, panel, new File(dir, name + "-home.png"));
		panel.show(AsgardiansPanel.BINGO);
		panel.updateBattle("event-2", view, null);
		PanelPreview.save(frame, panel, new File(dir, name + "-enemy.png"));
		for (String tab : new String[]{"Ours", "Ships", "Log"})
		{
			click(panel, tab);
			PanelPreview.save(frame, panel, new File(dir, name + "-" + tab.toLowerCase() + ".png"));
		}
		frame.dispose();
	}

	/** Presses the tab with this label. */
	private static boolean click(Container c, String label)
	{
		for (Component child : c.getComponents())
		{
			boolean match = child instanceof javax.swing.JLabel && label.equals(((javax.swing.JLabel) child).getText())
				|| child instanceof javax.swing.AbstractButton && label.equals(((javax.swing.AbstractButton) child).getText());
			if (match)
			{
				Component target = child;
				while (target != null && target.getMouseListeners().length == 0)
				{
					target = target.getParent();
				}
				if (target != null)
				{
					Dimension size = target.getSize();
					for (int id : new int[]{java.awt.event.MouseEvent.MOUSE_PRESSED, java.awt.event.MouseEvent.MOUSE_RELEASED, java.awt.event.MouseEvent.MOUSE_CLICKED})
					{
						target.dispatchEvent(new java.awt.event.MouseEvent(target, id, 0, java.awt.event.InputEvent.BUTTON1_DOWN_MASK, size.width / 2,
							size.height / 2, 1, false, java.awt.event.MouseEvent.BUTTON1));
					}
					return true;
				}
			}
			if (child instanceof Container && click((Container) child, label))
			{
				return true;
			}
		}
		return false;
	}
}
