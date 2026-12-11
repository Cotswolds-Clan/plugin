package com.cotswoldsclan.companion.link;

import com.cotswoldsclan.companion.api.SiteReply;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class PluginLinkTest
{
	private static final LinkAccount OAK = new LinkAccount("Oak Leaf", 1234567890123456789L, "IRONMAN");
	private static final LinkAccount ELM = new LinkAccount("Elm Bark", 42L, "NORMAL");
	private static final Instant NOW = Instant.parse("2026-12-11T09:31:42Z");
	private static final Instant EXPIRES = NOW.plus(Duration.ofMinutes(10));

	private final FakeApi api = new FakeApi();
	private final FakeScheduler scheduler = new FakeScheduler();
	private final FakeStores stores = new FakeStores();
	private final MutableClock clock = new MutableClock(NOW);
	private final List<LinkView> views = new ArrayList<>();
	private final PluginLink link = new PluginLink(api, scheduler, clock, new SecureRandom(), views::add);

	@Test
	public void aFreshAccountAsksForACodeAndShowsIt()
	{
		link.start(OAK, stores.of(OAK));

		assertEquals(LinkView.Phase.REQUESTING, lastView().getPhase());
		assertEquals(OAK, api.lastRequest().account);

		api.answerRequest(SiteReply.ok(new LinkCode("OAK-4821", EXPIRES)));

		assertEquals(LinkView.Phase.CODE, lastView().getPhase());
		assertEquals("OAK-4821", lastView().getCode());
		assertNull(lastView().getHint());
		assertEquals(Duration.ofSeconds(5), scheduler.nextDelay());
	}

	@Test
	public void pollsWithTheTokenWhoseHashItSent()
	{
		link.start(OAK, stores.of(OAK));
		api.answerRequest(SiteReply.ok(new LinkCode("OAK-4821", EXPIRES)));

		scheduler.runNext();

		assertEquals(api.lastRequest().tokenSha256, LinkToken.sha256(api.lastPoll().token));
		assertEquals("Oak Leaf", api.lastPoll().name);
	}

	@Test
	public void showsOnlyTheLinkCommandWhenNoDmWillCome()
	{
		showCode();

		api.answerPoll(SiteReply.ok(new LinkStatus(LinkStatus.PENDING, "link_command", null)));

		assertEquals(LinkView.Phase.CODE, lastView().getPhase());
		assertEquals("OAK-4821", lastView().getCode());
		assertEquals("link_command", lastView().getHint());
		assertEquals(Duration.ofSeconds(5), scheduler.nextDelay());
	}

	@Test
	public void keepsTheTokenOnceLinked()
	{
		showCode();
		api.answerPoll(SiteReply.ok(new LinkStatus(LinkStatus.PENDING, "dm", null)));
		scheduler.runNext();
		String token = api.lastPoll().token;

		api.answerPoll(SiteReply.ok(new LinkStatus(LinkStatus.LINKED, null, null)));

		assertEquals(LinkView.Phase.LINKED, lastView().getPhase());
		assertEquals("Oak Leaf", lastView().getName());
		assertEquals(token, stores.of(OAK).token);
		assertEquals(token, link.token());
		assertNull("no more polling once linked", scheduler.pending());
	}

	@Test
	public void anAccountWithATokenIsLinkedWithoutAsking()
	{
		stores.of(OAK).token = "saved";

		link.start(OAK, stores.of(OAK));

		assertEquals(LinkView.Phase.LINKED, lastView().getPhase());
		assertEquals("saved", link.token());
		assertTrue(api.requests.isEmpty());
	}

	@Test
	public void aDeclinedLinkStopsAndStaysQuietUntilLinkIsClicked()
	{
		showCode();

		api.answerPoll(SiteReply.ok(new LinkStatus(LinkStatus.DECLINED, null, null)));

		assertEquals(LinkView.Phase.DECLINED, lastView().getPhase());
		assertTrue(lastView().canLink());
		assertNull(scheduler.pending());
		assertNull(link.token());
		assertNull("the token is thrown away", stores.of(OAK).token);

		assertStaysQuietOnTheNextLogin();
	}

	@Test
	public void aRefusedLinkShowsTheReasonAndStaysQuiet()
	{
		showCode();

		api.answerPoll(SiteReply.ok(new LinkStatus(LinkStatus.REFUSED, null, "not_your_rsn")));

		assertEquals(LinkView.Phase.REFUSED, lastView().getPhase());
		assertEquals("not_your_rsn", lastView().getReason());
		assertNull(scheduler.pending());

		assertStaysQuietOnTheNextLogin();
	}

	@Test
	public void anExpiredLinkStopsAndStaysQuiet()
	{
		showCode();

		api.answerPoll(SiteReply.ok(new LinkStatus(LinkStatus.EXPIRED, null, null)));

		assertEquals(LinkView.Phase.EXPIRED, lastView().getPhase());
		assertNull(scheduler.pending());

		assertStaysQuietOnTheNextLogin();
	}

	@Test
	public void stopsPollingOnceExpiresAtPasses()
	{
		showCode();
		api.answerPoll(SiteReply.ok(new LinkStatus(LinkStatus.PENDING, "dm", null)));
		int polls = api.polls.size();
		clock.now = EXPIRES;

		scheduler.runNext();

		assertEquals(LinkView.Phase.EXPIRED, lastView().getPhase());
		assertEquals("no poll after expiry", polls, api.polls.size());
		assertNull(scheduler.pending());
		assertTrue(stores.of(OAK).stoppedAsking);
	}

	@Test
	public void theLinkButtonAsksAgainAndLinkingClearsTheStop()
	{
		stores.of(OAK).stoppedAsking = true;
		link.start(OAK, stores.of(OAK));

		link.linkClicked();

		assertEquals(LinkView.Phase.REQUESTING, lastView().getPhase());
		assertEquals(1, api.requests.size());
		api.answerRequest(SiteReply.ok(new LinkCode("OAK-4821", EXPIRES)));
		scheduler.runNext();
		api.answerPoll(SiteReply.ok(new LinkStatus(LinkStatus.LINKED, null, null)));
		assertEquals(LinkView.Phase.LINKED, lastView().getPhase());
		assertFalse(stores.of(OAK).stoppedAsking);
	}

	@Test
	public void theLinkButtonDoesNothingWhileACodeIsLive()
	{
		showCode();

		link.linkClicked();

		assertEquals(1, api.requests.size());
	}

	@Test
	public void aNotLinkedAnswerLaterDropsTheTokenAndDoesNotRelinkByItself()
	{
		stores.of(OAK).token = "saved";
		link.start(OAK, stores.of(OAK));

		link.unauthorized();

		assertEquals(LinkView.Phase.UNLINKED, lastView().getPhase());
		assertTrue(lastView().canLink());
		assertNull(link.token());
		assertNull(stores.of(OAK).token);
		assertTrue(api.requests.isEmpty());

		assertStaysQuietOnTheNextLogin();
	}

	@Test
	public void aNotLinkedAnswerWhilePollingEndsTheLink()
	{
		showCode();

		api.answerPoll(SiteReply.notLinked());

		assertEquals(LinkView.Phase.UNLINKED, lastView().getPhase());
		assertNull(scheduler.pending());
		assertTrue(stores.of(OAK).stoppedAsking);
	}

	@Test
	public void endingTheSessionCancelsPollingAndIgnoresLateReplies()
	{
		showCode();
		api.answerPoll(SiteReply.ok(new LinkStatus(LinkStatus.PENDING, "dm", null)));
		FakeScheduler.Task scheduled = scheduler.pending();

		link.end();

		assertTrue("the scheduled poll is cancelled", scheduled.cancelled);
		assertEquals(LinkView.Phase.OFF, lastView().getPhase());
		api.answerPoll(SiteReply.ok(new LinkStatus(LinkStatus.LINKED, null, null)));
		assertEquals(LinkView.Phase.OFF, lastView().getPhase());
		assertNull(stores.of(OAK).token);
		assertNull(link.account());
	}

	@Test
	public void aCodeThatArrivesAfterTheSessionEndedIsIgnored()
	{
		link.start(OAK, stores.of(OAK));
		link.end();

		api.answerRequest(SiteReply.ok(new LinkCode("OAK-4821", EXPIRES)));

		assertEquals(LinkView.Phase.OFF, lastView().getPhase());
		assertNull(scheduler.pending());
	}

	@Test
	public void twoAccountsKeepTheirOwnTokenAndStop()
	{
		showCode();
		api.answerPoll(SiteReply.ok(new LinkStatus(LinkStatus.LINKED, null, null)));
		String oakToken = stores.of(OAK).token;
		link.end();

		link.start(ELM, stores.of(ELM));
		assertEquals("Elm Bark", api.lastRequest().account.getName());
		api.answerRequest(SiteReply.ok(new LinkCode("ELM-1111", EXPIRES)));
		scheduler.runNext();
		api.answerPoll(SiteReply.ok(new LinkStatus(LinkStatus.DECLINED, null, null)));
		link.end();

		assertEquals(oakToken, stores.of(OAK).token);
		assertFalse(stores.of(OAK).stoppedAsking);
		assertNull(stores.of(ELM).token);
		assertTrue(stores.of(ELM).stoppedAsking);

		link.start(OAK, stores.of(OAK));
		assertEquals(LinkView.Phase.LINKED, lastView().getPhase());
		assertEquals(oakToken, link.token());
	}

	@Test
	public void retriesTheCodeRequestAfterRetryAfterWhenRateLimited()
	{
		link.start(OAK, stores.of(OAK));

		api.answerRequest(SiteReply.rateLimited(Duration.ofSeconds(30)));

		assertEquals(LinkView.Phase.RETRYING, lastView().getPhase());
		assertEquals(Duration.ofSeconds(30), scheduler.nextDelay());
		scheduler.runNext();
		assertEquals(2, api.requests.size());
	}

	@Test
	public void retriesTheCodeRequestWithGrowingDelaysWhenTheSiteFails()
	{
		link.start(OAK, stores.of(OAK));

		api.answerRequest(SiteReply.failed());
		Duration first = scheduler.nextDelay();
		scheduler.runNext();
		api.answerRequest(SiteReply.failed());
		Duration second = scheduler.nextDelay();

		assertEquals(LinkView.Phase.RETRYING, lastView().getPhase());
		assertTrue(first.compareTo(Duration.ofSeconds(1)) >= 0);
		assertTrue("backs off: " + first + " then " + second, second.compareTo(first) > 0);
	}

	@Test
	public void backingOffNeverWaitsPastTheCodesExpiry()
	{
		showCode();
		clock.now = EXPIRES.minusSeconds(8);

		api.answerPoll(SiteReply.rateLimited(Duration.ofSeconds(60)));

		assertEquals(Duration.ofSeconds(8), scheduler.nextDelay());
		clock.now = EXPIRES;
		scheduler.runNext();
		assertEquals(LinkView.Phase.EXPIRED, lastView().getPhase());
	}

	@Test
	public void aRejectedCodeRequestIsNotRetried()
	{
		link.start(OAK, stores.of(OAK));

		api.answerRequest(SiteReply.rejected());

		assertEquals(LinkView.Phase.FAILED, lastView().getPhase());
		assertTrue(lastView().canLink());
		assertNull(scheduler.pending());
	}

	@Test
	public void keepsPollingThroughSiteErrorsWhileTheCodeIsLive()
	{
		showCode();

		api.answerPoll(SiteReply.failed());
		assertTrue(scheduler.nextDelay().compareTo(Duration.ofSeconds(5)) >= 0);
		scheduler.runNext();
		api.answerPoll(SiteReply.rateLimited(Duration.ofSeconds(60)));

		assertEquals(Duration.ofSeconds(60), scheduler.nextDelay());
		assertEquals(LinkView.Phase.CODE, lastView().getPhase());
	}

	private void assertStaysQuietOnTheNextLogin()
	{
		link.end();
		int requests = api.requests.size();

		link.start(OAK, stores.of(OAK));

		assertEquals(LinkView.Phase.UNLINKED, lastView().getPhase());
		assertTrue(lastView().canLink());
		assertEquals("no request until Link is clicked", requests, api.requests.size());

		link.linkClicked();

		assertEquals(requests + 1, api.requests.size());
	}

	/** Starts a fresh account, answers with a code and runs the first poll. */
	private void showCode()
	{
		link.start(OAK, stores.of(OAK));
		api.answerRequest(SiteReply.ok(new LinkCode("OAK-4821", EXPIRES)));
		scheduler.runNext();
	}

	private LinkView lastView()
	{
		return views.get(views.size() - 1);
	}

	// ---- fakes at the plugin's boundaries: the Site, the clock, the scheduler and saved config ----

	static final class CodeRequest
	{
		final LinkAccount account;
		final String tokenSha256;
		final Consumer<SiteReply<LinkCode>> callback;

		CodeRequest(LinkAccount account, String tokenSha256, Consumer<SiteReply<LinkCode>> callback)
		{
			this.account = account;
			this.tokenSha256 = tokenSha256;
			this.callback = callback;
		}
	}

	static final class Poll
	{
		final String token;
		final String name;
		final Consumer<SiteReply<LinkStatus>> callback;

		Poll(String token, String name, Consumer<SiteReply<LinkStatus>> callback)
		{
			this.token = token;
			this.name = name;
			this.callback = callback;
		}
	}

	static final class FakeApi implements LinkApi
	{
		final List<CodeRequest> requests = new ArrayList<>();
		final List<Poll> polls = new ArrayList<>();

		@Override
		public void requestCode(LinkAccount account, String tokenSha256, Consumer<SiteReply<LinkCode>> callback)
		{
			requests.add(new CodeRequest(account, tokenSha256, callback));
		}

		@Override
		public void poll(String token, String name, Consumer<SiteReply<LinkStatus>> callback)
		{
			polls.add(new Poll(token, name, callback));
		}

		CodeRequest lastRequest()
		{
			return requests.get(requests.size() - 1);
		}

		Poll lastPoll()
		{
			return polls.get(polls.size() - 1);
		}

		void answerRequest(SiteReply<LinkCode> reply)
		{
			lastRequest().callback.accept(reply);
		}

		void answerPoll(SiteReply<LinkStatus> reply)
		{
			lastPoll().callback.accept(reply);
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

		/** Runs the next pending task, as the executor would once its delay passes. */
		void runNext()
		{
			Task t = pending();
			t.ran = true;
			t.runnable.run();
		}
	}

	static final class FakeStore implements LinkStore
	{
		String token;
		boolean stoppedAsking;

		@Nullable
		@Override
		public String token()
		{
			return token;
		}

		@Override
		public void saveToken(String token)
		{
			this.token = token;
		}

		@Override
		public void clearToken()
		{
			token = null;
		}

		@Override
		public boolean stoppedAsking()
		{
			return stoppedAsking;
		}

		@Override
		public void setStoppedAsking(boolean stopped)
		{
			stoppedAsking = stopped;
		}
	}

	/** One saved link per account, as RuneScape-profile config keeps it. */
	static final class FakeStores
	{
		final Map<Long, FakeStore> byAccount = new HashMap<>();

		FakeStore of(LinkAccount account)
		{
			return byAccount.computeIfAbsent(account.getHash(), h -> new FakeStore());
		}
	}

	static final class MutableClock extends Clock
	{
		Instant now;

		MutableClock(Instant now)
		{
			this.now = now;
		}

		@Override
		public ZoneOffset getZone()
		{
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(java.time.ZoneId zone)
		{
			return this;
		}

		@Override
		public Instant instant()
		{
			return now;
		}
	}
}
