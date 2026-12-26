package com.cotswoldsclan.companion.api;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Request;
import okhttp3.Response;
import okio.Timeout;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class SiteClientTest
{
	private final AtomicBoolean gateOpen = new AtomicBoolean();
	private final RecordingCallFactory http = new RecordingCallFactory();
	private final SiteClient site = new SiteClient(http, gateOpen::get);

	private final AtomicInteger requestsBuilt = new AtomicInteger();
	private final Supplier<Request.Builder> request = () ->
	{
		requestsBuilt.incrementAndGet();
		return new Request.Builder().url(SiteApi.BASE_URL + "thresholds");
	};

	@Test
	public void buildsAndSendsNothingWhileTheGateIsClosed()
	{
		boolean sent = site.enqueue(request, NO_CALLBACK);

		assertFalse(sent);
		assertEquals(0, requestsBuilt.get());
		assertTrue(http.calls.isEmpty());
	}

	@Test
	public void sendsWithTheUserAgentWhileTheGateIsOpen()
	{
		gateOpen.set(true);

		boolean sent = site.enqueue(request, NO_CALLBACK);

		assertTrue(sent);
		assertEquals(1, http.calls.size());
		RecordingCall call = http.calls.get(0);
		assertTrue(call.enqueued);
		assertEquals("https://api.cotswoldsclan.com/v1/thresholds", call.request.url().toString());
		assertEquals("CotswoldsCompanion/1.0.0 (+https://github.com/Cotswolds-Clan/plugin)",
			call.request.header("User-Agent"));
	}

	@Test
	public void stopsSendingOnceTheGateCloses()
	{
		gateOpen.set(true);
		site.enqueue(request, NO_CALLBACK);
		gateOpen.set(false);

		boolean sent = site.enqueue(request, NO_CALLBACK);

		assertFalse(sent);
		assertEquals(1, requestsBuilt.get());
		assertEquals(1, http.calls.size());
	}

	@Test
	public void sendsToTheLocalSiteWhenOneIsGiven()
	{
		gateOpen.set(true);
		SiteClient local = new SiteClient(http, gateOpen::get, okhttp3.HttpUrl.get("http://localhost:8787"));

		local.enqueue(request, NO_CALLBACK);

		assertEquals("http://localhost:8787/v1/thresholds", http.calls.get(0).request.url().toString());
	}

	@Test
	public void onlyDeveloperModeHonoursALocalSite()
	{
		assertEquals(null, SiteClient.localSite(false, "http://localhost:8787"));
		assertEquals(null, SiteClient.localSite(true, null));
		assertEquals(null, SiteClient.localSite(true, "not a url"));
		assertEquals(okhttp3.HttpUrl.get("http://localhost:8787/"), SiteClient.localSite(true, "http://localhost:8787"));
	}

	@Test
	public void aLocalSiteMustBeOnThisComputer()
	{
		for (String local : new String[]{"http://localhost:8787/", "http://127.0.0.1:8787/", "http://[::1]:8787/"})
		{
			assertEquals(okhttp3.HttpUrl.get(local), SiteClient.localSite(true, local));
		}
		for (String remote : new String[]{"https://example.com", "http://192.168.1.10:8787", "http://0.0.0.0:8787",
			"http://localhost.example.com", "http://localhost@example.com"})
		{
			assertEquals(remote, null, SiteClient.localSite(true, remote));
		}
	}

	private static final Callback NO_CALLBACK = new Callback()
	{
		@Override
		public void onFailure(Call call, java.io.IOException e)
		{
		}

		@Override
		public void onResponse(Call call, Response response)
		{
		}
	};

	private static final class RecordingCallFactory implements Call.Factory
	{
		final List<RecordingCall> calls = new ArrayList<>();

		@Override
		public Call newCall(Request request)
		{
			RecordingCall call = new RecordingCall(request);
			calls.add(call);
			return call;
		}
	}

	private static final class RecordingCall implements Call
	{
		final Request request;
		boolean enqueued;

		RecordingCall(Request request)
		{
			this.request = request;
		}

		@Override
		public Request request()
		{
			return request;
		}

		@Override
		public Response execute()
		{
			throw new UnsupportedOperationException("the plugin never sends synchronously");
		}

		@Override
		public void enqueue(Callback callback)
		{
			enqueued = true;
		}

		@Override
		public void cancel()
		{
		}

		@Override
		public boolean isExecuted()
		{
			return enqueued;
		}

		@Override
		public boolean isCanceled()
		{
			return false;
		}

		@Override
		public Timeout timeout()
		{
			return Timeout.NONE;
		}

		@Override
		public Call clone()
		{
			return new RecordingCall(request);
		}
	}
}
