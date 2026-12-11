package com.cotswoldsclan.companion.api;

import com.cotswoldsclan.companion.link.LinkAccount;
import com.cotswoldsclan.companion.link.LinkCode;
import com.cotswoldsclan.companion.link.LinkStatus;
import com.google.gson.Gson;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.Timeout;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class SiteLinkApiTest
{
	private static final String TOKEN = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8";
	private static final String TOKEN_SHA256 = "ea866a757e4c38babfa8127cbe9a409d3e1f93a00ff1488ff735fcf917afffd0";
	private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

	private final AtomicBoolean gateOpen = new AtomicBoolean(true);
	private final FakeCalls http = new FakeCalls();
	private final SiteLinkApi api = new SiteLinkApi(new SiteClient(http, gateOpen::get), new Gson());
	private final List<SiteReply<LinkCode>> codes = new ArrayList<>();
	private final List<SiteReply<LinkStatus>> statuses = new ArrayList<>();

	@Test
	public void asksForACodeWithExactlyTheGoldenSample() throws IOException
	{
		// The sample's name has a plain space; the game may give a non-breaking one.
		api.requestCode(new LinkAccount("Oak Leaf", 1234567890123456789L, "IRONMAN"), TOKEN_SHA256, codes::add);

		Request sent = http.last().request;
		assertEquals("POST", sent.method());
		assertEquals("https://api.cotswoldsclan.com/v1/link", sent.url().toString());
		assertEquals(SiteApi.USER_AGENT, sent.header("User-Agent"));
		assertEquals("application/json; charset=utf-8", sent.body().contentType().toString());
		assertNull("POST /v1/link has no auth", sent.header("Authorization"));
		Buffer body = new Buffer();
		sent.body().writeTo(body);
		assertEquals(new JsonParser().parse(sample("link-request.json")), new JsonParser().parse(body.readUtf8()));
	}

	@Test
	public void readsTheCodeFromTheGoldenSample() throws IOException
	{
		api.requestCode(new LinkAccount("Oak Leaf", 1L, "NORMAL"), TOKEN_SHA256, codes::add);

		http.last().respond(201, sample("link-response.json"), null);

		assertEquals(SiteReply.ok(new LinkCode("OAK-4821", Instant.parse("2026-12-11T09:41:42Z"))), codes.get(0));
	}

	@Test
	public void pollsWithTheTokenAndTheName()
	{
		api.poll(TOKEN, "Oak Leaf", statuses::add);

		Request sent = http.last().request;
		assertEquals("GET", sent.method());
		assertEquals("https://api.cotswoldsclan.com/v1/link", sent.url().toString());
		assertEquals("Bearer " + TOKEN, sent.header("Authorization"));
		assertEquals("Oak Leaf", sent.header("X-Cotswolds-Name"));
		assertEquals(SiteApi.USER_AGENT, sent.header("User-Agent"));
	}

	@Test
	public void readsEveryLinkStateSample() throws IOException
	{
		assertEquals(new LinkStatus("pending", "dm", null), poll(200, sample("link-status-pending-dm.json")));
		assertEquals(new LinkStatus("pending", "link_command", null),
			poll(200, sample("link-status-pending-link-command.json")));
		assertEquals(new LinkStatus("linked", null, null), poll(200, sample("link-status-linked.json")));
		assertEquals(new LinkStatus("declined", null, null), poll(200, sample("link-status-declined.json")));
		assertEquals(new LinkStatus("refused", null, "not_your_rsn"), poll(200, sample("link-status-refused.json")));
		assertEquals(new LinkStatus("expired", null, null), poll(200, sample("link-status-expired.json")));
	}

	@Test
	public void sortsErrorsByWhatThePluginDoes() throws IOException
	{
		String error = sample("error.json");
		assertEquals(SiteReply.notLinked(), pollReply(401, error, null));
		assertEquals(SiteReply.rejected(), pollReply(400, error, null));
		assertEquals(SiteReply.rejected(), pollReply(404, error, null));
		assertEquals(SiteReply.rateLimited(Duration.ofSeconds(30)), pollReply(429, error, "30"));
		assertEquals(SiteReply.failed(), pollReply(500, error, null));
		assertEquals(SiteReply.failed(), pollReply(503, "<html>down</html>", null));
		assertEquals("a body it can't read", SiteReply.rejected(), pollReply(200, "not json", null));
		assertEquals("no state", SiteReply.rejected(), pollReply(200, "{}", null));
	}

	@Test
	public void waitsAMinuteWhenRateLimitedWithoutRetryAfter()
	{
		assertEquals(SiteReply.rateLimited(Duration.ofSeconds(60)), pollReply(429, "{}", null));
		assertEquals(SiteReply.rateLimited(Duration.ofSeconds(60)), pollReply(429, "{}", "soon"));
	}

	@Test
	public void aNetworkErrorIsAFailure()
	{
		api.poll(TOKEN, "Oak Leaf", statuses::add);

		http.last().fail(new IOException("no route"));

		assertEquals(SiteReply.failed(), statuses.get(0));
	}

	@Test
	public void sendsNothingWhileTheGateIsClosed()
	{
		gateOpen.set(false);

		api.requestCode(new LinkAccount("Oak Leaf", 1L, "NORMAL"), TOKEN_SHA256, codes::add);
		api.poll(TOKEN, "Oak Leaf", statuses::add);

		assertTrue(http.calls.isEmpty());
	}

	private LinkStatus poll(int code, String body)
	{
		SiteReply<LinkStatus> reply = pollReply(code, body, null);
		assertEquals(SiteReply.Outcome.OK, reply.getOutcome());
		return reply.getBody();
	}

	private SiteReply<LinkStatus> pollReply(int code, String body, String retryAfter)
	{
		statuses.clear();
		api.poll(TOKEN, "Oak Leaf", statuses::add);
		http.last().respond(code, body, retryAfter);
		assertEquals(1, statuses.size());
		return statuses.get(0);
	}

	static String sample(String path) throws IOException
	{
		try (InputStream in = SiteLinkApiTest.class.getResourceAsStream("/api/v1/" + path))
		{
			byte[] bytes = new byte[in.available()];
			int read = 0;
			while (read < bytes.length)
			{
				read += in.read(bytes, read, bytes.length - read);
			}
			return new String(bytes, StandardCharsets.UTF_8);
		}
	}

	private static final class FakeCalls implements Call.Factory
	{
		final List<FakeCall> calls = new ArrayList<>();

		@Override
		public Call newCall(Request request)
		{
			FakeCall call = new FakeCall(request);
			calls.add(call);
			return call;
		}

		FakeCall last()
		{
			return calls.get(calls.size() - 1);
		}
	}

	private static final class FakeCall implements Call
	{
		final Request request;
		Callback callback;

		FakeCall(Request request)
		{
			this.request = request;
		}

		void respond(int code, String body, String retryAfter)
		{
			Response.Builder response = new Response.Builder()
				.request(request)
				.protocol(Protocol.HTTP_1_1)
				.code(code)
				.message("")
				.body(ResponseBody.create(JSON, body));
			if (retryAfter != null)
			{
				response.header("Retry-After", retryAfter);
			}
			try
			{
				callback.onResponse(this, response.build());
			}
			catch (IOException e)
			{
				throw new AssertionError(e);
			}
		}

		void fail(IOException e)
		{
			callback.onFailure(this, e);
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
			this.callback = callback;
		}

		@Override
		public void cancel()
		{
		}

		@Override
		public boolean isExecuted()
		{
			return callback != null;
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
			return new FakeCall(request);
		}
	}
}
