package com.cotswoldsclan.companion.detect;

import java.util.EnumMap;
import java.util.Map;
import net.runelite.api.Experience;
import net.runelite.api.Skill;

/** The client's skills at the boundary: level 1 and no XP unless the test sets them. */
final class FakeSkills implements PlayerSkills
{
	private final Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
	private final Map<Skill, Integer> xp = new EnumMap<>(Skill.class);

	void set(Skill skill, int level)
	{
		set(skill, level, Experience.getXpForLevel(level));
	}

	void set(Skill skill, int level, int xp)
	{
		levels.put(skill, level);
		this.xp.put(skill, xp);
	}

	@Override
	public int realLevel(Skill skill)
	{
		return levels.getOrDefault(skill, 1);
	}

	@Override
	public int xp(Skill skill)
	{
		return xp.getOrDefault(skill, 0);
	}
}
