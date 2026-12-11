package com.cotswoldsclan.companion.detect;

import net.runelite.api.Client;
import net.runelite.api.Skill;

/** The local player's skills as the client holds them. Read on the client thread. */
public interface PlayerSkills
{
	int realLevel(Skill skill);

	int xp(Skill skill);

	static PlayerSkills of(Client client)
	{
		return new PlayerSkills()
		{
			@Override
			public int realLevel(Skill skill)
			{
				return client.getRealSkillLevel(skill);
			}

			@Override
			public int xp(Skill skill)
			{
				return client.getSkillExperience(skill);
			}
		};
	}
}
