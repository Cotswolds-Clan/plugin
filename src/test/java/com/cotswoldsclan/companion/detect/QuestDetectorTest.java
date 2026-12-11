/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/test/java/dinkplugin/notifiers/QuestNotifierTest.java at 9157d6d.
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
import java.util.Collections;
import java.util.List;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import org.junit.Before;
import org.junit.Test;

public class QuestDetectorTest
{
	private final FakeSite site = new FakeSite();
	private final FakeGameReads game = new FakeGameReads();
	private final QuestDetector detector = new QuestDetector(game, site.sender);

	/** Dink's quest counts. */
	@Before
	public void counts()
	{
		counts(22, 156, 44, 293);
	}

	@Test
	public void aCompletedQuestIsSent()
	{
		complete("You have completed the Dragon Slayer I quest!");

		assertEquals(Collections.singletonList(new QuestDetector.Data("Dragon Slayer I", 22, 156, 44, 293)), sent());
	}

	@Test
	public void theCountsAreReadOnceOnTheNextTick()
	{
		game.widgetText(InterfaceID.Questscroll.QUEST_TITLE, "You have completed Dragon Slayer II!");
		detector.onWidgetLoaded(widgetLoaded(InterfaceID.QUESTSCROLL));
		// The game counts the quest after the scroll loads.
		counts(23, 156, 49, 293);
		detector.onGameTick(new GameTick());
		detector.onGameTick(new GameTick());

		assertEquals(Collections.singletonList(new QuestDetector.Data("Dragon Slayer II", 23, 156, 49, 293)), sent());
	}

	@Test
	public void otherInterfacesAreIgnored()
	{
		game.widgetText(InterfaceID.Questscroll.QUEST_TITLE, "You have completed the Dragon Slayer I quest!");
		detector.onWidgetLoaded(widgetLoaded(-1));
		detector.onGameTick(new GameTick());

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void aPartialCompletionIsNotSent()
	{
		complete("You have... kind of... completed Hazeel Cult!");

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void questNamesAreParsedAsDinkDoes()
	{
		assertEquals("Recipe for Disaster - Another Cook's Quest", QuestNames.parse("You have completed Another Cook's Quest!"));
		assertEquals("Recipe for Disaster - Another Cook's Quest", QuestNames.parse("You have assisted the Lumbridge Cook... again!"));
		assertEquals("Recipe for Disaster - Goblin Generals", QuestNames.parse("You have freed the Goblin Generals!"));
		assertEquals("Recipe for Disaster - Sir Amik Varze", QuestNames.parse("You have freed Sir Amik Varze!"));
		assertEquals("Recipe for Disaster - Skrach Uglogwee", QuestNames.parse("You have freed Skrach 'Bone Crusher' Uglogwee!"));
		assertEquals("Recipe for Disaster", QuestNames.parse("You have completed Recipe for Disaster!"));

		assertEquals("Doric's Quest", QuestNames.parse("You have completed Doric's Quest!"));
		assertEquals("Heroes Quest", QuestNames.parse("You have completed the Heroes' Quest!"));

		assertEquals("Dragon Slayer II", QuestNames.parse("You have completed Dragon Slayer II!"));
		assertEquals("Rag and Bone Man II", QuestNames.parse("You have completed Rag and Bone Man II!"));
		assertEquals("Fairytale II - Cure a Queen", QuestNames.parse("You have completed Fairytale II - Cure a Queen!"));

		assertNull(QuestNames.parse("You have... kind of... completed Hazeel Cult!"));
		assertEquals("Hazeel Cult", QuestNames.parse("You have completed Hazeel Cult!"));
	}

	@Test
	public void theDataIsTheGoldenSample() throws IOException
	{
		counts(150, 172, 290, 330);
		complete("You have completed Dragon Slayer II!");

		GoldenSample.assertData(QuestDetector.KIND, sent().get(0));
	}

	private void complete(String title)
	{
		game.widgetText(InterfaceID.Questscroll.QUEST_TITLE, title);
		detector.onWidgetLoaded(widgetLoaded(InterfaceID.QUESTSCROLL));
		detector.onGameTick(new GameTick());
	}

	private void counts(int completed, int total, int points, int totalPoints)
	{
		game.varbit(VarbitID.QUESTS_COMPLETED_COUNT, completed);
		game.varbit(VarbitID.QUESTS_TOTAL_COUNT, total);
		game.varp(VarPlayerID.QP, points);
		game.varbit(VarbitID.QP_MAX, totalPoints);
	}

	private List<Object> sent()
	{
		return site.data(QuestDetector.KIND);
	}

	private static WidgetLoaded widgetLoaded(int group)
	{
		WidgetLoaded event = new WidgetLoaded();
		event.setGroupId(group);
		return event;
	}
}
