package com.cotswoldsclan.companion.link;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;

/** The plugin's executor at the boundary: records each task and runs it when a test says. */
public final class FakeScheduler implements Scheduler
{
	public final List<Task> tasks = new ArrayList<>();

	public static final class Task implements Scheduler.Cancellable
	{
		public final Duration delay;
		public final Runnable runnable;
		public boolean cancelled;
		public boolean ran;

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

	/** The first task neither cancelled nor run, or null. */
	@Nullable
	public Task pending()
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

	public Duration nextDelay()
	{
		return pending().delay;
	}

	/** Runs the next pending task, as the executor would once its delay passes. */
	public void runNext()
	{
		Task t = pending();
		t.ran = true;
		t.runnable.run();
	}
}
