package com.cotswoldsclan.companion.api;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Timeout;

/** OkHttp at the network boundary: records each call and answers it when a test says. */
final class FakeCalls implements Call.Factory
{
	private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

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

	static final class FakeCall implements Call
	{
		final Request request;
		Callback callback;

		FakeCall(Request request)
		{
			this.request = request;
		}

		/** Answers with the status and body, plus a {@code Retry-After} if given and any header name/value pairs. */
		void respond(int code, String body, String retryAfter, String... headers)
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
			for (int i = 0; i + 1 < headers.length; i += 2)
			{
				response.header(headers[i], headers[i + 1]);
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
