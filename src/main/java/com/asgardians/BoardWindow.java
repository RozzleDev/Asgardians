package com.asgardians;

import static com.asgardians.PanelParts.QUIET;
import static com.asgardians.PanelParts.TEXT;
import static com.asgardians.PanelParts.addCard;
import static com.asgardians.PanelParts.small;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.IntUnaryOperator;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;

/**
 * The board in a window of its own, as big as the member likes. The side panel redraws it whenever it redraws its own
 * board, so it keeps up by itself. It remembers its size, place and whether it stays on top. Swing thread.
 */
final class BoardWindow
{
	private static final String BOUNDS_KEY = "boardWindow";
	/** Also in the plugin's settings: {@link AsgardiansConfig#boardWindowOnTop}. */
	static final String ON_TOP_KEY = "boardWindowOnTop";
	private static final int SIDE = 225;
	private static final int GAP = 12;
	private static final Dimension SIZE = new Dimension(1280, 600);

	private final JFrame frame = new JFrame("Asgardians board");
	private final JPanel body = new JPanel(new BorderLayout());
	private final AsgardiansPanel.Settings settings;

	BoardWindow(AsgardiansPanel.Settings settings, Runnable closed)
	{
		this.settings = settings;
		body.setBackground(PanelParts.BACKGROUND);
		body.setBorder(new EmptyBorder(GAP, GAP, GAP, GAP));
		frame.setContentPane(body);
		frame.setIconImage(AsgIcon.create(32));
		frame.setMinimumSize(new Dimension(480, 320));
		frame.setAlwaysOnTop(onTop());
		frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
		Rectangle saved = bounds(settings.get(BOUNDS_KEY));
		if (saved != null && onScreen(saved))
		{
			frame.setBounds(saved);
		}
		else
		{
			frame.setSize(SIZE);
			frame.setLocationRelativeTo(null);
		}
		frame.addWindowListener(new WindowAdapter()
		{
			@Override
			public void windowClosing(WindowEvent e)
			{
				save();
				closed.run();
			}
		});
	}

	/** Brings the window to the front. Only when the member asks: a redraw never takes the keyboard from the game. */
	void open()
	{
		frame.setExtendedState(frame.getExtendedState() & ~java.awt.Frame.ICONIFIED);
		frame.setVisible(true);
		frame.toFront();
	}

	void close()
	{
		save();
		frame.dispose();
	}

	void show(String title, JComponent page)
	{
		frame.setTitle(title);
		body.removeAll();
		body.add(page);
		body.revalidate();
		body.repaint();
	}

	/** Off until the member turns it on, like other Plugin Hub pop-outs. */
	boolean onTop()
	{
		return "true".equals(settings.get(ON_TOP_KEY));
	}

	void toggleOnTop()
	{
		settings.set(ON_TOP_KEY, String.valueOf(!onTop()));
		applyOnTop();
	}

	/** Follows the setting, which can also be changed in the plugin's settings while the window is open. */
	void applyOnTop()
	{
		frame.setAlwaysOnTop(onTop());
	}

	boolean isOnTop()
	{
		return frame.isAlwaysOnTop();
	}

	private void save()
	{
		if ((frame.getExtendedState() & java.awt.Frame.MAXIMIZED_BOTH) == 0)
		{
			Rectangle r = frame.getBounds();
			settings.set(BOUNDS_KEY, r.x + "," + r.y + "," + r.width + "," + r.height);
		}
	}

	/** "x,y,width,height", or null when it isn't that. */
	static Rectangle bounds(String saved)
	{
		if (saved == null || !saved.matches("-?\\d{1,6},-?\\d{1,6},\\d{1,6},\\d{1,6}"))
		{
			return null;
		}
		String[] n = saved.split(",");
		return new Rectangle(Integer.parseInt(n[0]), Integer.parseInt(n[1]), Integer.parseInt(n[2]), Integer.parseInt(n[3]));
	}

	/** Whether enough of the window's top would show to grab it: the screen it was on may be gone. */
	private static boolean onScreen(Rectangle r)
	{
		Rectangle bar = new Rectangle(r.x, r.y, r.width, 30);
		for (GraphicsDevice screen : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices())
		{
			Rectangle seen = screen.getDefaultConfiguration().getBounds().intersection(bar);
			if (seen.width >= 100 && seen.height >= 20)
			{
				return true;
			}
		}
		return false;
	}

	// ---- what it shows ----

	/** The boards filling the window, with a column as wide as the side panel beside them. */
	static JPanel page(JComponent boards, JPanel side)
	{
		JPanel page = new JPanel(new BorderLayout(GAP, 0));
		page.setOpaque(false);
		page.add(boards, BorderLayout.CENTER);
		JPanel holder = new JPanel(new BorderLayout());
		holder.setOpaque(false);
		holder.add(side, BorderLayout.NORTH);
		holder.setPreferredSize(new Dimension(SIDE, 10));
		page.add(holder, BorderLayout.EAST);
		return page;
	}

