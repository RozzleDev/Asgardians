package com.asgardians;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.BackgroundComponent;

/**
 * Acts out each Battleships shot on screen: a cannonball flies in, then a splash, a hitsplat on the ship, or the ship
 * going down and leaving a wreck. One at a time, in the order they were fired.
 */
class BattleOverlay extends Overlay
{
	/** About as big as the game's collection log popup: the picture on the left, the words beside it. */
	static final int WIDTH = 240;
	private static final int SCENE_HEIGHT = 62;
	/** The picture is the part of a 320 by 140 scene around the ship, scaled to fit. */
	private static final double SCALE = SCENE_HEIGHT / 140.0;
	private static final int SCENE_LEFT = 128;
	private static final int SCENE_WIDTH = (int) Math.round(168 * SCALE);
	private static final int PAD = 4;
	private static final int GAP = 6;
	/** Popups waiting beyond this many skip the misses, then the oldest, so a busy minute doesn't play for ages. */
	static final int MAX_WAITING = 4;
	/** When the cannonball lands. */
	static final long LANDS = 900;

	private static final Color FOAM = new Color(0xDF, 0xE6, 0xF5);

	private final BooleanSupplier enabled;
	private final Supplier<Color> background;
	private final LongSupplier clock;
	private final Deque<BattleMessages.Popup> waiting = new ArrayDeque<>();
	private BattleMessages.Popup current;
	private long started;

	BattleOverlay(Plugin plugin, BooleanSupplier enabled, Supplier<Color> background, LongSupplier clock)
	{
		super(plugin);
		this.enabled = enabled;
		this.background = background;
		this.clock = clock;
		setPosition(OverlayPosition.TOP_CENTER);
	}

	static long duration(BattleMessages.Kind kind)
	{
		return kind == BattleMessages.Kind.SUNK ? 7500 : kind == BattleMessages.Kind.HIT || kind == BattleMessages.Kind.NEWS ? 5000 : 4000;
	}

	/** The first to go when there are too many. */
	private static boolean minor(BattleMessages.Popup popup)
	{
		return popup.getKind() == BattleMessages.Kind.MISS || popup.getKind() == BattleMessages.Kind.FOG;
	}

	/** When the words appear. Only a shot has a cannonball to wait for. */
	private static long lands(BattleMessages.Popup popup)
	{
		return popup.getKind() == BattleMessages.Kind.FOG || popup.getKind() == BattleMessages.Kind.NEWS ? 200 : LANDS;
	}

	synchronized void add(BattleMessages.Popup popup)
	{
		waiting.addLast(popup);
		while (waiting.size() > MAX_WAITING)
		{
			BattleMessages.Popup drop = waiting.stream().filter(BattleOverlay::minor).findFirst().orElse(waiting.peekFirst());
			waiting.remove(drop);
		}
	}

	synchronized void clear()
	{
		waiting.clear();
		current = null;
	}

