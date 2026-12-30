package com.asgardians;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.AbstractButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import org.junit.Test;

/** Groups planned for later. */
public class UpcomingTest
{
	private static final ZoneId LONDON = ZoneId.of("Europe/London");
	private static final Instant NOW = Instant.parse("2027-01-05T17:45:00Z");
	private static final String START = "2027-01-05T20:00:00Z";
	private static final String ROLES = "\"roles\":[{\"name\":\"Melee\",\"count\":1},{\"name\":\"Mage\",\"count\":1},{\"name\":\"Any role\",\"count\":2}]";

	/** @param members "RSN:role" each; the first is the host */
	private static String group(String id, String start, String extra, String... members)
	{
		return "{\"id\":\"" + id + "\",\"activity\":\"tob\",\"name\":\"ToB\",\"size\":4,\"startsAt\":\"" + start + "\"," + ROLES
			+ ",\"host\":\"" + members[0].split(":")[0] + "\"" + extra + ",\"members\":[" + people(members) + "]}";
	}

	private static String people(String... members)
	{
		List<String> out = new ArrayList<>();
		for (String m : members)
		{
			out.add("{\"rsn\":\"" + m.split(":")[0] + "\",\"role\":\"" + m.split(":")[1] + "\"}");
		}
		return String.join(",", out);
	}

	private static ClanData.GroupList planned(String... groups)
	{
		return GroupsTest.list("{\"mine\":null,\"groups\":[],\"upcoming\":[" + String.join(",", groups) + "]}");
	}

	private static List<String> changes(ClanData.GroupList before, ClanData.GroupList now, String onPurpose)
	{
		return Upcoming.changes(before, now, "Rozzle", onPurpose, ClanData.Group::getTitle, NOW, LONDON);
	}

	@Test
	public void timesAreInThePlayersOwnZone()
	{
		Instant start = Instant.parse(START);
		assertEquals("Today 20:00", Upcoming.when(start, NOW, LONDON));
		assertEquals("Today 15:00", Upcoming.when(start, NOW, ZoneId.of("America/New_York")));
		assertEquals("Today 07:00", Upcoming.when(start, NOW, ZoneId.of("Australia/Sydney")));
		assertEquals("Fri 8 Jan 20:00", Upcoming.when(Instant.parse("2027-01-08T20:00:00Z"), NOW, LONDON));
		// Still Monday evening in New York when it's Tuesday there and in London.
		assertEquals("Tomorrow 15:00", Upcoming.when(start, Instant.parse("2027-01-05T03:00:00Z"), ZoneId.of("America/New_York")));
		// Picking 20:00 in summer time is 19:00 UTC.
		assertEquals(Instant.parse("2027-07-05T19:00:00Z"), Upcoming.start(LocalDate.of(2027, 7, 5), 20 * 60, LONDON));
	}

	@Test
	public void rolesFillUp()
	{
		ClanData.Group g = planned(group("u", START, "", "Freya:Melee", "Clo:Any role")).findUpcoming("u");
		assertEquals(0, Upcoming.open(g, g.getRoles().get(0)));
		assertEquals(1, Upcoming.open(g, g.getRoles().get(1)));
		assertEquals(1, Upcoming.open(g, g.getRoles().get(2)));
		assertFalse(Upcoming.full(g));
		assertTrue(Upcoming.full(planned(group("u", START, "", "Freya:Melee", "Clo:Any role", "Thor:Any role", "Rozzle:Mage")).findUpcoming("u")));
	}

