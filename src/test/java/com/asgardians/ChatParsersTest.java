package com.asgardians;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import net.runelite.client.util.Text;
import org.junit.Test;

public class ChatParsersTest
{
	@Test
	public void pickpockets()
	{
		assertTrue(ChatParsers.isPickpocket("You pick the guard's pocket."));
		assertTrue(ChatParsers.isPickpocket("You pick Martin the Master Gardener's pocket."));
		assertFalse(ChatParsers.isPickpocket("You fail to pick the guard's pocket."));
		assertFalse(ChatParsers.isPickpocket("Your Vorkath kill count is: 1,512."));
	}

	@Test
	public void killCounts()
	{
		ChatParsers.KillCount kc = ChatParsers.killCount("Your Vorkath kill count is: 1,512.");
		assertEquals("Vorkath", kc.getSource());
		assertEquals(1512, kc.getCount());

		kc = ChatParsers.killCount("Your completed Chambers of Xeric count is: 50.");
		assertEquals("Chambers of Xeric", kc.getSource());
		assertEquals(50, kc.getCount());

		kc = ChatParsers.killCount("Your completed Tombs of Amascut: Expert Mode count is: 7.");
		assertEquals("Tombs of Amascut: Expert Mode", kc.getSource());

		assertNull(ChatParsers.killCount("Welcome to Old School RuneScape."));
	}

	@Test
	public void guardiansOfTheRiftCountsFromRiftsClosed()
	{
		// The game writes "Rifts" with a capital and colours the number, as RuneLite's own Chat Commands plugin expects.
		ChatParsers.KillCount kc = ChatParsers.killCount(net.runelite.client.util.Text.removeTags(
			"Amount of Rifts you have closed: <col=ff0000>1,234</col>."));
		assertEquals("Guardians of the Rift", kc.getSource());
		assertEquals(1234, kc.getCount());

		kc = ChatParsers.killCount("Amount of rifts you have closed: 7");
		assertEquals(7, kc.getCount());

		// Wintertodt and Tempoross already read like other kill counts.
		assertEquals("Wintertodt", ChatParsers.killCount("Your subdued Wintertodt count is: 812.").getSource());
		assertEquals("Tempoross", ChatParsers.killCount("Your Tempoross kill count is: 40.").getSource());
	}

	@Test
	public void collectionLog()
	{
		assertEquals("Virtus robe top", ChatParsers.newCollectionLogItem("New item added to your collection log: Virtus robe top"));
		assertNull(ChatParsers.newCollectionLogItem("Your collection log has been updated."));
	}

	@Test
	public void pets()
	{
		assertFalse(ChatParsers.pet("You have a funny feeling like you're being followed.").isDuplicate());
		assertFalse(ChatParsers.pet("You feel something weird sneaking into your backpack.").isDuplicate());
		assertTrue(ChatParsers.pet("You have a funny feeling like you would have been followed...").isDuplicate());
		assertNull(ChatParsers.pet("You feel a funny feeling."));
	}

	@Test
	public void clanPetBroadcast()
	{
		ChatParsers.ClanPet pet = ChatParsers.clanPet("Str4tty has a funny feeling like he's being followed: Vorki at 1,234 killcount.");
		assertEquals("Str4tty", pet.getRsn());
		assertEquals("Vorki", pet.getPetName());

		pet = ChatParsers.clanPet("Im CoffeeMan feels something weird sneaking into her backpack: Heron at 99 Fishing.");
		assertEquals("Im CoffeeMan", pet.getRsn());
		assertEquals("Heron", pet.getPetName());

		assertNull(ChatParsers.clanPet("Str4tty received a drop: Twisted bow (1,400,000,000 coins)."));
	}

	/** Since November 2026 the pronoun and the numbers are tags, which are gone by the time the message is read. */
	@Test
	public void clanPetBroadcastWithTags()
	{
		assertClanPet("Str4tty", "Dom", "<img=2><int_p1=0>Str4tty has a funny feeling like <switch,int_p1,he's,she's,they're>"
			+ " being followed: Dom at <int_0=5107><int_0:spacer> levels from Doom of Mokhaiotl.");
		assertClanPet("Im CoffeeMan", "Skotos", "<img=2> <int_p1=1>Im CoffeeMan feels something weird sneaking into"
			+ " <switch,int_p1,his,her,their> backpack: <int_0=13>Skotos at <int_0:spacer> killcount from Skotizo.");
		assertClanPet("Str4tty", "Chompy chick", "Str4tty has a funny feeling like <switch,int_p1,he,she,they>"
			+ " would have been followed: Chompy chick at 4,001 kills.");
		assertClanPet("Str4tty", "Abyssal orphan", "Str4tty feels like <switch,int_p1,he's,she's,they've>"
			+ " acquired something special: Abyssal orphan");
		assertClanPet("Str4tty", "Huberte", "Str4tty has a funny feeling like <switch,int_p1,he's,she's,they're>"
			+ " being followed: Huberte from Hueycoatl.");
	}

	private static void assertClanPet(String rsn, String petName, String raw)
	{
		ChatParsers.ClanPet pet = ChatParsers.clanPet(Text.removeTags(raw));
		assertNotNull(raw, pet);
		assertEquals(rsn, pet.getRsn());
		assertEquals(petName, pet.getPetName());
	}
}
