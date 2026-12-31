package com.asgardians;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.client.util.ImageUtil;

/** Battleships pictures: the game's hitsplats and ships, and the wooden hulls drawn over any shape of ship. */
final class BattleArt
{
	static final BufferedImage HIT = load("hit");
	static final BufferedImage MISS = load("miss");
	static final BufferedImage SUNK = load("sunk");
	static final BufferedImage CANNONBALL = load("cannonball");
	static final BufferedImage ENEMY_SHIP = load("enemy_ship");
	static final BufferedImage OUR_SHIP = load("our_ship");
	static final BufferedImage WRECK = load("wreck");
	static final BufferedImage BARREL = load("barrel");
	static final BufferedImage KIT = load("kit");
	static final BufferedImage SPYGLASS = load("spy");
	static final BufferedImage CHEST = load("chest");

	/** Pixels to a square, the same chunky size as the game's item icons (as on the website). */
	static final int PX = 16;
	/** Hulls are kept this much bigger, so they stay sharp at the board's odd sizes. */
	private static final int SCALE = 4;
	private static final int[][] SIDES = {{0, 1}, {1, 0}, {0, -1}, {-1, 0}};
	private static final Map<String, BufferedImage> HULLS = new HashMap<>();

	private BattleArt()
	{
	}

	private static BufferedImage load(String name)
	{
		return ImageUtil.loadImageResource(BattleArt.class, "battleships/" + name + ".png");
	}

	/** What a shot found or a team hid: "barrel" or "kit"; null for anything else. */
	static BufferedImage found(String kind)
	{
		return "barrel".equals(kind) ? BARREL : "kit".equals(kind) ? KIT : null;
	}

	/** The picture that goes with something the extras did, or null for the fog. */
	static BufferedImage of(BattleData.Extra extra)
	{
		switch (extra.getKind())
		{
			case "barrel":
			case "blocked":
			case "held":
				return BARREL;
			case "kit":
			case "repair":
				return KIT;
			case "glass":
				// A Spyglass from a pet has no tile.
				return extra.getTile() != null ? CHEST : SPYGLASS;
			case "spy":
				return SPYGLASS;
			default:
				return null;
		}
	}

	/** The fog bank over a board whose squares are {@code size} wide: a soft cloud, and a dashed line around its squares. */
	static void fog(Graphics2D graphics, List<BattleData.Cell> cells, int columns, int rows, int size)
	{
		if (cells == null || cells.isEmpty())
		{
			return;
		}
		// Drawn small and stretched, which blurs it.
		int s = 6;
		BufferedImage cloud = new BufferedImage(columns * s, rows * s, BufferedImage.TYPE_INT_ARGB);
		java.util.Random speckle = new java.util.Random(cells.get(0).hashCode());
		for (BattleData.Cell c : cells)
		{
			for (int i = 0; i < s * s; i++)
			{
				cloud.setRGB(c.getCol() * s + i % s, c.getRow() * s + i / s, (120 + speckle.nextInt(75)) << 24 | 0xE3ECF0);
			}
		}
		Graphics2D g = (Graphics2D) graphics.create();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(cloud, 0, 0, columns * size, rows * size, null);
		g.setColor(new Color(255, 255, 255, 220));
		g.setStroke(new java.awt.BasicStroke(1, java.awt.BasicStroke.CAP_BUTT, java.awt.BasicStroke.JOIN_MITER, 10, new float[]{4, 3}, 0));
		for (BattleData.Cell c : cells)
		{
			int x = c.getCol() * size;
			int y = c.getRow() * size;
			for (int[] side : SIDES)
			{
				if (!cells.contains(new BattleData.Cell(c.getRow() + side[0], c.getCol() + side[1])))
				{
					int left = side[1] > 0 ? x + size : x;
					int top = side[0] > 0 ? y + size : y;
					g.drawLine(left, top, side[1] != 0 ? left : x + size, side[0] != 0 ? top : y + size);
				}
			}
		}
		g.dispose();
	}

