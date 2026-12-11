package com.cotswoldsclan.companion;

import com.cotswoldsclan.companion.link.LinkStore;
import javax.annotation.Nullable;
import net.runelite.client.config.ConfigManager;

/**
 * One account's saved link, in RuneScape-profile config so each account on the PC keeps its own.
 * Bound to the profile that was current when the account came in, so a late write can never
 * land on another account.
 */
class ProfileLinkStore implements LinkStore
{
	private final ConfigManager configManager;
	private final String profileKey;

	ProfileLinkStore(ConfigManager configManager, String profileKey)
	{
		this.configManager = configManager;
		this.profileKey = profileKey;
	}

	@Nullable
	@Override
	public String token()
	{
		String token = configManager.getConfiguration(CotswoldsCompanionConfig.GROUP, profileKey, CotswoldsCompanionConfig.LINK_TOKEN);
		return token == null || token.isEmpty() ? null : token;
	}

	@Override
	public void saveToken(String token)
	{
		configManager.setConfiguration(CotswoldsCompanionConfig.GROUP, profileKey, CotswoldsCompanionConfig.LINK_TOKEN, token);
	}

	@Override
	public void clearToken()
	{
		configManager.unsetConfiguration(CotswoldsCompanionConfig.GROUP, profileKey, CotswoldsCompanionConfig.LINK_TOKEN);
	}

	@Override
	public boolean stoppedAsking()
	{
		return Boolean.parseBoolean(configManager.getConfiguration(CotswoldsCompanionConfig.GROUP, profileKey,
			CotswoldsCompanionConfig.LINK_STOPPED_ASKING));
	}

	@Override
	public void setStoppedAsking(boolean stopped)
	{
		if (stopped)
		{
			configManager.setConfiguration(CotswoldsCompanionConfig.GROUP, profileKey, CotswoldsCompanionConfig.LINK_STOPPED_ASKING, "true");
		}
		else
		{
			configManager.unsetConfiguration(CotswoldsCompanionConfig.GROUP, profileKey, CotswoldsCompanionConfig.LINK_STOPPED_ASKING);
		}
	}
}
