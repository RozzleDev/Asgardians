package com.asgardians;

import static com.asgardians.PanelParts.Card;
import static com.asgardians.PanelParts.GOOD;
import static com.asgardians.PanelParts.HIGHLIGHT;
import static com.asgardians.PanelParts.QUIET;
import static com.asgardians.PanelParts.TEXT;
import static com.asgardians.PanelParts.addCard;
import static com.asgardians.PanelParts.button;
import static com.asgardians.PanelParts.plain;
import static com.asgardians.PanelParts.small;
import static com.asgardians.PanelParts.spread;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;

/** The LFG tab's planned groups: the member's own, then everyone else's, soonest first. Swing thread only. */
final class UpcomingCards
{
	private UpcomingCards()
	{
	}

	static void draw(JPanel column, GroupTabs.Input in, GroupTabs.Actions actions)
	{
		Instant now = in.now();
		List<ClanData.Group> mine = Upcoming.mine(in.getGroups(), in.getMe());
		List<ClanData.Group> others = Upcoming.sorted(in.getGroups());
		others.removeIf(g -> g.has(in.getMe()));
		if (!mine.isEmpty())
		{
			addCard(column, PanelParts.section(mine.size() == 1 ? "Your upcoming group" : "Your upcoming groups"));
			mine.forEach(g -> addCard(column, mineCard(g, in, now, actions)));
		}
		if (!others.isEmpty() || mine.isEmpty())
		{
			addCard(column, PanelParts.section("Upcoming" + (others.isEmpty() ? "" : " (" + others.size() + ")")));
		}
		if (others.isEmpty() && mine.isEmpty())
		{
			Card card = new Card(null);
			card.add(small("Nothing planned yet. Pick \"Later\" above to plan a group.", QUIET));
			addCard(column, card);
		}
		others.forEach(g -> addCard(column, card(g, in, now, actions)));
	}

	/** The picture, title and host, then the day and time in the player's own time zone. */
	private static void top(Card card, ClanData.Group g, GroupTabs.Input in, Instant now)
	{
		card.addWide(GroupTabs.header(g, in));
		card.gap();
		String left = g.start().isAfter(now) ? "in " + ClanView.countdown(now, g.start()) : "starting";
		JPanel when = spread(PanelParts.bold(Upcoming.when(g.start(), now, in.getZone()), PanelParts.TODO), plain("in now".equals(left) ? "starting" : left, QUIET));
		when.setToolTipText("Your own time (" + in.getZone().getId() + ")");
		card.addWide(when);
		card.gap();
	}

	private static void note(Card card, ClanData.Group g)
	{
		if (g.getNote() != null && !g.getNote().trim().isEmpty())
		{
			card.add(small(g.getNote(), TEXT));
		}
	}

	/** Each role with who has it, and what's open in green. */
	private static void roles(Card card, ClanData.Group g, GroupTabs.Input in, GroupTabs.Actions actions)
	{
		boolean kicks = DropRecorder.sameRsn(g.getHost(), in.getMe()) && !in.isBusy();
		List<ClanData.GroupMember> placed = new ArrayList<>();
		for (ClanData.GroupRole role : Upcoming.roles(g))
		{
			for (ClanData.GroupMember m : Upcoming.inRole(g, role.getName()))
			{
				placed.add(m);
				card.addWide(member(role.getName(), m, g, in, kicks, actions));
			}
			int open = Upcoming.open(g, role);
			if (open > 0)
			{
				card.addWide(spread(plain(role.getName(), TEXT), plain(open == 1 ? "Open" : open + " open", GOOD)));
			}
		}
		for (ClanData.GroupMember m : ClanView.orEmpty(g.getMembers()))
		{
			// No role, or one the group no longer has.
			if (m != null && m.getRsn() != null && !placed.contains(m))
			{
				card.addWide(member("Joined", m, g, in, kicks, actions));
			}
		}
	}

