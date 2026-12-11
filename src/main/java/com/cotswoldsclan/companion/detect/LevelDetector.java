/*
 * Detection ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/notifiers/LevelNotifier.java at 9157d6d.
 * Only the detection is ported: Dink's settings, messages, webhooks and screenshots are not.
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

import com.cotswoldsclan.companion.report.ReportSender;
import com.cotswoldsclan.companion.report.ThresholdFilter;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Experience;
import net.runelite.api.GameState;
import net.runelite.api.Skill;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.StatChanged;
import net.runelite.client.eventbus.Subscribe;

/**
 * Sends a {@code level} report when the local player reaches a new level in a skill, virtual
 * levels and 200M XP included, or a new combat level, if it clears the thresholds.
 *
 * <p>After login it waits for the game to send every skill, then reads them all as the starting
 * point; level-ups in that window are not seen. Runs on the client thread.
 */
@Slf4j
public class LevelDetector
{
	static final String KIND = "level";
	/** Ticks (~10 s) to wait after login before reading every skill, as Dink does. */
	static final int SETTLE_TICKS = 16;
	/** The level reported for 200M XP, as in Dink. */
	static final int LEVEL_FOR_MAX_XP = Experience.MAX_VIRT_LEVEL + 1;
	private static final int SKILL_COUNT = Skill.values().length;
	private static final Set<Skill> COMBAT_SKILLS = EnumSet.of(Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE,
		Skill.HITPOINTS, Skill.MAGIC, Skill.RANGED, Skill.PRAYER);

	private final PlayerSkills skills;
	private final ThresholdFilter filter;
	private final ReportSender reports;

	/** Each skill's level, virtual levels included. Complete once the skills are read. */
	private final Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
	private final Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
	/** Null until the skills are read. */
	@Nullable
	private Integer combatLevel;
	private int settleTicks;

	public LevelDetector(PlayerSkills skills, ThresholdFilter filter, ReportSender reports)
	{
		this.skills = skills;
		this.filter = filter;
		this.reports = reports;
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (settleTicks > SETTLE_TICKS)
		{
			readAll();
		}
		else if (levels.size() < SKILL_COUNT)
		{
			settleTicks++;
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		// The next world, or account, may have other stats: a Leagues world, say. Dink starts over
		// when the world type changes; any hop or logout is simpler and needs no world read.
		GameState state = event.getGameState();
		if (state == GameState.LOGIN_SCREEN || state == GameState.HOPPING)
		{
			reset();
		}
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		Skill skill = event.getSkill();
		int newXp = event.getXp();
		if (newXp <= 0 || event.getLevel() <= 1)
		{
			return;
		}

		Integer previousXp = xp.put(skill, newXp);
		if (previousXp == null)
		{
			return;
		}

		int level = level(event.getLevel(), newXp);
		Integer previousLevel = levels.put(skill, level);
		if (previousLevel == null)
		{
			// Seen twice before the skills were read: read them on the next tick.
			settleTicks = SETTLE_TICKS + 1;
			return;
		}

		if (level < previousLevel || newXp < previousXp)
		{
			// Stats never go down: these are some other stats. Start over.
			reset();
			return;
		}

		levelUp(skill.getName(), previousLevel, level);

		if (level > previousLevel && combatLevel != null && COMBAT_SKILLS.contains(skill))
		{
			int previousCombat = combatLevel;
			combatLevel = combatLevel();
			levelUp(ThresholdFilter.COMBAT, previousCombat, combatLevel);
		}
	}

	private void levelUp(String skill, int previous, int level)
	{
		// Only the new level is asked about, unlike Dink, which counts a milestone jumped over: the
		// Site sees only the new level, so it would Skip anything else.
		if (level > previous && filter.level(skill, level))
		{
			log.debug("Level up: {} to {}", skill, level);
			reports.send(KIND, new Data(skill, level));
		}
	}

	private void readAll()
	{
		for (Skill skill : Skill.values())
		{
			int skillXp = skills.xp(skill);
			levels.put(skill, level(skills.realLevel(skill), skillXp));
			xp.put(skill, skillXp);
		}
		combatLevel = combatLevel();
		settleTicks = 0;
	}

	private void reset()
	{
		levels.clear();
		xp.clear();
		combatLevel = null;
		settleTicks = 0;
	}

	private int combatLevel()
	{
		return Experience.getCombatLevel(real(Skill.ATTACK), real(Skill.STRENGTH), real(Skill.DEFENCE),
			real(Skill.HITPOINTS), real(Skill.MAGIC), real(Skill.RANGED), real(Skill.PRAYER));
	}

	/** A skill's level without virtual levels. */
	private int real(Skill skill)
	{
		Integer level = levels.get(skill);
		return level != null ? Math.min(level, Experience.MAX_REAL_LEVEL) : skills.realLevel(skill);
	}

	/** The level to report: the real level below 99, else the virtual level, and 127 at 200M XP. */
	private static int level(int realLevel, int xp)
	{
		if (realLevel < Experience.MAX_REAL_LEVEL)
		{
			return realLevel;
		}
		return xp >= Experience.MAX_SKILL_XP ? LEVEL_FOR_MAX_XP : Experience.getLevelForXp(xp);
	}

	/** The {@code data} of a {@code level} report, as docs/api.md gives it. */
	@Value
	public static class Data
	{
		/** A skill's name, or {@code "Combat"}. */
		String skill;
		int level;
	}
}
