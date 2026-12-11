package com.cotswoldsclan.companion.link;

import javax.annotation.Nullable;

/** One account's saved link: its token and whether the plugin has stopped asking to link it. */
public interface LinkStore
{
	@Nullable
	String token();

	void saveToken(String token);

	void clearToken();

	/** Set after a link ends without linking: from then on only the panel's Link button asks again. */
	boolean stoppedAsking();

	void setStoppedAsking(boolean stopped);
}
