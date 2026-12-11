package com.cotswoldsclan.companion.detect;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.runelite.api.ChatMessageType;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.events.ChatMessage;

/** The client's state at the boundary: zero, null or absent unless the test sets it. */
final class FakeGame implements ClientReads
{
	static final String PLAYER_NAME = "dank dank";

	final Map<Integer, Integer> varps = new HashMap<>();
	final Map<Integer, Integer> varbits = new HashMap<>();
	final Map<Integer, String> varcStrings = new HashMap<>();
	final Map<Integer, Map<Integer, Integer>> widgets = new HashMap<>();
	final Map<String, Integer> npcs = new HashMap<>();
	String playerName = PLAYER_NAME;

	/** A widget showing these items, as id then quantity pairs. */
	void widget(int componentId, int... idsAndQuantities)
	{
		Map<Integer, Integer> items = new LinkedHashMap<>();
		for (int i = 0; i < idsAndQuantities.length; i += 2)
		{
			items.merge(idsAndQuantities[i], idsAndQuantities[i + 1], Integer::sum);
		}
		widgets.put(componentId, items);
	}

	@Override
	public String playerName()
	{
		return playerName;
	}

	@Override
	public int varp(int varpId)
	{
		return varps.getOrDefault(varpId, 0);
	}

	@Override
	public int varbit(int varbitId)
	{
		return varbits.getOrDefault(varbitId, 0);
	}

	@Override
	@Nullable
	public String varcString(int varcId)
	{
		return varcStrings.get(varcId);
	}

	@Override
	@Nullable
	public Map<Integer, Integer> widgetItems(int componentId)
	{
		return widgets.get(componentId);
	}

	@Override
	@Nullable
	public Integer npcIdNamed(String name)
	{
		return npcs.get(name);
	}

	/** A chat message as the game sends it, with no sender. */
	static ChatMessage chat(ChatMessageType type, String message)
	{
		return new ChatMessage(null, type, "", message, null, 0);
	}

	static ChatMessage gameMessage(String message)
	{
		return chat(ChatMessageType.GAMEMESSAGE, message);
	}

	/** An NPC with only an id and a name: anything else it is asked throws. */
	static NPC npc(int id, String name)
	{
		return fake(NPC.class, id, name);
	}

	static NPCComposition npcComposition(int id, String name)
	{
		return fake(NPCComposition.class, id, name);
	}

	private static <T> T fake(Class<T> type, int id, String name)
	{
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) ->
		{
			switch (method.getName())
			{
				case "getId":
					return id;
				case "getName":
					return name;
				case "hashCode":
					return System.identityHashCode(proxy);
				case "equals":
					return proxy == args[0];
				case "toString":
					return type.getSimpleName() + "(" + id + ", " + name + ")";
				default:
					throw new UnsupportedOperationException(method.getName());
			}
		}));
	}
}