	@Test
	public void theReminderComesOnceFifteenMinutesBefore()
	{
		ClanData.GroupList list = planned(group("u", START, ",\"world\":416", "Freya:Melee", "Rozzle:Mage"), group("other", START, "", "Clo:Melee"));
		Set<String> done = new HashSet<>();
		assertEquals(0, Upcoming.due(list, "Rozzle", Instant.parse("2027-01-05T19:44:59Z"), done).size());
		Instant at = Instant.parse("2027-01-05T19:45:03Z");
		List<ClanData.Group> due = Upcoming.due(list, "Rozzle", at, done);
		assertEquals(1, due.size());
		assertEquals("ToB starts in 15 minutes. You're Mage. Hop to W416.", Upcoming.reminder(due.get(0), "ToB", "Rozzle", at));
		assertEquals(0, Upcoming.due(list, "Rozzle", at.plusSeconds(5), done).size());
		// Moved to another time: worth saying again.
		ClanData.GroupList moved = planned(group("u", "2027-01-05T21:00:00Z", "", "Freya:Melee", "Rozzle:Any role"));
		at = Instant.parse("2027-01-05T20:59:30Z");
		due = Upcoming.due(moved, "Rozzle", at, done);
		assertEquals("ToB starts in 1 minute. Hop to the host's world.", Upcoming.reminder(due.get(0), "ToB", "Rozzle", at));
		assertEquals("ToB starts in 1 minute. You're Melee. Set its world in the LFG tab.", Upcoming.reminder(due.get(0), "ToB", "Freya", at));
		// Already started: too late to remind.
		assertEquals(0, Upcoming.due(list, "Rozzle", Instant.parse(START), new HashSet<>()).size());
	}

	@Test
	public void theListLoadsOftenAroundAStart()
	{
		ClanData.GroupList list = planned(group("u", START, "", "Freya:Melee", "Rozzle:Mage"));
		assertFalse(Upcoming.soon(list, "Rozzle", NOW));
		assertTrue(Upcoming.soon(list, "Rozzle", Instant.parse("2027-01-05T19:41:00Z")));
		assertTrue(Upcoming.soon(list, "Rozzle", Instant.parse("2027-01-05T20:05:00Z")));
		assertFalse(Upcoming.soon(list, "Rozzle", Instant.parse("2027-01-05T20:11:00Z")));
		assertFalse(Upcoming.soon(list, "Thor", Instant.parse("2027-01-05T19:50:00Z")));
		assertFalse(Upcoming.soon(null, "Rozzle", NOW));
	}

	@Test
	public void joiningLeavingAndCancelling()
	{
		String freya = group("u", START, "", "Freya:Melee");
		String both = group("u", START, "", "Freya:Melee", "Rozzle:Mage");
		assertEquals(List.of("You joined Freya's ToB group for today 20:00 as Mage."), changes(planned(freya), planned(both), null));
		assertEquals(List.of("You left the ToB group for today 20:00."), changes(planned(both), planned(freya), "u"));
		assertEquals(List.of("You were removed from the ToB group for today 20:00."), changes(planned(both), planned(freya), null));
		assertEquals(List.of("The ToB group for today 20:00 was cancelled."), changes(planned(both), planned(), null));
		assertEquals(List.of("Clo joined your ToB group (3/4)."),
			changes(planned(both), planned(group("u", START, "", "Freya:Melee", "Rozzle:Mage", "Clo:Any role")), null));
		assertEquals(List.of("Your ToB group will be on W416."),
			changes(planned(both), planned(group("u", START, ",\"world\":416", "Freya:Melee", "Rozzle:Mage")), null));
		String own = group("u", START, "", "Rozzle:Mage");
		assertEquals(List.of("Your ToB group for today 20:00 is planned. Others can join from the LFG tab."), changes(planned(), planned(own), null));
		assertEquals(List.of("You cancelled your ToB group for today 20:00."), changes(planned(own), planned(), "u"));
		// Nothing on the first load, or from a website that can't plan groups.
		assertEquals(List.of(), changes(null, planned(both), null));
		assertEquals(List.of(), changes(GroupsTest.list("{\"groups\":[]}"), planned(both), null));
		assertEquals(List.of(), changes(planned(freya), planned(), null));
	}

