/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/test/java/dinkplugin/notifiers/LevelNotifierTest.java at 9157d6d.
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
import net.runelite.api.Experience;
import net.runelite.api.GameState;
import net.runelite.api.Skill;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.StatChanged;
import static org.junit.Assert.assertEquals;
import org.junit.Before;
import org.junit.Test;

public class XpMilestoneDetectorTest
{
	private final FakeSite site = new FakeSite();
	private final XpMilestoneDetector detector = new XpMilestoneDetector(site.filter, site.sender);

	/** Dink's starting stats, and its milestone step of 5M XP. */
	@Before
	public void logIn()
	{
		site.thresholds(Thresholds.defaults().toBuilder().xpMilestoneStep(5_000_000).build());
		stat(Skill.AGILITY, 0, 1);
		stat(Skill.ATTACK, 14_000_000, 99);
		stat(Skill.HITPOINTS, 1200, 10);
		stat(Skill.HUNTER, 300, 4);
		stat(Skill.SLAYER, 9_800_000, 96);
		stat(Skill.FARMING, Experience.MAX_SKILL_XP, 99);
	}

	@Test
	public void aMilestoneIsSent()
	{
		stat(Skill.ATTACK, 15_000_100, 99);

		assertEquals(milestones("Attack", 15_000_000), sent());
	}

	@Test
	public void exactlyTheMilestoneIsSent()
	{
		stat(Skill.ATTACK, 15_000_000, 99);

		assertEquals(milestones("Attack", 15_000_000), sent());
	}

	@Test
	public void aJumpPastMilestonesSendsTheHighest()
	{
		stat(Skill.ATTACK, 20_000_999, 99);

		assertEquals(milestones("Attack", 20_000_000), sent());
	}

	@Test
	public void eachSkillIsSentOnItsOwn()
	{
		stat(Skill.ATTACK, 15_000_100, 99);
		stat(Skill.SLAYER, 15_000_100, 99);

		assertEquals(Arrays.asList(new XpMilestoneDetector.Data("Attack", 15_000_000),
			new XpMilestoneDetector.Data("Slayer", 15_000_000)), sent());
	}

	@Test
	public void aMilestoneBelow99IsSentToo()
	{
		stat(Skill.SLAYER, 10_000_000, 96);

		assertEquals(milestones("Slayer", 10_000_000), sent());
	}

	@Test
	public void theSameXpAtMaxIsNotAMilestone()
	{
		stat(Skill.FARMING, Experience.MAX_SKILL_XP, 99);

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void xpBelowTheNextMilestoneIsNeverSent()
	{
		stat(Skill.ATTACK, 14_999_999, 99);
		stat(Skill.HUNTER, 400, 5);

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void afterAHopOrLogoutTheXpIsLearntAgain()
	{
		for (GameState state : new GameState[]{GameState.HOPPING, GameState.LOGIN_SCREEN})
		{
			gameState(state);
			// Another world's or account's stats, as the game sends them on login.
			stat(Skill.ATTACK, 16_000_000, 99);
		}

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void xpGoingDownStartsThatSkillOver()
	{
		stat(Skill.ATTACK, 4_000_000, 90);
		stat(Skill.ATTACK, 4_900_000, 91);

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void theDataIsTheGoldenSample() throws IOException
	{
		site.thresholds(Thresholds.defaults());
		stat(Skill.WOODCUTTING, 24_999_000, 99);
		stat(Skill.WOODCUTTING, 25_000_200, 99);

		GoldenSample.assertData(XpMilestoneDetector.KIND, sent().get(0));
	}

	private void stat(Skill skill, int xp, int level)
	{
		detector.onStatChanged(new StatChanged(skill, xp, level, level));
	}

	private void gameState(GameState state)
	{
		GameStateChanged event = new GameStateChanged();
		event.setGameState(state);
		detector.onGameStateChanged(event);
	}

	private List<Object> sent()
	{
		return site.data(XpMilestoneDetector.KIND);
	}

	private static List<Object> milestones(String skill, long amount)
	{
		return Collections.singletonList(new XpMilestoneDetector.Data(skill, amount));
	}
}
