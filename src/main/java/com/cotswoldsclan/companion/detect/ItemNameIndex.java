package com.cotswoldsclan.companion.detect;

import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import lombok.extern.slf4j.Slf4j;

/**
 * Every unnoted item's id by its name, from the client's cache. Reading every item at once takes
 * a noticeable pause on the client thread, so it is built a {@link #SLICE} at a time, one slice a
 * tick. A lookup before it is done finishes it there and then, so no lookup ever misses an item.
 * Client thread only.
 */
@Slf4j
final class ItemNameIndex
{
	/** Items read per tick: the whole cache takes about half a minute. */
	static final int SLICE = 1_000;

	/** The client's item cache. */
	interface Cache
	{
		/** Item ids run from 0 to this, or 0 before the cache is loaded. */
		int itemCount();

		/** The item's name, or null for a noted item or a placeholder. */
		@Nullable
		String unnotedName(int id);
	}

	private final Cache cache;
	private final Map<String, Integer> ids = new HashMap<>();
	private int count;
	private int next;

	ItemNameIndex(Cache cache)
	{
		this.cache = cache;
	}

	/** Reads the next slice, if any is left. */
	void step()
	{
		index(SLICE);
	}

	@Nullable
	Integer idNamed(String name)
	{
		// Items are read in id order, so an id already found is the earliest with that name.
		Integer id = ids.get(name);
		if (id == null && !isComplete())
		{
			index(Integer.MAX_VALUE);
			id = ids.get(name);
		}
		return id;
	}

	private boolean isComplete()
	{
		return count > 0 && next >= count;
	}

	private void index(int max)
	{
		if (isComplete())
		{
			return;
		}
		if (count <= 0)
		{
			count = cache.itemCount();
		}
		int end = (int) Math.min(count, (long) next + max);
		for (; next < end; next++)
		{
			String name = cache.unnotedName(next);
			if (name != null)
			{
				// The earliest id wins when items share a name, as in Dink.
				ids.putIfAbsent(name, next);
			}
		}
		if (isComplete())
		{
			log.debug("Indexed {} item names", ids.size());
		}
	}
}
