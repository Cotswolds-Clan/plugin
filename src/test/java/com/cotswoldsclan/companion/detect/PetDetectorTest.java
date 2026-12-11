/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/test/java/dinkplugin/notifiers/PetNotifierTest.java at 9157d6d.
 * Its events are Dink's; its assertions are this plugin's.
 *
 * Copyright (c) 2022, Jake Barter
 * Copyright (c) 2022, pajlads
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
 * DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 * OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.cotswoldsclan.companion.detect;

import com.cotswoldsclan.companion.report.FakeSite;
import java.util.Collections;
import java.util.List;
import net.runelite.api.ChatMessageType;
import net.runelite.api.ScriptID;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarClientID;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

/** Dink's pet messages, and the pet {@code data} the Site receives. */
public class PetDetectorTest
{
	private final FakeSite site = new FakeSite();
	private final FakeItems items = new FakeItems()
		.add(ItemID.JAD_PET, "Tzrek-jad", 0)
		.add(ItemID.ABYSSALSIRE_PET, "Abyssal orphan", 0);
	private final FakeGame game = new FakeGame();
	private final PetDetector detector = new PetDetector(items, game, site.sender);

	@Test
	public void aPetInTheBackpackIsSentUnnamed()
	{
		chat("You feel something weird sneaking into your backpack.");
		chat("Your new pet has been automatically insured. If lost, it can be reclaimed from Probita in Ardougne.");
		waitForTheName();

		assertEquals(pet(null, null, false), sent());
	}

	@Test
	public void aDuplicateIsSent()
	{
		chat("You have a funny feeling like you would have been followed...");
		waitForTheName();

		assertEquals(pet(null, null, true), sent());
	}

	@Test
	public void theCollectionLogNamesThePet()
	{
		chat("You have a funny feeling like you're being followed.");
		chat("New item added to your collection log: TzRek-Jad");
		waitForTheName();

		assertEquals(pet(ItemID.JAD_PET, "TzRek-Jad", false), sent());
	}

	@Test
	public void theCollectionLogPopupNamesThePet()
	{
		game.varcStrings.put(VarClientID.NOTIFICATION_TITLE, "Collection log");
		game.varcStrings.put(VarClientID.NOTIFICATION_MAIN, "New item:<br>TzRek-Jad");

		chat("You have a funny feeling like you're being followed.");
		detector.onScriptPostFired(new ScriptPostFired(ScriptID.NOTIFICATION_DELAY));
		waitForTheName();

		assertEquals(pet(ItemID.JAD_PET, "TzRek-Jad", false), sent());
	}

	@Test
	public void anUntradeableDropNamesThePet()
	{
		chat("You have a funny feeling like you're being followed.");
		chat("Untradeable drop: TzRek-Jad");
		waitForTheName();

		assertEquals(pet(ItemID.JAD_PET, "TzRek-Jad", false), sent());
	}

	@Test
	public void anUntradeableDropNamesADuplicate()
	{
		chat("You have a funny feeling like you would have been followed...");
		chat("Untradeable drop: TzRek-Jad");
		waitForTheName();

		assertEquals(pet(ItemID.JAD_PET, "TzRek-Jad", true), sent());
	}

	@Test
	public void anUntradeableDropThatIsNoPetIsNotItsName()
	{
		chat("You have a funny feeling like you're being followed.");
		chat("Untradeable drop: Forsen");
		waitForTheName();

		assertEquals(pet(null, null, false), sent());
	}

	@Test
	public void theClanBroadcastNamesThePetAndEndsTheWait()
	{
		chat("You have a funny feeling like you're being followed.");
		tick();
		chat("random unrelated chat message");
		clan("random unrelated clan message");
		tick();
		clan(String.format("[ClanName] %s has a funny feeling like he would have been followed: %s at 50 killcount.",
			FakeGame.PLAYER_NAME, "TzRek-Jad"));
		tick();

		assertEquals(pet(ItemID.JAD_PET, "TzRek-Jad", false), sent());
	}

	@Test
	public void theClanBroadcastWithoutAMilestoneNamesThePet()
	{
		chat("You have a funny feeling like you're being followed.");
		tick();
		clan(String.format("[ClanName] %s feels like she's acquired something special: %s",
			FakeGame.PLAYER_NAME, "Abyssal orphan"));
		for (int i = 0; i < PetDetector.MAX_TICKS_WAIT; i++)
		{
			tick();
		}

		assertEquals(pet(ItemID.ABYSSALSIRE_PET, "Abyssal orphan", false), sent());
	}

	@Test
	public void theClanBroadcastNamesThePetOfAPlayerWithAHyphenOrUnderscore()
	{
		for (String name : new String[]{"Oak-Leaf", "Oak_Leaf 2", "Oak Leaf"})
		{
			game.playerName = name;
			chat("You have a funny feeling like you're being followed.");
			clan(String.format("[ClanName] %s has a funny feeling like he would have been followed: %s at 50 killcount.",
				name.replace(' ', ' '), "TzRek-Jad"));
			tick();
		}

		assertEquals(Collections.nCopies(3, new PetDetector.Data(ItemID.JAD_PET, "TzRek-Jad", false)), sent());
	}

	@Test
	public void anotherPlayersBroadcastIsNotTheirs()
	{
		clan("[ClanName] Someone Else has a funny feeling like he would have been followed: TzRek-Jad at 50 killcount.");
		chat("You have a funny feeling like you're being followed.");
		clan("[ClanName] Someone Else has a funny feeling like he would have been followed: TzRek-Jad at 50 killcount.");
		waitForTheName();

		assertEquals(pet(null, null, false), sent());
	}

	@Test
	public void otherMessagesAreIgnored()
	{
		chat("You feel Forsen's warmth behind you.");
		waitForTheName();

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void theDataIsTheGoldenSample()
	{
		items.add(ItemID.CHAOSELEPET, "Pet chaos elemental", 0);

		chat("You have a funny feeling like you're being followed.");
		chat("New item added to your collection log: Pet chaos elemental");
		waitForTheName();

		assertEquals(GoldenSample.data("pet.json"), GoldenSample.wire(sent().get(0)));
	}

	private void chat(String message)
	{
		detector.onChatMessage(FakeGame.gameMessage(message));
	}

	private void clan(String message)
	{
		detector.onChatMessage(FakeGame.chat(ChatMessageType.CLAN_MESSAGE, message));
	}

	private void tick()
	{
		detector.onGameTick(new GameTick());
	}

	private void waitForTheName()
	{
		for (int i = 0; i <= PetDetector.MAX_TICKS_WAIT; i++)
		{
			tick();
		}
	}

	private List<Object> sent()
	{
		return site.data(PetDetector.KIND);
	}

	private static List<Object> pet(Integer itemId, String name, boolean duplicate)
	{
		return Collections.singletonList(new PetDetector.Data(itemId, name, duplicate));
	}
}