	/** The popup playing now, moving on to the next when it's done; null when there's none. */
	synchronized BattleMessages.Popup playing()
	{
		long now = clock.getAsLong();
		if (current != null && now - started >= duration(current.getKind()))
		{
			current = null;
		}
		if (current == null && !waiting.isEmpty())
		{
			current = waiting.pollFirst();
			started = now;
		}
		return current;
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!enabled.getAsBoolean())
		{
			clear();
			return null;
		}
		BattleMessages.Popup popup = playing();
		return popup != null ? paint(graphics, popup, clock.getAsLong() - started, background.get()) : null;
	}

	/** RuneLite's own overlay colour, as see-through as the member's setting: 0 is solid, 100 leaves only the ships and words. */
	static Color background(Color runeLite, int transparency)
	{
		int alpha = (int) Math.round(255 * (1 - Math.max(0, Math.min(100, transparency)) / 100.0));
		return new Color(runeLite.getRed(), runeLite.getGreen(), runeLite.getBlue(), alpha);
	}

	/** Paints a popup as it looks {@code t} milliseconds in, and returns its size. */
	static Dimension paint(Graphics2D graphics, BattleMessages.Popup popup, long t, Color background)
	{
		Font titleFont = FontManager.getRunescapeBoldFont();
		Font lineFont = FontManager.getRunescapeFont();
		FontMetrics titles = graphics.getFontMetrics(titleFont);
		FontMetrics words = graphics.getFontMetrics(lineFont);
		int wordsX = PAD + SCENE_WIDTH + GAP;
		int wordsWidth = WIDTH - wordsX - PAD;
		List<String> lines = new ArrayList<>();
		for (String line : popup.getLines())
		{
			lines.addAll(wrap(line, words, wordsWidth));
		}
		int text = titles.getHeight() + lines.size() * words.getHeight();
		int height = PAD * 2 + Math.max(SCENE_HEIGHT, text);

		Graphics2D g = (Graphics2D) graphics.create();
		if (background.getAlpha() > 0)
		{
			new BackgroundComponent(background, new Rectangle(0, 0, WIDTH, height), true).render(g);
		}

		Graphics2D scene = (Graphics2D) g.create(PAD, (height - SCENE_HEIGHT) / 2, SCENE_WIDTH, SCENE_HEIGHT);
		scene.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		scene.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		scene.scale(SCALE, SCALE);
		scene.translate(-SCENE_LEFT, 0);
		scene(scene, popup, t, background.getAlpha() / 255f);
		scene.dispose();

		// The words wait for the cannonball, so they don't give the shot away.
		long lands = lands(popup);
		if (t >= lands)
		{
			g.setComposite(AlphaComposite.SrcOver.derive((float) ease((t - lands) / 250.0)));
			int y = (height - text) / 2 + titles.getAscent();
			centred(g, titleFont, popup.getTitle(), wordsX, wordsWidth, y, popup.getColour());
			y += titles.getDescent() + words.getAscent();
			for (String line : lines)
			{
				centred(g, lineFont, line, wordsX, wordsWidth, y, Color.WHITE);
				y += words.getHeight();
			}
		}
		g.dispose();
		return new Dimension(WIDTH, height);
	}

	private static void centred(Graphics2D g, Font font, String text, int left, int width, int y, Color colour)
	{
		g.setFont(font);
		int x = left + (width - g.getFontMetrics().stringWidth(text)) / 2;
		g.setColor(Color.BLACK);
		g.drawString(text, x + 1, y + 1);
		g.setColor(colour);
		g.drawString(text, x, y);
	}

	static List<String> wrap(String text, FontMetrics metrics, int width)
	{
		List<String> out = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" "))
		{
			if (line.length() > 0 && metrics.stringWidth(line + " " + word) > width)
			{
				out.add(line.toString());
				line.setLength(0);
			}
			line.append(line.length() > 0 ? " " : "").append(word);
		}
		out.add(line.toString());
		return out;
	}

	private static double clamp(double v)
	{
		return Math.max(0, Math.min(1, v));
	}

	private static double ease(double v)
	{
		double t = clamp(v);
		return 1 - (1 - t) * (1 - t);
	}

	private static void scene(Graphics2D graphics, BattleMessages.Popup popup, long t, float sea)
	{
		Graphics2D g = (Graphics2D) graphics.create();
		g.setComposite(AlphaComposite.SrcOver.derive(sea));
		g.setColor(new Color(0x5F, 0x6D, 0x97));
		g.fillRect(0, 0, 320, 140);
		g.setColor(new Color(0x56, 0x63, 0x8C));
		g.fillRect(0, 0, 320, 38);
		ripples(g, 22, new Color(0x76, 0x83, 0xAC));
		ripples(g, 58, new Color(0x76, 0x83, 0xAC));
		ripples(g, 92, new Color(0x87, 0x94, 0xBB));
		ripples(g, 132, new Color(0x87, 0x94, 0xBB));
		g.setComposite(AlphaComposite.SrcOver);

		if (popup.getKind() == BattleMessages.Kind.FOG)
		{
			g.setColor(new Color(0xE3, 0xEC, 0xF0, 90));
			for (int i = 0; i < 9; i++)
			{
				g.fill(new Ellipse2D.Double(100 + i * 37 % 170 + t / 90.0, 30 + i * 53 % 70, 96, 38));
			}
			g.dispose();
			return;
		}
		if (popup.getKind() == BattleMessages.Kind.NEWS)
		{
			// It bobs up out of the sea and stays there.
			picture(g, popup.getPicture(), 212 - 40.0 * popup.getPicture().getWidth() / popup.getPicture().getHeight(),
				30 + 110 * (1 - ease(t / 500.0)) + 3 * Math.sin(t / 400.0), 80);
			g.dispose();
			return;
		}
		boolean landed = t >= LANDS;
		if (popup.getKind() == BattleMessages.Kind.MISS)
		{
			if (landed)
			{
				splash(g, t - LANDS);
				splat(g, BattleArt.MISS, 212, 70, "0", t - LANDS, 1);
			}
		}
		else
		{
			Graphics2D water = (Graphics2D) g.create(0, 0, 320, 128);
			boolean sunk = popup.getKind() == BattleMessages.Kind.SUNK;
			double down = sunk ? clamp((t - 1700) / 2400.0) : 0;
			if (down < 1)
			{
				Graphics2D ship = (Graphics2D) water.create();
				if (landed && t < LANDS + 500 && ((t - LANDS) / 100) % 2 == 0)
				{
					ship.translate(3, -2);
				}
				ship.translate(8 * down, 150 * down * down);
				ship.rotate(Math.toRadians(24 * Math.sqrt(down) * down), 212, 120);
				picture(ship, popup.isEnemy() ? BattleArt.ENEMY_SHIP : BattleArt.OUR_SHIP, popup.isEnemy() ? 142 : 150, 6, 124);
				ship.dispose();
			}
			if (sunk && t > 3900)
			{
				picture(water, BattleArt.WRECK, 172, 26 + 112 * (1 - ease((t - 3900) / 1100.0)), 112);
			}
			water.dispose();
			foam(g);
			double shown = sunk ? 1 - clamp((t - 2400) / 300.0) : 1;
			if (landed && shown > 0)
			{
				splat(g, BattleArt.HIT, 212, 82, "1", t - LANDS, shown);
			}
		}
		if (!landed)
		{
			double p = t / (double) LANDS;
			double y = p < 0.45 ? -52 * ease(p / 0.45) : -52 * (1 - Math.pow((p - 0.45) / 0.55, 2));
			picture(g, BattleArt.CANNONBALL, 203 - 100 * (1 - p), (popup.getKind() == BattleMessages.Kind.MISS ? 69 : 73) + y, 18);
		}
		g.dispose();
	}

	private static void ripples(Graphics2D g, int y, Color colour)
	{
		g.setColor(colour);
		for (int i = 0; i < 9; i++)
		{
			g.fillRect((i * 41 + y * 7) % 320, y - 1, 10 + i % 3 * 6, 2);
		}
	}

	private static void foam(Graphics2D g)
	{
		Path2D line = new Path2D.Double();
		line.moveTo(148, 128);
		for (int x = 148, up = -7; x < 268; x += 24, up = -up)
		{
			line.quadTo(x + 12, 128 + up, x + 24, 128);
		}
		g.setColor(new Color(FOAM.getRed(), FOAM.getGreen(), FOAM.getBlue(), 190));
		g.setStroke(new BasicStroke(3));
		g.draw(line);
	}

	/** Rings spreading over the water and a column of spray. */
	private static void splash(Graphics2D g, long t)
	{
		double ring = t % 1300 / 1300.0;
		if (t < 3900)
		{
			double s = 0.2 + 1.15 * ease(ring);
			g.setColor(new Color(FOAM.getRed(), FOAM.getGreen(), FOAM.getBlue(), (int) (255 * (1 - ring))));
			g.setStroke(new BasicStroke(3));
			g.draw(new Ellipse2D.Double(212 - 54 * s, 92 - 15 * s, 108 * s, 30 * s));
		}
		double tall = t < 350 ? 1.25 * ease(t / 350.0) : 1.25 - 0.25 * ease((t - 350) / 650.0);
		Path2D spray = new Path2D.Double();
		spray.moveTo(190, 94);
		spray.quadTo(193, 68, 200, 56);
		spray.quadTo(203, 70, 207, 46);
		spray.quadTo(213, 68, 217, 52);
		spray.quadTo(223, 70, 226, 94);
		spray.closePath();
		AffineTransform rise = AffineTransform.getTranslateInstance(0, 94);
		rise.scale(1, Math.max(0.01, tall));
		rise.translate(0, -94);
		g.setColor(new Color(FOAM.getRed(), FOAM.getGreen(), FOAM.getBlue(), 230));
		g.fill(rise.createTransformedShape(spray));
	}

	/** A hitsplat with its number, as it appears over anything hit in the game; it pops in slightly too big. */
	private static void splat(Graphics2D graphics, BufferedImage image, int x, int y, String number, long t, double shown)
	{
		double p = clamp(t / 400.0) - 1;
		double s = 1 + 2.7 * p * p * p + 1.7 * p * p;
		if (s <= 0)
		{
			return;
		}
		Graphics2D g = (Graphics2D) graphics.create();
		g.setComposite(AlphaComposite.SrcOver.derive((float) shown));
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
		g.translate(x, y);
		g.scale(s, s);
		g.drawImage(image, -27, -26, 54, 52, null);
		g.setFont(FontManager.getRunescapeSmallFont().deriveFont(32f));
		int w = g.getFontMetrics().stringWidth(number);
		g.setColor(Color.BLACK);
		g.drawString(number, -w / 2 + 2, 13);
		g.setColor(Color.WHITE);
		g.drawString(number, -w / 2, 11);
		g.dispose();
	}

	private static void picture(Graphics2D g, BufferedImage image, double x, double y, double height)
	{
		AffineTransform at = AffineTransform.getTranslateInstance(x, y);
		at.scale(height / image.getHeight(), height / image.getHeight());
		g.drawImage(image, at, null);
	}
}
