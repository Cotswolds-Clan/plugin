package com.cotswoldsclan.companion.link;

import javax.annotation.Nullable;

/** One account's saved link: its token. */
public interface LinkStore
{
	@Nullable
	String token();

	void saveToken(String token);

	void clearToken();
}