	/** A ship moved to the top left corner. */
	static List<BattleData.Cell> normalise(List<BattleData.Cell> cells)
	{
		int row = cells.stream().mapToInt(BattleData.Cell::getRow).min().orElse(0);
		int col = cells.stream().mapToInt(BattleData.Cell::getCol).min().orElse(0);
		List<BattleData.Cell> out = new ArrayList<>();
		for (BattleData.Cell c : cells)
		{
			out.add(new BattleData.Cell(c.getRow() - row, c.getCol() - col));
		}
		return out;
	}

	static int width(List<BattleData.Cell> cells)
	{
		return cells.stream().mapToInt(BattleData.Cell::getCol).max().orElse(0) + 1;
	}

	static int height(List<BattleData.Cell> cells)
	{
		return cells.stream().mapToInt(BattleData.Cell::getRow).max().orElse(0) + 1;
	}

	/** Paints a ship with its top left square at x, y. */
	static void ship(Graphics2D g, List<BattleData.Cell> cells, boolean sunk, double x, double y, double cell)
	{
		if (cells == null || cells.isEmpty())
		{
			return;
		}
		List<BattleData.Cell> own = normalise(cells);
		BufferedImage img = hull(own, sunk);
		Object before = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(img, (int) Math.round(x), (int) Math.round(y), (int) Math.round(width(own) * cell), (int) Math.round(height(own) * cell), null);
		if (before != null)
		{
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, before);
		}
	}

	private static synchronized BufferedImage hull(List<BattleData.Cell> cells, boolean sunk)
	{
		return HULLS.computeIfAbsent(cells + "|" + sunk, k -> draw(cells, sunk));
	}

	private static final class End
	{
		private final int row;
		private final int col;
		private final int dx;
		private final int dy;

		private End(int row, int col, int dx, int dy)
		{
			this.row = row;
			this.col = col;
			this.dx = dx;
			this.dy = dy;
		}
	}

	/** Planks along the hull, cannons on the open sides and a pointed bow at the last end. Same drawing as the website's hull.ts. */
	private static BufferedImage draw(List<BattleData.Cell> cells, boolean sunk)
	{
		Set<BattleData.Cell> has = new HashSet<>(cells);
		List<double[]> spine = new ArrayList<>();
		List<End> ends = new ArrayList<>();
		for (BattleData.Cell cell : cells)
		{
			int row = cell.getRow();
			int col = cell.getCol();
			double x = col + 0.5;
			double y = row + 0.5;
			boolean right = on(has, row, col + 1);
			boolean down = on(has, row + 1, col);
			if (right)
			{
				spine.add(new double[]{x, y, x + 1, y});
			}
			if (down)
			{
				spine.add(new double[]{x, y, x, y + 1});
			}
			if (right && down && on(has, row + 1, col + 1))
			{
				spine.add(new double[]{x, y, x + 1, y + 1});
				spine.add(new double[]{x + 1, y, x, y + 1});
			}
			if (cells.size() == 1)
			{
				spine.add(new double[]{x, y, x, y});
			}
			int[] near = null;
			int count = 0;
			for (int[] side : SIDES)
			{
				if (on(has, row + side[0], col + side[1]))
				{
					near = near == null ? side : near;
					count++;
				}
			}
			if (count == 1)
			{
				ends.add(new End(row, col, -near[1], -near[0]));
			}
		}
		End bow = ends.isEmpty() ? null : ends.get(ends.size() - 1);

		Set<Integer> guns = new HashSet<>();
		int w = width(cells) * PX;
		int h = height(cells) * PX;
		for (BattleData.Cell cell : cells)
		{
			for (int[] side : SIDES)
			{
				int dy = side[0];
				int dx = side[1];
				boolean end = ends.stream().anyMatch(e -> e.row == cell.getRow() && e.col == cell.getCol() && e.dx == dx && e.dy == dy);
				if (end || on(has, cell.getRow() + dy, cell.getCol() + dx))
				{
					continue;
				}
				for (int along : new int[]{-4, 3})
				{
					if (bow != null && cell.getCol() == bow.col && cell.getRow() == bow.row && along * (dx != 0 ? bow.dy : bow.dx) > 0)
					{
						continue;
					}
					for (int out = 6; out <= 7; out++)
					{
						int gx = (int) Math.floor((cell.getCol() + 0.5) * PX + dx * out + (dx > 0 ? -0.5 : 0));
						int gy = (int) Math.floor((cell.getRow() + 0.5) * PX + dy * out + (dy > 0 ? -0.5 : 0));
						for (int wide = 0; wide <= 1; wide++)
						{
							guns.add(dx != 0 ? (gy + along + wide) * w + gx : gy * w + gx + along + wide);
						}
					}
				}
			}
		}

		// Edge, rail, light plank, dark plank, seam, gun.
		int[] colours = sunk ? new int[]{0xFFD9483B, 0xFF2B3F46, 0xFF3A5059, 0xFF2D4149, 0xFF1D2E35, 0xFF24363D}
			: new int[]{0xFF1A0F08, 0xFF6E431F, 0xFFB98148, 0xFFA26D38, 0xFF7A4C25, 0xFF6D7376};
		BufferedImage img = new BufferedImage(w * SCALE, h * SCALE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		for (int y = 0; y < h; y++)
		{
			for (int x = 0; x < w; x++)
			{
				int colour;
				if (!inside(spine, bow, x, y, 0))
				{
					if (!guns.contains(y * w + x))
					{
						continue;
					}
					colour = colours[5];
				}
				else if (!inside(spine, bow, x, y, 1))
				{
					colour = colours[0];
				}
				else if (!inside(spine, bow, x, y, 2))
				{
					colour = colours[1];
				}
				else if (!inside(spine, bow, x, y, 3))
				{
					colour = colours[4];
				}
				else
				{
					int row = y / PX;
					int col = x / PX;
					boolean flat = on(has, row, col - 1) || on(has, row, col + 1);
					int plank = flat ? y % PX : x % PX;
					int along = flat ? x : y;
					int board = plank / 3;
					colour = plank % 3 == 1 || (along + board * 5) % 11 == 0 ? colours[4] : board % 2 == 1 ? colours[2] : colours[3];
				}
				g.setColor(new Color(colour));
				g.fillRect(x * SCALE, y * SCALE, SCALE, SCALE);
			}
		}
		g.dispose();
		return img;
	}

	private static boolean on(Set<BattleData.Cell> has, int row, int col)
	{
		return has.contains(new BattleData.Cell(row, col));
	}

	private static boolean inside(List<double[]> spine, End bow, int px, int py, int inset)
	{
		double x = px + 0.5;
		double y = py + 0.5;
		double half = 6.2 - inset;
		if (bow != null)
		{
			double a = x - (bow.col + 0.5) * PX;
			double b = y - (bow.row + 0.5) * PX;
			double along = a * bow.dx + b * bow.dy;
			double off = Math.abs(a * bow.dy - b * bow.dx);
			if (along > -4 && off < 8)
			{
				return along < 8 - inset && off <= half * (1 - Math.pow((along + 4) / (12.6 - inset), 1.9));
			}
		}
		for (double[] line : spine)
		{
			double x1 = line[0] * PX;
			double y1 = line[1] * PX;
			double dx = line[2] * PX - x1;
			double dy = line[3] * PX - y1;
			double length = dx * dx + dy * dy;
			double t = length > 0 ? Math.max(0, Math.min(1, ((x - x1) * dx + (y - y1) * dy) / length)) : 0;
			if (Math.max(Math.abs(x - x1 - t * dx), Math.abs(y - y1 - t * dy)) <= half)
			{
				return true;
			}
		}
		return false;
	}
}
