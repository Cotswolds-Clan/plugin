package com.cotswoldsclan.companion.link;

import java.time.Duration;

/** Runs a task later, off the client thread. */
public interface Scheduler
{
	interface Cancellable
	{
		void cancel();
	}

	Cancellable after(Duration delay, Runnable task);
}
