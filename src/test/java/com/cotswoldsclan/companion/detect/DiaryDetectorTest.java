/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/test/java/dinkplugin/notifiers/DiaryNotifierTest.java at 9157d6d.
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
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.runelite.api.ChatMessageType;
import net.runelite.api.GameState;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.VarbitID;
import static org.junit.Assert.assertEquals;
import org.junit.Before;
import org.junit.Test;

public class DiaryDetectorTest
{
	private static final int COMPLETED_TASKS = 469;
	private static final int TOTAL_TASKS = 492;

	private final FakeSite site = new FakeSite();
	private final FakeGameReads game = new FakeGameReads();
	private final DiaryDetector detector = new DiaryDetector(game, site.filter, site.sender);

	/** Dink's task counts. */
	@Before
	public void taskCounts()
	{
		game.intScript(DiaryDetector.COMPLETED_TASKS_SCRIPT, COMPLETED_TASKS);
		game.intScript(DiaryDetector.TOTAL_TASKS_SCRIPT, TOTAL_TASKS);
	}

	@Test
	public void aFirstDiaryIsSent()
	{
		site.thresholds(Thresholds.defaults().toBuilder().diaryTiers(Arrays.asList("easy", "hard", "elite")).build());
		logIn(0);

		game.intScript(DiaryDetector.COMPLETED_TASKS_SCRIPT, 11);
		varbit(VarbitID.DESERT_DIARY_EASY_COMPLETE, 1);
		tick();

		assertEquals(diaries(new DiaryDetector.Data("Desert", "easy", 11, TOTAL_TASKS)), sent());
	}

	@Test
	public void karamjaIsCompleteAtTwo()
	{
		logIn(1);

		varbit(VarbitID.ATJUN_HARD_DONE, 2);
		tick();

		assertEquals(diaries(new DiaryDetector.Data("Karamja", "hard", COMPLETED_TASKS, TOTAL_TASKS)), sent());
	}

	@Test
	public void theMessageBoxIsSent()
	{
		logIn(1);

		messageBox("Congratulations! You have completed all of the hard tasks in the Karamja area. Speak to Pirate Jackie the Fruit to claim your reward.");
		tick();

		assertEquals(diaries(new DiaryDetector.Data("Karamja", "hard", COMPLETED_TASKS, TOTAL_TASKS)), sent());
	}

	@Test
	public void theMessageBoxMayShortenTheArea()
	{
		game.varbit(VarbitID.WESTERN_DIARY_HARD_COMPLETE, 0);
		logIn(1);

		messageBox("Congratulations! You have completed all of the hard tasks in the Western Province area. Speak to the Elder Gnome child at the Gnome Stronghold to claim your reward.");
		tick();

		assertEquals(diaries(new DiaryDetector.Data("Western Provinces", "hard", COMPLETED_TASKS, TOTAL_TASKS)), sent());
	}

	@Test
	public void theVarbitAndTheMessageBoxAreOneReport()
	{
		logIn(1);

		varbit(VarbitID.ATJUN_HARD_DONE, 2);
		messageBox("Congratulations! You have completed all of the hard tasks in the Karamja area. Speak to Pirate Jackie the Fruit to claim your reward.");
		tick();
		messageBox("Congratulations! You have completed all of the hard tasks in the Karamja area. Speak to Pirate Jackie the Fruit to claim your reward.");
		tick();

		assertEquals(diaries(new DiaryDetector.Data("Karamja", "hard", COMPLETED_TASKS, TOTAL_TASKS)), sent());
	}

	@Test
	public void twoDiariesOnOneTickAreBothSent()
	{
		logIn(0);

		varbit(VarbitID.VARROCK_DIARY_HARD_COMPLETE, 1);
		varbit(VarbitID.FALADOR_DIARY_HARD_COMPLETE, 1);
		tick();

		assertEquals(Arrays.<Object>asList(
			new DiaryDetector.Data("Varrock", "hard", COMPLETED_TASKS, TOTAL_TASKS),
			new DiaryDetector.Data("Falador", "hard", COMPLETED_TASKS, TOTAL_TASKS)), sent());
	}

	@Test
	public void aSecondDiaryOnTheNextTickIsSent()
	{
		logIn(0);

		varbit(VarbitID.VARROCK_DIARY_HARD_COMPLETE, 1);
		tick();
		varbit(VarbitID.FALADOR_DIARY_HARD_COMPLETE, 1);
		tick();

		assertEquals(2, sent().size());
	}

	@Test
	public void aLateMessageBoxAfterTheVarbitIsNotSentAgain()
	{
		logIn(1);

		varbit(VarbitID.ATJUN_HARD_DONE, 2);
		tick();
		tick();
		tick();
		messageBox("Congratulations! You have completed all of the hard tasks in the Karamja area. Speak to Pirate Jackie the Fruit to claim your reward.");
		tick();

		assertEquals(diaries(new DiaryDetector.Data("Karamja", "hard", COMPLETED_TASKS, TOTAL_TASKS)), sent());
	}

	@Test
	public void startingKaramjaIsNotCompletingIt()
	{
		logIn(0);

		varbit(VarbitID.ATJUN_HARD_DONE, 1);
		tick();

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void anAlreadyCompleteDiaryIsNotSent()
	{
		logIn(1);

		varbit(VarbitID.DESERT_DIARY_ELITE_COMPLETE, 1);
		tick();

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void nothingIsSentBeforeTheDiariesAreRead()
	{
		varbit(VarbitID.DESERT_DIARY_ELITE_COMPLETE, 1);
		tick();

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void afterALoadingScreenTheDiariesAreReadAgain()
	{
		logIn(0);
		GameStateChanged loading = new GameStateChanged();
		loading.setGameState(GameState.LOADING);
		detector.onGameStateChanged(loading);

		varbit(VarbitID.DESERT_DIARY_ELITE_COMPLETE, 1);
		tick();

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void tiersBelowTheThresholdsAreNeverSent()
	{
		logIn(0);

		varbit(VarbitID.FALADOR_DIARY_EASY_COMPLETE, 1);
		messageBox("Congratulations! You have completed all of the easy tasks in the Karamja area. Speak to Pirate Jackie the Fruit to claim your reward.");
		tick();

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void theDataIsTheGoldenSample() throws IOException
	{
		game.intScript(DiaryDetector.COMPLETED_TASKS_SCRIPT, 152);
		logIn(0);

		varbit(VarbitID.VARROCK_DIARY_HARD_COMPLETE, 1);
		tick();

		GoldenSample.assertData(DiaryDetector.KIND, sent().get(0));
	}

	/** Every diary's varbit at {@code value}, unless the test set it, then Dink's 16 ticks. */
	private void logIn(int value)
	{
		game.varbitDefault = value;
		for (int i = 0; i < 16; i++)
		{
			tick();
		}
	}

	private void tick()
	{
		detector.onGameTick(new GameTick());
	}

	private void varbit(int varbit, int value)
	{
		VarbitChanged event = new VarbitChanged();
		event.setVarbitId(varbit);
		event.setValue(value);
		detector.onVarbitChanged(event);
	}

	private void messageBox(String message)
	{
		detector.onChatMessage(new ChatMessage(null, ChatMessageType.MESBOX, "", message, "", 0));
	}

	private List<Object> sent()
	{
		return site.data(DiaryDetector.KIND);
	}

	private static List<Object> diaries(DiaryDetector.Data data)
	{
		return Collections.singletonList(data);
	}
}
