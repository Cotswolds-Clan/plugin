package com.cotswoldsclan.companion.detect;

import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;

/** The client's items at the boundary: only those the test adds, unnoted, named and priced. */
final class FakeItems implements Items
{
	private final Map<Integer, String> names = new HashMap<>();
	private final Map<Integer, Long> prices = new HashMap<>();
	private final Map<Integer, Integer> unnoted = new HashMap<>();

	FakeItems add(int id, String name, long price)
	{
		names.put(id, name);
		prices.put(id, price);
		return this;
	}

	/** A noted id for an item already added. */
	FakeItems noted(int notedId, int id)
	{
		unnoted.put(notedId, id);
		return this;
	}

	@Override
	public int unnoted(int id)
	{
		return unnoted.getOrDefault(id, id);
	}

	@Override
	public String name(int id)
	{
		return names.getOrDefault(id, "null");
	}

	@Override
	public long price(int id)
	{
		return prices.getOrDefault(id, 0L);
	}

	@Override
	@Nullable
	public Integer idNamed(String name)
	{
		for (Map.Entry<Integer, String> item : names.entrySet())
		{
			if (item.getValue().equals(name))
			{
				return item.getKey();
			}
		}
		return null;
	}
}
