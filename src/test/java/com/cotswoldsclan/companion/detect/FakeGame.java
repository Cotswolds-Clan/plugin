package com.cotswoldsclan.companion.detect;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Hitsplat;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.Player;
import net.runelite.api.WallObject;
import net.runelite.api.events.ChatMessage;

/**
 * The client's state at the boundary: zero, null or absent unless the test sets it. Also makes the
 * game's chat lines and objects. The game's interfaces are large, so the objects answer only the
 * methods named, by proxy; any other method returns 0, false or null.
 */
final class FakeGame implements GameReads
{
	static final String PLAYER_NAME = "dank dank";

	private final Map<Integer, Integer> varps = new HashMap<>();
	private final Map<Integer, Integer> varbits = new HashMap<>();
	private final Map<Integer, String> varcStrings = new HashMap<>();
	private final Map<Integer, String> widgetText = new HashMap<>();
	private final Map<Integer, Map<Integer, Integer>> widgetItems = new HashMap<>();
	private final Map<String, Integer> npcs = new HashMap<>();
	private final Map<Integer, Integer> scripts = new HashMap<>();
	String playerName = PLAYER_NAME;
	/** The value of any varbit the test hasn't set. */
	int varbitDefault;

	void varp(int varpId, int value)
	{
		varps.put(varpId, value);
	}

	void varbit(int varbitId, int value)
	{
		varbits.put(varbitId, value);
	}

	void varcString(int varcId, String value)
	{
		varcStrings.put(varcId, value);
	}

	void widgetText(int componentId, String text)
	{
		widgetText.put(componentId, text);
	}

	/** A widget showing these items, as id then quantity pairs. */
	void widget(int componentId, int... idsAndQuantities)
	{
		Map<Integer, Integer> items = new LinkedHashMap<>();
		for (int i = 0; i < idsAndQuantities.length; i += 2)
		{
			items.merge(idsAndQuantities[i], idsAndQuantities[i + 1], Integer::sum);
		}
		widgetItems.put(componentId, items);
	}

	void npcInScene(String name, int id)
	{
		npcs.put(name, id);
	}

	void intScript(int script, int value)
	{
		scripts.put(script, value);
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
		return varbits.getOrDefault(varbitId, varbitDefault);
	}

	@Override
	@Nullable
	public String varcString(int varcId)
	{
		return varcStrings.get(varcId);
	}

	@Override
	@Nullable
	public String widgetText(int componentId)
	{
		return widgetText.get(componentId);
	}

	@Override
	@Nullable
	public Map<Integer, Integer> widgetItems(int componentId)
	{
		return widgetItems.get(componentId);
	}

	@Override
	@Nullable
	public Integer npcIdNamed(String name)
	{
		return npcs.get(name);
	}

	@Override
	public int intScript(int script)
	{
		return scripts.getOrDefault(script, 0);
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

	static NPC npc(int id, String name)
	{
		Map<String, Object> answers = new HashMap<>();
		answers.put("getId", id);
		answers.put("getName", name);
		return fake(NPC.class, answers);
	}

	static NPCComposition npcComposition(int id, String name)
	{
		Map<String, Object> answers = new HashMap<>();
		answers.put("getId", id);
		answers.put("getName", name);
		return fake(NPCComposition.class, answers);
	}

	static Player player(String name, int combatLevel, boolean dead)
	{
		Map<String, Object> answers = new HashMap<>();
		answers.put("getName", name);
		answers.put("getCombatLevel", combatLevel);
		answers.put("isDead", dead);
		return fake(Player.class, answers);
	}

	static WallObject wallObject(int id)
	{
		Map<String, Object> answers = new HashMap<>();
		answers.put("getId", id);
		return fake(WallObject.class, answers);
	}

	static Hitsplat hitsplat(int type, int amount)
	{
		return new Hitsplat()
		{
			@Override
			public int getHitsplatType()
			{
				return type;
			}

			@Override
			public int getAmount()
			{
				return amount;
			}

			@Override
			public int getDisappearsOnGameCycle()
			{
				return 1;
			}
		};
	}

	private static <T> T fake(Class<T> type, Map<String, Object> answers)
	{
		Object fake = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) ->
		{
			switch (method.getName())
			{
				case "equals":
					return proxy == args[0];
				case "hashCode":
					return System.identityHashCode(proxy);
				case "toString":
					return type.getSimpleName() + answers;
				default:
					if (answers.containsKey(method.getName()))
					{
						return answers.get(method.getName());
					}
					Class<?> returns = method.getReturnType();
					return returns.isPrimitive() && returns != void.class ? zero(returns) : null;
			}
		});
		return type.cast(fake);
	}

	private static Object zero(Class<?> type)
	{
		if (type == boolean.class)
		{
			return false;
		}
		if (type == int.class)
		{
			return 0;
		}
		if (type == long.class)
		{
			return 0L;
		}
		if (type == short.class)
		{
			return (short) 0;
		}
		if (type == byte.class)
		{
			return (byte) 0;
		}
		if (type == double.class)
		{
			return 0d;
		}
		if (type == float.class)
		{
			return 0f;
		}
		return (char) 0;
	}
}
