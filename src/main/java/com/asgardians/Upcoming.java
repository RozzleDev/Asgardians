package com.asgardians;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

/** Groups planned for later: their times, open roles, chat lines and reminders. Pure, so it can be tested. */
final class Upcoming
{
	/** How far ahead a group can be planned, counting today. */
	static final int DAYS = 7;
	/** How long before the start its members are reminded. */
	static final Duration REMINDER = Duration.ofMinutes(15);
	/** Roles offered when the website doesn't list any for an activity. The last one takes anyone. */
	static final List<String> ROLES = List.of("Melee", "Range", "Mage", "Any role");
	/** Around a start the list is loaded often: from a little before the reminder to a little after the start. */
	private static final Duration SOON_BEFORE = Duration.ofMinutes(20);
	private static final Duration SOON_AFTER = Duration.ofMinutes(10);

	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.UK);
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK);

	private Upcoming()
	{
	}

	/** The planned groups with a usable time, soonest first. */
	static List<ClanData.Group> sorted(ClanData.GroupList list)
	{
		List<ClanData.Group> out = new ArrayList<>();
		for (ClanData.Group g : ClanView.orEmpty(list != null ? list.getUpcoming() : null))
		{
			if (g != null && g.getId() != null && g.start() != null)
			{
				out.add(g);
			}
		}
		out.sort(Comparator.comparing(ClanData.Group::start));
		return out;
	}

	/** The member's own planned groups, soonest first. */
	static List<ClanData.Group> mine(ClanData.GroupList list, String me)
	{
		List<ClanData.Group> out = sorted(list);
		out.removeIf(g -> !g.has(me));
		return out;
	}

	/** "Today", "Tomorrow" or "Thu 31 Dec", in the player's own time zone. */
	static String day(LocalDate day, LocalDate today)
	{
		return day.equals(today) ? "Today" : day.equals(today.plusDays(1)) ? "Tomorrow" : DAY.format(day);
	}

	/** "Today 20:00", in the player's own time zone. */
	static String when(Instant start, Instant now, ZoneId zone)
	{
		return day(start.atZone(zone).toLocalDate(), now.atZone(zone).toLocalDate()) + " " + time(start, zone);
	}

	static String time(Instant at, ZoneId zone)
	{
		return TIME.format(at.atZone(zone));
	}

	/** "today 20:00", for the middle of a sentence. */
	private static String whenInText(Instant start, Instant now, ZoneId zone)
	{
		String when = when(start, now, zone);
		return when.startsWith("To") ? "to" + when.substring(2) : when;
	}

	/** The time picked in the form as a moment, in the player's own time zone. */
	static Instant start(LocalDate day, int minutesIntoDay, ZoneId zone)
	{
		return ZonedDateTime.of(day, java.time.LocalTime.of(minutesIntoDay / 60, minutesIntoDay % 60), zone).toInstant();
	}

	/** Places left in a role. */
	static int open(ClanData.Group g, ClanData.GroupRole role)
	{
		return Math.max(0, role.getCount() - inRole(g, role.getName()).size());
	}

	/** Who has a role. */
	static List<ClanData.GroupMember> inRole(ClanData.Group g, String role)
	{
		List<ClanData.GroupMember> out = new ArrayList<>();
		for (ClanData.GroupMember m : ClanView.orEmpty(g.getMembers()))
		{
			if (m != null && m.getRsn() != null && role != null && role.equals(m.getRole()))
			{
				out.add(m);
			}
		}
		return out;
	}

	/** The group's usable roles. */
	static List<ClanData.GroupRole> roles(ClanData.Group g)
	{
		List<ClanData.GroupRole> out = new ArrayList<>();
		for (ClanData.GroupRole r : ClanView.orEmpty(g.getRoles()))
		{
			if (r != null && r.getName() != null && r.getCount() > 0)
			{
				out.add(r);
			}
		}
		return out;
	}

	/** Every place is taken. */
	static boolean full(ClanData.Group g)
	{
		if (g.isFull())
		{
			return true;
		}
		List<ClanData.GroupRole> roles = roles(g);
		return !roles.isEmpty() && roles.stream().allMatch(r -> open(g, r) == 0);
	}

	static String roleOf(ClanData.Group g, String rsn)
	{
		for (ClanData.GroupMember m : ClanView.orEmpty(g.getMembers()))
		{
			if (m != null && DropRecorder.sameRsn(m.getRsn(), rsn))
			{
				return m.getRole();
			}
		}
		return null;
	}

	/** A role worth naming: "Any role" says nothing about what to do. */
	static boolean named(String role)
	{
		return role != null && !role.trim().isEmpty() && !role.toLowerCase(Locale.UK).startsWith("any");
	}

	private static String as(String role)
	{
		return named(role) ? " as " + role : "";
	}

	/** One of the member's groups starts soon or has just started, so the list is worth loading often. */
	static boolean soon(ClanData.GroupList list, String me, Instant now)
	{
		for (ClanData.Group g : mine(list, me))
		{
			if (now.isAfter(g.start().minus(SOON_BEFORE)) && now.isBefore(g.start().plus(SOON_AFTER)))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * The member's groups to remind them about now, each once per start time. Logging in later than 15 minutes before
	 * still reminds, with the time that's left.
	 *
	 * @param done reminders already given; the new ones are added
	 */
	static List<ClanData.Group> due(ClanData.GroupList list, String me, Instant now, Set<String> done)
	{
		List<ClanData.Group> out = new ArrayList<>();
		for (ClanData.Group g : mine(list, me))
		{
			Duration left = Duration.between(now, g.start());
			if (left.compareTo(Duration.ZERO) > 0 && left.compareTo(REMINDER) <= 0 && done.add(g.getId() + "@" + g.start()))
			{
				out.add(g);
			}
		}
		return out;
	}

	/** "ToB HM starts in 15 minutes. You're Mage. Hop to W416." */
	static String reminder(ClanData.Group g, String title, String me, Instant now)
	{
		long minutes = Math.max(1, (Duration.between(now, g.start()).getSeconds() + 59) / 60);
		String role = roleOf(g, me);
		boolean hostNoWorld = g.getWorld() == null && DropRecorder.sameRsn(g.getHost(), me);
		return title + " starts in " + minutes + (minutes == 1 ? " minute." : " minutes.") + (named(role) ? " You're " + role + "." : "")
			+ (hostNoWorld ? " Set its world in the LFG tab." : " Hop to " + Groups.world(g) + ".");
	}

	/**
	 * Lines about the planned groups the member is in or has asked to join.
	 *
	 * @param before        the previous list; null, or one without planned groups, says nothing
	 * @param leftOnPurpose the ID of a group the member just left or cancelled themselves, or null
	 * @param title         a group's short title
	 */
	static List<String> changes(ClanData.GroupList before, ClanData.GroupList now, String me, String leftOnPurpose,
		Function<ClanData.Group, String> title, Instant at, ZoneId zone)
	{
		List<String> out = new ArrayList<>();
		if (before == null || before.getUpcoming() == null || now == null || me == null)
		{
			return out;
		}
		for (ClanData.Group was : sorted(before))
		{
			ClanData.Group is = now.findUpcoming(was.getId());
			String group = title.apply(was) + " group";
			String when = whenInText(was.start(), at, zone);
			boolean meant = was.getId().equals(leftOnPurpose);
			if (was.has(me))
			{
				ClanData.Group started = now.find(was.getId());
				if (is != null && is.has(me))
				{
					stillIn(out, was, is, me, title.apply(is) + " group", at, zone);
				}
				else if (started != null && started.has(me))
				{
					out.add("Your " + group + " is starting! " + (started.getId().equals(now.getMine())
						? "Hop to " + Groups.world(started) + "." : "Join it from the LFG tab."));
				}
				else if (meant)
				{
					out.add(is == null && DropRecorder.sameRsn(was.getHost(), me) ? "You cancelled your " + group + " for " + when + "."
						: "You left the " + group + " for " + when + ".");
				}
				else if (is != null || started != null)
				{
					out.add("You were removed from the " + group + " for " + when + ".");
				}
				else
				{
					out.add("The " + group + " for " + when + (was.start().isAfter(at) ? " was cancelled." : " was closed."));
				}
			}
			else if (was.isAsked() && (is == null || !is.isAsked() && !is.has(me)))
			{
				out.add(meant ? "You took back your request to join the " + group + "."
					: is == null ? "The " + group + " you asked to join has started or was cancelled."
					: (was.getHost() != null ? was.getHost() : "The host") + " didn't accept you into the " + group + " this time.");
			}
		}
		for (ClanData.Group is : sorted(now))
		{
			ClanData.Group was = before.findUpcoming(is.getId());
			String text = title.apply(is) + " group for " + whenInText(is.start(), at, zone);
			if (is.has(me) && (was == null || !was.has(me)))
			{
				out.add(DropRecorder.sameRsn(is.getHost(), me)
					? "Your " + text + " is planned. Others can " + (is.isApproval() ? "ask to " : "") + "join from the LFG tab."
					: (was != null && was.isAsked() ? (is.getHost() != null ? is.getHost() : "The host") + " accepted you. " : "")
						+ "You joined " + Groups.possessive(is.getHost()) + " " + text + as(roleOf(is, me)) + ".");
			}
			else if (is.isAsked() && !is.has(me) && (was == null || !was.isAsked()))
			{
				out.add("You asked to join " + Groups.possessive(is.getHost()) + " " + text + ". You'll join when the host accepts you.");
			}
		}
		return out;
	}

	/** What changed in a planned group the member was and still is in. */
	private static void stillIn(List<String> out, ClanData.Group was, ClanData.Group is, String me, String group, Instant at, ZoneId zone)
	{
		boolean host = DropRecorder.sameRsn(is.getHost(), me);
		for (ClanData.GroupMember m : ClanView.orEmpty(host ? is.getRequests() : null))
		{
			if (m != null && m.getRsn() != null && !was.asked(m.getRsn()) && !is.has(m.getRsn()))
			{
				out.add(m.getRsn() + " asked to join your " + group + as(m.getRole()) + ". Accept or decline in the LFG tab.");
			}
		}
		for (ClanData.GroupMember m : ClanView.orEmpty(is.getMembers()))
		{
			if (m != null && m.getRsn() != null && !was.has(m.getRsn()) && !DropRecorder.sameRsn(m.getRsn(), me))
			{
				out.add(m.getRsn() + " joined your " + group + as(m.getRole()) + " (" + is.seats() + ").");
			}
		}
		for (ClanData.GroupMember m : ClanView.orEmpty(was.getMembers()))
		{
			if (m != null && m.getRsn() != null && !is.has(m.getRsn()) && !DropRecorder.sameRsn(m.getRsn(), me))
			{
				out.add(m.getRsn() + " left your " + group + " (" + is.seats() + ").");
			}
		}
		if (is.getHost() != null && !DropRecorder.sameRsn(is.getHost(), was.getHost()))
		{
			out.add((host ? "You're" : is.getHost() + " is") + " now the host of your " + group + ".");
		}
		if (!is.start().equals(was.start()))
		{
			out.add("Your " + group + " moved to " + whenInText(is.start(), at, zone) + ".");
		}
		if (is.getWorld() != null && !is.getWorld().equals(was.getWorld()))
		{
			out.add("Your " + group + " will be on " + Groups.world(is) + ".");
		}
	}
}
