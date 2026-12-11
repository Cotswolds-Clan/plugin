package com.cotswoldsclan.companion.api;

/** The Site API v1, as described in docs/api.md. */
public final class SiteApi
{
	/** The plugin's version, as it appears in the User-Agent. */
	public static final String VERSION = "1.0.0";

	public static final String BASE_URL = "https://api.cotswoldsclan.com/v1/";

	/** The one User-Agent every request carries. */
	public static final String USER_AGENT = "CotswoldsCompanion/" + VERSION + " (+https://github.com/Cotswolds-Clan/plugin)";

	/** Carries the current in-game name on every request with a token. */
	public static final String NAME_HEADER = "X-Cotswolds-Name";

	private SiteApi()
	{
	}

	/** The name as the Site expects it: the game's non-breaking spaces turned into plain spaces. */
	public static String displayName(String name)
	{
		return name.replace(' ', ' ');
	}
}
