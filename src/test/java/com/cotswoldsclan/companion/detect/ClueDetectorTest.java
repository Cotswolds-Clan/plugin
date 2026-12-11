/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/test/java/dinkplugin/notifiers/ClueNotifierTest.java at 9157d6d.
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
import com.cotswoldsclan.companion.report.Thresholds;
import java.util.Collections;
import java.util.List;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import static org.junit.Assert.assertEquals;
import org.junit.Before;
import org.junit.Test;

/** Dink's clue messages and reward screens, and the clue {@code data} the Site receives. */
public class ClueDetectorTest
{
	private static final int RUBY_PRICE = 900;
	private static final int TUNA_PRICE = 100;

	private final FakeSite site = new FakeSite();
	private final FakeItems items = new FakeItems()
		.add(ItemID.RUBY, "Ruby", RUBY_PRICE)
		.add(ItemID.TUNA, "Tuna", TUNA_PRICE);
	private final FakeGame game = new FakeGame();
	private final ClueDetector detector = new ClueDetector(items, game, site.filter, site.sender);

	/** Dink's tests send rewards worth 500 or more. */
	@Before
	public void lowerTheMinimumValue()
	{
		site.thresholds(Thresholds.defaults().toBuilder().lootMinValue(500).build());
	}

	@Test
	public void aRewardWorthEnoughIsSent()
	{
		chat("You have completed 1312 medium Treasure Trails.");
		reward(ItemID.RUBY, 1);

		assertEquals(clue("medium", 1312, new ReportItem(ItemID.RUBY, "Ruby", 1, RUBY_PRICE), RUBY_PRICE), sent());
	}

	@Test
	public void theFirstClueOfATierIsSent()
	{
		chat("You have completed 1 easy Treasure Trail.");
		reward(ItemID.RUBY, 1);

		assertEquals(clue("easy", 1, new ReportItem(ItemID.RUBY, "Ruby", 1, RUBY_PRICE), RUBY_PRICE), sent());
	}

	@Test
	public void aRewardBelowTheThresholdIsNeverSent()
	{
		chat("You have completed 1337 medium Treasure Trails.");
		reward(ItemID.TUNA, 1);

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void anAlwaysTierIsSentWhateverItIsWorth()
	{
		chat("You have completed 5 master Treasure Trails.");
		reward(ItemID.TUNA, 1);

		assertEquals(clue("master", 5, new ReportItem(ItemID.TUNA, "Tuna", 1, TUNA_PRICE), TUNA_PRICE), sent());
	}

	@Test
	public void aRewardScreenWithoutTheMessageIsNotSent()
	{
		reward(ItemID.RUBY, 1);

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void theMessageGoesStaleAfterATick()
	{
		chat("You have completed 1312 medium Treasure Trails.");
		detector.onGameTick(new GameTick());
		detector.onGameTick(new GameTick());
		reward(ItemID.RUBY, 1);

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void theDataIsTheGoldenSample()
	{
		site.thresholds(Thresholds.defaults());
		items.add(ItemID.BOOTS_RANGER, "Ranger boots", 31_000_000).add(ItemID.COINS, "Coins", 1);

		chat("You have completed 123 medium Treasure Trails.");
		game.widget(InterfaceID.TrailRewardscreen.ITEMS, ItemID.BOOTS_RANGER, 1, ItemID.COINS, 4000, ItemID.COINS, 200);
		loadRewardScreen();

		assertEquals(GoldenSample.data("clue.json"), GoldenSample.wire(sent().get(0)));
	}

	private void chat(String message)
	{
		detector.onChatMessage(FakeGame.gameMessage(message));
	}

	private void reward(int itemId, int quantity)
	{
		game.widget(InterfaceID.TrailRewardscreen.ITEMS, itemId, quantity);
		loadRewardScreen();
	}

	private void loadRewardScreen()
	{
		WidgetLoaded event = new WidgetLoaded();
		event.setGroupId(InterfaceID.TRAIL_REWARDSCREEN);
		detector.onWidgetLoaded(event);
	}

	private List<Object> sent()
	{
		return site.data(ClueDetector.KIND);
	}

	private static List<Object> clue(String tier, int count, ReportItem item, long value)
	{
		return Collections.singletonList(new ClueDetector.Data(tier, count, Collections.singletonList(item), value));
	}
}
