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

	/** Set per RuneScape profile once a link ends without linking: only the Link button asks again. */
	String LINK_STOPPED_ASKING = "linkStoppedAsking";

	// Declared so the token is marked secret wherever config is listed. The plugin reads and
	// writes both keys per RuneScape profile through ConfigManager, never through these methods.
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