	@Test
	public void askingWhenTheHostPicks()
	{
		String open = group("u", START, ",\"approval\":true", "Freya:Melee");
		String asked = group("u", START, ",\"approval\":true,\"asked\":true", "Freya:Melee");
		String in = group("u", START, ",\"approval\":true", "Freya:Melee", "Rozzle:Mage");
		assertEquals(List.of("You asked to join Freya's ToB group for today 20:00. You'll join when the host accepts you."),
			changes(planned(open), planned(asked), null));
		assertEquals(List.of("Freya accepted you. You joined Freya's ToB group for today 20:00 as Mage."), changes(planned(asked), planned(in), null));
		assertEquals(List.of("Freya didn't accept you into the ToB group this time."), changes(planned(asked), planned(open), null));
		assertEquals(List.of("You took back your request to join the ToB group."), changes(planned(asked), planned(open), "u"));
		String host = group("u", START, ",\"approval\":true", "Rozzle:Melee");
		String request = group("u", START, ",\"approval\":true,\"requests\":[" + people("Clo:Mage") + "]", "Rozzle:Melee");
		assertEquals(List.of("Clo asked to join your ToB group as Mage. Accept or decline in the LFG tab."), changes(planned(host), planned(request), null));
	}

	@Test
	public void startingSaysSoOnceAndIsntAnnouncedAsNew()
	{
		String both = group("u", START, ",\"world\":416", "Freya:Melee", "Rozzle:Mage");
		ClanData.GroupList before = planned(both);
		ClanData.GroupList mine = GroupsTest.list("{\"mine\":\"u\",\"upcoming\":[],\"groups\":[" + both + "]}");
		assertEquals(List.of("Your ToB group is starting! Hop to W416."), changes(before, mine, null));
		assertEquals(List.of(), Groups.changes(before, mine, "Rozzle", null));
		assertEquals(List.of(), Groups.started(before, mine, "Rozzle"));
		assertEquals(1, Groups.started(before, mine, "Thor").size());
		// In another open group at the time: the place is kept and nothing moves them.
		ClanData.GroupList elsewhere = GroupsTest.list("{\"mine\":\"g\",\"upcoming\":[],\"groups\":[{\"id\":\"g\",\"members\":[{\"rsn\":\"Rozzle\"}]}," + both + "]}");
		assertEquals(List.of("Your ToB group is starting! Join it from the LFG tab."), changes(before, elsewhere, null));
	}

	private static GroupTabs.Input input(ClanData.GroupList list)
	{
		List<ClanData.GroupActivity> activities = new Gson().fromJson("{\"activities\":[{\"id\":\"tob\",\"name\":\"ToB\",\"minSize\":2,\"maxSize\":5,"
			+ "\"defaultSize\":4,\"loot\":true},{\"id\":\"titans\",\"name\":\"Royal Titans\",\"maxSize\":2,\"roles\":[\"Fire\",\"Ice\"]}]}",
			ClanData.GroupActivityList.class).getActivities();
		return new GroupTabs.Input(list, activities, false, null, "Rozzle", Map.of("rozzle", 420), false, false, Instant.now(), LONDON, null);
	}

	@Test
	public void theTabShowsPlannedGroupsOnlyWhenTheWebsiteHasThem()
	{
		GroupTabs.GroupForm form = new GroupTabs.GroupForm(v -> { });
		JPanel column = PanelParts.column();
		GroupTabs.draw(column, input(GroupsTest.list("{\"groups\":[]}")), form, GroupsTest.actions());
		String text = texts(column);
		assertTrue(text, text.contains("Open groups") || text.contains("OPEN GROUPS"));
		assertFalse(text, text.contains("Later"));
		assertTrue(form.isVisible());

		String tomorrow = Instant.now().plusSeconds(30 * 3600).toString();
		List<String> joined = new ArrayList<>();
		GroupTabs.Actions actions = new GroupTabs.Actions()
		{
			public void create(GroupTabs.GroupForm.Values values) { }
			public void join(ClanData.Group group) { }
			public void join(ClanData.Group group, String role) { joined.add(group.getId() + " " + role); }
			public void leave(ClanData.Group group) { }
			public void close(ClanData.Group group) { }
			public void kick(ClanData.Group group, String rsn) { }
			public void joinParty(ClanData.Group group) { }
			public void refresh() { }
		};
		Component card = column.getComponent(0);
		GroupTabs.draw(column, input(planned(group("mine", tomorrow, ",\"voiceAtStart\":true", "Rozzle:Melee", "Clo:Mage"),
			group("other", tomorrow, "", "Freya:Melee", "Thor:Any role", "Str4tty:Any role"), "{\"id\":\"odd\"}", "null", "{}")), form, actions);
		assertTrue("the form stays in place", column.getComponent(0) == card);
		assertFalse("folded until it's opened", form.isVisible());
		text = texts(column);
		assertTrue(text, text.contains("Rozzle (you) ★") && text.contains("Voice channel opens at") && text.contains("Use W420"));
		button(column, "Join as Mage").doClick();
		assertEquals(List.of("other Mage"), joined);
	}

