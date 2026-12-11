package com.cotswoldsclan.companion.stub;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * A local stand-in for the Site, for trying the plugin in game before the real one is live.
 * It speaks docs/api.md from memory: restart it and every link is forgotten (the plugin then
 * gets {@code 401} and shows "Link your account").
 *
 * <p>Run with {@code ./gradlew stub}, then the client with {@code ./gradlew run -PsiteUrl=http://localhost:8787}.
 * A link confirms itself {@value #CONFIRM_AFTER_SECONDS} seconds after the code is shown, as if the
 * Member had confirmed it in Discord.
 *
 * <p>To try the plugin's retries, make {@code POST /v1/reports} answer with a status:
 * {@code curl "localhost:8787/_stub/reports?status=503"} (or 400, 401, 429), and
 * {@code curl "localhost:8787/_stub/reports?status=0"} to accept them again.
 *
 * <p>To try level-ups without a level near a milestone, {@code ./gradlew stub -PlevelEveryFrom=1}
 * serves thresholds that send every level. {@code ./gradlew stub -PlowThresholds} serves
 * thresholds that almost everything clears: loot worth 1 gp, every kill count and Slayer task, every
 * tier, and an XP milestone every {@value #LOW_XP_STEP} XP. The plugin fetches them when the
 * account links, and again hourly.
 */
public final class StubSite
{
	static final int PORT = 8787;
	static final String LEVEL_EVERY_FROM = "stub.levelEveryFrom";
	static final String LOW_THRESHOLDS = "stub.lowThresholds";
	static final int LOW_XP_STEP = 100_000;
	static final int CONFIRM_AFTER_SECONDS = 15;
	private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().create();

	/** Token SHA-256 -> the pending link for it. */
	private final Map<String, Pending> pending = new ConcurrentHashMap<>();
	/** SHA-256 of linked tokens. */
	private final Set<String> linked = ConcurrentHashMap.newKeySet();
	private final Set<String> reportIds = ConcurrentHashMap.newKeySet();
	private volatile int forcedReportStatus;

	private static final class Pending
	{
		final String name;
		final String code;
		final Instant shownAt = Instant.now();
		final Instant expiresAt = shownAt.plus(Duration.ofMinutes(10));

		Pending(String name, String code)
		{
			this.name = name;
			this.code = code;
		}
	}

	public static void main(String[] args) throws IOException
	{
		StubSite site = new StubSite();
		HttpServer server = HttpServer.create(new InetSocketAddress("localhost", PORT), 0);
		server.createContext("/", site::handle);
		server.start();
		System.out.println("Stub Site on http://localhost:" + PORT + "/v1/");
		System.out.println("Start the client with: ./gradlew run -PsiteUrl=http://localhost:" + PORT);
	}

	private void handle(HttpExchange exchange) throws IOException
	{
		try
		{
			String method = exchange.getRequestMethod();
			String path = exchange.getRequestURI().getPath();
			String body = read(exchange.getRequestBody());
			System.out.printf("%n%s %s%n  User-Agent: %s%n  X-Cotswolds-Name: %s%n", method, exchange.getRequestURI(),
				exchange.getRequestHeaders().getFirst("User-Agent"),
				exchange.getRequestHeaders().getFirst("X-Cotswolds-Name"));
			if (exchange.getRequestHeaders().containsKey("If-None-Match"))
			{
				System.out.println("  If-None-Match: " + exchange.getRequestHeaders().getFirst("If-None-Match"));
			}
			if (!body.isEmpty())
			{
				System.out.println(indent(pretty(body)));
			}

			if (path.equals("/v1/link") && method.equals("POST"))
			{
				requestLink(exchange, body);
			}
			else if (path.equals("/v1/link") && method.equals("GET"))
			{
				pollLink(exchange);
			}
			else if (path.equals("/v1/thresholds") && method.equals("GET"))
			{
				thresholds(exchange);
			}
			else if (path.equals("/v1/reports") && method.equals("POST"))
			{
				report(exchange, body);
			}
			else if (path.equals("/_stub/reports"))
			{
				String query = exchange.getRequestURI().getQuery();
				forcedReportStatus = query != null && query.startsWith("status=") ? Integer.parseInt(query.substring(7)) : 0;
				send(exchange, 200, "{\"reports_status\": " + forcedReportStatus + "}");
			}
			else
			{
				error(exchange, 404, "not_found");
			}
		}
		catch (RuntimeException e)
		{
			e.printStackTrace();
			error(exchange, 500, "server_error");
		}
	}

	private void requestLink(HttpExchange exchange, String body) throws IOException
	{
		JsonObject request = object(body);
		if (request == null || !request.has("name") || !request.has("token_sha256"))
		{
			error(exchange, 400, "invalid_request");
			return;
		}
		String name = request.get("name").getAsString();
		String code = (name.replaceAll("[^A-Za-z]", "") + "XXX").substring(0, 3).toUpperCase()
			+ "-" + (1000 + ThreadLocalRandom.current().nextInt(9000));
		Pending link = new Pending(name, code);
		pending.put(request.get("token_sha256").getAsString(), link);
		System.out.println("  -> code " + code + ", confirms itself in " + CONFIRM_AFTER_SECONDS + " s");

		JsonObject answer = new JsonObject();
		answer.addProperty("code", code);
		answer.addProperty("expires_at", link.expiresAt.toString());
		send(exchange, 201, answer.toString());
	}

	private void pollLink(HttpExchange exchange) throws IOException
	{
		String hash = tokenHash(exchange);
		if (hash != null && linked.contains(hash))
		{
			send(exchange, 200, "{\"state\": \"linked\"}");
			return;
		}
		Pending link = hash == null ? null : pending.get(hash);
		if (link == null)
		{
			error(exchange, 401, "not_linked");
			return;
		}
		if (Instant.now().isAfter(link.expiresAt))
		{
			send(exchange, 200, "{\"state\": \"expired\"}");
		}
		else if (Instant.now().isAfter(link.shownAt.plusSeconds(CONFIRM_AFTER_SECONDS)))
		{
			pending.remove(hash);
			linked.add(hash);
			System.out.println("  -> " + link.name + " linked");
			send(exchange, 200, "{\"state\": \"linked\"}");
		}
		else
		{
			send(exchange, 200, "{\"state\": \"pending\", \"hint\": \"dm\"}");
		}
	}

	private void thresholds(HttpExchange exchange) throws IOException
	{
		if (!isLinked(exchange))
		{
			error(exchange, 401, "not_linked");
			return;
		}
		String body = sample("thresholds.json");
		String etag = "\"1\"";
		String levelEveryFrom = System.getProperty(LEVEL_EVERY_FROM);
		boolean low = System.getProperty(LOW_THRESHOLDS) != null;
		if (levelEveryFrom != null || low)
		{
			JsonObject thresholds = object(body);
			if (low)
			{
				lower(thresholds);
			}
			if (levelEveryFrom != null)
			{
				thresholds.addProperty("level_every_from", Integer.parseInt(levelEveryFrom));
			}
			body = thresholds.toString();
			etag = "\"stub-" + (low ? "low-" : "") + levelEveryFrom + "\"";
		}
		if (etag.equals(exchange.getRequestHeaders().getFirst("If-None-Match")))
		{
			System.out.println("  -> 304");
			exchange.getResponseHeaders().set("ETag", etag);
			exchange.sendResponseHeaders(304, -1);
			exchange.close();
			return;
		}
		exchange.getResponseHeaders().set("ETag", etag);
		send(exchange, 200, body);
	}

	/** Thresholds that almost every report clears, for trying each detector in game. */
	private static void lower(JsonObject thresholds)
	{
		thresholds.addProperty("loot_min_value", 1);
		thresholds.addProperty("level_every_from", 1);
		thresholds.addProperty("restricted_level_every_from", 1);
		JsonArray combatLevels = new JsonArray();
		for (int level = 4; level <= 126; level++)
		{
			combatLevels.add(level);
		}
		thresholds.add("combat_level_milestones", combatLevels);
		thresholds.addProperty("xp_milestone_step", LOW_XP_STEP);
		thresholds.addProperty("kill_count_step", 1);
		thresholds.addProperty("slayer_task_step", 1);
		thresholds.add("clue_always_tiers", tiers("beginner", "easy", "medium", "hard", "elite", "master"));
		thresholds.add("combat_task_tiers", tiers("easy", "medium", "hard", "elite", "master", "grandmaster"));
		thresholds.add("diary_tiers", tiers("easy", "medium", "hard", "elite"));
		thresholds.add("leagues_task_tiers", tiers("easy", "medium", "hard", "elite", "master"));
	}

	private static JsonArray tiers(String... tiers)
	{
		JsonArray array = new JsonArray();
		for (String tier : tiers)
		{
			array.add(tier);
		}
		return array;
	}

	private void report(HttpExchange exchange, String body) throws IOException
	{
		int forced = forcedReportStatus;
		if (forced == 401 || !isLinked(exchange))
		{
			error(exchange, 401, "not_linked");
			return;
		}
		if (forced == 429)
		{
			exchange.getResponseHeaders().set("Retry-After", "10");
			error(exchange, 429, "rate_limited");
			return;
		}
		if (forced == 400 || forced >= 500)
		{
			error(exchange, forced, forced == 400 ? "invalid_request" : "server_error");
			return;
		}

		JsonObject report = object(body);
		if (report == null || !report.has("id") || !report.has("kind") || !report.has("at")
			|| !report.has("account_type") || !report.has("data") || !report.get("data").isJsonObject())
		{
			error(exchange, 400, "invalid_request");
			return;
		}
		String id = report.get("id").getAsString();
		boolean duplicate = !reportIds.add(id);
		System.out.println("  -> accepted a " + report.get("kind").getAsString() + " report" + (duplicate ? " (duplicate)" : ""));
		send(exchange, 202, "{\"id\": \"" + id + "\", \"duplicate\": " + duplicate + "}");
	}

	private boolean isLinked(HttpExchange exchange)
	{
		String hash = tokenHash(exchange);
		return hash != null && linked.contains(hash);
	}

	private static String tokenHash(HttpExchange exchange)
	{
		String auth = exchange.getRequestHeaders().getFirst("Authorization");
		if (auth == null || !auth.startsWith("Bearer "))
		{
			return null;
		}
		try
		{
			byte[] digest = MessageDigest.getInstance("SHA-256")
				.digest(auth.substring(7).getBytes(StandardCharsets.US_ASCII));
			StringBuilder hex = new StringBuilder();
			for (byte b : digest)
			{
				hex.append(String.format("%02x", b));
			}
			return hex.toString();
		}
		catch (NoSuchAlgorithmException e)
		{
			throw new IllegalStateException(e);
		}
	}

	private static void error(HttpExchange exchange, int status, String error) throws IOException
	{
		System.out.println("  -> " + status + " " + error);
		send(exchange, status, "{\"error\": \"" + error + "\", \"message\": \"From the stub Site.\"}");
	}

	private static void send(HttpExchange exchange, int status, String body) throws IOException
	{
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, bytes.length);
		try (OutputStream out = exchange.getResponseBody())
		{
			out.write(bytes);
		}
	}

	private static JsonObject object(String json)
	{
		try
		{
			JsonElement element = new JsonParser().parse(json);
			return element.isJsonObject() ? element.getAsJsonObject() : null;
		}
		catch (RuntimeException e)
		{
			return null;
		}
	}

	private static String pretty(String json)
	{
		try
		{
			return PRETTY.toJson(new JsonParser().parse(json));
		}
		catch (RuntimeException e)
		{
			return json;
		}
	}

	private static String indent(String text)
	{
		return "  " + text.replace("\n", "\n  ");
	}

	private static String sample(String name) throws IOException
	{
		try (InputStream in = StubSite.class.getResourceAsStream("/api/v1/" + name))
		{
			return read(in);
		}
	}

	private static String read(InputStream in) throws IOException
	{
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] buffer = new byte[8192];
		for (int n; (n = in.read(buffer)) != -1; )
		{
			out.write(buffer, 0, n);
		}
		return out.toString(StandardCharsets.UTF_8.name());
	}
}
