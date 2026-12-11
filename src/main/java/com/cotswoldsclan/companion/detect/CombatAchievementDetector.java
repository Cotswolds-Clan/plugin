/*
 * Detection ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/notifiers/CombatTaskNotifier.java and
 * src/main/java/dinkplugin/domain/CombatAchievementTier.java at 9157d6d.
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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import lombok.Getter;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.eventbus.Subscribe;

/**
 * Sends a {@code combat_achievement} report when the local player completes a combat task, if it
 * clears the thresholds.
 *
 * <p>The game's message names the task and its tier. The points come from the client a tick
 * later, once the game has sent the new total. Runs on the client thread.
 */
@Slf4j
public class CombatAchievementDetector
{
	static final String KIND = "combat_achievement";
	private static final Pattern ACHIEVEMENT =
		Pattern.compile("Congratulations, you've completed an? (?<tier>\\w+) combat task: (?<task>.+)\\.");
	private static final Pattern TASK_POINTS = Pattern.compile("\\s+\\(\\d+ points?\\)$");

	/** A combat task tier, and the points each of its tasks is worth. */
	@Getter
	public enum Tier
	{
		EASY(VarbitID.CA_THRESHOLD_EASY),
		MEDIUM(VarbitID.CA_THRESHOLD_MEDIUM),
		HARD(VarbitID.CA_THRESHOLD_HARD),
		ELITE(VarbitID.CA_THRESHOLD_ELITE),
		MASTER(VarbitID.CA_THRESHOLD_MASTER),
		GRANDMASTER(VarbitID.CA_THRESHOLD_GRANDMASTER);

		/** One point for an easy task, and one more for each tier up. */
		private final int points = ordinal() + 1;
		/** Holds the points that unlock this tier's rewards. */
		private final int unlockVarbit;

		Tier(int unlockVarbit)
		{
			this.unlockVarbit = unlockVarbit;
		}

		/** The tier as docs/api.md names it. */
		String id()
		{
			return name().toLowerCase(Locale.ROOT);
		}

		@Nullable
		static Tier byId(String id)
		{
			for (Tier tier : values())
			{
				if (tier.id().equals(id))
				{
					return tier;
				}
			}
			return null;
		}
	}

	private final GameReads game;
	private final ThresholdFilter filter;
	private final ReportSender reports;

	/** Tasks completed this tick, read once the game has sent the new points. */
	private final List<Task> completed = new ArrayList<>();

	public CombatAchievementDetector(GameReads game, ThresholdFilter filter, ReportSender reports)
	{
		this.game = game;
		this.filter = filter;
		this.reports = reports;
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		String message = ChatText.gameMessage(event);
		if (message == null)
		{
			return;
		}
		Matcher matcher = ACHIEVEMENT.matcher(message);
		if (!matcher.find())
		{
			return;
		}
		Tier tier = Tier.byId(matcher.group("tier"));
		if (tier != null)
		{
			completed.add(new Task(TASK_POINTS.matcher(matcher.group("task")).replaceFirst(""), tier));
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (completed.isEmpty())
		{
			return;
		}
		NavigableMap<Integer, Tier> unlocks = new TreeMap<>();
		for (Tier tier : Tier.values())
		{
			int unlockAt = game.varbit(tier.getUnlockVarbit());
			if (unlockAt > 0)
			{
				unlocks.put(unlockAt, tier);
			}
		}

		// Dink reads the points at the end of the message's tick; the start of the next is as good.
		// Tasks completed on one tick share that total, so each task's own is worked back from it:
		// the total after a task is the final total less the points of every task after it.
		int total = game.varbit(VarbitID.CA_POINTS);
		for (Task task : completed)
		{
			total -= task.tier.getPoints();
		}
		for (Task task : completed)
		{
			int before = total;
			total += task.tier.getPoints();
			completed(task, before, total, unlocks);
		}
		completed.clear();
	}

	private void completed(Task task, int before, int total, NavigableMap<Integer, Tier> unlocks)
	{
		// The task unlocked a tier if the points before it were short of that tier's.
		Map.Entry<Integer, Tier> reached = unlocks.floorEntry(total);
		int taskPoints = task.tier.getPoints();
		String completedTier = reached != null && before < reached.getKey() ? reached.getValue().id() : null;

		String tier = task.tier.id();
		if (filter.combatAchievement(tier, completedTier))
		{
			log.debug("Combat task: {} ({})", task.name, tier);
			reports.send(KIND, new Data(task.name, tier, taskPoints, total, completedTier));
		}
	}

	@Value
	private static class Task
	{
		String name;
		Tier tier;
	}

	/** The {@code data} of a {@code combat_achievement} report, as docs/api.md gives it. */
	@Value
	public static class Data
	{
		String task;
		String tier;
		int taskPoints;
		int totalPoints;
		/** The tier whose rewards the task unlocked, if it did. */
		@Nullable
		String completedTier;
	}
}
