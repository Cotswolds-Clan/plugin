package com.cotswoldsclan.companion;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(CotswoldsCompanionConfig.GROUP)
public interface CotswoldsCompanionConfig extends Config
{
	String GROUP = "cotswolds-companion";

	/** The Plugin Link token. Kept per RuneScape profile (see {@link ProfileLinkStore}), never shown. */
	String LINK_TOKEN = "linkToken";

	// Declared so the token is marked secret wherever config is listed. The plugin reads and
	// writes it per RuneScape profile through ConfigManager, never through this method.
	@ConfigItem(
		keyName = LINK_TOKEN,
		name = "Link token",
		description = "This account's Plugin Link token",
		hidden = true,
		secret = true
	)
	default String linkToken()
	{
		return "";
	}
}
