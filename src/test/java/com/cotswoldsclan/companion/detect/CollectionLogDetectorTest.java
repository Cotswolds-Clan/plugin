/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/test/java/dinkplugin/notifiers/CollectionNotifierTest.java at 9157d6d.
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
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.runelite.api.GameState;
import net.runelite.api.ScriptID;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import static org.junit.Assert.assertEquals;
import org.junit.Before;
import org.junit.Test;

/** Dink's collection log messages and pop-ups, and the collection_log {@code data} the Site receives. */
public class CollectionLogDetectorTest
{
	/** Dink's fallback for the slots in the whole log. */
	private static final int TOTAL_ENTRIES = 1_692;
	private static final int SEERCULL_PRICE = 23_000;
	private static final int SEERS_RING_PRICE = 420_000;

	private final FakeSite site = new FakeSite();
	private final FakeItems items = new FakeItems()
		.add(ItemID.DAGANOTH_CAVE_MAGIC_SHORTBOW, "Seercull", SEERCULL_PRICE)
		.add(ItemID.SEER_RING, "Seers ring", SEERS_RING_PRICE);
	private final FakeGame game = new FakeGame();
	private final CollectionLogDetector detector = new CollectionLogDetector(items, game, site.sender);

	/** Dink's setup: new slots said in chat, and the game's counts. */
	@Before
	public void logIn()
	{
		game.varbits.put(VarbitID.OPTION_COLLECTION_NEW_ITEM, 1);
		game.varps.put(VarPlayerID.COLLECTION_COUNT_MAX, TOTAL_ENTRIES);
		game.varps.put(VarPlayerID.COLLECTION_COUNT, 299);
		tick();
	}

	@Test
	public void aNewSlotInChatIsSent()
	{
		chat("New item added to your collection log: Seercull");

		assertEquals(slots(seercull(300, TOTAL_ENTRIES)), sent());
	}

	@Test
	public void aNewSlotInThePopupIsSentAndTheChatIgnored()
	{
		game.varbits.put(VarbitID.OPTION_COLLECTION_NEW_ITEM, 3);
		game.varcStrings.put(VarClientID.NOTIFICATION_TITLE, "Collection log");
		game.varcStrings.put(VarClientID.NOTIFICATION_MAIN, "New item:<br>Seercull");

		chat("New item added to your collection log: Seercull");
		assertEquals(Collections.emptyList(), site.reports);

		script(ScriptID.NOTIFICATION_START);
		script(ScriptID.NOTIFICATION_DELAY);

		assertEquals(slots(seercull(300, TOTAL_ENTRIES)), sent());
	}

	@Test
	public void unknownCountsAreLeftOutUntilTheGameSendsThem()
	{
		gameState(GameState.LOGIN_SCREEN);
		game.varps.put(VarPlayerID.COLLECTION_COUNT, 0);
		game.varps.put(VarPlayerID.COLLECTION_COUNT_MAX, 0);

		chat("New item added to your collection log: Seercull");

		// Jagex sends the counts shortly after.
		game.varps.put(VarPlayerID.COLLECTION_COUNT, 100);
		game.varps.put(VarPlayerID.COLLECTION_COUNT_MAX, TOTAL_ENTRIES);
		tick();
		chat("New item added to your collection log: Seers ring");

		assertEquals(Arrays.asList(seercull(null, null),
			new CollectionLogDetector.Data(ItemID.SEER_RING, "Seers ring", (long) SEERS_RING_PRICE, 101, TOTAL_ENTRIES)),
			sent());
	}

	@Test
	public void slotsInOneTickAreCountedHere()
	{
		chat("New item added to your collection log: Seercull");
		chat("New item added to your collection log: Seers ring");

		assertEquals(Arrays.asList(seercull(300, TOTAL_ENTRIES),
			new CollectionLogDetector.Data(ItemID.SEER_RING, "Seers ring", (long) SEERS_RING_PRICE, 301, TOTAL_ENTRIES)),
			sent());
	}

	@Test
	public void aSlotNoItemIsNamedForIsNotSent()
	{
		chat("New item added to your collection log: Forsen's left sock");

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void otherMessagesAreIgnored()
	{
		chat("New item added to your backpack: weed");

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void theDataIsTheGoldenSample()
	{
		items.add(ItemID.TRAIL_ZAMORAK_CHAPS, "Zamorak chaps", 500_812);
		game.varps.put(VarPlayerID.COLLECTION_COUNT_MAX, 1568);
		game.varps.put(VarPlayerID.COLLECTION_COUNT, 420);
		gameState(GameState.LOGIN_SCREEN);
		tick();

		chat("New item added to your collection log: Zamorak chaps");

		assertEquals(GoldenSample.data("collection_log.json"), GoldenSample.wire(sent().get(0)));
	}

	private void chat(String message)
	{
		detector.onChatMessage(FakeGame.gameMessage(message));
	}

	private void script(int id)
	{
		detector.onScriptPostFired(new ScriptPostFired(id));
	}

	private void tick()
	{
		detector.onGameTick(new GameTick());
	}

	private void gameState(GameState state)
	{
		GameStateChanged event = new GameStateChanged();
		event.setGameState(state);
		detector.onGameStateChanged(event);
	}

	private List<Object> sent()
	{
		return site.data(CollectionLogDetector.KIND);
	}

	private static CollectionLogDetector.Data seercull(Integer completed, Integer total)
	{
		return new CollectionLogDetector.Data(ItemID.DAGANOTH_CAVE_MAGIC_SHORTBOW, "Seercull", (long) SEERCULL_PRICE,
			completed, total);
	}

	private static List<Object> slots(CollectionLogDetector.Data data)
	{
		return Collections.singletonList(data);
	}
}