	static JPanel message(String text)
	{
		JPanel column = PanelParts.column();
		addCard(column, small(text, QUIET));
		return column;
	}

	/** Both waters side by side. {@code team} and {@code square} are what's picked here; {@code pick} is told of a click. */
	static JPanel battle(BattleTabs.Input in, BattleTabs.Ui ui, Integer team, BattleData.Cell square, BattleTabs.Actions actions,
		BiConsumer<Integer, BattleData.Cell> pick, JComponent controls)
	{
		BattleData.View view = in.getView();
		if (view == null || ClanView.orEmpty(view.getTeams()).size() != 2)
		{
			return message(in.getError() != null ? in.getError() : view == null ? "Loading the battle…" : "The two teams haven't been picked yet.");
		}
		boolean member = view.getMe() != null;
		boolean aiming = BattleTabs.aimed(view, ui) != null;
		List<BattleData.Team> teams = new java.util.ArrayList<>(view.ordered());
		if (member)
		{
			// The enemy's waters first, where the shots go. The panel lists the member's own team first.
			java.util.Collections.reverse(teams);
		}
		JPanel side = PanelParts.column();
		addCard(side, controls);
		addCard(side, BattleTabs.score(view, view.ordered(), in));
		if (in.getError() != null)
		{
			addCard(side, small(in.getError(), PanelParts.BAD));
		}
		if (member && view.isLive() && !view.toAim().isEmpty())
		{
			addCard(side, BattleTabs.aimCard(view, ui, in, actions));
		}
		JComponent extras = BattleTabs.extrasCard(view, in);
		if (extras != null)
		{
			addCard(side, extras);
		}

		JPanel boards = new JPanel(new java.awt.GridLayout(1, 0, GAP, 0));
		boards.setOpaque(false);
		BattleData.Board looked = null;
		for (BattleData.Team owner : teams)
		{
			BattleData.Board board = view.board(owner.getId());
			boolean enemy = !member || view.getMe().getTeamId() != owner.getId();
			if (board == null || (view.isPlacing() && ClanView.orEmpty(board.getShips()).isEmpty()))
			{
				continue;
			}
			boolean target = aiming && enemy;
			BattleData.Cell shown = target ? ui.getSquare() : !aiming && team != null && team == owner.getId() ? square : null;
			if (shown != null)
			{
				looked = board;
			}
			JPanel half = new JPanel(new BorderLayout(0, 6));
			half.setOpaque(false);
			half.add(PanelParts.bold(owner.getName() + "'s waters", BattleMessages.colour(owner, TEXT)), BorderLayout.NORTH);
			half.add(fitted(new BattleTabs.BoardView(view, board, owner, shown, target, view.isPlacing() || (aiming && !enemy) ? null : cell ->
			{
				if (target)
				{
					actions.square(cell);
				}
				else
				{
					pick.accept(owner.getId(), cell);
				}
			}), width -> BattleTabs.BoardView.heightFor(view, width)), BorderLayout.CENTER);
			boards.add(half);
		}
		if (boards.getComponentCount() == 0)
		{
			boards.add(message("The boards open when the battle starts."));
		}
		if (looked != null)
		{
			addCard(side, BattleTabs.squareCard(looked, aiming ? ui.getSquare() : square, in, aiming ? null : actions));
		}
		else if (!aiming && !view.isPlacing())
		{
			addCard(side, small("Click a square to see its tile.", QUIET));
		}
		return page(boards, side);
	}

	/** Holds one board as big as fits, keeping its shape. {@code height} gives how tall it is for a width. */
	static JPanel fitted(JComponent board, IntUnaryOperator height)
	{
		JPanel holder = new JPanel(new LayoutManager()
		{
			@Override
			public void layoutContainer(Container parent)
			{
				Insets in = parent.getInsets();
				int room = parent.getHeight() - in.top - in.bottom;
				int all = parent.getWidth() - in.left - in.right;
				int w = all;
				while (w > 40 && height.applyAsInt(w) > room)
				{
					w--;
				}
				board.setBounds(in.left + (all - w) / 2, in.top, w, height.applyAsInt(w));
			}

			@Override
			public Dimension preferredLayoutSize(Container parent)
			{
				return new Dimension(400, height.applyAsInt(400));
			}

			@Override
			public Dimension minimumLayoutSize(Container parent)
			{
				return new Dimension(100, 100);
			}

			@Override
			public void addLayoutComponent(String name, Component c)
			{
			}

			@Override
			public void removeLayoutComponent(Component c)
			{
			}
		});
		holder.setOpaque(false);
		holder.add(board);
		return holder;
	}
}
