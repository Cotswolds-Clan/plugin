package com.cotswoldsclan.companion.api;

import com.cotswoldsclan.companion.ClanGate;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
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
	/**
	 * A system property naming a local Site to send to instead, such as {@code http://localhost:8787}.
	 * Honoured only in developer mode and only for this computer, for testing against a stub.
	 */
	static final String LOCAL_SITE_PROPERTY = "cotswolds.site";
	/** This computer, as {@link HttpUrl#host()} gives it. */
	private static final Set<String> LOOPBACK_HOSTS =
		Collections.unmodifiableSet(new HashSet<>(Arrays.asList("localhost", "127.0.0.1", "::1")));

	private final Call.Factory http;
	private final BooleanSupplier gateOpen;
	/** Where to send instead of the real Site, or null to send to it. */
	@Nullable
	private final HttpUrl localSite;

	@Inject
	SiteClient(OkHttpClient http, ClanGate gate, @Named("developerMode") boolean developerMode)
	{
		this(http, gate::isActive, localSite(developerMode, System.getProperty(LOCAL_SITE_PROPERTY)));
		if (localSite != null)
		{
			log.info("Sending to the local Site at {}", localSite);
		}
		else if (developerMode && System.getProperty(LOCAL_SITE_PROPERTY) != null)
		{
			log.warn("{} is not an address on this computer: sending to the real Site", LOCAL_SITE_PROPERTY);
		}
	}

	SiteClient(Call.Factory http, BooleanSupplier gateOpen)
	{
		this(http, gateOpen, null);
	}

	SiteClient(Call.Factory http, BooleanSupplier gateOpen, @Nullable HttpUrl localSite)
	{
		this.http = http;
		this.gateOpen = gateOpen;
		this.localSite = localSite;
	}

	@Nullable
	static HttpUrl localSite(boolean developerMode, @Nullable String property)
	{
		HttpUrl url = developerMode && property != null ? HttpUrl.parse(property) : null;
		return url != null && LOOPBACK_HOSTS.contains(url.host()) ? url : null;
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
		if (localSite != null)
		{
			built = built.newBuilder()
				.url(built.url().newBuilder()
					.scheme(localSite.scheme())
					.host(localSite.host())
					.port(localSite.port())
					.build())
				.build();
		}
		http.newCall(built).enqueue(callback);
		return true;
	}
}
