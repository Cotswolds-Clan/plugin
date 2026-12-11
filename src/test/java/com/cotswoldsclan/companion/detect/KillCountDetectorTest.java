/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/test/java/dinkplugin/notifiers/KillCountNotifierTest.java at 9157d6d.
 * Its chat lines are Dink's; its assertions are this plugin's.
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

import com.cotswoldsclan.companion.detect.KillCountDetector.Data;
import com.cotswoldsclan.companion.report.FakeSite;
import com.cotswoldsclan.companion.report.Thresholds;
import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.runelite.api.ChatMessageType;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameTick;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class KillCountDetectorTest
{
	private static final Gson WIRE =
		new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();

	private final FakeSite site = new FakeSite();
	private final KillCountDetector detector = new KillCountDetector(site.filter, site.sender);

	@Test
	public void aCountAtTheStepIsSent()
	{
		step(70);

		game("Your King Black Dragon kill count is: 420.");
		tick();

		assertEquals(sent("King Black Dragon", 420, null, null), sent());
	}

	@Test
	public void theFirstKillIsSent()
	{
		game("Your King Black Dragon kill count is: 1.");
		tick();

		assertEquals(sent("King Black Dragon", 1, null, null), sent());
	}

	@Test
	public void aPersonalBestIsSentWithItsTime()
	{
		game("Your Zulrah kill count is: 12.");
		game("Fight duration: 0:56.50 (new personal best).");
		tick();

		assertEquals(sent("Zulrah", 12, 56_500L, true), sent());
	}

	@Test
	public void aTimeWaitsForItsCount()
	{
		game("Fight duration: 1:54.00 (new personal best)");
		ticks(KillCountDetector.MAX_WAIT_TICKS - 1);
		game("Your Grotesque Guardians kill count is: 79.");
		tick();

		assertEquals(sent("Grotesque Guardians", 79, 114_000L, true), sent());
	}

	@Test
	public void aTimeWaitingTooLongIsDropped()
	{
		step(1);

		game("Fight duration: 1:54.00 (new personal best)");
		ticks(KillCountDetector.MAX_WAIT_TICKS + 1);
		game("Your Grotesque Guardians kill count is: 80.");
		tick();

		assertEquals(sent("Grotesque Guardians", 80, null, null), sent());
	}

	@Test
	public void timesInHoursOrWholeSecondsAreRead()
	{
		game("Your Zulrah kill count is: 1.");
		game("Fight duration: 1:00:56.50 (new personal best).");
		tick();
		game("Your Zulrah kill count is: 13.");
		game("Fight duration: 0:56 (new personal best).");
		tick();

		assertEquals(Arrays.<Object>asList(
			new Data("Zulrah", 1, 3_656_500L, true),
			new Data("Zulrah", 13, 56_000L, true)
		), sent());
	}

	@Test
	public void aChambersOfXericPersonalBestIsSent()
	{
		raidComplete("Congratulations - your raid is complete!\nTeam size: 24+ players Duration: 36:04.20 (new personal best)");
		game("Your completed Chambers of Xeric count is: 125.");
		tick();

		assertEquals(sent("Chambers of Xeric", 125, 2_164_200L, true), sent());
	}

	@Test
	public void aChambersOfXericCountAtTheStepIsSentWithItsTime()
	{
		step(25);

		raidComplete("Congratulations - your raid is complete!\nTeam size: Solo Duration: 46:31.80 Personal best: 40:24.60");
		game("Your completed Chambers of Xeric count is: 150.");
		tick();

		assertEquals(sent("Chambers of Xeric", 150, 2_791_800L, null), sent());
	}

	@Test
	public void theTheatreOfBloodsChallengeTimeIsKept()
	{
		game("Wave 'The Final Challenge' (Normal Mode) complete!\nDuration: 7:42.60\nTheatre of Blood completion time: 21:33.60 (new personal best)");
		game("Theatre of Blood total completion time: 25:28.80 (new personal best)");
		game("Your completed Theatre of Blood count is: 1.");
		tick();

		assertEquals(sent("Theatre of Blood", 1, 1_293_600L, true), sent());
	}

	@Test
	public void aTheatreOfBloodTotalTimePersonalBestIsNotTheChallenges()
	{
		step(5);

		game("Wave 'The Final Challenge' (Normal Mode) complete!\nDuration: 6:37.80\nTheatre of Blood completion time: 19:26.40. Personal best: 19:24.00");
		game("Theatre of Blood total completion time: 26:34.20 (new personal best)");
		game("Your completed Theatre of Blood count is: 5.");
		tick();

		assertEquals(sent("Theatre of Blood", 5, 1_166_400L, null), sent());
	}

	@Test
	public void theGauntletIsItsBoss()
	{
		game("Challenge duration: 10:25 (new personal best).");
		game("Preparation time: 7:09.60. Hunllef kill time: 3:15.40.");
		game("Your Gauntlet completion count is: 10.");
		tick();

		assertEquals(sent("Crystalline Hunllef", 10, 625_000L, true), sent());
	}

	@Test
	public void subduedTimesAreRead()
	{
		game("Subdued in 6:30 (new personal best).");
		game("Your Tempoross kill count is: 69.");
		tick();

		assertEquals(sent("Tempoross", 69, 390_000L, true), sent());
	}

	@Test
	public void aTombsOfAmascutModeIsPartOfItsName()
	{
		game("Tombs of Amascut: Expert Mode total completion time: 25:00 (new personal best)");
		game("Your completed Tombs of Amascut: Expert Mode count is: 8.");
		tick();

		assertEquals(sent("Tombs of Amascut: Expert Mode", 8, 1_500_000L, true), sent());
	}

	@Test
	public void aTimeThatIsNotAPersonalBestIsSentWithoutTheFlag()
	{
		step(6);

		game("Your Zulrah kill count is: 12.");
		game("Fight duration: 0:59.30. Personal best: 0:56.50");
		tick();

		assertEquals(sent("Zulrah", 12, 59_300L, null), sent());
	}

	@Test
	public void otherCountsAreRead()
	{
		step(1);

		game("Your Lunar Chest count is: 30.");
		tick();
		game("Your Yama success count is: 4.");
		game("Fight duration: 6:50. Personal best: 6:41");
		tick();
		game("Your Bryophyta chests opened count is: 5.");
		tick();
		game("Your King Black Dragon kill count is: 1,337.");
		tick();
		game("Subdued in 6:13. Personal best: 5:57");
		game("Your Tempoross kill count is: 1,337.");
		tick();

		assertEquals(Arrays.<Object>asList(
			new Data("Lunar Chest", 30, null, null),
			new Data("Yama", 4, 410_000L, null),
			new Data("Bryophyta chests", 5, null, null),
			new Data("King Black Dragon", 1337, null, null),
			new Data("Tempoross", 1337, 373_000L, null)
		), sent());
	}

	@Test
	public void theDataIsTheGoldenSample() throws IOException
	{
		raidComplete("Congratulations - your raid is complete!\nTeam size: Solo Duration: 46:34.00 (new personal best)");
		game("Your completed Chambers of Xeric count is: 100.");
		tick();

		try (Reader sample = new InputStreamReader(
			getClass().getResourceAsStream("/api/v1/reports/kill_count.json"), StandardCharsets.UTF_8))
		{
			JsonObject expected = new JsonParser().parse(sample).getAsJsonObject().getAsJsonObject("data");
			assertEquals(expected, WIRE.toJsonTree(sent().get(0)));
		}
	}

	@Test
	public void countsBelowTheThresholdsAreNeverSent()
	{
		game("Your Zulrah kill count is: 12.");
		game("Fight duration: 0:59.30. Personal best: 0:56.50");
		tick();
		raidComplete("Congratulations - your raid is complete!\nTeam size: Solo Duration: 46:31.80 Personal best: 40:24.60");
		game("Your completed Chambers of Xeric count is: 147.");
		tick();
		game("Subdued in 6:13. Personal best: 5:57");
		game("Your Tempoross kill count is: 69.");
		tick();
		game("Tombs of Amascut total completion time: 29:45.60. Personal best: 25:08.40");
		game("Your completed Tombs of Amascut count is: 40.");
		tick();
		game("Theatre of Blood total completion time: 23:42.60. Personal best: 20:47.00");
		game("Your completed Theatre of Blood count is: 17.");
		tick();

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void agilityLapsAreNotKillCounts()
	{
		step(1);

		game("Your Ardougne Rooftop lap count is: 200.");
		tick();
		game("Your Agility Arena Total Ticket count is: 1,000.");
		tick();
		game("Your Prifddinas Agility Course lap count is: 1.");
		tick();

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void onlyTheGamesOwnMessagesCount()
	{
		detector.onChatMessage(new ChatMessage(null, ChatMessageType.PUBLICCHAT, "Oak Leaf",
			"Your King Black Dragon kill count is: 1.", null, 0));
		detector.onChatMessage(new ChatMessage(null, ChatMessageType.FRIENDSCHATNOTIFICATION, "",
			"Your King Black Dragon kill count is: 1.", null, 0));
		tick();

		assertEquals(Collections.emptyList(), site.reports);
	}

	private void step(int step)
	{
		site.thresholds(Thresholds.defaults().toBuilder().killCountStep(step).build());
	}

	private void game(String message)
	{
		detector.onChatMessage(new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "", message, null, 0));
	}

	/** Dink's raid message, with its line breaks as the game sends them. */
	private void raidComplete(String message)
	{
		detector.onChatMessage(new ChatMessage(null, ChatMessageType.FRIENDSCHATNOTIFICATION, "",
			message.replace("\n", "<br>"), null, 0));
	}

	private void tick()
	{
		detector.onGameTick(new GameTick());
	}

	private void ticks(int n)
	{
		for (int i = 0; i < n; i++)
		{
			tick();
		}
	}

	private List<Object> sent()
	{
		return site.data("kill_count");
	}

	private static List<Object> sent(String boss, int count, Long timeMs, Boolean personalBest)
	{
		return Collections.singletonList(new Data(boss, count, timeMs, personalBest));
	}
}
