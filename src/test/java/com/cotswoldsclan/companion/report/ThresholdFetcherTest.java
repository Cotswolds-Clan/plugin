package com.cotswoldsclan.companion.report;

import com.cotswoldsclan.companion.api.SiteReply;
import com.cotswoldsclan.companion.link.LinkAccount;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class ThresholdFetcherTest
{
	private static final LinkAccount OAK = new LinkAccount("Oak Leaf", 1234567890123456789L, "IRONMAN");
	private static final Thresholds LOWER = Thresholds.defaults().toBuilder().version(2).lootMinValue(1_000).build();

	private final FakeApi api = new FakeApi();
	private final ReportSenderTest.FakeLink link = new ReportSenderTest.FakeLink();
	private final ReportSenderTest.FakeScheduler scheduler = new ReportSenderTest.FakeScheduler();
	private final ThresholdFilter filter = new ThresholdFilter();
	private final ThresholdFetcher fetcher = new ThresholdFetcher(api, link, scheduler, filter);

	@Test
	public void usesTheDocumentedValuesUntilTheFirstAnswer()
	{
		assertEquals(Thresholds.defaults(), filter.thresholds());
		assertEquals(300_000, filter.thresholds().getLootMinValue());
	}

	@Test
	public void fetchesOnStartAndEveryHour()
	{
		link.linked(OAK, "token");

		fetcher.start();

		assertEquals(1, api.fetches.size());
		assertEquals("token", api.last().token);
		assertEquals("Oak Leaf", api.last().name);
		assertNull(api.last().etag);
		assertEquals(Duration.ofHours(1), scheduler.nextDelay());
		scheduler.runNext();
		assertEquals(2, api.fetches.size());
		assertEquals(Duration.ofHours(1), scheduler.nextDelay());
	}

	@Test
	public void newThresholdsReplaceTheFilters()
	{
		link.linked(OAK, "token");
		fetcher.start();

		api.answer(SiteReply.ok(new FetchedThresholds(LOWER, "\"2\"")));

		assertEquals(LOWER, filter.thresholds());
		assertTrue(filter.loot(1_000));
	}

	@Test
	public void sendsTheLastETagAndKeepsTheThresholdsWhenNotModified()
	{
		link.linked(OAK, "token");
		fetcher.start();
		api.answer(SiteReply.ok(new FetchedThresholds(LOWER, "\"2\"")));

		scheduler.runNext();
		assertEquals("\"2\"", api.last().etag);
		api.answer(SiteReply.ok(FetchedThresholds.notModified()));

		assertEquals(LOWER, filter.thresholds());
		scheduler.runNext();
		assertEquals("a 304 keeps the ETag", "\"2\"", api.last().etag);
	}

	@Test
	public void theETagOutlivesALogout()
	{
		link.linked(OAK, "token");
		fetcher.start();
		api.answer(SiteReply.ok(new FetchedThresholds(LOWER, "\"2\"")));
		fetcher.stop();

		fetcher.start();

		assertEquals("\"2\"", api.last().etag);
	}

	@Test
	public void keepsTheThresholdsItHasOnAnyError()
	{
		link.linked(OAK, "token");
		fetcher.start();
		api.answer(SiteReply.ok(new FetchedThresholds(LOWER, "\"2\"")));

		for (SiteReply<FetchedThresholds> error : java.util.Arrays.<SiteReply<FetchedThresholds>>asList(
			SiteReply.failed(), SiteReply.rateLimited(Duration.ofSeconds(30)), SiteReply.rejected()))
		{
			scheduler.runNext();
			api.answer(error);
			assertEquals(LOWER, filter.thresholds());
			assertEquals("\"2\"", api.last().etag);
		}
		assertEquals(0, link.unauthorized);
	}

	@Test
	public void notLinkedHandsOverToLinking()
	{
		link.linked(OAK, "token");
		fetcher.start();

		api.answer(SiteReply.notLinked());

		assertEquals(1, link.unauthorized);
		assertEquals(Thresholds.defaults(), filter.thresholds());
	}

	@Test
	public void fetchesNothingWhileNotLinkedButTriesAgainNextHour()
	{
		link.linked(OAK, null);

		fetcher.start();

		assertTrue(api.fetches.isEmpty());
		link.linked(OAK, "token");
		scheduler.runNext();
		assertEquals(1, api.fetches.size());
	}

	@Test
	public void stoppingCancelsTheHourlyFetchAndIgnoresLateReplies()
	{
		link.linked(OAK, "token");
		fetcher.start();
		ReportSenderTest.FakeScheduler.Task hourly = scheduler.pending();

		fetcher.stop();
		api.answer(SiteReply.notLinked());

		assertTrue(hourly.cancelled);
		assertNull(scheduler.pending());
		assertEquals(0, link.unauthorized);
	}

	@Test
	public void restartingDoesNotLeaveTwoHourlyFetches()
	{
		link.linked(OAK, "token");
		fetcher.start();
		fetcher.start();

		assertEquals(1, live());
		scheduler.runNext();

		assertEquals(3, api.fetches.size());
		assertEquals(1, live());
	}

	private long live()
	{
		return scheduler.tasks.stream().filter(t -> !t.cancelled && !t.ran).count();
	}

	static final class Fetch
	{
		final String token;
		final String name;
		final String etag;
		final Consumer<SiteReply<FetchedThresholds>> callback;

		Fetch(String token, String name, String etag, Consumer<SiteReply<FetchedThresholds>> callback)
		{
			this.token = token;
			this.name = name;
			this.etag = etag;
			this.callback = callback;
		}
	}

	static final class FakeApi implements ReportApi
	{
		final List<Fetch> fetches = new ArrayList<>();

		@Override
		public boolean send(String token, String name, Report report, Consumer<SiteReply<Boolean>> callback)
		{
			throw new UnsupportedOperationException();
		}

		@Override
		public boolean fetchThresholds(String token, String name, @Nullable String etag,
			Consumer<SiteReply<FetchedThresholds>> callback)
		{
			fetches.add(new Fetch(token, name, etag, callback));
			return true;
		}

		Fetch last()
		{
			return fetches.get(fetches.size() - 1);
		}

		void answer(SiteReply<FetchedThresholds> reply)
		{
			last().callback.accept(reply);
		}
	}
}
