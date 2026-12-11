package com.cotswoldsclan.companion.api;

import com.cotswoldsclan.companion.report.FetchedThresholds;
import com.cotswoldsclan.companion.report.Report;
import com.cotswoldsclan.companion.report.Thresholds;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import okhttp3.Request;
import okio.Buffer;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class SiteReportApiTest
{
	private static final String TOKEN = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8";
	private static final Instant AT = Instant.parse("2026-12-11T09:31:42.600Z");

	private final AtomicBoolean gateOpen = new AtomicBoolean(true);
	private final FakeCalls http = new FakeCalls();
	private final SiteReportApi api = new SiteReportApi(new SiteClient(http, gateOpen::get), new Gson());
	private final List<SiteReply<Boolean>> sent = new ArrayList<>();
	private final List<SiteReply<FetchedThresholds>> fetched = new ArrayList<>();

	@Test
	public void sendsALootReportAsExactlyTheGoldenSample() throws IOException
	{
		JsonObject sample = parse(SiteLinkApiTest.sample("reports/loot.json"));
		Report report = new Report("3f2c9a1e-7b4d-4c8a-9e21-5d6f7a8b9c03", "loot", AT, "IRONMAN",
			sample.get("data"));

		assertTrue(api.send(TOKEN, "Oak Leaf", report, sent::add));

		Request request = http.last().request;
		assertEquals("POST", request.method());
		assertEquals("https://api.cotswoldsclan.com/v1/reports", request.url().toString());
		assertEquals("Bearer " + TOKEN, request.header("Authorization"));
		assertEquals("Oak Leaf", request.header("X-Cotswolds-Name"));
		assertEquals(SiteApi.USER_AGENT, request.header("User-Agent"));
		assertEquals("application/json; charset=utf-8", request.body().contentType().toString());
		assertEquals(sample, body(request));
	}

	@Test
	public void typedDataIsSentInSnakeCaseWithOptionalFieldsLeftOut() throws IOException
	{
		Report report = new Report("3f2c9a1e-7b4d-4c8a-9e21-5d6f7a8b9c07", "speedrun", AT, "IRONMAN",
			new Speedrun("Cook's Assistant", 73200, 73200, true, null));

		api.send(TOKEN, "Oak Leaf", report, sent::add);

		assertEquals(parse(SiteLinkApiTest.sample("reports/speedrun.json")), body(http.last().request));
	}

	@Test
	public void alwaysSendsMillisecondsInTheTime()
	{
		Report report = new Report("3f2c9a1e-7b4d-4c8a-9e21-5d6f7a8b9c04", "level",
			Instant.parse("2026-12-11T09:31:42.000123456Z"), "NORMAL", new JsonObject());

		api.send(TOKEN, "Oak Leaf", report, sent::add);

		assertEquals("2026-12-11T09:31:42.000Z", body(http.last().request).get("at").getAsString());
	}

	@Test
	public void anAcceptedReportIsOk() throws IOException
	{
		api.send(TOKEN, "Oak Leaf", report(), sent::add);

		http.last().respond(202, SiteLinkApiTest.sample("report-accepted.json"), null);

		assertEquals(SiteReply.ok(true), sent.get(0));
	}

	@Test
	public void sortsReportErrorsByWhatThePluginDoes() throws IOException
	{
		String error = SiteLinkApiTest.sample("error.json");
		assertEquals(SiteReply.rejected(), sendReply(400, error, null));
		assertEquals(SiteReply.rejected(), sendReply(404, error, null));
		assertEquals(SiteReply.notLinked(), sendReply(401, error, null));
		assertEquals(SiteReply.rateLimited(java.time.Duration.ofSeconds(12)), sendReply(429, error, "12"));
		assertEquals(SiteReply.failed(), sendReply(502, "", null));
	}

	@Test
	public void sendsNothingWhileTheGateIsClosed()
	{
		gateOpen.set(false);

		assertFalse(api.send(TOKEN, "Oak Leaf", report(), sent::add));
		assertFalse(api.fetchThresholds(TOKEN, "Oak Leaf", null, fetched::add));
		assertTrue(http.calls.isEmpty());
	}

	@Test
	public void fetchesThresholdsWithoutAnETagTheFirstTime() throws IOException
	{
		assertTrue(api.fetchThresholds(TOKEN, "Oak Leaf", null, fetched::add));

		Request request = http.last().request;
		assertEquals("GET", request.method());
		assertEquals("https://api.cotswoldsclan.com/v1/thresholds", request.url().toString());
		assertEquals("Bearer " + TOKEN, request.header("Authorization"));
		assertEquals("Oak Leaf", request.header("X-Cotswolds-Name"));
		assertNull(request.header("If-None-Match"));

		http.last().respond(200, SiteLinkApiTest.sample("thresholds.json"), null, "ETag", "\"1\"");

		assertEquals(SiteReply.ok(new FetchedThresholds(Thresholds.defaults(), "\"1\"")), fetched.get(0));
	}

	@Test
	public void sendsTheLastETagAndReadsNotModified()
	{
		api.fetchThresholds(TOKEN, "Oak Leaf", "\"7\"", fetched::add);

		assertEquals("\"7\"", http.last().request.header("If-None-Match"));
		http.last().respond(304, "", null);

		assertEquals(SiteReply.ok(FetchedThresholds.notModified()), fetched.get(0));
	}

	@Test
	public void aFieldMissingOrNullKeepsItsDefaultAndUnknownFieldsAreIgnored()
	{
		api.fetchThresholds(TOKEN, "Oak Leaf", null, fetched::add);

		http.last().respond(200, "{\"version\": 2, \"loot_min_value\": 500000, \"diary_tiers\": null, \"new_rule\": [1]}",
			null, "ETag", "\"2\"");

		Thresholds expected = Thresholds.defaults().toBuilder().version(2).lootMinValue(500_000).build();
		assertEquals(SiteReply.ok(new FetchedThresholds(expected, "\"2\"")), fetched.get(0));
	}

	@Test
	public void unreadableThresholdsAreRejected()
	{
		api.fetchThresholds(TOKEN, "Oak Leaf", null, fetched::add);

		http.last().respond(200, "[]", null);

		assertEquals(SiteReply.rejected(), fetched.get(0));
	}

	private SiteReply<Boolean> sendReply(int code, String body, String retryAfter)
	{
		sent.clear();
		api.send(TOKEN, "Oak Leaf", report(), sent::add);
		http.last().respond(code, body, retryAfter);
		assertEquals(1, sent.size());
		return sent.get(0);
	}

	private static Report report()
	{
		return new Report("3f2c9a1e-7b4d-4c8a-9e21-5d6f7a8b9c04", "level", AT, "IRONMAN", new JsonObject());
	}

	private static JsonObject body(Request request)
	{
		try
		{
			Buffer buffer = new Buffer();
			request.body().writeTo(buffer);
			return parse(buffer.readUtf8());
		}
		catch (IOException e)
		{
			throw new AssertionError(e);
		}
	}

	private static JsonObject parse(String json)
	{
		return new JsonParser().parse(json).getAsJsonObject();
	}

	/** Data as a detector would build it. */
	private static final class Speedrun
	{
		final String quest;
		final long timeMs;
		final long personalBestMs;
		final boolean isPersonalBest;
		final String optionalNote;

		Speedrun(String quest, long timeMs, long personalBestMs, boolean isPersonalBest, String optionalNote)
		{
			this.quest = quest;
			this.timeMs = timeMs;
			this.personalBestMs = personalBestMs;
			this.isPersonalBest = isPersonalBest;
			this.optionalNote = optionalNote;
		}
	}
}
