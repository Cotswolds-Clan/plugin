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
import net.runelite.api.Experience;
import net.runelite.api.GameState;
import net.runelite.api.Skill;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.StatChanged;
import static org.junit.Assert.assertEquals;
import org.junit.Before;
import org.junit.Test;

/**
 * The pattern every detector test follows: feed the game's events to the detector, then assert
 * the {@code data} the Site received. Below-threshold events must never reach it.
 */
public class LevelDetectorTest
{
	private final FakeSite site = new FakeSite();
	private final FakeSkills skills = new FakeSkills();
	private final LevelDetector detector = new LevelDetector(skills, site.filter, site.sender);

	/** Dink's starting stats, then the ticks it waits before reading them. */
	@Before
	public void logIn()
	{
		skills.set(Skill.ATTACK, 99);
		skills.set(Skill.HITPOINTS, 10);
		skills.set(Skill.HUNTER, 4);
		skills.set(Skill.SLAYER, 96);
		skills.set(Skill.FARMING, 99, Experience.MAX_SKILL_XP);
		stat(Skill.AGILITY, 0, 1);
		stat(Skill.ATTACK, 14_000_000, 99);
		stat(Skill.HITPOINTS, 1200, 10);
		stat(Skill.HUNTER, 300, 4);
		stat(Skill.SLAYER, 9_800_000, 96);
		stat(Skill.FARMING, Experience.MAX_SKILL_XP, 99);
		ticks(LevelDetector.SETTLE_TICKS + 2);
	}

	@Test
	public void aVirtualLevelIsSent()
	{
		stat(Skill.ATTACK, 15_000_000, 99, 100);

		assertEquals(levels("Attack", 100), sent());
	}

	@Test
	public void theDataIsTheGoldenSamples() throws IOException
	{
		stat(Skill.FISHING, Experience.getXpForLevel(85), 85);

		Gson wire = new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();
		try (Reader sample = new InputStreamReader(
			getClass().getResourceAsStream("/api/v1/reports/level.json"), StandardCharsets.UTF_8))
		{
			JsonObject expected = new JsonParser().parse(sample).getAsJsonObject().getAsJsonObject("data");
			assertEquals(expected, wire.toJsonTree(sent().get(0)));
		}
	}

	@Test
	public void twoHundredMillionXpIsLevel127()
	{
		stat(Skill.HUNTER, 200_000_000, 99, 126);

		assertEquals(levels("Hunter", 127), sent());
	}

	@Test
	public void eachSkillIsSentOnItsOwnAndOnlyWhenItClears()
	{
		stat(Skill.AGILITY, 400, 5);
		stat(Skill.HUNTER, 14_000_000, 99);

		assertEquals(levels("Hunter", 99), sent());
	}

	@Test
	public void aJumpPastAMilestoneIsSentOnlyIfTheNewLevelClears()
	{
		stat(Skill.HUNTER, Experience.getXpForLevel(51), 51);

		// The Site sees only the new level, so 51 would be Skipped.
		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void aLevelInARestrictedSkillIsAlwaysSent()
	{
		site.thresholds(Thresholds.defaults().toBuilder()
			.restrictedSkills(Collections.singletonMap("skiller", Collections.singletonList("hunter")))
			.build());

		stat(Skill.HUNTER, 600, 6);

		assertEquals(levels("Hunter", 6), sent());
	}

	@Test
	public void theDefaultRestrictedSkillSlayerIsSent()
	{
		stat(Skill.SLAYER, 10_695_000, 97);

		assertEquals(levels("Slayer", 97), sent());
	}

	@Test
	public void moreXpAtMaxIsNotALevel()
	{
		stat(Skill.FARMING, Experience.MAX_SKILL_XP, 99);
		stat(Skill.ATTACK, 14_000_100, 99);

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void aCombatLevelAtAMilestoneIsSent()
	{
		site.thresholds(Thresholds.defaults().toBuilder().combatLevelMilestones(Collections.singletonList(36)).build());

		skills.set(Skill.HITPOINTS, 13);
		stat(Skill.HITPOINTS, 2000, 13);

		assertEquals(levels("Combat", 36), sent());
	}

	@Test
	public void aSkillAndTheCombatLevelItRaisedAreSentApart()
	{
		site.thresholds(Thresholds.defaults().toBuilder()
			.levelMilestones(Collections.singletonList(13))
			.combatLevelMilestones(Collections.singletonList(36))
			.build());

		skills.set(Skill.HITPOINTS, 13);
		stat(Skill.HITPOINTS, 2000, 13);

		assertEquals(Arrays.asList(new LevelDetector.Data("Hitpoints", 13), new LevelDetector.Data("Combat", 36)),
			sent());
	}

	@Test
	public void afterAHopOrLogoutTheStatsAreLearntAgain()
	{
		for (GameState state : new GameState[]{GameState.HOPPING, GameState.LOGIN_SCREEN})
		{
			gameState(state);
			// Another world's or account's stats, as the game sends them on login.
			stat(Skill.ATTACK, 15_000_000, 99);
			stat(Skill.HUNTER, 14_000_000, 99);
		}

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void levelsGoingDownStartOver()
	{
		stat(Skill.ATTACK, 13_000_000, 98);
		stat(Skill.ATTACK, 15_000_000, 99);

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void levelUpsAreSeenAgainOnceTheNewStatsAreRead()
	{
		gameState(GameState.HOPPING);
		skills.set(Skill.ATTACK, 99, 15_000_000);
		stat(Skill.ATTACK, 15_000_000, 99);
		ticks(LevelDetector.SETTLE_TICKS + 2);

		stat(Skill.ATTACK, 17_000_000, 99);

		assertEquals(levels("Attack", 101), sent());
	}

	@Test
	public void levelsBelowTheThresholdsAreNeverSent()
	{
		stat(Skill.AGILITY, 100, 2);
		stat(Skill.AGILITY, 400, 5);
		stat(Skill.HUNTER, 600, 6);
		stat(Skill.HITPOINTS, 2000, 13);

		assertEquals(Collections.emptyList(), site.reports);
	}

	private void stat(Skill skill, int xp, int level)
	{
		stat(skill, xp, level, level);
	}

	/** A StatChanged as the game sends it: the level is the real one, the boosted one may differ. */
	private void stat(Skill skill, int xp, int level, int boostedLevel)
	{
		detector.onStatChanged(new StatChanged(skill, xp, level, boostedLevel));
	}

	private void gameState(GameState state)
	{
		GameStateChanged event = new GameStateChanged();
		event.setGameState(state);
		detector.onGameStateChanged(event);
	}

	private void ticks(int n)
	{
		for (int i = 0; i < n; i++)
		{
			detector.onGameTick(new GameTick());
		}
	}

	private List<Object> sent()
	{
		return site.data("level");
	}

	private static List<Object> levels(String skill, int level)
	{
		return Collections.singletonList(new LevelDetector.Data(skill, level));
	}
}
