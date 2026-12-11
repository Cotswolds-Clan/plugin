/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/test/java/dinkplugin/notifiers/SlayerNotifierTest.java at 9157d6d.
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

import com.cotswoldsclan.companion.detect.SlayerDetector.Data;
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

public class SlayerDetectorTest
{
	private static final Gson WIRE =
		new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();

	private final FakeSite site = new FakeSite();
	private final SlayerDetector detector = new SlayerDetector(site.filter, site.sender);

	@Test
	public void aTaskIsSent()
	{
		game("You have completed your task! You killed 1 TzTok-Jad. You gained 69,420 xp.");
		game("You've completed 100 tasks and received 10 points, giving you a total of 200; return to a Slayer master.");

		assertEquals(sent(new Data("TzTok-Jad", 1, 100, 10)), site.data("slayer"));
	}

	@Test
	public void numbersWithCommasAreRead()
	{
		game("You have completed your task! You killed 245 Cave Kraken. You gained 62,475 xp.");
		game("You've completed 1,000 tasks and received 1,000 points, giving you a total of 2,584, return to a Slayer master.");

		assertEquals(sent(new Data("Cave Kraken", 245, 1000, 1000)), site.data("slayer"));
	}

	@Test
	public void aBossTaskNamesTheBoss()
	{
		everyTask();

		game("You are granted an extra reward of 5k Slayer XP for completing your boss task against the Cave Kraken boss.");
		game("You have completed your task! You killed 50 Bosses. You gained 14,200 xp.");
		game("You've completed 150 tasks and received 10 points, giving you a total of 200; return to a Slayer master.");
		tick();
		game("You are granted an extra reward of 5k Slayer XP for completing your boss task against Barrows brothers.");
		game("You have completed your task! You killed 36 Bosses. You gained 8,943 xp.");
		game("You've completed 881 tasks and received 20 points, giving you a total of 689; return to a Slayer master.");
		tick();
		game("You are granted an extra reward of 5k Slayer XP for completing your boss task against the Chaos Elemental.");
		game("You have completed your task! You killed 11 Bosses. You gained 7,954 xp.");
		game("You've completed 242 tasks and received 15 points, giving you a total of 3,254; return to a Slayer master.");

		assertEquals(Arrays.<Object>asList(
			new Data("Cave Kraken", 50, 150, 10),
			new Data("Barrows brothers", 36, 881, 20),
			new Data("Chaos Elemental", 11, 242, 15)
		), site.data("slayer"));
	}

	@Test
	public void theDataIsTheGoldenSample() throws IOException
	{
		game("You have completed your task! You killed 135 Kalphite. You gained 12,150 xp.");
		game("You've completed 300 tasks and received 15 points, giving you a total of 1,215; return to a Slayer master.");

		try (Reader sample = new InputStreamReader(
			getClass().getResourceAsStream("/api/v1/reports/slayer.json"), StandardCharsets.UTF_8))
		{
			JsonObject expected = new JsonParser().parse(sample).getAsJsonObject().getAsJsonObject("data");
			assertEquals(expected, WIRE.toJsonTree(site.data("slayer").get(0)));
		}
	}

	@Test
	public void tasksBelowTheThresholdsAreNeverSent()
	{
		game("You have completed your task! You killed 1 TzTok-Jad. You gained 69,420 xp.");
		game("You've completed 101 tasks and received 0 points, giving you a total of 200; return to a Slayer master.");

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void partsWaitingTwoTicksAreDropped()
	{
		game("You have completed your task! You killed 1 TzTok-Jad. You gained 69,420 xp.");
		tick();
		tick();
		game("You've completed 100 tasks and received 10 points, giving you a total of 200; return to a Slayer master.");

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void aPartWaitingOneTickIsKept()
	{
		game("You have completed your task! You killed 1 TzTok-Jad. You gained 69,420 xp.");
		tick();
		game("You've completed 100 tasks and received 10 points, giving you a total of 200; return to a Slayer master.");

		assertEquals(sent(new Data("TzTok-Jad", 1, 100, 10)), site.data("slayer"));
	}

	@Test
	public void theTaskCountAloneIsNotATask()
	{
		game("You've completed 100 tasks and received 10 points, giving you a total of 200; return to a Slayer master.");

		assertEquals(Collections.emptyList(), site.reports);
	}

	private void everyTask()
	{
		site.thresholds(Thresholds.defaults().toBuilder().slayerTaskStep(1).build());
	}

	private void game(String message)
	{
		detector.onChatMessage(new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "", message, null, 0));
	}

	private void tick()
	{
		detector.onGameTick(new GameTick());
	}

	private static List<Object> sent(Data data)
	{
		return Collections.singletonList(data);
	}
}
