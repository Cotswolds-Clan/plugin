/*
 * Detection ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/notifiers/DiaryNotifier.java and
 * src/main/java/dinkplugin/domain/AchievementDiary.java at 9157d6d.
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
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.GameState;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.util.Text;

/**
 * Sends a {@code diary} report when the local player completes an achievement diary tier, if
 * the tier clears the thresholds. It sees the completion by the diary's varbit or by the game's
 * message box, whichever comes first.
 *
 * <p>After login, and after each loading screen, it waits a few ticks, then reads every diary's
 * varbit as the starting point. Runs on the client thread.
 */
@Slf4j
public class DiaryDetector
{
	static final String KIND = "diary";
	/** Ticks to wait before reading every diary, as Dink does. */
	static final int INIT_DELAY_TICKS = 4;
	/** Ticks after a report in which another is not sent, so a varbit and a message are one report. */
	private static final int COOLDOWN_TICKS = 2;

	/**
	 * Diary tasks done across all areas.
	 *
	 * @see <a href="https://github.com/Joshua-F/cs2-scripts/blob/master/scripts/%5Bproc,script3971%5D.cs2">CS2 Reference</a>
	 */
	static final int COMPLETED_TASKS_SCRIPT = 3971;
	/**
	 * Diary tasks in the game.
	 *
	 * @see <a href="https://github.com/Joshua-F/cs2-scripts/blob/master/scripts/%5Bproc,script3980%5D.cs2">CS2 Reference</a>
	 */
	static final int TOTAL_TASKS_SCRIPT = 3980;

	private static final Pattern COMPLETION =
		Pattern.compile("Congratulations! You have completed all of the (?<tier>.+) tasks in the (?<area>.+) area");
	private static final Map<Integer, Diary> DIARIES = new HashMap<>();

	static
	{
		for (Diary diary : Diary.values())
		{
			DIARIES.put(diary.varbit, diary);
		}
	}

	private final GameReads game;
	private final ThresholdFilter filter;
	private final ReportSender reports;

	/** Each diary's varbit, by varbit. Complete once every diary is read. */
	private final Map<Integer, Integer> completion = new HashMap<>();
	/** Completions seen this tick, sent on the next once the scripts can run cleanly. */
	private final Set<Diary> completed = new LinkedHashSet<>();
	private int initDelayTicks;
	private int cooldownTicks;

	public DiaryDetector(GameReads game, ThresholdFilter filter, ReportSender reports)
	{
		this.game = game;
		this.filter = filter;
		this.reports = reports;
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() != GameState.LOGGED_IN)
		{
			reset();
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		cooldownTicks = Math.max(cooldownTicks - 1, 0);

		// Dink sends with ClientThread.invokeLater, "to run scripts cleanly": the next tick is
		// the same wait, and needs no ClientThread.
		for (Diary diary : completed)
		{
			send(diary);
		}
		completed.clear();

		int ticks = initDelayTicks;
		initDelayTicks = Math.max(ticks - 1, 0);
		if (ticks == 1)
		{
			readAll();
		}
		else if (ticks == 0 && completion.size() < DIARIES.size())
		{
			initDelayTicks = INIT_DELAY_TICKS;
		}
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		if (event.getType() != ChatMessageType.MESBOX)
		{
			return;
		}

		String message = Text.removeTags(event.getMessage().replace("<br>", "\n")).replace(' ', ' ').trim();
		Matcher matcher = COMPLETION.matcher(message);
		if (!matcher.find())
		{
			return;
		}

		Diary diary = Diary.find(matcher.group("tier"), matcher.group("area").trim());
		if (diary == null)
		{
			log.debug("Unknown diary: {}", message);
			return;
		}

		completion.put(diary.varbit, diary.completeValue);
		completed(diary);
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		Diary diary = DIARIES.get(event.getVarbitId());
		if (diary == null || completion.isEmpty())
		{
			// Not a diary, or the diaries aren't read yet.
			return;
		}

		int value = event.getValue();
		Integer previous = completion.get(diary.varbit);
		if (previous == null || value < previous)
		{
			// Unread, or progress lost: these are some other diaries. Start over.
			log.debug("Diary {} {} went from {} to {}: starting over", diary.tier, diary.area, previous, value);
			reset();
		}
		else if (value > previous)
		{
			completion.put(diary.varbit, value);
			if (diary.isComplete(value))
			{
				completed(diary);
			}
		}
	}

	private void completed(Diary diary)
	{
		// Asked first, so a tier below the thresholds never runs the scripts.
		if (filter.diary(diary.tier))
		{
			completed.add(diary);
		}
	}

