package com.cotswoldsclan.companion.report;

import com.cotswoldsclan.companion.link.LinkAccount;
import com.cotswoldsclan.companion.link.LinkSession;
import javax.annotation.Nullable;

/** The running link session, as the test sets it. A 401 drops the token, as PluginLink does. */
final class FakeLink implements LinkSession
{
	LinkAccount account;
	String token;
	int unauthorized;

	void linked(LinkAccount account, String token)
	{
		this.account = account;
		this.token = token;
	}

	@Nullable
	@Override
	public LinkAccount account()
	{
		return account;
	}

	@Nullable
	@Override
	public String token()
	{
		return token;
	}

	@Override
	public void unauthorized()
	{
		unauthorized++;
		token = null;
	}
}