	private static JPanel member(String role, ClanData.GroupMember m, ClanData.Group g, GroupTabs.Input in, boolean kicks, GroupTabs.Actions actions)
	{
		boolean me = DropRecorder.sameRsn(m.getRsn(), in.getMe());
		JComponent name = plain(m.getRsn() + (me ? " (you)" : "") + (DropRecorder.sameRsn(m.getRsn(), g.getHost()) ? " ★" : ""), me ? HIGHLIGHT : QUIET);
		if (m.getKc() != null)
		{
			name.setToolTipText(m.getKc() + " kc");
		}
		if (kicks && !me)
		{
			JPanel right = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 6, 0));
			right.setOpaque(false);
			right.add(name);
			right.add(PanelParts.link("Kick", () -> actions.kick(g, m.getRsn())));
			return spread(plain(role, TEXT), right);
		}
		return spread(plain(role, TEXT), name);
	}

	/** A planned group the member is in. */
	private static Card mineCard(ClanData.Group g, GroupTabs.Input in, Instant now, GroupTabs.Actions actions)
	{
		boolean host = DropRecorder.sameRsn(g.getHost(), in.getMe());
		Card card = new Card(null).outlined(HIGHLIGHT, PanelParts.CARD);
		top(card, g, in, now);
		roles(card, g, in, actions);
		note(card, g);
		GroupTabs.requests(card, g, host, Upcoming.full(g), in, actions);
		card.gap();
		Instant remind = g.start().minus(Upcoming.REMINDER);
		String full = Upcoming.full(g) ? "Full. " : "";
		card.add(PanelParts.status(GOOD, full + (now.isBefore(remind) ? "Reminder at " + Upcoming.time(remind, in.getZone()) + "."
			: g.getWorld() != null ? "Hop to W" + g.getWorld() + "." : "Starting soon.")));
		if (g.isVoiceAtStart())
		{
			card.add(small("Voice channel opens at " + Upcoming.time(g.start(), in.getZone()) + ".", QUIET));
		}
		Integer world = in.getMe() != null ? in.getOnline().get(in.getMe().toLowerCase(java.util.Locale.UK)) : null;
		if (host)
		{
			boolean canSet = world != null && !world.equals(g.getWorld()) && !in.isBusy();
			card.addWide(spread(plain(g.getWorld() != null ? "World " + g.getWorld() : "No world set", QUIET),
				canSet ? PanelParts.link("Use W" + world, () -> actions.setWorld(g)) : null));
		}
		card.gap();
		JPanel buttons = buttons();
		buttons.add(enabled(button("Leave", () -> actions.leave(g)), !in.isBusy()));
		if (host || Boolean.TRUE.equals(g.getCanClose()))
		{
			buttons.add(enabled(button("Cancel", () -> actions.close(g)), !in.isBusy()));
		}
		card.addWide(buttons);
		if (host)
		{
			card.add(small("If you leave, the next player to have joined becomes host.", QUIET));
		}
		return card;
	}

	/** Someone else's planned group, with a button for each open role. */
	private static Card card(ClanData.Group g, GroupTabs.Input in, Instant now, GroupTabs.Actions actions)
	{
		Card card = g.isAsked() ? new Card(null).outlined(HIGHLIGHT, PanelParts.CARD) : new Card(null);
		top(card, g, in, now);
		roles(card, g, in, actions);
		note(card, g);
		if (g.isAsked())
		{
			card.add(PanelParts.status(HIGHLIGHT, "Asked to join: waiting for " + (g.getHost() != null ? g.getHost() : "the host") + "."));
			card.gap();
			card.addWide(enabled(button("Take back request", () -> actions.cancel(g)), !in.isBusy()));
		}
		else
		{
			if (g.isApproval())
			{
				card.add(small("The host accepts who joins.", QUIET));
			}
			card.gap();
			String join = g.isApproval() ? "Ask to join" : "Join";
			List<ClanData.GroupRole> open = Upcoming.roles(g);
			boolean noRoles = open.isEmpty();
			open.removeIf(r -> Upcoming.open(g, r) == 0);
			if (Upcoming.full(g) || !noRoles && open.isEmpty())
			{
				card.addWide(enabled(button("Full", () -> { }), false));
			}
			else if (noRoles)
			{
				card.addWide(enabled(button(join, true, () -> actions.join(g, null)), !in.isBusy()));
			}
			else
			{
				for (ClanData.GroupRole role : open)
				{
					String text = Upcoming.named(role.getName()) ? join + " as " + role.getName() : open.size() > 1 ? join + ", any role" : join;
					card.addWide(enabled(button(text, true, () -> actions.join(g, role.getName())), !in.isBusy()));
					card.add(javax.swing.Box.createVerticalStrut(3));
				}
			}
		}
		if (Boolean.TRUE.equals(g.getCanClose()))
		{
			card.addWide(enabled(button("Remove", () -> actions.close(g)), !in.isBusy()));
		}
		return card;
	}

	private static JPanel buttons()
	{
		JPanel row = new JPanel(new java.awt.GridLayout(1, 0, 4, 0));
		row.setOpaque(false);
		return row;
	}

	private static JButton enabled(JButton button, boolean on)
	{
		button.setEnabled(on);
		return button;
	}
}
