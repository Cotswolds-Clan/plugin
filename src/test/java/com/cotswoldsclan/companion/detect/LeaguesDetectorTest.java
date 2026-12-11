/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/test/java/dinkplugin/notifiers/LeaguesNotifierTest.java at 9157d6d.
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
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.runelite.api.ChatMessageType;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameTick;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class LeaguesDetectorTest
{
	private static final String FROZEN_DOOR = "Congratulations, you've completed a hard task: The Frozen Door.";

	private final FakeSite site = new FakeSite();
	private final FakeLeague league = new FakeLeague();
	private final LeaguesDetector detector = new LeaguesDetector(league, site.filter, site.sender);

	@Test
	public void aMasteryIsSent()
	{
		message("Congratulations, you've unlocked a new Melee Combat Mastery: Melee I.");

		assertEquals(sent(LeaguesDetector.Data.mastery("Melee", 1)), sent());
	}

	@Test
	public void anAreaIsSent()
	{
		message("Congratulations, you've unlocked a new area: Kandarin.");

		assertEquals(sent(LeaguesDetector.Data.area("Kandarin")), sent());
	}

	@Test
	public void aRelicIsSentWithItsTier()
	{
		league.relicTiers.put("Endless Harvest", 1);

		message("Congratulations, you've unlocked a new Relic: Endless Harvest.");

		assertEquals(sent(LeaguesDetector.Data.relic("Endless Harvest", 1)), sent());
	}

	@Test
	public void aRelicTheCacheDoesNotKnowIsSentWithoutATier()
	{
		message("Congratulations, you've unlocked a new Relic: Animal Wrangler.");

		assertEquals(sent(LeaguesDetector.Data.relic("Animal Wrangler", null)), sent());
	}

	@Test
	public void aTaskOfATierThatClearsIsSent()
	{
		site.thresholds(Thresholds.defaults().toBuilder().leaguesTaskTiers(Arrays.asList("hard", "elite")).build());
		league.points = 200 * 10 + 80;

		message(FROZEN_DOOR);

		assertEquals(sent(LeaguesDetector.Data.task("The Frozen Door", "hard", 80, 2080)), sent());
	}

	@Test
	public void aMediumTaskIsWorthItsPoints()
	{
		site.thresholds(Thresholds.defaults().toBuilder().leaguesTaskTiers(Collections.singletonList("medium")).build());
		league.points = 100 * 10 + 100 * 30;

		message("Congratulations, you've completed a medium task: Equip Amy's Saw.");

		assertEquals(sent(LeaguesDetector.Data.task("Equip Amy's Saw", "medium", 30, 4000)), sent());
	}

	@Test
	public void aTasksTotalIsReadOnTheNextTickOnceTheGameHasSentIt()
	{
		league.points = 2520 - 200;

		detector.onChatMessage(new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "",
			"Congratulations, you've completed an elite task: The Frozen Door.", null, 0));
		league.points = 2520;
		detector.onGameTick(new GameTick());

		assertEquals(sent(LeaguesDetector.Data.task("The Frozen Door", "elite", 200, 2520)), sent());
	}

	@Test
	public void theDataIsTheGoldenSamples()
	{
		league.points = 2520;
		league.relicTiers.put("Production Prodigy", 1);

		message("Congratulations, you've completed an elite task: The Frozen Door.");
		message("Congratulations, you've unlocked a new area: Kandarin.");
		message("Congratulations, you've unlocked a new Relic: Production Prodigy.");
		message("Congratulations, you've unlocked a new Melee Combat Mastery: Melee I.");

		List<Object> sent = sent();
		assertEquals(GoldenSample.data("leagues.json"), GoldenSample.wire(sent.get(0)));
		assertEquals(GoldenSample.data("leagues-area.json"), GoldenSample.wire(sent.get(1)));
		assertEquals(GoldenSample.data("leagues-relic.json"), GoldenSample.wire(sent.get(2)));
		assertEquals(GoldenSample.data("leagues-mastery.json"), GoldenSample.wire(sent.get(3)));
	}

	@Test
	public void aTaskBelowTheThresholdsIsNeverSent()
	{
		league.points = 100 * 10 + 40;

		// The default thresholds send only elite and master tasks.
		message(FROZEN_DOOR);

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void aCombatAchievementIsNotALeaguesTask()
	{
		message("Congratulations, you've completed a hard combat task: Ready to Pounce.");

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void nothingIsSentOffALeaguesWorld()
	{
		league.league = false;

		message("Congratulations, you've completed an elite task: The Frozen Door.");
		message("Congratulations, you've unlocked a new Relic: Animal Wrangler.");
		message("Congratulations, you've unlocked a new area: Kandarin.");
		message("Congratulations, you've unlocked a new Melee Combat Mastery: Melee I.");

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void aPluginsMessageIsNotTheGames()
	{
		ChatMessage event = new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "runelite",
			"Congratulations, you've unlocked a new area: Kandarin.", null, 0);
		detector.onChatMessage(event);

		assertEquals(Collections.emptyList(), site.reports);
	}

	/** The game's message, then the tick on which a task's total is read. */
	private void message(String message)
	{
		detector.onChatMessage(new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "", message, null, 0));
		detector.onGameTick(new GameTick());
	}

	private List<Object> sent()
	{
		return site.data(LeaguesDetector.KIND);
	}

	private static List<Object> sent(LeaguesDetector.Data data)
	{
		return Collections.singletonList(data);
	}
}
