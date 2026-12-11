/*
 * Detection ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/notifiers/CollectionNotifier.java at 9157d6d.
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.GameState;
import net.runelite.api.ScriptID;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.eventbus.Subscribe;

/**
 * Sends a {@code collection_log} report when the local player fills a new collection log slot.
 * There are no thresholds: every one is sent.
 *
 * <p>The game says so in chat or in a pop-up, as the player's "Collection log - New addition
 * notification" setting chooses; with that setting off nothing is seen. Runs on the client thread.
 */
@Slf4j
public class CollectionLogDetector
{
	static final String KIND = "collection_log";
	static final Pattern NEW_ITEM = Pattern.compile("New item added to your collection log: (?<itemName>(.*))");
	static final String POPUP_TITLE = "Collection log";
	static final int POPUP_PREFIX_LENGTH = "New item:".length();
	/** {@link VarbitID#OPTION_COLLECTION_NEW_ITEM} when the game says it in chat only. */
	private static final int CHAT_ONLY = 1;

	private final Items items;
	private final ClientReads game;
	private final ReportSender reports;

	/**
	 * Slots filled, counted here: the game's count lags a few ticks behind the message, and
	 * several slots can fill in one tick. Negative until read from the game.
	 */
	private int completed = -1;
	private boolean popupStarted;

	public CollectionLogDetector(Items items, ClientReads game, ReportSender reports)
	{
		this.items = items;
		this.game = game;
		this.reports = reports;
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState state = event.getGameState();
		if (state != GameState.HOPPING && state != GameState.LOGGED_IN && state != GameState.LOADING)
		{
			completed = -1;
			popupStarted = false;
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (completed < 0)
		{
			int count = game.varp(VarPlayerID.COLLECTION_COUNT);
			if (count > 0)
			{
				completed = count;
			}
		}
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		String message = ChatText.gameMessage(event);
		if (message == null || game.varbit(VarbitID.OPTION_COLLECTION_NEW_ITEM) != CHAT_ONLY)
		{
			// With the pop-up on, the pop-up is read instead.
			return;
		}
		Matcher matcher = NEW_ITEM.matcher(message);
		if (matcher.find())
		{
			newSlot(matcher.group("itemName"));
		}
	}

	@Subscribe
	public void onScriptPostFired(ScriptPostFired event)
	{
		if (event.getScriptId() == ScriptID.NOTIFICATION_START)
		{
			popupStarted = true;
		}
		else if (event.getScriptId() == ScriptID.NOTIFICATION_DELAY)
		{
			boolean started = popupStarted;
			popupStarted = false;
			if (started && POPUP_TITLE.equalsIgnoreCase(game.varcString(VarClientID.NOTIFICATION_TITLE)))
			{
				String text = ChatText.sanitize(game.varcString(VarClientID.NOTIFICATION_MAIN));
				if (text.length() > POPUP_PREFIX_LENGTH)
				{
					newSlot(text.substring(POPUP_PREFIX_LENGTH).trim());
				}
			}
		}
	}

	private void newSlot(String name)
	{
		if (completed >= 0)
		{
			completed++;
		}
		int total = game.varp(VarPlayerID.COLLECTION_COUNT_MAX);
		// The counts are invalid when the player hasn't had the character summary tab open, say.
		boolean countsValid = total > 0 && completed > 0;
		Integer itemId = items.idNamed(name);
		if (itemId == null)
		{
			// The Site needs the item's id, so a slot without one can't be sent.
			log.debug("Collection log: no item is named {}: not sent", name);
			return;
		}

		log.debug("Collection log: {} ({}/{})", name, completed, total);
		reports.send(KIND, new Data(itemId, name, items.price(itemId),
			countsValid ? completed : null, countsValid ? total : null));
	}

	/**
	 * The {@code data} of a {@code collection_log} report, as docs/api.md gives it. Like Dink,
	 * counts the game hasn't sent are left out.
	 */
	@Value
	public static class Data
	{
		/** The new slot's item. */
		int itemId;
		String name;
		/** {@code 0} for untradeables. */
		long price;
		@Nullable
		Integer completedEntries;
		@Nullable
		Integer totalEntries;
	}
}
