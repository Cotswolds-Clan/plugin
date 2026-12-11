package com.cotswoldsclan.companion.api;

import com.cotswoldsclan.companion.ClanGate;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;

/**
 * The only way the plugin talks to the Site. It refuses to build or send a request
 * unless the {@link ClanGate} is open.
 */
@Slf4j
@Singleton
public class SiteClient
{
	private final Call.Factory http;
	private final BooleanSupplier gateOpen;

	@Inject
	SiteClient(OkHttpClient http, ClanGate gate)
	{
		this(http, gate::isActive);
	}

	SiteClient(Call.Factory http, BooleanSupplier gateOpen)
	{
		this.http = http;
		this.gateOpen = gateOpen;
	}

	/**
	 * Builds the request and queues it on the OkHttp thread pool, if the gate is open.
	 * The request is only built once the gate has been checked, so nothing about the
	 * account is even put together while it is closed.
	 *
	 * @return whether the request was sent
	 */
	public boolean enqueue(Supplier<Request.Builder> request, Callback callback)
	{
		if (!gateOpen.getAsBoolean())
		{
			log.debug("Clan gate closed: not sending");
			return false;
		}

		Request built = request.get()
			.header("User-Agent", SiteApi.USER_AGENT)
			.build();
		http.newCall(built).enqueue(callback);
		return true;
	}
}