	@Test
	public void aMemberInAGroupCanStillPlanOne()
	{
		GroupTabs.GroupForm form = new GroupTabs.GroupForm(v -> { });
		JPanel column = PanelParts.column();
		ClanData.GroupList in = GroupsTest.list("{\"mine\":\"g\",\"upcoming\":[],\"groups\":[{\"id\":\"g\",\"host\":\"Rozzle\",\"members\":[{\"rsn\":\"Rozzle\"}]}]}");
		GroupTabs.draw(column, input(in), form, GroupsTest.actions());
		form.show(true, false);
		assertTrue(texts(column).contains("Plan a group"));
		assertTrue(form.values().getStartsAt() != null);
		Component card = form.getParent();
		int at = column.getComponentZOrder(card);
		GroupTabs.draw(column, input(in), form, GroupsTest.actions());
		assertEquals(at, column.getComponentZOrder(card));
	}

	@Test
	public void theFormPlansAGroup()
	{
		GroupTabs.GroupForm form = new GroupTabs.GroupForm(v -> { });
		GroupTabs.draw(PanelParts.column(), input(planned()), form, GroupsTest.actions());
		assertNull("Now is picked to begin with", form.values().getStartsAt());
		assertEquals(List.of(), form.values().getRoles());
		form.show(true, true);
		GroupTabs.GroupForm.Values v = form.values();
		assertTrue(v.getStartsAt().isAfter(Instant.now().plusSeconds(29 * 60)));
		assertEquals(4, v.getRoles().size());
		assertEquals(Integer.valueOf(4), v.getSize());
		assertEquals("Melee", v.getRole());
		// The picked day goes by while the client stays open: a time still to come is picked instead.
		form.setPlanning(true, false, LONDON, Instant.now().minusSeconds(40 * 86400));
		form.setPlanning(true, false, LONDON, Instant.now());
		assertTrue(form.values().getStartsAt().isAfter(Instant.now()));
		// The website's own roles, within the activity's cap.
		combo(form, "activity").setSelectedItem("Royal Titans");
		v = form.values();
		assertEquals(List.of(new ClanData.GroupRole("Fire", 1), new ClanData.GroupRole("Ice", 1)), v.getRoles());
		assertEquals(Integer.valueOf(2), v.getSize());
		// A time that has passed can't be sent.
		combo(form, "day").setSelectedIndex(0);
		combo(form, "time").setSelectedIndex(0);
		assertNull(form.values());
		assertTrue(texts(form).contains("That time has passed"));
		assertFalse(button(form, "Schedule group").isEnabled());
	}

	private static javax.swing.JComboBox<?> combo(GroupTabs.GroupForm form, String field)
	{
		try
		{
			java.lang.reflect.Field f = GroupTabs.GroupForm.class.getDeclaredField(field);
			f.setAccessible(true);
			return (javax.swing.JComboBox<?>) f.get(form);
		}
		catch (ReflectiveOperationException e)
		{
			throw new AssertionError(e);
		}
	}

	private static AbstractButton button(Container c, String text)
	{
		for (Component k : c.getComponents())
		{
			if (k instanceof AbstractButton && text.equals(((AbstractButton) k).getText()))
			{
				return (AbstractButton) k;
			}
			AbstractButton found = k instanceof Container ? button((Container) k, text) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}

	private static String texts(Container c)
	{
		StringBuilder out = new StringBuilder();
		for (Component k : c.getComponents())
		{
			if (k instanceof JLabel)
			{
				out.append(((JLabel) k).getText()).append('\n');
			}
			if (k instanceof Container)
			{
				out.append(texts((Container) k));
			}
		}
		return out.toString();
	}
}
