package com.cotswoldsclan.companion.detect;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Hitsplat;
import net.runelite.api.Player;
import net.runelite.api.WallObject;

/**
 * Stand-ins for the game's objects in detector tests, and the golden samples' {@code data}. The
 * game's interfaces are large, so the fakes answer only the methods named, by proxy; any other
 * method returns 0, false or null.
 */
final class GameFakes
{
	private static final Gson WIRE = new GsonBuilder()
		.setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
		.create();

	private GameFakes()
	{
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

	/** The {@code data} of a golden sample under /api/v1/reports/. */
	static JsonObject sampleData(String file)
	{
		try (Reader sample = new InputStreamReader(
			GameFakes.class.getResourceAsStream("/api/v1/reports/" + file), StandardCharsets.UTF_8))
		{
			return new JsonParser().parse(sample).getAsJsonObject().getAsJsonObject("data");
		}
		catch (IOException e)
		{
			throw new UncheckedIOException(e);
		}
	}

	/** {@code data} as the Site receives it. */
	static JsonElement wire(Object data)
	{
		return WIRE.toJsonTree(data);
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
