package com.cotswoldsclan.companion.report;

import com.cotswoldsclan.companion.api.SiteReply;
import com.cotswoldsclan.companion.link.LinkAccount;
import com.cotswoldsclan.companion.link.LinkSession;
import com.cotswoldsclan.companion.link.Scheduler;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class ReportSenderTest
{
	private static final LinkAccount OAK = new LinkAccount("Oak Leaf", 1234567890123456789L, "IRONMAN");
	private static final LinkAccount ELM = new LinkAccount("Elm Bark", 42L, "NORMAL");
	private static final Instant NOW = Instant.parse("2026-12-11T09:31:42.600Z");

	private final FakeApi api = new FakeApi();
	private final FakeLink link = new FakeLink();
	private final FakeScheduler scheduler = new FakeScheduler();
	private final FixedJitter jitter = new FixedJitter();
	private int nextId;
	private final ReportSender sender = new ReportSender(api, link, scheduler, Clock.fixed(NOW, ZoneOffset.UTC),
		jitter, () -> new UUID(0, ++nextId));

	@Test
	public void sendsAReportWithAFreshIdTheTimeAndTheAccountType()
	{
		link.linked(OAK, "token");

		sender.send("loot", "data");

		Sent sent = api.last();
		assertEquals("token", sent.token);
		assertEquals("Oak Leaf", sent.name);
		assertEquals(new Report("00000000-0000-0000-0000-000000000001", "loot", NOW, "IRONMAN", "data"), sent.report);
	}

	@Test
	public void sendsOneAtATimeInOrder()
	{
		link.linked(OAK, "token");

		sender.send("level", "first");
		sender.send("level", "second");

		assertEquals(1, api.sent.size());
		api.answer(SiteReply.ok(true));
		assertEquals(2, api.sent.size());
		assertEquals("second", api.last().report.getData());
		api.answer(SiteReply.ok(true));
		assertEquals(2, api.sent.size());
	}

	@Test
	public void sendsNothingWhileNotLinked()
	{
		link.linked(OAK, null);

		sender.send("loot", "data");
		link.linked(OAK, "token");
		sender.resume();

		assertTrue("a report made while unlinked is dropped", api.sent.isEmpty());
	}

	@Test
	public void sendsNothingOutsideTheGateAndCarriesOnWhenResumed()
	{
		link.linked(OAK, "token");
		api.gateOpen = false;

		sender.send("loot", "data");
		assertTrue(api.sent.isEmpty());

		api.gateOpen = true;
		sender.resume();

		assertEquals(1, api.sent.size());
		assertEquals("data", api.last().report.getData());
	}

	@Test
	public void retriesNetworkAndServerErrorsWithExponentialBackoffUpToFiveMinutes()
	{
		link.linked(OAK, "token");
		sender.send("loot", "data");
		String id = api.last().report.getId();

		List<Duration> delays = new ArrayList<>();
		for (int i = 0; i < 9; i++)
		{
			api.answer(SiteReply.failed());
			delays.add(scheduler.nextDelay());
			scheduler.runNext();
		}

		assertEquals(Arrays.asList(seconds(5), seconds(10), seconds(20), seconds(40), seconds(80), seconds(160),
			seconds(300), seconds(300), seconds(300)), delays);
		assertEquals("every retry is the same report", id, api.last().report.getId());
		assertEquals(10, api.sent.size());
	}

	@Test
	public void addsUpToAQuarterOfJitter()
	{
		link.linked(OAK, "token");
		sender.send("loot", "data");
		jitter.value = 0.5;

		api.answer(SiteReply.failed());

		assertEquals(Duration.ofMillis(5_625), scheduler.nextDelay());
	}

	@Test
	public void aSuccessResetsTheBackoff()
	{
		link.linked(OAK, "token");
		sender.send("loot", "a");
		api.answer(SiteReply.failed());
		scheduler.runNext();
		api.answer(SiteReply.failed());
		scheduler.runNext();
		api.answer(SiteReply.ok(true));

		sender.send("loot", "b");
		api.answer(SiteReply.failed());

		assertEquals(seconds(5), scheduler.nextDelay());
	}

	@Test
	public void waitsRetryAfterWhenRateLimited()
	{
		link.linked(OAK, "token");
		sender.send("loot", "data");

		api.answer(SiteReply.rateLimited(seconds(42)));

		assertEquals(seconds(42), scheduler.nextDelay());
		assertEquals(1, api.sent.size());
		scheduler.runNext();
		assertEquals(2, api.sent.size());
	}

	@Test
	public void newReportsWaitBehindABackoff()
	{
		link.linked(OAK, "token");
		sender.send("loot", "a");
		api.answer(SiteReply.failed());

		sender.send("loot", "b");

		assertEquals(1, api.sent.size());
		scheduler.runNext();
		assertEquals("a", api.last().report.getData());
	}

	@Test
	public void aRejectedReportIsDroppedAndTheNextIsSent()
	{
		link.linked(OAK, "token");
		sender.send("loot", "bad");
		sender.send("loot", "good");

		api.answer(SiteReply.rejected());

		assertNull("never retried", scheduler.pending());
		assertEquals("good", api.last().report.getData());
		api.answer(SiteReply.ok(true));
		assertEquals(2, api.sent.size());
	}

	@Test
	public void notLinkedDropsTheQueueAndHandsOverToLinking()
	{
		link.linked(OAK, "token");
		sender.send("loot", "a");
		sender.send("loot", "b");
		sender.send("loot", "c");

		api.answer(SiteReply.notLinked());

		assertEquals(1, link.unauthorized);
		assertNull(scheduler.pending());
		link.linked(OAK, "new token");
		sender.resume();
		assertEquals("nothing left to send", 1, api.sent.size());
	}

	@Test
	public void reportsQueuedBeforeAnotherRequestUnlinkedAreNotSentAfterRelinking()
	{
		link.linked(OAK, "old token");
		api.gateOpen = false;
		sender.send("loot", "queued");

		// The threshold fetch got the 401, then the Member linked again.
		link.unauthorized();
		link.linked(OAK, "new token");
		api.gateOpen = true;
		sender.resume();

		assertTrue(api.sent.isEmpty());
	}

	@Test
	public void keepsAtMostTwoHundredReportsAndDropsTheOldest()
	{
		link.linked(OAK, "token");
		api.gateOpen = false;
		for (int i = 1; i <= 205; i++)
		{
			sender.send("loot", i);
		}
		api.gateOpen = true;

		sender.resume();
		for (int i = 0; i < 300 && api.lastUnanswered() != null; i++)
		{
			api.answer(SiteReply.ok(true));
		}

		assertEquals(200, api.sent.size());
		assertEquals(6, api.sent.get(0).report.getData());
		assertEquals(205, api.last().report.getData());
	}

	@Test
	public void anotherAccountsReportsAreNotSentWithThisOnesToken()
	{
		link.linked(OAK, "oak token");
		api.gateOpen = false;
		sender.send("loot", "oak's");

		link.linked(ELM, "elm token");
		api.gateOpen = true;
		sender.send("loot", "elm's");

		assertEquals(1, api.sent.size());
		assertEquals("elm token", api.last().token);
		assertEquals("elm's", api.last().report.getData());
	}

	@Test
	public void stoppingCancelsTheRetryAndIgnoresLateReplies()
	{
		link.linked(OAK, "token");
		sender.send("loot", "a");
		api.answer(SiteReply.failed());
		FakeScheduler.Task retry = scheduler.pending();

		sender.stop();

		assertTrue(retry.cancelled);
		retry.runnable.run();
		assertEquals("a cancelled retry that runs anyway does nothing", 1, api.sent.size());
	}

	@Test
	public void aReplyAfterStoppingIsIgnoredAndTheReportIsSentAgainOnResume()
	{
		link.linked(OAK, "token");
		sender.send("loot", "a");
		Sent first = api.last();

		sender.stop();
		first.callback.accept(SiteReply.failed());
		assertNull(scheduler.pending());

		sender.resume();
		assertEquals(2, api.sent.size());
		assertEquals(first.report, api.last().report);
	}

	private static Duration seconds(long s)
	{
		return Duration.ofSeconds(s);
	}

	// ---- fakes at the boundaries: the Site, the link, the scheduler and the random jitter ----

	static final class Sent
	{
		final String token;
		final String name;
		final Report report;
		final Consumer<SiteReply<Boolean>> callback;
		boolean answered;

		Sent(String token, String name, Report report, Consumer<SiteReply<Boolean>> callback)
		{
			this.token = token;
			this.name = name;
			this.report = report;
			this.callback = callback;
		}
	}

	static final class FakeApi implements ReportApi
	{
		final List<Sent> sent = new ArrayList<>();
		boolean gateOpen = true;

		@Override
		public boolean send(String token, String name, Report report, Consumer<SiteReply<Boolean>> callback)
		{
			if (!gateOpen)
			{
				return false;
			}
			sent.add(new Sent(token, name, report, callback));
			return true;
		}

		@Override
		public boolean fetchThresholds(String token, String name, @Nullable String etag,
			Consumer<SiteReply<FetchedThresholds>> callback)
		{
			throw new UnsupportedOperationException();
		}

		Sent last()
		{
			return sent.get(sent.size() - 1);
		}

		@Nullable
		Sent lastUnanswered()
		{
			return sent.isEmpty() || last().answered ? null : last();
		}

		void answer(SiteReply<Boolean> reply)
		{
			Sent s = last();
			assertFalse("already answered", s.answered);
			s.answered = true;
			s.callback.accept(reply);
		}
	}

	static final class FakeLink implements LinkSession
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

	static final class FakeScheduler implements Scheduler
	{
		final List<Task> tasks = new ArrayList<>();

		static final class Task implements Scheduler.Cancellable
		{
			final Duration delay;
			final Runnable runnable;
			boolean cancelled;
			boolean ran;

			Task(Duration delay, Runnable runnable)
			{
				this.delay = delay;
				this.runnable = runnable;
			}

			@Override
			public void cancel()
			{
				cancelled = true;
			}
		}

		@Override
		public Cancellable after(Duration delay, Runnable task)
		{
			Task t = new Task(delay, task);
			tasks.add(t);
			return t;
		}

		@Nullable
		Task pending()
		{
			for (Task t : tasks)
			{
				if (!t.cancelled && !t.ran)
				{
					return t;
				}
			}
			return null;
		}

		Duration nextDelay()
		{
			return pending().delay;
		}

		void runNext()
		{
			Task t = pending();
			t.ran = true;
			t.runnable.run();
		}
	}

	/** Jitter the test chooses: none unless set. */
	static final class FixedJitter extends Random
	{
		double value;

		@Override
		public double nextDouble()
		{
			return value;
		}
	}
}
