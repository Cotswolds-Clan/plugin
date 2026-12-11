package com.cotswoldsclan.companion.detect;

import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;

/** The client's widgets, vars and scripts at the boundary: unloaded, 0 and 0 unless the test sets them. */
final class FakeGameReads implements GameReads
{
	private final Map<Integer, String> widgetText = new HashMap<>();
	private final Map<Integer, Integer> varbits = new HashMap<>();
	private final Map<Integer, Integer> varps = new HashMap<>();
	private final Map<Integer, Integer> scripts = new HashMap<>();
	/** The value of any varbit the test hasn't set. */
	int varbitDefault;

	void widgetText(int component, String text)
	{
		widgetText.put(component, text);
	}

	void varbit(int varbit, int value)
	{
		varbits.put(varbit, value);
	}

	void varp(int varp, int value)
	{
		varps.put(varp, value);
	}

	void intScript(int script, int value)
	{
		scripts.put(script, value);
	}

	@Nullable
	@Override
	public String widgetText(int component)
	{
		return widgetText.get(component);
	}

	@Override
	public int varbit(int varbit)
	{
		return varbits.getOrDefault(varbit, varbitDefault);
	}

	@Override
	public int varp(int varp)
	{
		return varps.getOrDefault(varp, 0);
	}

	@Override
	public int intScript(int script)
	{
		return scripts.getOrDefault(script, 0);
	}
}
