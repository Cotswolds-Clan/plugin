/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/util/Utils.java and src/main/java/dinkplugin/DinkPlugin.java at 9157d6d.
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

import java.util.regex.Pattern;
import javax.annotation.Nullable;
import net.runelite.api.ChatMessageType;
import net.runelite.api.events.ChatMessage;

/** Chat text as Dink reads it. */
final class ChatText
{
	private static final Pattern TAGS = Pattern.compile("(<[^>]*>)|(@[^@\\s]+@)");

	private ChatText()
	{
	}

	/** A game message's plain text, or null if it isn't one or another plugin sent it. */
	@Nullable
	static String gameMessage(ChatMessage message)
	{
		if (message.getType() != ChatMessageType.GAMEMESSAGE || "runelite".equals(source(message)))
		{
			return null;
		}
		return sanitize(message.getMessage());
	}

	/** The text without formatting tags, line breaks as newlines, and non-breaking spaces as spaces. */
	static String sanitize(@Nullable String text)
	{
		if (text == null || text.isEmpty())
		{
			return "";
		}
		return TAGS.matcher(text.replace("<br>", "\n")).replaceAll("").replace(' ', ' ').trim();
	}

	/** Upper case first, the rest lower case, as the game names items. */
	static String ucFirst(String text)
	{
		if (text.length() < 2)
		{
			return text.toUpperCase();
		}
		return Character.toUpperCase(text.charAt(0)) + text.substring(1).toLowerCase();
	}

	private static String source(ChatMessage message)
	{
		String name = message.getName();
		return name != null && !name.isEmpty() ? name : message.getSender();
	}
}
