/*
 * Detection ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/notifiers/QuestNotifier.java at 9157d6d.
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
import javax.annotation.Nullable;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.eventbus.Subscribe;

/**
 * Sends a {@code quest} report when the local player completes a quest: the game shows its
 * scroll. Quests have no thresholds, so every one is sent. Runs on the client thread.
 */
@Slf4j
public class QuestDetector
{
	static final String KIND = "quest";

	private final GameReads game;
	private final ReportSender reports;

	/** A quest completed this tick, sent on the next once the game has counted it. */
	@Nullable
	private String completed;

	public QuestDetector(GameReads game, ReportSender reports)
	{
		this.game = game;
		this.reports = reports;
	}

	@Subscribe
	public void onWidgetLoaded(WidgetLoaded event)
	{
		if (event.getGroupId() == InterfaceID.QUESTSCROLL)
		{
			completed = QuestNames.parse(game.widgetText(InterfaceID.Questscroll.QUEST_TITLE));
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		// Dink waits for the client to process the quest's varbits too, with invokeLater: a tick
		// is the same wait, and needs no ClientThread.
		String quest = completed;
		if (quest == null)
		{
			return;
		}
		completed = null;

		Data data = new Data(quest,
			game.varbit(VarbitID.QUESTS_COMPLETED_COUNT),
			game.varbit(VarbitID.QUESTS_TOTAL_COUNT),
			game.varp(VarPlayerID.QP),
			game.varbit(VarbitID.QP_MAX));
		log.debug("Quest completed: {}", quest);
		reports.send(KIND, data);
	}

	/** The {@code data} of a {@code quest} report, as docs/api.md gives it. */
	@Value
	public static class Data
	{
		String quest;
		int completedQuests;
		int totalQuests;
		int questPoints;
		int totalQuestPoints;
	}
}
