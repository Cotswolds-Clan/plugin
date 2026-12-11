/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/test/java/dinkplugin/notifiers/CombatTaskNotifierTest.java and
 * src/test/java/dinkplugin/notifiers/CombatTaskMatcherTest.java at 9157d6d.
 * Its chat lines and points are Dink's; its assertions are this plugin's.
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

import com.cotswoldsclan.companion.detect.CombatAchievementDetector.Data;
import com.cotswoldsclan.companion.detect.CombatAchievementDetector.Tier;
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
import org.junit.Before;
import org.junit.Test;

public class CombatAchievementDetectorTest
{
	private static final Gson WIRE =
		new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();

	private final FakeSite site = new FakeSite();
	private final FakeCombatTaskPoints points = new FakeCombatTaskPoints();
	private final CombatAchievementDetector detector =
		new CombatAchievementDetector(points, site.filter, site.sender);

	/** Dink's unlock points, elite's not yet sent by the game. */
	@Before
	public void unlockPoints()
	{
		points.unlockAt(Tier.EASY, 33);
		points.unlockAt(Tier.MEDIUM, 115);
		points.unlockAt(Tier.HARD, 304);
		points.unlockAt(Tier.MASTER, 1465);
		points.unlockAt(Tier.GRANDMASTER, 2005);
	}

	@Test
	public void aTaskIsSentWithItsPoints()
	{
		points.total = 200;

		complete("Congratulations, you've completed a hard combat task: Whack-a-Mole.");

		assertEquals(sent(new Data("Whack-a-Mole", "hard", 3, 200, null)), site.data("combat_achievement"));
	}

	@Test
	public void aTaskThatUnlocksATiersRewardsNamesThatTier()
	{
		points.total = 1460 + 6;

		complete("Congratulations, you've completed a grandmaster combat task: No Pressure (6 points).");

		assertEquals(sent(new Data("No Pressure", "grandmaster", 6, 1466, "master")),
			site.data("combat_achievement"));
	}

	@Test
	public void theLastTaskUnlocksGrandmaster()
	{
		points.total = 1999 + 6;

		complete("Congratulations, you've completed a grandmaster combat task: No Pressure (6 points).");

		assertEquals(sent(new Data("No Pressure", "grandmaster", 6, 2005, "grandmaster")),
			site.data("combat_achievement"));
	}

	@Test
	public void theDataIsTheGoldenSample() throws IOException
	{
		points.total = 1465;

		complete("Congratulations, you've completed a grandmaster combat task: Peach Conjurer (6 points).");

		assertEquals(goldenData(), WIRE.toJsonTree(site.data("combat_achievement").get(0)));
	}

	@Test
	public void everyTierAndTaskNameIsRead()
	{
		site.thresholds(Thresholds.defaults().toBuilder()
			.combatTaskTiers(Arrays.asList("easy", "medium", "hard", "elite", "master", "grandmaster"))
			.build());
		points.total = 200;

		complete("Congratulations, you've completed an easy combat task: Defence? What Defence?.");
		complete("Congratulations, you've completed an easy combat task: A Slow Death.");
		complete("Congratulations, you've completed a medium combat task: Fire in the Hole!.");
		complete("Congratulations, you've completed a medium combat task: I'd rather Be Illiterate.");
		complete("Congratulations, you've completed a hard combat task: Whack-a-Mole.");
		complete("Congratulations, you've completed a master combat task: Nibblers, Begone!.");
		complete("Congratulations, you've completed a grandmaster combat task: Inferno Grandmaster.");
		complete("Congratulations, you've completed a hard combat task: I Can't Reach That (3 points).");

		assertEquals(Arrays.<Object>asList(
			new Data("Defence? What Defence?", "easy", 1, 200, null),
			new Data("A Slow Death", "easy", 1, 200, null),
			new Data("Fire in the Hole!", "medium", 2, 200, null),
			new Data("I'd rather Be Illiterate", "medium", 2, 200, null),
			new Data("Whack-a-Mole", "hard", 3, 200, null),
			new Data("Nibblers, Begone!", "master", 5, 200, null),
			new Data("Inferno Grandmaster", "grandmaster", 6, 200, null),
			new Data("I Can't Reach That", "hard", 3, 200, null)
		), site.data("combat_achievement"));
	}

	@Test
	public void tasksOnOneTickEachGetTheirOwnTotalAndKeepTheUnlock()
	{
		// 300 before: the first hard task reaches 303, the second 306, past hard's 304.
		points.total = 306;
		String line = "Congratulations, you've completed a hard combat task: ";

		detector.onChatMessage(new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "", line + "Whack-a-Mole.", null, 0));
		detector.onChatMessage(
			new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "", line + "I Can't Reach That.", null, 0));
		detector.onGameTick(new GameTick());

		assertEquals(Arrays.<Object>asList(
			new Data("Whack-a-Mole", "hard", 3, 303, null),
			new Data("I Can't Reach That", "hard", 3, 306, "hard")
		), site.data("combat_achievement"));
	}

	@Test
	public void tasksBelowTheThresholdsAreNeverSent()
	{
		points.total = 200;

		complete("Congratulations, you've completed an easy combat task: A Slow Death.");
		complete("Congratulations, you've completed a medium combat task: Fire in the Hole!.");

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void aTaskBelowTheThresholdsThatUnlocksATierIsSent()
	{
		points.total = 33;

		complete("Congratulations, you've completed an easy combat task: A Slow Death.");

		assertEquals(sent(new Data("A Slow Death", "easy", 1, 33, "easy")), site.data("combat_achievement"));
	}

	@Test
	public void otherLinesAreIgnored()
	{
		points.total = 200;

		complete("Congratulations, you've completed a gachi combat task: Swordfight with the homies.");
		complete("Your King Black Dragon kill count is: 581.");
		complete("You have completed your task! You killed 31 TzKal-Zuk. You gained 75 xp.");
		complete("Congratulations, you just advanced a Strength level.");

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void onlyTheGamesOwnMessagesCount()
	{
		points.total = 200;
		String line = "Congratulations, you've completed a hard combat task: Whack-a-Mole.";

		detector.onChatMessage(new ChatMessage(null, ChatMessageType.PUBLICCHAT, "Oak Leaf", line, null, 0));
		detector.onChatMessage(new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "runelite", line, null, 0));
		detector.onGameTick(new GameTick());

		assertEquals(Collections.emptyList(), site.reports);
	}

	/** The game's message, then the tick on which the new points are read. */
	private void complete(String message)
	{
		detector.onChatMessage(new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "", message, null, 0));
		detector.onGameTick(new GameTick());
	}

	private JsonObject goldenData() throws IOException
	{
		try (Reader sample = new InputStreamReader(
			getClass().getResourceAsStream("/api/v1/reports/combat_achievement.json"), StandardCharsets.UTF_8))
		{
			return new JsonParser().parse(sample).getAsJsonObject().getAsJsonObject("data");
		}
	}

	private static List<Object> sent(Data data)
	{
		return Collections.singletonList(data);
	}
}
