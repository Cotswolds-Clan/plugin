/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/test/java/dinkplugin/notifiers/SpeedrunNotifierTest.java at 9157d6d.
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
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.runelite.api.ChatMessageType;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import static org.junit.Assert.assertEquals;
import org.junit.Before;
import org.junit.Test;

public class SpeedrunDetectorTest
{
	private static final String QUEST_NAME = "Cook's Assistant";
	/** Dink's personal best, 1:30.25. */
	private static final String PERSONAL_BEST = "1:30.25";
	private static final long PERSONAL_BEST_MS = 90_250;

	private final FakeSite site = new FakeSite();
	private final FakeGameReads game = new FakeGameReads();
	private final SpeedrunDetector detector = new SpeedrunDetector(game, site.sender);

	/** Dink's speedrun scroll. */
	@Before
	public void scroll()
	{
		game.widgetText(InterfaceID.QuestscrollSpeedrun.QUEST_TITLE, "You have completed " + QUEST_NAME + "!");
		game.widgetText(InterfaceID.QuestscrollSpeedrun.BEST_TEXT, PERSONAL_BEST);
	}

	@Test
	public void aPersonalBestIsSent()
	{
		finish("1:15.30", "Speedrun duration: 1:15.30 (new personal best)");

		assertEquals(runs(new SpeedrunDetector.Data(QUEST_NAME, 75_300, 75_300, true)), sent());
	}

	@Test
	public void aRunThatIsNotAPersonalBestIsSentToo()
	{
		finish("1:40.30", "Speedrun duration: 1:40.30");

		assertEquals(runs(new SpeedrunDetector.Data(QUEST_NAME, 100_300, PERSONAL_BEST_MS, false)), sent());
	}

	@Test
	public void eachRunIsJudgedByItsOwnMessage()
	{
		finish("1:15.30", "Speedrun duration: 1:15.30 (new personal best)");
		finish("1:45.30", "Speedrun duration: 1:45.30");
		// A scroll with no message before it is not a personal best either.
		game.widgetText(InterfaceID.QuestscrollSpeedrun.TIME_TEXT, "1:50.00");
		detector.onWidgetLoaded(speedrunScroll());

		assertEquals(Arrays.asList(
			new SpeedrunDetector.Data(QUEST_NAME, 75_300, 75_300, true),
			new SpeedrunDetector.Data(QUEST_NAME, 105_300, PERSONAL_BEST_MS, false),
			new SpeedrunDetector.Data(QUEST_NAME, 110_000, PERSONAL_BEST_MS, false)), sent());
	}

	@Test
	public void aScrollWithoutATimeIsNotSent()
	{
		detector.onChatMessage(gameMessage("Speedrun duration: 1:15.30 (new personal best)"));
		detector.onWidgetLoaded(speedrunScroll());

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void timesAreParsedWithHoursAndHundredths()
	{
		assertEquals(3_735_000, SpeedrunDetector.millis("1:02:15"));
		assertEquals(75_300, SpeedrunDetector.millis("1:15.30"));
		assertEquals(0, SpeedrunDetector.millis("soon"));
	}

	@Test
	public void theDataIsTheGoldenSample() throws IOException
	{
		finish("1:13.20", "Speedrun duration: <col=ff0000>1:13.20</col> (new personal best)");

		GoldenSample.assertData(SpeedrunDetector.KIND, sent().get(0));
	}

	private void finish(String time, String message)
	{
		game.widgetText(InterfaceID.QuestscrollSpeedrun.TIME_TEXT, time);
		detector.onChatMessage(gameMessage(message));
		detector.onWidgetLoaded(speedrunScroll());
	}

	private List<Object> sent()
	{
		return site.data(SpeedrunDetector.KIND);
	}

	private static List<Object> runs(SpeedrunDetector.Data data)
	{
		return Collections.singletonList(data);
	}

	private static ChatMessage gameMessage(String message)
	{
		return new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "", message, "", 0);
	}

	private static WidgetLoaded speedrunScroll()
	{
		WidgetLoaded event = new WidgetLoaded();
		event.setGroupId(InterfaceID.QUESTSCROLL_SPEEDRUN);
		return event;
	}
}