	private void send(Diary diary)
	{
		int cooldown = cooldownTicks;
		cooldownTicks = COOLDOWN_TICKS;
		if (cooldown > 0)
		{
			log.debug("Diary {} {} during cooldown: not sent", diary.tier, diary.area);
			return;
		}

		Data data = new Data(diary.area, diary.tier,
			game.intScript(COMPLETED_TASKS_SCRIPT), game.intScript(TOTAL_TASKS_SCRIPT));
		log.debug("Diary completed: {}", data);
		reports.send(KIND, data);
	}

	private void readAll()
	{
		for (int varbit : DIARIES.keySet())
		{
			completion.put(varbit, game.varbit(varbit));
		}
	}

	private void reset()
	{
		completion.clear();
		completed.clear();
		initDelayTicks = 0;
		cooldownTicks = 0;
	}

	/** The {@code data} of a {@code diary} report, as docs/api.md gives it. */
	@Value
	public static class Data
	{
		String area;
		/** Lowercase, such as {@code "hard"}. */
		String tier;
		int tasksCompleted;
		int tasksTotal;
	}

	/** Each diary tier, by the varbit that says it is complete. */
	private enum Diary
	{
		ARDOUGNE_EASY(VarbitID.ARDOUGNE_DIARY_EASY_COMPLETE, "Ardougne", "easy"),
		ARDOUGNE_MEDIUM(VarbitID.ARDOUGNE_DIARY_MEDIUM_COMPLETE, "Ardougne", "medium"),
		ARDOUGNE_HARD(VarbitID.ARDOUGNE_DIARY_HARD_COMPLETE, "Ardougne", "hard"),
		ARDOUGNE_ELITE(VarbitID.ARDOUGNE_DIARY_ELITE_COMPLETE, "Ardougne", "elite"),
		DESERT_EASY(VarbitID.DESERT_DIARY_EASY_COMPLETE, "Desert", "easy"),
		DESERT_MEDIUM(VarbitID.DESERT_DIARY_MEDIUM_COMPLETE, "Desert", "medium"),
		DESERT_HARD(VarbitID.DESERT_DIARY_HARD_COMPLETE, "Desert", "hard"),
		DESERT_ELITE(VarbitID.DESERT_DIARY_ELITE_COMPLETE, "Desert", "elite"),
		FALADOR_EASY(VarbitID.FALADOR_DIARY_EASY_COMPLETE, "Falador", "easy"),
		FALADOR_MEDIUM(VarbitID.FALADOR_DIARY_MEDIUM_COMPLETE, "Falador", "medium"),
		FALADOR_HARD(VarbitID.FALADOR_DIARY_HARD_COMPLETE, "Falador", "hard"),
		FALADOR_ELITE(VarbitID.FALADOR_DIARY_ELITE_COMPLETE, "Falador", "elite"),
		FREMENNIK_EASY(VarbitID.FREMENNIK_DIARY_EASY_COMPLETE, "Fremennik", "easy"),
		FREMENNIK_MEDIUM(VarbitID.FREMENNIK_DIARY_MEDIUM_COMPLETE, "Fremennik", "medium"),
		FREMENNIK_HARD(VarbitID.FREMENNIK_DIARY_HARD_COMPLETE, "Fremennik", "hard"),
		FREMENNIK_ELITE(VarbitID.FREMENNIK_DIARY_ELITE_COMPLETE, "Fremennik", "elite"),
		KANDARIN_EASY(VarbitID.KANDARIN_DIARY_EASY_COMPLETE, "Kandarin", "easy"),
		KANDARIN_MEDIUM(VarbitID.KANDARIN_DIARY_MEDIUM_COMPLETE, "Kandarin", "medium"),
		KANDARIN_HARD(VarbitID.KANDARIN_DIARY_HARD_COMPLETE, "Kandarin", "hard"),
		KANDARIN_ELITE(VarbitID.KANDARIN_DIARY_ELITE_COMPLETE, "Kandarin", "elite"),
		// Karamja's easy to hard varbits are 0 when not started, 1 when started, 2 when complete.
		KARAMJA_EASY(VarbitID.ATJUN_EASY_DONE, "Karamja", "easy", 2),
		KARAMJA_MEDIUM(VarbitID.ATJUN_MED_DONE, "Karamja", "medium", 2),
		KARAMJA_HARD(VarbitID.ATJUN_HARD_DONE, "Karamja", "hard", 2),
		KARAMJA_ELITE(VarbitID.KARAMJA_DIARY_ELITE_COMPLETE, "Karamja", "elite"),
		KOUREND_EASY(VarbitID.KOUREND_DIARY_EASY_COMPLETE, "Kourend & Kebos", "easy"),
		KOUREND_MEDIUM(VarbitID.KOUREND_DIARY_MEDIUM_COMPLETE, "Kourend & Kebos", "medium"),
		KOUREND_HARD(VarbitID.KOUREND_DIARY_HARD_COMPLETE, "Kourend & Kebos", "hard"),
		KOUREND_ELITE(VarbitID.KOUREND_DIARY_ELITE_COMPLETE, "Kourend & Kebos", "elite"),
		LUMBRIDGE_EASY(VarbitID.LUMBRIDGE_DIARY_EASY_COMPLETE, "Lumbridge & Draynor", "easy"),
		LUMBRIDGE_MEDIUM(VarbitID.LUMBRIDGE_DIARY_MEDIUM_COMPLETE, "Lumbridge & Draynor", "medium"),
		LUMBRIDGE_HARD(VarbitID.LUMBRIDGE_DIARY_HARD_COMPLETE, "Lumbridge & Draynor", "hard"),
		LUMBRIDGE_ELITE(VarbitID.LUMBRIDGE_DIARY_ELITE_COMPLETE, "Lumbridge & Draynor", "elite"),
		MORYTANIA_EASY(VarbitID.MORYTANIA_DIARY_EASY_COMPLETE, "Morytania", "easy"),
		MORYTANIA_MEDIUM(VarbitID.MORYTANIA_DIARY_MEDIUM_COMPLETE, "Morytania", "medium"),
		MORYTANIA_HARD(VarbitID.MORYTANIA_DIARY_HARD_COMPLETE, "Morytania", "hard"),
		MORYTANIA_ELITE(VarbitID.MORYTANIA_DIARY_ELITE_COMPLETE, "Morytania", "elite"),
		VARROCK_EASY(VarbitID.VARROCK_DIARY_EASY_COMPLETE, "Varrock", "easy"),
		VARROCK_MEDIUM(VarbitID.VARROCK_DIARY_MEDIUM_COMPLETE, "Varrock", "medium"),
		VARROCK_HARD(VarbitID.VARROCK_DIARY_HARD_COMPLETE, "Varrock", "hard"),
		VARROCK_ELITE(VarbitID.VARROCK_DIARY_ELITE_COMPLETE, "Varrock", "elite"),
		WESTERN_EASY(VarbitID.WESTERN_DIARY_EASY_COMPLETE, "Western Provinces", "easy"),
		WESTERN_MEDIUM(VarbitID.WESTERN_DIARY_MEDIUM_COMPLETE, "Western Provinces", "medium"),
		WESTERN_HARD(VarbitID.WESTERN_DIARY_HARD_COMPLETE, "Western Provinces", "hard"),
		WESTERN_ELITE(VarbitID.WESTERN_DIARY_ELITE_COMPLETE, "Western Provinces", "elite"),
		WILDERNESS_EASY(VarbitID.WILDERNESS_DIARY_EASY_COMPLETE, "Wilderness", "easy"),
		WILDERNESS_MEDIUM(VarbitID.WILDERNESS_DIARY_MEDIUM_COMPLETE, "Wilderness", "medium"),
		WILDERNESS_HARD(VarbitID.WILDERNESS_DIARY_HARD_COMPLETE, "Wilderness", "hard"),
		WILDERNESS_ELITE(VarbitID.WILDERNESS_DIARY_ELITE_COMPLETE, "Wilderness", "elite");

		final int varbit;
		final String area;
		final String tier;
		/** The varbit's value once complete. */
		final int completeValue;

		Diary(int varbit, String area, String tier)
		{
			this(varbit, area, tier, 1);
		}

		Diary(int varbit, String area, String tier, int completeValue)
		{
			this.varbit = varbit;
			this.area = area;
			this.tier = tier;
			this.completeValue = completeValue;
		}

		boolean isComplete(int value)
		{
			return value >= completeValue;
		}

		/** The diary a completion message names: the message may shorten the area's name. */
		@Nullable
		static Diary find(String tier, String area)
		{
			for (Diary diary : values())
			{
				if (diary.tier.equalsIgnoreCase(tier) && containsEither(diary.area, area))
				{
					return diary;
				}
			}
			return null;
		}

		private static boolean containsEither(String a, String b)
		{
			return a.length() >= b.length() ? a.contains(b) : b.contains(a);
		}
	}
}
