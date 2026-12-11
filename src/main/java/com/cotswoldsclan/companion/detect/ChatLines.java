/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/util/Utils.java (sanitize) and
 * src/main/java/dinkplugin/DinkPlugin.java (onChatMessage) at 9157d6d.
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

import javax.annotation.Nullable;
import net.runelite.api.ChatMessageType;
import net.runelite.api.events.ChatMessage;
import net.runelite.client.util.Text;

/** The game's own chat lines, as the chat detectors read them. */
final class ChatLines
{
	private ChatLines()
	{
	}

	/**
	 * The plain text of a game message, the kind the game sends only to the local player, or null
	 * for any other line. Lines that plugins add to the chat box are not the game's, so are null.
	 */
	@Nullable
	static String gameMessage(ChatMessage event)
	{
		if (event.getType() != ChatMessageType.GAMEMESSAGE || "runelite".equals(source(event)))
		{
			return null;
		}
		return plain(event.getMessage());
	}

	/** A chat line without its tags, its line breaks as {@code \n}. */
	static String plain(@Nullable String message)
	{
		if (message == null || message.isEmpty())
		{
			return "";
		}
		return Text.removeTags(message.replace("<br>", "\n")).replace(' ', ' ').trim();
	}

	private static String source(ChatMessage event)
	{
		String name = event.getName();
		return name != null && !name.isEmpty() ? name : event.getSender();
	}
}
