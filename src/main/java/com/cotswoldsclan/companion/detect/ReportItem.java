package com.cotswoldsclan.companion.detect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Value;

/** An element of a report's {@code items}: the Item of docs/api.md. */
@Value
public class ReportItem
{
	/** Unnoted. */
	int id;
	String name;
	int quantity;
	/** Grand Exchange price of one, in coins: {@code 0} for untradeables. */
	long priceEach;

	/** Each item's quantities, by id, as report items in the same order, noted items merged into unnoted. */
	static List<ReportItem> of(Items items, Map<Integer, Integer> quantities)
	{
		Map<Integer, Integer> unnoted = new LinkedHashMap<>();
		quantities.forEach((id, quantity) -> unnoted.merge(items.unnoted(id), quantity, Integer::sum));

		List<ReportItem> list = new ArrayList<>(unnoted.size());
		unnoted.forEach((id, quantity) -> list.add(new ReportItem(id, items.name(id), quantity, items.price(id))));
		return list;
	}

	/** The total value: the sum of {@code quantity × price_each}. */
	static long value(List<ReportItem> items)
	{
		long value = 0;
		for (ReportItem item : items)
		{
			value += item.quantity * item.priceEach;
		}
		return value;
	}
}
